package dev.jdtech.jellyfin.betterfin.playback

class PlaybackTarget {
    var generation: Int = 0
        private set

    var desiredMs: Long = 0L
        private set

    var settled: Boolean = true
        private set

    private var resumeCorrectionUsed: Boolean = false
    private var userSeeked: Boolean = false

    fun beginItem(resumeMs: Long): Int {
        generation += 1
        desiredMs = resumeMs.coerceAtLeast(0L)
        settled = desiredMs <= 0L
        resumeCorrectionUsed = false
        userSeeked = false
        return generation
    }

    fun userSeek(positionMs: Long): Int {
        generation += 1
        desiredMs = positionMs.coerceAtLeast(0L)
        settled = desiredMs <= 0L
        resumeCorrectionUsed = true
        userSeeked = true
        return generation
    }

    fun shouldCorrectResume(eventGeneration: Int): Boolean {
        return eventGeneration == generation &&
            !resumeCorrectionUsed &&
            !userSeeked &&
            desiredMs > 0L
    }

    fun markResumeCorrectionApplied() {
        resumeCorrectionUsed = true
    }

    fun notePosition(currentMs: Long) {
        if (desiredMs <= 0L || kotlin.math.abs(currentMs - desiredMs) <= 1_500L) {
            settled = true
        }
    }

    fun shouldHoldReport(currentMs: Long): Boolean {
        if (settled || desiredMs <= 0L) return false
        return kotlin.math.abs(currentMs - desiredMs) > 1_500L
    }

    fun skipBaseMs(currentAbsoluteMs: Long): Long {
        return if (!settled) desiredMs else currentAbsoluteMs.coerceAtLeast(0L)
    }

    fun skipTargetMs(currentAbsoluteMs: Long, deltaMs: Long, durationMs: Long): Long {
        val next = (skipBaseMs(currentAbsoluteMs) + deltaMs).coerceAtLeast(0L)
        return if (durationMs > 0L) next.coerceAtMost(durationMs) else next
    }
}
