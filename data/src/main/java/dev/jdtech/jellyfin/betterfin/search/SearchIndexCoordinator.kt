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

    fun start() {
        scope.launch { syncCurrent(forceFull = false) }
    }

    fun onResume() {
        scope.launch { syncCurrent(forceFull = false) }
    }

    suspend fun syncCurrent(forceFull: Boolean) {
        val serverId = appPreferences.getValue(appPreferences.currentServer) ?: return
        val userId = jellyfinApi.userId?.toString() ?: return
        val key = "$serverId|$userId"
        val switched = lastSessionKey != null && lastSessionKey != key
        lastSessionKey = key
        runCatching { index.ensureLoaded(serverId, userId) }
        runCatching { index.sync(serverId, userId, forceFull = forceFull || switched) }
            .onFailure { error ->
                if (error is CancellationException) throw error
                Timber.w(error, "Search index sync failed")
            }
    }

    suspend fun rebuild() {
        val serverId = appPreferences.getValue(appPreferences.currentServer) ?: return
        val userId = jellyfinApi.userId?.toString() ?: return
        index.clearAndRebuild(serverId, userId)
    }
}
