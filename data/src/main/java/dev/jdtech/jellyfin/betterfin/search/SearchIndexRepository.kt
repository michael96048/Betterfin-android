package dev.jdtech.jellyfin.betterfin.search

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.repository.JellyfinRepository
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import timber.log.Timber

class SearchIndexRepository(
    private val jellyfinApi: JellyfinApi,
    private val store: SearchIndexStore,
    private val repository: JellyfinRepository,
) {
    private val mutex = Mutex()
    private val snapshot = AtomicReference<SearchIndexSnapshot?>(null)
    private val syncGeneration = AtomicInteger(0)
    private var indexTotal = 0
    private var largeRefreshAnnounced = false

    fun currentEntries(): List<SearchIndexEntry> = snapshot.get()?.entries.orEmpty()

    fun localSearch(query: String): List<FindroidItem> {
        val baseUrl = repository.getBaseUrl()
        return SearchIndexMerge.localMatches(currentEntries(), query).mapNotNull {
            it.toFindroidItem(baseUrl)
        }
    }

    fun cancelSync() {
        syncGeneration.incrementAndGet()
    }

    suspend fun ensureLoaded(serverId: String, userId: String) {
        val current = snapshot.get()
        if (current != null && current.serverId == serverId && current.userId == userId) return
        withContext(Dispatchers.IO) {
            val entries = store.readEntries(serverId, userId)
            val meta = store.readMeta(serverId, userId)
            snapshot.set(
                SearchIndexSnapshot(serverId, userId, meta?.lastSyncEpochMs ?: 0L, entries),
            )
        }
    }

    suspend fun sync(serverId: String, userId: String, forceFull: Boolean) = mutex.withLock {
        val generation = syncGeneration.incrementAndGet()
        val meta = store.readMeta(serverId, userId)
        val existingEntries =
            snapshot.get()?.takeIf { it.serverId == serverId && it.userId == userId }?.entries
                ?: store.readEntries(serverId, userId)
        if (existingEntries.isNotEmpty()) {
            snapshot.set(
                SearchIndexSnapshot(
                    serverId,
                    userId,
                    meta?.lastSyncEpochMs ?: 0L,
                    existingEntries,
                ),
            )
        }

        val needsFull =
            forceFull || meta == null || meta.lastSyncEpochMs <= 0L || existingEntries.isEmpty()
        val startedAt = System.currentTimeMillis()
        largeRefreshAnnounced = false
        if (needsFull) {
            dev.jdtech.jellyfin.betterfin.status.LoadStatus.indexStarted(startedAt)
            store.clear(serverId, userId)
            snapshot.set(SearchIndexSnapshot(serverId, userId, 0L, emptyList()))
            val collected = mutableListOf<SearchIndexEntry>()
            try {
                pageItems(minDateLastSaved = null, idsOnly = false, reportTotal = true) { page ->
                    ensureCurrent(generation)
                    collected += page
                    store.upsertBatch(serverId, userId, page)
                    snapshot.set(SearchIndexSnapshot(serverId, userId, 0L, collected.toList()))
                    dev.jdtech.jellyfin.betterfin.status.LoadStatus.indexProgress(
                        collected.size,
                        indexTotal,
                    )
                }
                dev.jdtech.jellyfin.betterfin.status.LoadStatus.indexFinished()
            } catch (error: Exception) {
                dev.jdtech.jellyfin.betterfin.status.LoadStatus.indexFinished(failed = true)
                throw error
            }
            ensureCurrent(generation)
            val nextMeta = SearchIndexMeta(serverId, userId, startedAt, startedAt)
            store.replaceAll(serverId, userId, collected, nextMeta)
            snapshot.set(SearchIndexSnapshot(serverId, userId, startedAt, collected))
            return@withLock
        }

        val since =
            SearchSyncClock.minDateLastSaved((meta.lastSyncEpochMs - OVERLAP_MS).coerceAtLeast(0L))
        val changed = mutableListOf<SearchIndexEntry>()
        pageItems(minDateLastSaved = since, idsOnly = false) { page ->
            ensureCurrent(generation)
            changed += page
            if (changed.size >= LARGE_REFRESH_TITLES && !largeRefreshAnnounced) {
                largeRefreshAnnounced = true
                dev.jdtech.jellyfin.betterfin.status.LoadStatus.announceLibrarySetup()
            }
        }
        var merged = SearchIndexMerge.applyChanges(existingEntries, changed, emptyList())
        var removalCheckedAt = meta.lastRemovalCheckEpochMs
        val removedIds = mutableListOf<String>()
        if (startedAt - meta.lastRemovalCheckEpochMs >= REMOVAL_CHECK_INTERVAL_MS) {
            val liveIds = mutableSetOf<String>()
            pageItems(minDateLastSaved = null, idsOnly = true) { page ->
                ensureCurrent(generation)
                page.forEach { liveIds += it.id }
            }
            val kept = SearchIndexMerge.dropMissing(merged, liveIds)
            val keptIds = kept.map { it.id.lowercase() }.toSet()
            removedIds += merged.map { it.id }.filter { it.lowercase() !in keptIds }
            merged = kept
            removalCheckedAt = startedAt
        }
        ensureCurrent(generation)
        store.applyDelta(
            serverId,
            userId,
            changed,
            removedIds,
            SearchIndexMeta(serverId, userId, startedAt, removalCheckedAt),
        )
        snapshot.set(SearchIndexSnapshot(serverId, userId, startedAt, merged))
    }

    fun lastSyncEpochMs(): Long = snapshot.get()?.lastSyncEpochMs ?: 0L

    fun hasCachedEntries(): Boolean = currentEntries().isNotEmpty()

    suspend fun applyLibraryChange(
        serverId: String,
        userId: String,
        addedOrUpdated: Collection<String>,
        removed: Collection<String>,
    ) {
        mutex.withLock {
            val current =
                snapshot.get()?.takeIf { it.serverId == serverId && it.userId == userId }
                    ?: return@withLock
            val upserts = fetchByIds(addedOrUpdated)
            val nextEntries = SearchIndexMerge.applyChanges(current.entries, upserts, removed)
            store.deleteIds(serverId, userId, removed)
            store.upsertBatch(serverId, userId, upserts)
            snapshot.set(current.copy(entries = nextEntries))
        }
    }

    suspend fun clearAndRebuild(serverId: String, userId: String) {
        cancelSync()
        mutex.withLock {
            store.clear(serverId, userId)
            snapshot.set(null)
        }
        sync(serverId, userId, forceFull = true)
    }

    fun clearAll() {
        cancelSync()
        snapshot.set(null)
        store.clearAll()
    }

    private suspend fun ensureCurrent(generation: Int) {
        coroutineContext.ensureActive()
        if (generation != syncGeneration.get()) {
            throw CancellationException("Search index sync was replaced")
        }
    }

    private suspend fun pageItems(
        minDateLastSaved: java.time.LocalDateTime?,
        idsOnly: Boolean,
        reportTotal: Boolean = false,
        onPage: suspend (List<SearchIndexEntry>) -> Unit,
    ) {
        var start = 0
        while (true) {
            coroutineContext.ensureActive()
            val response =
                withContext(Dispatchers.IO) {
                    jellyfinApi.libraryApi
                        .getItems(
                            jellyfinApi.userId!!,
                            includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
                            recursive = true,
                            startIndex = start,
                            limit = PAGE_SIZE,
                            minDateLastSaved = minDateLastSaved,
                            fields = if (idsOnly) emptyList() else listOf(ItemFields.SORT_NAME),
                            enableUserData = false,
                            enableImages = !idsOnly,
                            enableImageTypes =
                                if (idsOnly) emptyList() else listOf(ImageType.PRIMARY),
                            imageTypeLimit = if (idsOnly) 0 else 1,
                            enableTotalRecordCount = reportTotal,
                        )
                        .content
                }
            if (reportTotal) {
                indexTotal = response.totalRecordCount
            }
            val page = response.items
            val entries =
                if (idsOnly) {
                    page.map { SearchIndexEntry(it.id.toString(), "", type = "Movie") }
                } else {
                    page.mapNotNull { it.toSearchIndexEntry() }
                }
            onPage(entries)
            if (page.size < PAGE_SIZE) break
            start += page.size
        }
    }

    private suspend fun fetchByIds(ids: Collection<String>): List<SearchIndexEntry> {
        val uuids = ids.mapNotNull { runCatching { UUID.fromString(it) }.getOrNull() }
        if (uuids.isEmpty()) return emptyList()
        return try {
            withContext(Dispatchers.IO) {
                jellyfinApi.libraryApi
                    .getItems(
                        jellyfinApi.userId!!,
                        ids = uuids,
                        fields = listOf(ItemFields.SORT_NAME),
                        enableUserData = false,
                        enableImageTypes = listOf(ImageType.PRIMARY),
                        imageTypeLimit = 1,
                        enableTotalRecordCount = false,
                    )
                    .content
                    .items
                    .mapNotNull { it.toSearchIndexEntry() }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Timber.w(error, "Unable to refresh search index items")
            emptyList()
        }
    }

    companion object {
        private const val PAGE_SIZE = 1500
        private const val OVERLAP_MS = 60_000L
        private const val REMOVAL_CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
        private const val LARGE_REFRESH_TITLES = 500
    }
}
