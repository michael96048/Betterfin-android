package dev.jdtech.jellyfin.betterfin.bandwidth

object LowBandwidthStore {
    @Volatile var active: Boolean = false

    @Volatile var maxBitrateBps: Int = 1_500_000

    @Volatile var imageMaxWidth: Int = 320

    @Volatile var imageQuality: Int = 70

    fun applyBitrate(configuredBps: Int): Int {
        if (!active) return configuredBps
        return minOf(configuredBps, maxBitrateBps)
    }
}
