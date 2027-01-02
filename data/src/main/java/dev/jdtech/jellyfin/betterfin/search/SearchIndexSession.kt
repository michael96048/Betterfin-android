package dev.jdtech.jellyfin.betterfin.search

object SearchIndexSession {
    fun shouldSync(serverId: String?, userId: String?): Boolean {
        return !serverId.isNullOrBlank() && !userId.isNullOrBlank()
    }

    fun shouldClear(
        sessionMissing: Boolean,
        explicitSignOut: Boolean,
        userSwitched: Boolean,
        serverChanged: Boolean,
    ): Boolean {
        if (sessionMissing && !explicitSignOut && !userSwitched && !serverChanged) return false
        return explicitSignOut || userSwitched || serverChanged
    }
}
