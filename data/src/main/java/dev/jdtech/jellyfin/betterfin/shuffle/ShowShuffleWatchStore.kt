package dev.jdtech.jellyfin.betterfin.shuffle

import android.content.Context
import dev.jdtech.jellyfin.models.FindroidEpisode
import dev.jdtech.jellyfin.models.FindroidItem
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object ShowShuffleWatchFilter {
    fun shouldHide(
        episodeId: String?,
        seriesId: String?,
        resumeTicks: Long,
        shuffledEpisodes: Set<String>,
        shuffledSeries: Set<String>,
        snapshotTicks: Long? = null,
    ): Boolean {
        val episodeKey = episodeId?.lowercase().orEmpty()
        if (episodeKey.isNotEmpty() && episodeKey in shuffledEpisodes) {
            return snapshotTicks == null || resumeTicks == snapshotTicks
        }
        val seriesKey = seriesId?.lowercase().orEmpty()
        if (seriesKey.isEmpty() || seriesKey !in shuffledSeries) return false
        return resumeTicks <= 0L
    }

    fun finished(positionTicks: Long, runtimeTicks: Long): Boolean {
        if (runtimeTicks <= 0L) return false
        return positionTicks.toDouble() / runtimeTicks.toDouble() >= 0.9
    }
}

data class ShuffleWatchSnapshot(
    val played: Boolean,
    val playCount: Int,
    val lastPlayedDate: LocalDateTime?,
    val playbackPositionTicks: Long,
)

object ShowShuffleStopState {
    fun afterStop(before: ShuffleWatchSnapshot, finished: Boolean): ShuffleWatchSnapshot =
        if (finished) before.copy(played = true, playbackPositionTicks = 0L) else before
}

class ShowShuffleWatchStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val stoppedEpisodes = mutableSetOf<String>()

    fun saveWatchSnapshot(
        episodeId: String,
        played: Boolean,
        playCount: Int,
        lastPlayedDate: LocalDateTime?,
        playbackPositionTicks: Long,
    ) {
        if (episodeId.isBlank()) return
        prefs
            .edit()
            .putBoolean(playedKey(episodeId), played)
            .putInt(playCountKey(episodeId), playCount)
            .putLong(positionKey(episodeId), playbackPositionTicks)
            .apply {
                if (lastPlayedDate != null) {
                    putString(
                        lastPlayedKey(episodeId),
                        lastPlayedDate.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                    )
                } else {
                    remove(lastPlayedKey(episodeId))
                }
            }
            .apply()
    }

    fun markShuffleStopped(episodeId: String) {
        if (episodeId.isBlank()) return
        stoppedEpisodes += episodeId.lowercase()
    }

    fun shuffleStopped(episodeId: String): Boolean = episodeId.lowercase() in stoppedEpisodes

    fun watchSnapshot(episodeId: String): ShuffleWatchSnapshot? {
        if (episodeId.isBlank() || !prefs.contains(playedKey(episodeId))) return null
        val lastPlayed =
            prefs.getString(lastPlayedKey(episodeId), null)?.let { raw ->
                runCatching { LocalDateTime.parse(raw, DateTimeFormatter.ISO_LOCAL_DATE_TIME) }
                    .getOrNull()
            }
        return ShuffleWatchSnapshot(
            played = prefs.getBoolean(playedKey(episodeId), false),
            playCount = prefs.getInt(playCountKey(episodeId), 0),
            lastPlayedDate = lastPlayed,
            playbackPositionTicks = prefs.getLong(positionKey(episodeId), 0L),
        )
    }

    fun saveResumePoint(
        shuffleKey: String,
        episodeId: String,
        positionTicks: Long,
        runtimeTicks: Long,
    ) {
        if (shuffleKey.isBlank() || episodeId.isBlank() || positionTicks <= 0L) return
        val previous = resumePoint(shuffleKey)?.positionTicks
        if (!ShowShuffleResume.shouldReplaceResumePoint(previous, positionTicks)) return
        prefs
            .edit()
            .putString(resumeEpisodeKey(shuffleKey), episodeId.lowercase())
            .putLong(resumePositionKey(shuffleKey), positionTicks)
            .putLong(resumeRuntimeKey(shuffleKey), runtimeTicks.coerceAtLeast(0L))
            .apply()
    }

    fun clearResumePoint(shuffleKey: String) {
        if (shuffleKey.isBlank()) return
        prefs
            .edit()
            .remove(resumeEpisodeKey(shuffleKey))
            .remove(resumePositionKey(shuffleKey))
            .remove(resumeRuntimeKey(shuffleKey))
            .apply()
    }

    fun resumePoint(shuffleKey: String): ShuffleResumePoint? {
        if (shuffleKey.isBlank()) return null
        val episodeId = prefs.getString(resumeEpisodeKey(shuffleKey), null) ?: return null
        if (episodeId.isBlank()) return null
        return ShuffleResumePoint(
            shuffleKey = shuffleKey,
            episodeId = episodeId,
            positionTicks = prefs.getLong(resumePositionKey(shuffleKey), 0L),
            runtimeTicks = prefs.getLong(resumeRuntimeKey(shuffleKey), 0L),
        )
    }

    fun recordStarted(episodeId: String, seriesId: String?) {
        if (episodeId.isBlank()) return
        val episodes = shuffledEpisodes().toMutableSet()
        episodes += episodeId.lowercase()
        val series = shuffledSeries().toMutableSet()
        if (!seriesId.isNullOrBlank()) series += seriesId.lowercase()
        prefs.edit().putStringSet(KEY_EPISODES, episodes).putStringSet(KEY_SERIES, series).apply()
    }

    fun filterContinueWatching(items: List<FindroidItem>): List<FindroidItem> {
        val episodes = shuffledEpisodes()
        val series = shuffledSeries()
        if (episodes.isEmpty() && series.isEmpty()) return items
        return items.filterNot { item ->
            val episode = item as? FindroidEpisode
            ShowShuffleWatchFilter.shouldHide(
                episodeId = item.id.toString(),
                seriesId = episode?.seriesId?.toString(),
                resumeTicks = item.playbackPositionTicks,
                shuffledEpisodes = episodes,
                shuffledSeries = series,
                snapshotTicks = watchSnapshot(item.id.toString())?.playbackPositionTicks,
            )
        }
    }

    private fun shuffledEpisodes(): Set<String> =
        prefs.getStringSet(KEY_EPISODES, emptySet()).orEmpty().map { it.lowercase() }.toSet()

    private fun shuffledSeries(): Set<String> =
        prefs.getStringSet(KEY_SERIES, emptySet()).orEmpty().map { it.lowercase() }.toSet()

    private fun playedKey(episodeId: String) = "played_${episodeId.lowercase()}"

    private fun playCountKey(episodeId: String) = "play_count_${episodeId.lowercase()}"

    private fun lastPlayedKey(episodeId: String) = "last_played_${episodeId.lowercase()}"

    private fun positionKey(episodeId: String) = "position_${episodeId.lowercase()}"

    private fun resumeEpisodeKey(shuffleKey: String) = "resume_episode_${shuffleKey.lowercase()}"

    private fun resumePositionKey(shuffleKey: String) = "resume_position_${shuffleKey.lowercase()}"

    private fun resumeRuntimeKey(shuffleKey: String) = "resume_runtime_${shuffleKey.lowercase()}"

    companion object {
        const val PREFS_NAME = "betterfin_show_shuffle_watch"
        private const val KEY_EPISODES = "episodes"
        private const val KEY_SERIES = "series"
    }
}
