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

    private val startedIds = mutableSetOf<String>()

    fun begin(episodeIds: List<UUID> = emptyList()) {
        queue = episodeIds
        startedIds.clear()
        active = true
    }

    fun markStarted(itemId: UUID) {
        startedIds += itemId.toString().lowercase()
    }

    fun hasStarted(itemId: UUID): Boolean = itemId.toString().lowercase() in startedIds

    fun end() {
        active = false
        queue = emptyList()
        startedIds.clear()
    }

    fun isActive(): Boolean = active
}
