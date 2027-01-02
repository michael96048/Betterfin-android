package dev.jdtech.jellyfin.betterfin.shuffle

import java.util.UUID

data class ShuffleResumePoint(
    val shuffleKey: String,
    val episodeId: String,
    val positionTicks: Long,
    val runtimeTicks: Long,
)

object ShowShuffleResume {
    fun shouldPrompt(point: ShuffleResumePoint?): Boolean {
        if (point == null) return false
        if (point.shuffleKey.isBlank() || point.episodeId.isBlank()) return false
        if (point.positionTicks <= 0L) return false
        if (
            point.runtimeTicks > 0L &&
                ShowShuffleWatchFilter.finished(point.positionTicks, point.runtimeTicks)
        ) {
            return false
        }
        return true
    }

    fun shouldReplaceResumePoint(previousTicks: Long?, nextTicks: Long): Boolean {
        if (nextTicks <= 0L) return false
        if (previousTicks == null || previousTicks <= 0L) return true
        return nextTicks + 10_000_000L >= previousTicks
    }

    fun queueForResume(resumeEpisodeId: UUID, freshQueue: List<UUID>): List<UUID> {
        return listOf(resumeEpisodeId) + freshQueue.filter { it != resumeEpisodeId }
    }

    fun queueForNewEpisode(unfinishedEpisodeId: UUID?, freshQueue: List<UUID>): List<UUID> {
        if (unfinishedEpisodeId == null) return freshQueue
        val remaining = freshQueue.filter { it != unfinishedEpisodeId }
        return remaining.ifEmpty { freshQueue }
    }

    fun libraryKey(libraryId: UUID): String = "library:${libraryId.toString().lowercase()}"

    fun showKey(seriesId: UUID): String = "show:${seriesId.toString().lowercase()}"

    fun seasonKey(seasonId: UUID): String = "season:${seasonId.toString().lowercase()}"

    fun playlistKey(playlistId: UUID): String = "playlist:${playlistId.toString().lowercase()}"
}
