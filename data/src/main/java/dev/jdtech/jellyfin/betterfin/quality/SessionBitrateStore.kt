package dev.jdtech.jellyfin.betterfin.quality

/** Session-only bitrate cap. The user's saved quality preference is never overwritten. */
object SessionBitrateStore {
    @Volatile
    var sessionMaxBitrateBps: Int? = null
        private set

    fun apply(configuredBps: Int): Int {
        val session = sessionMaxBitrateBps ?: configuredBps
        val capped = minOf(configuredBps, session)
        return dev.jdtech.jellyfin.betterfin.bandwidth.LowBandwidthStore.applyBitrate(capped)
    }

    fun stepDown(currentPlayingBps: Int, measuredBitrateBps: Int = 0): Int {
        val current =
            if (currentPlayingBps > 0) currentPlayingBps else AutoQualityEngine.LADDER_BPS.first()
        val next = AutoQualityEngine.targetAutoQualityBitrate(current, measuredBitrateBps)
        sessionMaxBitrateBps = next
        return next
    }

    fun setCap(bitrateBps: Int?) {
        sessionMaxBitrateBps = bitrateBps
    }

    fun reset() {
        sessionMaxBitrateBps = null
    }
}
