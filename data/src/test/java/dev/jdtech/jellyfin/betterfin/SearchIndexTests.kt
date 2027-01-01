package dev.jdtech.jellyfin.betterfin

import dev.jdtech.jellyfin.betterfin.search.SearchDebounce
import dev.jdtech.jellyfin.betterfin.search.SearchIndexEntry
import dev.jdtech.jellyfin.betterfin.search.SearchIndexMerge
import dev.jdtech.jellyfin.betterfin.search.SearchMatcher
import dev.jdtech.jellyfin.betterfin.search.SearchSyncClock
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleStopState
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleWatchFilter
import dev.jdtech.jellyfin.betterfin.shuffle.ShuffleWatchSnapshot
import dev.jdtech.jellyfin.betterfin.watchlater.WatchLaterNames
import dev.jdtech.jellyfin.models.FindroidImages
import dev.jdtech.jellyfin.models.FindroidMovie
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchIndexTests {
    private fun entry(id: String, name: String, type: String = "Movie") =
        SearchIndexEntry(
            id = id,
            name = name,
            originalTitle = name,
            sortName = name,
            year = 2020,
            type = type,
            primaryImageTag = "tag",
        )

    @Test
    fun searchWaitsForTwoCharacters() {
        assertFalse(SearchDebounce.shouldSearch("a"))
        assertFalse(SearchDebounce.shouldSearch(" b "))
        assertTrue(SearchDebounce.shouldSearch("bo"))
        assertEquals(300L, SearchDebounce.PAUSE_MS)
    }

    @Test
    fun localIndexMatchingStaysForgiving() {
        val entries =
            listOf(
                entry("11111111-1111-1111-1111-111111111111", "Bob's Burgers", "Series"),
                entry("22222222-2222-2222-2222-222222222222", "Star Trek"),
            )
        assertEquals(
            "Bob's Burgers",
            SearchIndexMerge.localMatches(entries, "bobs burgers").single().name,
        )
        assertTrue(SearchMatcher.searchTitleMatches("startrek", "Star Trek"))
        assertTrue(SearchIndexMerge.localMatches(entries, "playlist").isEmpty())
    }

    @Test
    fun incrementalSyncAppliesUpdatesAndRemovals() {
        val current =
            listOf(
                entry("11111111-1111-1111-1111-111111111111", "Old Title"),
                entry("22222222-2222-2222-2222-222222222222", "Keep Me"),
            )
        val updated =
            SearchIndexMerge.applyChanges(
                current = current,
                upserts = listOf(entry("11111111-1111-1111-1111-111111111111", "New Title")),
                removedIds = listOf("22222222-2222-2222-2222-222222222222"),
            )
        assertEquals(listOf("New Title"), updated.map { it.name })
        val reconciled =
            SearchIndexMerge.dropMissing(
                current = updated,
                liveIds = setOf("11111111-1111-1111-1111-111111111111"),
            )
        assertEquals("New Title", reconciled.single().name)
    }

    @Test
    fun incrementalSyncTimestampStaysOnTheRealInstant() {
        val zone = ZoneId.of("-06:00")
        val instant = Instant.parse("2026-12-30T07:52:38.756Z")
        val local = SearchSyncClock.minDateLastSaved(instant.toEpochMilli(), zone)
        assertEquals(instant, local.atZone(zone).toInstant())
        val utcWallTime = LocalDateTime.ofInstant(instant, ZoneOffset.UTC)
        assertFalse(utcWallTime.atZone(zone).toInstant() == instant)
    }

    @Test
    fun localAndServerResultsMergeWithoutDuplicateIds() {
        val localId = UUID.fromString("11111111-1111-1111-1111-111111111111")
        val serverId = UUID.fromString("22222222-2222-2222-2222-222222222222")
        val local = listOf(movie(localId, "Local Movie"))
        val server = listOf(movie(localId, "Local Movie"), movie(serverId, "Fresh Movie"))
        val merged = SearchIndexMerge.mergeResults(local, server, "movie")
        assertEquals(setOf(localId, serverId), merged.map { it.id }.toSet())
    }

    @Test
    fun watchLaterDisplayNameHidesServerPlaylistName() {
        assertEquals("Watch Later", WatchLaterNames.displayName("|My List|"))
        assertEquals("Shows", WatchLaterNames.displayName("Shows"))
    }

    @Test
    fun finishedShuffleEpisodeBecomesPlayed() {
        assertTrue(ShowShuffleWatchFilter.finished(90, 100))
        assertFalse(ShowShuffleWatchFilter.finished(50, 100))
        val before =
            ShuffleWatchSnapshot(
                played = false,
                playCount = 0,
                lastPlayedDate = null,
                playbackPositionTicks = 0L,
            )
        assertTrue(ShowShuffleStopState.afterStop(before, finished = true).played)
        assertEquals(before, ShowShuffleStopState.afterStop(before, finished = false))
    }

    private fun movie(id: UUID, name: String) =
        FindroidMovie(
            id = id,
            name = name,
            originalTitle = name,
            overview = "",
            sources = emptyList(),
            played = false,
            favorite = false,
            canPlay = true,
            canDownload = false,
            runtimeTicks = 0L,
            playbackPositionTicks = 0L,
            premiereDate = null,
            people = emptyList(),
            genres = emptyList(),
            communityRating = null,
            officialRating = null,
            status = "",
            productionYear = 2020,
            endDate = null,
            trailer = null,
            images = FindroidImages(),
            chapters = emptyList(),
            trickplayInfo = null,
        )
}
