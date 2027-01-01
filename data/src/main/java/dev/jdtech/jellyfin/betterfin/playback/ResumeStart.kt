package dev.jdtech.jellyfin.betterfin.playback

object ResumeStart {
    fun ticksToMs(ticks: Long): Long = ticks / 10_000L

    fun shouldSeekToSaved(currentMs: Long, savedMs: Long): Boolean {
        if (savedMs <= 0L) return false
        return currentMs + 250L < savedMs || currentMs > savedMs + 1_000L
    }

    fun nextQueueStartMs(savedPositionTicks: Long, shuffleActive: Boolean): Long {
        if (shuffleActive) return 0L
        return ticksToMs(savedPositionTicks).coerceAtLeast(0L)
    }
}
