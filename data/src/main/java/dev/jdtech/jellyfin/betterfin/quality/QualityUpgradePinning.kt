package dev.jdtech.jellyfin.betterfin.quality

object QualityUpgradePinning {
    fun <T> prependUpgraded(
        recommendations: List<T>,
        upgraded: List<T>,
        idOf: (T) -> String,
    ): List<T> {
        val seen = mutableSetOf<String>()
        val pinned = mutableListOf<T>()
        for (item in upgraded + recommendations) {
            val id = idOf(item).lowercase()
            if (seen.add(id)) pinned += item
        }
        return pinned
    }
}
