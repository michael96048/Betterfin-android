package dev.jdtech.jellyfin.betterfin.search

object SearchSyncPolicy {
    const val MIN_BACKGROUND_SYNC_MS = 10 * 60 * 1000L

    fun shouldSyncInBackground(
        lastSyncEpochMs: Long,
        nowEpochMs: Long,
        hasCachedEntries: Boolean,
        force: Boolean = false,
    ): Boolean {
        if (force || !hasCachedEntries || lastSyncEpochMs <= 0L) return true
        return nowEpochMs - lastSyncEpochMs >= MIN_BACKGROUND_SYNC_MS
    }
}
