package dev.jdtech.jellyfin.betterfin.shuffle

import java.util.UUID

/**
 * In-memory flag for the current Show-Shuffle playback session. While active, Jellyfin watch-state
 * reporting is suppressed and episodes start at 0:00.
 */
object ShowShuffleSession {
    @Volatile
    var active: Boolean = false
        private set

    @Volatile
    var queue: List<UUID> = emptyList()
        private set

    fun begin(episodeIds: List<UUID> = emptyList()) {
        queue = episodeIds
        active = true
    }

    fun end() {
        active = false
        queue = emptyList()
    }

    fun isActive(): Boolean = active
}
