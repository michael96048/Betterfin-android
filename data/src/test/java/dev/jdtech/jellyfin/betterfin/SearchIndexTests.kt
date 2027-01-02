package dev.jdtech.jellyfin.betterfin

import dev.jdtech.jellyfin.betterfin.playback.ResumeStart
import dev.jdtech.jellyfin.betterfin.search.SearchDebounce
import dev.jdtech.jellyfin.betterfin.search.SearchIndexEntry
import dev.jdtech.jellyfin.betterfin.search.SearchIndexMerge
import dev.jdtech.jellyfin.betterfin.search.SearchMatcher
import dev.jdtech.jellyfin.betterfin.search.SearchSyncClock
import dev.jdtech.jellyfin.betterfin.search.SearchSyncPolicy
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleSession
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
        assertEquals(8_000L, SearchDebounce.SERVER_TIMEOUT_MS)
    }

    @Test
    fun backgroundSearchSyncRunsOnlyOccasionally() {
        assertTrue(SearchSyncPolicy.shouldSyncInBackground(0L, 1_000L, hasCachedEntries = false))
        assertFalse(
            SearchSyncPolicy.shouldSyncInBackground(
                lastSyncEpochMs = 1_000L,
                nowEpochMs = 1_000L + 60_000L,
                hasCachedEntries = true,
            ),
        )
        assertTrue(
            SearchSyncPolicy.shouldSyncInBackground(
                lastSyncEpochMs = 1_000L,
                nowEpochMs = 1_000L + SearchSyncPolicy.MIN_BACKGROUND_SYNC_MS,
                hasCachedEntries = true,
            ),
        )
    }

    @Test
    fun nextEpisodeResumeUsesSavedPositionUnlessShuffling() {
        assertEquals(12_000L, ResumeStart.nextQueueStartMs(120_000_000L, shuffleActive = false))
        assertEquals(0L, ResumeStart.nextQueueStartMs(120_000_000L, shuffleActive = true))
    }

    @Test
    fun shuffleSessionTracksOnlyStartedEpisodes() {
        val first = UUID.fromString("11111111-1111-1111-1111-111111111111")
        val second = UUID.fromString("22222222-2222-2222-2222-222222222222")
        ShowShuffleSession.begin(listOf(first, second))
        ShowShuffleSession.markStarted(first)
        assertTrue(ShowShuffleSession.hasStarted(first))
        assertFalse(ShowShuffleSession.hasStarted(second))
        ShowShuffleSession.end()
        assertFalse(ShowShuffleSession.hasStarted(first))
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
    fun seriesScopedSearchKeepsMockedSeriesResults() {
        val series =
            movie(UUID.fromString("33333333-3333-3333-3333-333333333333"), "The Last of Us")
        val show =
            dev.jdtech.jellyfin.models.FindroidShow(
                id = UUID.fromString("44444444-4444-4444-4444-444444444444"),
                name = "The Expanse",
                originalTitle = null,
                overview = "",
                sources = emptyList(),
                seasons = emptyList(),
                played = false,
                favorite = false,
                canPlay = true,
                canDownload = false,
                unplayedItemCount = null,
                genres = emptyList(),
                people = emptyList(),
                runtimeTicks = 0L,
                communityRating = null,
                officialRating = null,
                status = "",
                productionYear = null,
                endDate = null,
                trailer = null,
                images = dev.jdtech.jellyfin.models.FindroidImages(),
            )
        val mocked = listOf(series, show)
        val results = mocked.filter {
            dev.jdtech.jellyfin.betterfin.search.SearchScope.matches(
                it,
                dev.jdtech.jellyfin.betterfin.search.SearchScope.Kind.SERIES,
            )
        }
        assertTrue(results.isNotEmpty())
        assertEquals(listOf("The Expanse"), results.map { it.name })
        assertEquals(
            listOf(org.jellyfin.sdk.model.api.BaseItemKind.SERIES),
            dev.jdtech.jellyfin.betterfin.search.SearchScope.includeItemTypes(
                dev.jdtech.jellyfin.betterfin.search.SearchScope.Kind.SERIES,
            ),
        )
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
