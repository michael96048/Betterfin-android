package dev.jdtech.jellyfin.betterfin.home

import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem

object UnifiedContinueWatching {
    fun merge(
        resumeItems: List<FindroidItem>,
        nextUpItems: List<FindroidEpisode>,
    ): List<FindroidItem> {
        val resumeSeriesIds = resumeItems.mapNotNull { (it as? FindroidEpisode)?.seriesId }.toSet()
        val dedupedNextUp = nextUpItems.filter { it.seriesId !in resumeSeriesIds }
        return (resumeItems + dedupedNextUp).sortedByDescending { it.lastPlayedEpochMs }
    }
}
