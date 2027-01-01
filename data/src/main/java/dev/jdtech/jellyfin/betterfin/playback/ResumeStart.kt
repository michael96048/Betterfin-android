package dev.jdtech.jellyfin.betterfin.playback

object ResumeStart {
    fun ticksToMs(ticks: Long): Long = ticks / 10_000L

    fun startPositionMs(
        savedTicks: Long,
        startFromBeginning: Boolean,
        shuffleActive: Boolean,
        shuffleResumeMs: Long = 0L,
    ): Long {
        if (shuffleActive) return shuffleResumeMs.coerceAtLeast(0L)
        if (startFromBeginning) return 0L
        return ticksToMs(savedTicks).coerceAtLeast(0L)
    }

    fun resolvedTicks(fetchedTicks: Long?, fallbackTicks: Long): Long {
        return fetchedTicks ?: fallbackTicks
    }

    fun shouldSeekToSaved(currentMs: Long, savedMs: Long): Boolean {
        if (savedMs <= 0L) return false
        return currentMs + 250L < savedMs || currentMs > savedMs + 1_000L
    }

    fun resumeReached(currentMs: Long, targetMs: Long): Boolean {
        if (targetMs <= 0L) return true
        return currentMs + 1_000L >= targetMs
    }

    fun shouldHoldProgressReport(currentMs: Long, targetMs: Long, resumeSettled: Boolean): Boolean {
        if (resumeSettled || targetMs <= 0L) return false
        return currentMs + 1_000L < targetMs
    }

    fun nextQueueStartMs(savedPositionTicks: Long, shuffleActive: Boolean): Long {
        if (shuffleActive) return 0L
        return ticksToMs(savedPositionTicks).coerceAtLeast(0L)
    }
}
