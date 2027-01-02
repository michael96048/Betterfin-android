package dev.jdtech.jellyfin.film.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.betterfin.BetterfinLibraryService
import dev.jdtech.jellyfin.betterfin.home.HomeRowCatalog
import dev.jdtech.jellyfin.betterfin.home.HomeRowSnapshot
import dev.jdtech.jellyfin.betterfin.prefs.BetterfinLocalStore
import dev.jdtech.jellyfin.betterfin.search.SearchIndexCoordinator
import dev.jdtech.jellyfin.betterfin.watchlater.WatchLaterRepository
import dev.jdtech.jellyfin.database.ServerDatabaseDao
import dev.jdtech.jellyfin.film.R as FilmR
import dev.jdtech.jellyfin.models.CollectionType
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidSeason
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.models.HomeItem
import dev.jdtech.jellyfin.models.HomeSection
import dev.jdtech.jellyfin.models.UiText
import dev.jdtech.jellyfin.repository.JellyfinRepository
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import dev.jdtech.jellyfin.utils.toView
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

@HiltViewModel
class HomeViewModel
@Inject
constructor(
    val repository: JellyfinRepository,
    val appPreferences: AppPreferences,
    val database: ServerDatabaseDao,
    private val betterfinLibraryService: BetterfinLibraryService,
    private val betterfinLocalStore: BetterfinLocalStore,
    private val watchLaterRepository: WatchLaterRepository,
    private val searchIndexCoordinator: SearchIndexCoordinator,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeState())
    val state = _state.asStateFlow()

    private val eventsChannel = Channel<HomeEvent>()
    val events = eventsChannel.receiveAsFlow()

    private val pendingHiddenIds = mutableSetOf<UUID>()
    private var loadJob: Job? = null
    private var recommendedJob: Job? = null
    private var lastResumeIds: Set<String> = emptySet()
    private var forceRecommendedRefresh = false

    init {
        runCatching { hydrateSnapshots() }
            .onFailure { Timber.e(it, "Failed to hydrate home snapshots") }
        viewModelScope.launch(Dispatchers.Default) {
            appPreferences.getValue(appPreferences.currentServer)?.let { serverId ->
                loadServerName(serverId)
            }
        }
    }

    fun loadData(forceRecommended: Boolean = false) {
        Timber.i("Loading data")
        forceRecommendedRefresh = forceRecommended
        runCatching { hydrateSnapshots() }
            .onFailure { Timber.e(it, "Failed to hydrate home snapshots") }
        loadJob?.cancel()
        recommendedJob?.cancel()
        loadJob =
            viewModelScope.launch(Dispatchers.Default) {
                _state.update { it.copy(isLoading = true, error = null) }
                try {
                    appPreferences.getValue(appPreferences.currentServer)?.let { serverId ->
                        kotlinx.coroutines.withTimeoutOrNull(8_000L) { loadServerName(serverId) }
                    }

                    val rows = betterfinLocalStore.homeRows()
                    _state.update {
                        it.copy(rowOrder = rows.filter { row -> row.visible }.map { row -> row.id })
                    }

                    runCatching { hydrateSnapshots() }
                        .onFailure { Timber.e(it, "Failed to hydrate home snapshots") }

                    searchIndexCoordinator.onResume()
                    recommendedJob =
                        viewModelScope.launch(Dispatchers.Default) {
                            loadSection("recommended", core = false) { loadRecommended() }
                        }
                    val results = coroutineScope {
                        listOf(
                                async {
                                    loadSection("suggestions", core = true) { loadSuggestions() }
                                },
                                async { loadSection("resume", core = true) { loadResumeItems() } },
                                async {
                                    loadSection("watchLater", core = false) { loadWatchLater() }
                                },
                                async {
                                    loadSection("pinned", core = false) { loadPinnedPlaylists() }
                                },
                                async { loadSection("views", core = true) { loadViews() } },
                            )
                            .awaitAll()
                    }

                    val coreResults = results.filter { it.core }
                    val allCoreFailed = coreResults.isNotEmpty() && coreResults.all { !it.ok }
                    val hasContent =
                        _state.value.suggestionsSection != null ||
                            _state.value.resumeSection != null ||
                            _state.value.views.isNotEmpty()
                    if (allCoreFailed && !hasContent) {
                        _state.update {
                            it.copy(
                                error =
                                    Exception(
                                        "Home could not be loaded. Check the connection and retry.",
                                    ),
                            )
                        }
                    }
                } catch (e: Exception) {
                    Timber.e(e, "Home load failed")
                    if (dev.jdtech.jellyfin.betterfin.session.LaunchSession.isUnauthorized(e)) {
                        runCatching { repository.clearRejectedSession() }
                    }
                    val hasContent =
                        _state.value.suggestionsSection != null ||
                            _state.value.resumeSection != null ||
                            _state.value.views.isNotEmpty()
                    if (!hasContent) {
                        _state.update {
                            it.copy(
                                error =
                                    Exception(
                                        "Home could not be loaded. Check the connection and retry.",
                                    ),
                            )
                        }
                    }
                } finally {
                    _state.update { it.copy(isLoading = false) }
                    dev.jdtech.jellyfin.betterfin.status.LoadStatus.clearHomeTasks()
                }
            }
    }

    private fun hydrateSnapshots() {
        val cacheKey = recommendedCacheKey() ?: return
        val hydrated =
            HomeSnapshotHydration.apply(
                state = _state.value,
                continueJson =
                    betterfinLocalStore.continueWatchingSnapshot(cacheKey.first, cacheKey.second),
                recommendedJson =
                    betterfinLocalStore.recommendedSnapshot(cacheKey.first, cacheKey.second),
                pendingHiddenIds = pendingHiddenIds,
                pendingWatchedIds = betterfinLocalStore.pendingWatchedIds(),
            )
        lastResumeIds =
            hydrated.resumeSection
                ?.homeSection
                ?.items
                ?.map { it.id.toString().lowercase() }
                ?.toSet() ?: lastResumeIds
        _state.update {
            it.copy(
                resumeSection = hydrated.resumeSection ?: it.resumeSection,
                recommendedSection = hydrated.recommendedSection ?: it.recommendedSection,
            )
        }
    }

    private data class SectionResult(val core: Boolean, val ok: Boolean)

    private suspend fun loadSection(
        name: String,
        core: Boolean,
        load: suspend () -> Unit,
    ): SectionResult {
        val label =
            when (name) {
                "resume" -> "Refreshing Continue Watching"
                "suggestions" -> "Loading Home rows"
                "views" -> "Loading Recently Added"
                "recommended" -> "Loading Recommended for You"
                "watchLater" -> "Loading Watch Later"
                "pinned" -> "Loading pinned playlists"
                else -> "Loading Home rows"
            }
        dev.jdtech.jellyfin.betterfin.status.LoadStatus.homeStarted(label)
        var failed = false
        return try {
            kotlinx.coroutines.withTimeout(20_000L) { load() }
            SectionResult(core = core, ok = true)
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            failed = true
            Timber.e(e, "Home section $name timed out")
            SectionResult(core = core, ok = false)
        } catch (e: kotlinx.coroutines.CancellationException) {
            failed = true
            throw e
        } catch (e: Exception) {
            failed = true
            Timber.e(e, "Home section $name failed")
            if (dev.jdtech.jellyfin.betterfin.session.LaunchSession.isUnauthorized(e)) {
                runCatching {
                    kotlinx.coroutines.withTimeoutOrNull(4_000L) {
                        repository.clearRejectedSession()
                    }
                }
            }
            SectionResult(core = core, ok = false)
        } finally {
            dev.jdtech.jellyfin.betterfin.status.LoadStatus.homeFinished(label, failed = failed)
        }
    }

    private suspend fun loadServerName(serverId: String) {
        val server = database.getServer(serverId)
        if (server != null) {
            _state.update { it.copy(server = server) }
        }
        val publicName = runCatching { repository.getPublicSystemInfo().serverName }.getOrNull()
        val caption =
            dev.jdtech.jellyfin.betterfin.server.ServerDisplayName.choose(
                publicName,
                server?.name,
            )
        _state.update { it.copy(serverCaption = caption) }
        val user = database.getServerCurrentUser(serverId)
        if (user != null) {
            _state.update { it.copy(userName = user.name, userId = user.id) }
        }
    }

    private suspend fun loadSuggestions() {
        Timber.i("Loading suggestions")
        if (!appPreferences.getValue(appPreferences.homeSuggestions)) {
            _state.update { it.copy(suggestionsSection = null) }
            return
        }

        val items = repository.getSuggestions()

        val section =
            if (items.isEmpty()) {
                null
            } else {
                HomeItem.Suggestions(id = UUID_SUGGESTIONS, items = items)
            }

        _state.update { it.copy(suggestionsSection = section) }
    }

    private suspend fun loadResumeItems() {
        Timber.i("Loading resume items")
        if (!appPreferences.getValue(appPreferences.homeContinueWatching)) {
            _state.update { it.copy(resumeSection = null) }
            lastResumeIds = emptySet()
            return
        }

        val loaded = betterfinLibraryService.loadUnifiedContinueWatching()
        if (!loaded.ok) {
            return
        }
        pendingHiddenIds.removeAll { id -> loaded.items.none { it.id == id } }
        val resumeItems = loaded.items.filter { it.id !in pendingHiddenIds }
        lastResumeIds = resumeItems.map { it.id.toString().lowercase() }.toSet()
        if (
            !betterfinLocalStore
                .homeRows()
                .first { it.id == HomeRowCatalog.CONTINUE_WATCHING }
                .visible
        ) {
            _state.update { it.copy(resumeSection = null) }
            return
        }

        val section =
            if (resumeItems.isEmpty()) {
                null
            } else {
                HomeItem.Section(
                    HomeSection(UUID_CONTINUE_WATCHING, UI_TEXT_CONTINUE_WATCHING, resumeItems),
                )
            }

        recommendedCacheKey()?.let { (serverId, userId) ->
            betterfinLocalStore.setContinueWatchingSnapshot(
                serverId,
                userId,
                HomeRowSnapshot.encode(resumeItems),
            )
        }
        _state.update { it.copy(resumeSection = section) }
    }

    private suspend fun loadNextUpItems() {
        _state.update { it.copy(nextUpSection = null) }
    }

    private suspend fun loadRecommended() {
        if (!appPreferences.getValue(appPreferences.homeRecommended)) {
            _state.update { it.copy(recommendedSection = null) }
            return
        }
        if (!betterfinLocalStore.homeRows().first { it.id == HomeRowCatalog.RECOMMENDED }.visible) {
            _state.update { it.copy(recommendedSection = null) }
            return
        }
        val cacheKey = recommendedCacheKey()
        if (
            !forceRecommendedRefresh &&
                cacheKey != null &&
                betterfinLocalStore.recommendedCacheFresh(cacheKey.first, cacheKey.second) &&
                _state.value.recommendedSection != null
        ) {
            return
        }
        val loaded = runCatching {
            betterfinLibraryService.loadRecommendations(lastResumeIds)
        }
            .getOrNull()
        if (loaded == null || !loaded.ok) {
            return
        }
        val items =
            loaded.items
                .map { it.item }
                .filter {
                    !it.played &&
                        it.id.toString().lowercase() !in betterfinLocalStore.pendingWatchedIds()
                }
        if (cacheKey != null) {
            betterfinLocalStore.setCachedRecommended(
                cacheKey.first,
                cacheKey.second,
                items.map { it.id.toString() },
            )
            betterfinLocalStore.setRecommendedSnapshot(
                cacheKey.first,
                cacheKey.second,
                HomeRowSnapshot.encode(items),
            )
        }
        _state.update { it.copy(recommendedSection = recommendedSection(items)) }
    }

    private fun recommendedSection(items: List<FindroidItem>): HomeItem.Section? {
        return HomeSnapshotHydration.recommendedSection(items)
    }

    companion object {
        internal val UUID_SUGGESTIONS = UUID.fromString("31e47044-9b79-4bb0-99d0-0e477ed65420")
        internal val UUID_CONTINUE_WATCHING =
            UUID(4937169328197226115, -4704919157662094443) // 44845958-8326-4e83-beb4-c4f42e9eeb95
        internal val UUID_NEXT_UP =
            UUID(1783371395749072194, -6164625418200444295) // 18bfced5-f237-4d42-aa72-d9d7fed19279
        internal val UUID_RECOMMENDED = UUID.fromString("7c2d1a90-4b11-4f0a-9d3e-2f6a8c1b0e55")

        internal val UI_TEXT_CONTINUE_WATCHING =
            UiText.StringResource(FilmR.string.continue_watching)
        internal val UI_TEXT_NEXT_UP = UiText.StringResource(FilmR.string.next_up)
        internal val UI_TEXT_RECOMMENDED = UiText.StringResource(FilmR.string.recommended_for_you)
    }

    private fun recommendedCacheKey(): Pair<String, String>? {
        val serverId = appPreferences.getValue(appPreferences.currentServer) ?: return null
        val userId = runCatching { repository.getUserId().toString() }.getOrNull() ?: return null
        return serverId to userId
    }

    private suspend fun loadWatchLater() {
        if (!betterfinLocalStore.homeRows().first { it.id == HomeRowCatalog.WATCH_LATER }.visible) {
            _state.update { it.copy(watchLaterSection = null) }
            return
        }
        val items = watchLaterRepository.items()
        val section =
            if (items.isEmpty()) {
                null
            } else {
                HomeItem.Section(
                    HomeSection(
                        UUID.fromString("6f2a1c90-4d77-4b18-9e21-0a8c5d3f7b12"),
                        UiText.StringResource(FilmR.string.watch_later),
                        items,
                    ),
                )
            }
        _state.update { it.copy(watchLaterSection = section) }
    }

    private suspend fun loadPinnedPlaylists() {
        if (
            !betterfinLocalStore
                .homeRows()
                .first { it.id == HomeRowCatalog.PINNED_PLAYLISTS }
                .visible
        ) {
            _state.update { it.copy(pinnedSection = null) }
            return
        }
        val items = betterfinLibraryService.loadPinnedPlaylistShows()
        val section =
            if (items.isEmpty()) {
                null
            } else {
                HomeItem.Section(
                    HomeSection(
                        UUID.fromString("0b7e4c21-9a55-4d18-8f02-6c1d9a7b3e44"),
                        UiText.StringResource(FilmR.string.pinned_playlists),
                        items,
                    ),
                )
            }
        _state.update { it.copy(pinnedSection = section) }
    }

    private suspend fun loadViews() {
        Timber.i("Loading views")
        val items =
            if (appPreferences.getValue(appPreferences.homeLatest)) {
                repository
                    .getUserViews()
                    .filter { view ->
                        CollectionType.fromString(view.collectionType?.serialName) in
                            CollectionType.supported
                    }
                    .map { view -> view to repository.getLatestMedia(view.id) }
                    .filter { (_, latest) -> latest.isNotEmpty() }
                    .map { (view, latest) -> view.toView(latest) }
                    .map { HomeItem.ViewItem(it) }
            } else {
                emptyList()
            }

        _state.update { it.copy(views = items) }
    }

    fun onAction(action: HomeAction) {
        when (action) {
            is HomeAction.OnRetryClick -> {
                loadData(forceRecommended = true)
            }
            is HomeAction.OnRemoveFromContinueWatching -> {
                removeFromContinueWatching(action.item)
            }
            is HomeAction.OnRemoveFromNextUp -> {
                removeFromContinueWatching(action.item)
            }
            is HomeAction.OnMarkPlayed -> {
                markPlayed(action.item)
            }
            is HomeAction.OnMarkUnplayed -> {
                markUnplayed(action.item)
            }
            is HomeAction.OnToggleFavorite -> {
                toggleFavorite(action.item)
            }
            else -> Unit
        }
    }

    private fun toggleFavorite(item: FindroidItem) {
        if (!dev.jdtech.jellyfin.betterfin.favorite.FavoriteAction.supported(item)) return
        val current = currentHomeItem(item.id) ?: item
        val nextFavorite = !current.favorite
        applyFavorite(item.id, nextFavorite)
        viewModelScope.launch {
            try {
                if (nextFavorite) {
                    repository.markAsFavorite(item.id)
                } else {
                    repository.unmarkAsFavorite(item.id)
                }
            } catch (e: Exception) {
                Timber.e(e, "Favorite toggle failed")
                applyFavorite(item.id, current.favorite)
            }
        }
    }

    private fun currentHomeItem(itemId: UUID): FindroidItem? {
        val state = _state.value
        val pools =
            listOf(
                state.suggestionsSection?.items.orEmpty(),
                state.resumeSection?.homeSection?.items.orEmpty(),
                state.nextUpSection?.homeSection?.items.orEmpty(),
                state.recommendedSection?.homeSection?.items.orEmpty(),
                state.watchLaterSection?.homeSection?.items.orEmpty(),
                state.pinnedSection?.homeSection?.items.orEmpty(),
                state.views.flatMap { it.view.items },
            )
        return pools.firstNotNullOfOrNull { items -> items.firstOrNull { it.id == itemId } }
    }

    private fun applyFavorite(itemId: UUID, favorite: Boolean) {
        _state.update { state ->
            state.copy(
                suggestionsSection =
                    state.suggestionsSection?.let { section ->
                        section.copy(
                            items = section.items.map { it.withFavorite(itemId, favorite) },
                        )
                    },
                resumeSection = state.resumeSection?.withFavorite(itemId, favorite),
                nextUpSection = state.nextUpSection?.withFavorite(itemId, favorite),
                recommendedSection = state.recommendedSection?.withFavorite(itemId, favorite),
                watchLaterSection = state.watchLaterSection?.withFavorite(itemId, favorite),
                pinnedSection = state.pinnedSection?.withFavorite(itemId, favorite),
                views = state.views.map { it.withFavorite(itemId, favorite) },
            )
        }
        persistContinueWatchingSnapshot(_state.value.resumeSection?.homeSection?.items.orEmpty())
        persistRecommendedSnapshot(_state.value.recommendedSection?.homeSection?.items.orEmpty())
    }

    private fun markPlayed(item: FindroidItem) {
        val previousRecommended = _state.value.recommendedSection
        val previousResume = _state.value.resumeSection
        betterfinLocalStore.addPendingWatched(item.id.toString())
        recommendedCacheKey()?.let { (serverId, userId) ->
            betterfinLocalStore.removeCachedRecommendedId(serverId, userId, item.id.toString())
        }
        previousRecommended?.let { section ->
            val remaining = section.homeSection.items.filter { it.id != item.id }
            _state.update { it.copy(recommendedSection = recommendedSection(remaining)) }
            persistRecommendedSnapshot(remaining)
        }
        previousResume?.let { section ->
            val remaining = section.homeSection.items.filter { it.id != item.id }
            _state.update {
                it.copy(
                    resumeSection =
                        if (remaining.isEmpty()) {
                            null
                        } else {
                            HomeItem.Section(section.homeSection.copy(items = remaining))
                        },
                )
            }
            persistContinueWatchingSnapshot(remaining)
        }
        viewModelScope.launch {
            val ok = repository.markAsPlayed(item.id)
            if (ok) {
                betterfinLocalStore.removePendingWatched(item.id.toString())
            } else {
                betterfinLocalStore.removePendingWatched(item.id.toString())
                _state.update {
                    it.copy(
                        recommendedSection = previousRecommended,
                        resumeSection = previousResume,
                    )
                }
                persistRecommendedSnapshot(previousRecommended?.homeSection?.items.orEmpty())
                persistContinueWatchingSnapshot(previousResume?.homeSection?.items.orEmpty())
                eventsChannel.send(HomeEvent.MarkWatchedFailed)
            }
        }
    }

    private fun markUnplayed(item: FindroidItem) {
        val previousRecommended = _state.value.recommendedSection
        val previousResume = _state.value.resumeSection
        val previousViews = _state.value.views
        betterfinLocalStore.removePendingWatched(item.id.toString())
        _state.update { state ->
            state.copy(
                recommendedSection = state.recommendedSection?.withPlayed(item.id, false),
                resumeSection = state.resumeSection?.withPlayed(item.id, false),
                views = state.views.map { it.withPlayed(item.id, false) },
            )
        }
        persistRecommendedSnapshot(_state.value.recommendedSection?.homeSection?.items.orEmpty())
        persistContinueWatchingSnapshot(_state.value.resumeSection?.homeSection?.items.orEmpty())
        viewModelScope.launch {
            val ok = repository.markAsUnplayed(item.id)
            if (!ok) {
                _state.update {
                    it.copy(
                        recommendedSection = previousRecommended,
                        resumeSection = previousResume,
                        views = previousViews,
                    )
                }
                persistRecommendedSnapshot(previousRecommended?.homeSection?.items.orEmpty())
                persistContinueWatchingSnapshot(previousResume?.homeSection?.items.orEmpty())
                eventsChannel.send(HomeEvent.MarkWatchedFailed)
            }
        }
    }

    private fun removeFromContinueWatching(item: FindroidItem) {
        val previous = _state.value.resumeSection
        pendingHiddenIds += item.id
        previous?.let { section ->
            val remaining = section.homeSection.items.filter { it.id != item.id }
            _state.update {
                it.copy(
                    resumeSection =
                        if (remaining.isEmpty()) {
                            null
                        } else {
                            HomeItem.Section(section.homeSection.copy(items = remaining))
                        },
                )
            }
            persistContinueWatchingSnapshot(remaining)
        }
        viewModelScope.launch {
            val removed =
                if (item is FindroidEpisode && item.playbackPositionTicks <= 0L) {
                    betterfinLibraryService.hideFromNextUp(item)
                } else {
                    betterfinLibraryService.hideFromContinueWatching(item.id)
                }
            if (!removed) {
                pendingHiddenIds -= item.id
                _state.update { it.copy(resumeSection = previous) }
                persistContinueWatchingSnapshot(previous?.homeSection?.items.orEmpty())
                eventsChannel.send(HomeEvent.RemoveFromContinueWatchingFailed)
            }
        }
    }

    private fun persistContinueWatchingSnapshot(items: List<FindroidItem>) {
        recommendedCacheKey()?.let { (serverId, userId) ->
            betterfinLocalStore.setContinueWatchingSnapshot(
                serverId,
                userId,
                HomeRowSnapshot.encode(items),
            )
        }
    }

    private fun persistRecommendedSnapshot(items: List<FindroidItem>) {
        recommendedCacheKey()?.let { (serverId, userId) ->
            betterfinLocalStore.setRecommendedSnapshot(
                serverId,
                userId,
                HomeRowSnapshot.encode(items),
            )
            betterfinLocalStore.setCachedRecommended(
                serverId,
                userId,
                items.map { it.id.toString() },
            )
        }
    }
}

private fun HomeItem.Section.withPlayed(itemId: UUID, played: Boolean): HomeItem.Section {
    return HomeItem.Section(
        homeSection.copy(items = homeSection.items.map { it.withPlayed(itemId, played) }),
    )
}

private fun HomeItem.ViewItem.withPlayed(itemId: UUID, played: Boolean): HomeItem.ViewItem {
    return copy(view = view.copy(items = view.items.map { it.withPlayed(itemId, played) }))
}

private fun HomeItem.Section.withFavorite(itemId: UUID, favorite: Boolean): HomeItem.Section {
    return HomeItem.Section(
        homeSection.copy(items = homeSection.items.map { it.withFavorite(itemId, favorite) }),
    )
}

private fun HomeItem.ViewItem.withFavorite(itemId: UUID, favorite: Boolean): HomeItem.ViewItem {
    return copy(view = view.copy(items = view.items.map { it.withFavorite(itemId, favorite) }))
}

private fun FindroidItem.withFavorite(itemId: UUID, favorite: Boolean): FindroidItem {
    if (id != itemId) return this
    return when (this) {
        is FindroidMovie -> copy(favorite = favorite)
        is FindroidEpisode -> copy(favorite = favorite)
        is FindroidShow -> copy(favorite = favorite)
        is FindroidSeason -> copy(favorite = favorite)
        else -> this
    }
}

private fun FindroidItem.withPlayed(itemId: UUID, played: Boolean): FindroidItem {
    if (id != itemId) return this
    return when (this) {
        is FindroidMovie -> copy(played = played)
        is FindroidEpisode -> copy(played = played)
        is FindroidShow -> copy(played = played)
        is FindroidSeason -> copy(played = played)
        else -> this
    }
}
