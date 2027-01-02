package dev.jdtech.jellyfin.betterfin.search

import dev.jdtech.jellyfin.api.JellyfinApi
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber

class SearchIndexCoordinator(
    private val jellyfinApi: JellyfinApi,
    private val appPreferences: AppPreferences,
    private val index: SearchIndexRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastSessionKey: String? = null
    private var lastBackgroundSyncMs = 0L

    fun start() {
        scope.launch { syncCurrent(forceFull = false) }
    }

    fun onResume() {
        scope.launch { syncIfDue() }
    }

    suspend fun ensureLoaded() {
        val serverId = appPreferences.getValue(appPreferences.currentServer) ?: return
        val userId = jellyfinApi.userId?.toString() ?: return
        index.ensureLoaded(serverId, userId)
    }

    fun syncInBackground() {
        scope.launch { syncIfDue() }
    }

    suspend fun syncIfDue() {
        val due =
            SearchSyncPolicy.shouldSyncInBackground(
                lastSyncEpochMs = index.lastSyncEpochMs(),
                nowEpochMs = System.currentTimeMillis(),
                hasCachedEntries = index.hasCachedEntries(),
            )
        if (
            !due &&
                System.currentTimeMillis() - lastBackgroundSyncMs <
                    SearchSyncPolicy.MIN_BACKGROUND_SYNC_MS
        ) {
            return
        }
        syncCurrent(forceFull = false)
    }

    fun clearForSessionChange() {
        index.clearAll()
        lastSessionKey = null
        lastBackgroundSyncMs = 0L
    }

    suspend fun syncCurrent(forceFull: Boolean) {
        val serverId = appPreferences.getValue(appPreferences.currentServer)
        val userId = jellyfinApi.userId?.toString()
        if (!SearchIndexSession.shouldSync(serverId, userId)) return
        serverId ?: return
        userId ?: return
        val key = "$serverId|$userId"
        val switched = lastSessionKey != null && lastSessionKey != key
        lastSessionKey = key
        runCatching { index.ensureLoaded(serverId, userId) }
        runCatching { index.sync(serverId, userId, forceFull = forceFull || switched) }
            .onFailure { error ->
                if (error is CancellationException) throw error
                Timber.w(error, "Search index sync failed")
            }
        lastBackgroundSyncMs = System.currentTimeMillis()
    }

    suspend fun rebuild() {
        val serverId = appPreferences.getValue(appPreferences.currentServer) ?: return
        val userId = jellyfinApi.userId?.toString() ?: return
        index.clearAndRebuild(serverId, userId)
        lastBackgroundSyncMs = System.currentTimeMillis()
    }
}
