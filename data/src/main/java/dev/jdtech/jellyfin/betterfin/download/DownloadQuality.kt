package dev.jdtech.jellyfin.betterfin.download

enum class DownloadQuality(
    val id: String,
    val label: String,
    val maxBitrate: Int?,
    val maxWidth: Int?,
    val maxHeight: Int?,
) {
    ORIGINAL("original", "Original", null, null, null),
    P1080_HIGH("1080_high", "1080p — High (8 Mbps)", 8_000_000, 1920, 1080),
    P1080_MEDIUM("1080_medium", "1080p — Medium (4 Mbps)", 4_000_000, 1920, 1080),
    P720_HIGH("720_high", "720p — High (4 Mbps)", 4_000_000, 1280, 720),
    P720_MEDIUM("720_medium", "720p — Medium (2 Mbps)", 2_000_000, 1280, 720),
    P480_HIGH("480_high", "480p — High (1.5 Mbps)", 1_500_000, 854, 480),
    P480_LOW("480_low", "480p — Low (800 kbps)", 800_000, 854, 480);

    val transcodes: Boolean
        get() = this != ORIGINAL

    fun estimatedSizeBytes(runtimeTicks: Long, originalSizeBytes: Long): Long? {
        if (this == ORIGINAL) {
            return originalSizeBytes.takeIf { it > 0 }
        }
        if (runtimeTicks <= 0L || maxBitrate == null) return null
        val seconds = runtimeTicks / 10_000_000.0
        return ((maxBitrate / 8.0) * seconds).toLong().coerceAtLeast(1L)
    }

    companion object {
        fun fromId(id: String?): DownloadQuality = entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}
