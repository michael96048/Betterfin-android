package dev.jdtech.jellyfin.betterfin.shuffle

import java.util.UUID

/**
 * In-memory flag for the current Show-Shuffle playback session. While active, Jellyfin watch-state
 * reporting is suppressed. Episodes start at 0:00 unless this session is resuming its own local
 * shuffle position.
 */
object ShowShuffleSession {
    @Volatile
    var active: Boolean = false
        private set

    @Volatile
    var queue: List<UUID> = emptyList()
        private set

    @Volatile
    var shuffleKey: String = ""
        private set

    @Volatile
    var resumeStartMs: Long = 0L
        private set

    @Volatile
    var resumeEpisodeId: UUID? = null
        private set

    private val startedIds = mutableSetOf<String>()

    fun begin(
        episodeIds: List<UUID> = emptyList(),
        shuffleKey: String = "",
        resumeStartMs: Long = 0L,
        resumeEpisodeId: UUID? = null,
    ) {
        queue = episodeIds
        startedIds.clear()
        this.shuffleKey = shuffleKey
        this.resumeStartMs = resumeStartMs.coerceAtLeast(0L)
        this.resumeEpisodeId = resumeEpisodeId
        active = true
    }

    fun markStarted(itemId: UUID) {
        startedIds += itemId.toString().lowercase()
    }

    fun hasStarted(itemId: UUID): Boolean = itemId.toString().lowercase() in startedIds

    fun consumeResumeStartMs(itemId: UUID): Long {
        if (!active || resumeStartMs <= 0L) return 0L
        val expected = resumeEpisodeId ?: queue.firstOrNull() ?: return 0L
        if (expected != itemId) return 0L
        val startMs = resumeStartMs
        resumeStartMs = 0L
        resumeEpisodeId = null
        return startMs
    }

    fun end() {
        active = false
        queue = emptyList()
        shuffleKey = ""
        resumeStartMs = 0L
        resumeEpisodeId = null
        startedIds.clear()
    }

    fun isActive(): Boolean = active

    fun forcesStartAtZero(): Boolean = active && queue.isNotEmpty()
}
