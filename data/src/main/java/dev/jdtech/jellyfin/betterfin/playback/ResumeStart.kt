package dev.jdtech.jellyfin.betterfin.playback

object ResumeStart {
    const val EARLY_START_MS = 10_000L
    const val SEEK_EARLY_TOLERANCE_MS = 3_000L

    fun ticksToMs(ticks: Long): Long = ticks / 10_000L

    fun msToTicks(positionMs: Long): Long = positionMs * 10_000L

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

    fun isMatroska(container: String?): Boolean {
        val value = container?.lowercase().orEmpty()
        return value.contains("mkv") || value.contains("matroska") || value.contains("webm")
    }

    fun shouldServerStart(
        supportsDirectPlay: Boolean,
        container: String?,
        positionMs: Long,
        forceServerStream: Boolean = false,
    ): Boolean {
        if (forceServerStream) return true
        return !supportsDirectPlay
    }

    fun shouldRemuxDirectPlay(
        directPlay: Boolean,
        container: String?,
        seekableKnown: Boolean,
        seekable: Boolean,
        positionMs: Long,
    ): Boolean {
        if (!directPlay || positionMs <= 0L) return false
        return seekableKnown && !seekable
    }

    fun mediaStartMs(savedPositionMs: Long, directPlay: Boolean): Long {
        return if (directPlay) savedPositionMs.coerceAtLeast(0L) else 0L
    }

    fun reportedPositionMs(currentMs: Long, pendingMs: Long, settled: Boolean): Long {
        if (!settled && pendingMs > 0L) return pendingMs
        return currentMs.coerceAtLeast(0L)
    }

    fun shouldFallbackToServerStream(
        directPlay: Boolean,
        seekFailed: Boolean,
        alreadyFellBack: Boolean,
    ): Boolean {
        return directPlay && seekFailed && !alreadyFellBack
    }

    fun playWhenReadyAfterSeek(wasPlaying: Boolean): Boolean = wasPlaying

    fun dragSeekPositionMs(dragPositionMs: Long, durationMs: Long): Long {
        if (durationMs <= 0L) return dragPositionMs.coerceAtLeast(0L)
        return dragPositionMs.coerceIn(0L, durationMs)
    }

    fun requestStartMs(savedPositionMs: Long, directPlay: Boolean): Long {
        val saved = savedPositionMs.coerceAtLeast(0L)
        if (directPlay || saved <= 0L) return saved
        return (saved - EARLY_START_MS).coerceAtLeast(0L)
    }

    fun timelineRelativeToRequest(
        directPlay: Boolean,
        playerDurationMs: Long,
        itemDurationMs: Long,
        requestStartMs: Long,
    ): Boolean {
        if (directPlay || requestStartMs <= 0L || playerDurationMs <= 0L || itemDurationMs <= 0L) {
            return false
        }
        return playerDurationMs + 5_000L < itemDurationMs
    }

    fun playerSeekTargetMs(
        savedPositionMs: Long,
        requestStartMs: Long,
        relativeTimeline: Boolean,
    ): Long {
        val saved = savedPositionMs.coerceAtLeast(0L)
        if (!relativeTimeline) return saved
        return (saved - requestStartMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    fun absolutePositionMs(
        playerPositionMs: Long,
        requestStartMs: Long,
        relativeTimeline: Boolean,
    ): Long {
        if (!relativeTimeline) return playerPositionMs.coerceAtLeast(0L)
        return (playerPositionMs + requestStartMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    fun shouldSeekToSaved(currentMs: Long, savedMs: Long): Boolean {
        if (savedMs <= 0L) return false
        return currentMs + 250L < savedMs || currentMs > savedMs + 1_000L
    }

    fun shouldCorrectEarlySeek(landedMs: Long, targetMs: Long, alreadyCorrected: Boolean): Boolean {
        if (alreadyCorrected) return false
        return landedMs < targetMs - SEEK_EARLY_TOLERANCE_MS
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
