package dev.jdtech.jellyfin.betterfin

import dev.jdtech.jellyfin.betterfin.download.DownloadQuality
import dev.jdtech.jellyfin.betterfin.errors.ErrorReportSanitizer
import dev.jdtech.jellyfin.betterfin.genre.GenreFilter
import dev.jdtech.jellyfin.betterfin.player.AudioTrackBadge
import dev.jdtech.jellyfin.betterfin.profile.UserInitials
import dev.jdtech.jellyfin.betterfin.quality.AutoQualityEngine
import dev.jdtech.jellyfin.betterfin.quality.LowQualityDetector
import dev.jdtech.jellyfin.betterfin.search.SearchMatcher
import dev.jdtech.jellyfin.betterfin.showshuffle.ShowShuffleEngine
import dev.jdtech.jellyfin.betterfin.showshuffle.ShuffleEpisode
import dev.jdtech.jellyfin.betterfin.trial.UnlockCode
import dev.jdtech.jellyfin.betterfin.watch.WatchEpisode
import dev.jdtech.jellyfin.betterfin.watch.WatchStateEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BetterfinEngineTests {
    @Test
    fun searchIgnoresApostrophes() {
        assertTrue(SearchMatcher.searchTitleMatches("bobs burgers", "Bob's Burgers"))
        assertEquals("bob burgers", SearchMatcher.normalizeSearchText("Bob's Burgers"))
    }

    @Test
    fun searchToleratesMinorMisspellings() {
        assertTrue(SearchMatcher.searchTitleMatches("bob burger", "Bob's Burgers"))
        assertFalse(SearchMatcher.searchTitleMatches("planet earth", "Bob's Burgers"))
    }

    @Test
    fun jumpPromptDetectsOutOfOrderEpisodes() {
        val episodes =
            listOf(
                WatchEpisode("a", 1, 1, played = true, playbackPositionTicks = 0),
                WatchEpisode("b", 1, 2, played = false, playbackPositionTicks = 100),
                WatchEpisode("c", 1, 3, played = false, playbackPositionTicks = 0),
                WatchEpisode("d", 1, 4, played = false, playbackPositionTicks = 0),
            )
        val jump = WatchStateEngine.detectEpisodeJump(episodes, "d")
        assertTrue(jump.shouldPrompt)
        assertEquals("forward", jump.direction)
    }

    @Test
    fun shuffleSkipsSpecialsAndKeepsEqualShowOddsInputs() {
        val episodes =
            listOf(
                ShuffleEpisode("s0", "show", 0, 0),
                ShuffleEpisode("e1", "show", 1, 0),
            )
        val eligible = ShowShuffleEngine.eligibleEpisodesForShow(episodes, nowEpochSeconds = 1_000)
        assertEquals(listOf("e1"), eligible.map { it.id })
    }

    @Test
    fun autoQualityStepsDownTheLadder() {
        assertEquals(10_000_000, AutoQualityEngine.nextAutoQualityBitrate(20_000_000))
        assertTrue(
            AutoQualityEngine.shouldStepDownForBuffering(
                playbackStarted = true,
                bufferSeconds = 6,
                stallsInWindow = 0,
                streamBitrate = 10_000_000,
                reloading = false,
            ),
        )
    }

    @Test
    fun camTokensAreDetected() {
        assertTrue(LowQualityDetector.containsLowQualityToken("Movie.HDCAM.mkv"))
        assertFalse(LowQualityDetector.containsLowQualityToken("Movie.BluRay.mkv"))
    }

    @Test
    fun animeIsDistinctFromAnimation() {
        assertTrue(GenreFilter.isAnime(listOf("Anime"), emptyList()))
        assertFalse(
            GenreFilter.matchesSelectedGenre(
                selectedGenre = "Animation",
                genres = listOf("Animation", "Anime"),
                tags = emptyList(),
            ),
        )
        assertTrue(
            GenreFilter.matchesSelectedGenre(
                selectedGenre = "Anime",
                genres = listOf("Animation"),
                tags = listOf("anime"),
            ),
        )
    }

    @Test
    fun unlockCodesMustMatchFriendsAndFamilyFormat() {
        assertTrue(UnlockCode.isWellFormed("BF-ABCD-1234"))
        assertFalse(UnlockCode.isWellFormed("bad-code"))
    }

    @Test
    fun audioTrackBadgeMapsLanguageCodes() {
        assertEquals("EN", AudioTrackBadge.label("eng", 1))
        assertEquals("JP", AudioTrackBadge.label("jpn", 2))
        assertEquals("SP", AudioTrackBadge.label("spa", 3))
        assertEquals("FR", AudioTrackBadge.label("fre", 4))
        assertEquals("2", AudioTrackBadge.label(null, 2))
    }

    @Test
    fun downloadQualityEstimatesTranscodedSize() {
        val runtimeTicks = 3_600L * 10_000_000L
        assertEquals(3_600_000_000L, DownloadQuality.P1080_HIGH.estimatedSizeBytes(runtimeTicks, 0))
        assertEquals(1234L, DownloadQuality.ORIGINAL.estimatedSizeBytes(runtimeTicks, 1234L))
    }

    @Test
    fun errorReportsStripUrlsTokensAndIds() {
        val sanitized =
            ErrorReportSanitizer.sanitize(
                "Failed https://example.invalid/Items token=abc123 user=alice 192.168.1.9",
            )
        assertFalse(sanitized.contains("https://"))
        assertFalse(sanitized.contains("192.168.1.9"))
        assertTrue(sanitized.contains("[redacted-url]"))
    }

    @Test
    fun searchScopeKeepsLibraryResultsToThatLibrary() {
        val movie =
            dev.jdtech.jellyfin.models.FindroidMovie(
                id = java.util.UUID.fromString("11111111-1111-1111-1111-111111111111"),
                name = "Sample",
                originalTitle = null,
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
                productionYear = null,
                endDate = null,
                trailer = null,
                images = dev.jdtech.jellyfin.models.FindroidImages(),
                chapters = emptyList(),
                trickplayInfo = null,
            )
        val show =
            dev.jdtech.jellyfin.models.FindroidShow(
                id = java.util.UUID.fromString("22222222-2222-2222-2222-222222222222"),
                name = "Sample Show",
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
        val scope = dev.jdtech.jellyfin.betterfin.search.SearchScope
        assertEquals(
            "Search TV Shows",
            scope.title(dev.jdtech.jellyfin.betterfin.search.SearchScope.Kind.SERIES),
        )
        assertEquals(
            "Search Movies",
            scope.title(dev.jdtech.jellyfin.betterfin.search.SearchScope.Kind.MOVIE),
        )
        assertTrue(
            scope.matches(show, dev.jdtech.jellyfin.betterfin.search.SearchScope.Kind.SERIES),
        )
        assertFalse(
            scope.matches(movie, dev.jdtech.jellyfin.betterfin.search.SearchScope.Kind.SERIES),
        )
        assertTrue(
            scope.matches(movie, dev.jdtech.jellyfin.betterfin.search.SearchScope.Kind.MOVIE),
        )
        assertFalse(
            scope.matches(show, dev.jdtech.jellyfin.betterfin.search.SearchScope.Kind.MOVIE),
        )
        assertTrue(scope.matches(movie, dev.jdtech.jellyfin.betterfin.search.SearchScope.Kind.ALL))
        assertTrue(scope.matches(show, dev.jdtech.jellyfin.betterfin.search.SearchScope.Kind.ALL))
    }

    @Test
    fun emptyShowShufflePlaylistUsesLocalSeriesPosters() {
        val art = dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt
        assertEquals(
            listOf("series-a", "series-b"),
            art.artIdsOrLocalSeries(emptyList(), listOf("series-a", "series-a", "series-b")),
        )
        assertEquals(
            listOf("movie-b"),
            art.artIdsOrLocalSeries(listOf("movie-b"), listOf("series-a")),
        )
        assertTrue(art.artIdsOrLocalSeries(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun playlistArtUsesUniqueSeriesAndMoviePosters() {
        val ids =
            dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.uniqueArtIds(
                listOf(
                    dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.PlaylistArtItem(
                        "Episode",
                        "ep1",
                        "series-a",
                    ),
                    dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.PlaylistArtItem(
                        "Episode",
                        "ep2",
                        "series-a",
                    ),
                    dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.PlaylistArtItem(
                        "Movie",
                        "movie-b",
                        null,
                    ),
                    dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.PlaylistArtItem(
                        "Series",
                        "series-c",
                        null,
                    ),
                    dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.PlaylistArtItem(
                        "Movie",
                        "movie-d",
                        null,
                    ),
                    dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.PlaylistArtItem(
                        "Movie",
                        "movie-e",
                        null,
                    ),
                ),
            )
        assertEquals(listOf("series-a", "movie-b", "series-c", "movie-d"), ids)
        assertEquals(
            "https://media.example/Items/series-a/Images/Primary?maxHeight=180&maxWidth=120&quality=80",
            dev.jdtech.jellyfin.betterfin.playlist.PlaylistArt.posterUrl(
                "https://media.example/",
                "series-a",
            ),
        )
    }

    @Test
    fun loadingSpinnerHidesAfterTheHardCap() {
        val started = 1_000L
        val busy =
            dev.jdtech.jellyfin.betterfin.status.LoadStatusState(
                homeTasks = listOf("Refreshing Continue Watching"),
                waitingSinceMs = started,
            )
        assertTrue(busy.spinnerVisible(started + 4_500L))
        assertFalse(busy.spinnerVisible(started + 15_000L))
        assertFalse(
            dev.jdtech.jellyfin.betterfin.status.LoadStatusState().spinnerVisible(started),
        )
    }

    @Test
    fun unauthorizedCheckIgnoresUnrelated401Text() {
        assertFalse(
            dev.jdtech.jellyfin.betterfin.session.LaunchSession.isUnauthorized(
                Exception("item 4010 failed"),
            ),
        )
        assertTrue(
            dev.jdtech.jellyfin.betterfin.session.LaunchSession.isUnauthorized(
                Exception("HTTP 401"),
            ),
        )
    }

    @Test
    fun homeSnapshotKeepsFavoriteFlag() {
        val movie =
            dev.jdtech.jellyfin.models.FindroidMovie(
                id = java.util.UUID.fromString("11111111-1111-1111-1111-111111111111"),
                name = "Sample",
                originalTitle = null,
                overview = "",
                sources = emptyList(),
                played = false,
                favorite = true,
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
                productionYear = null,
                endDate = null,
                trailer = null,
                images = dev.jdtech.jellyfin.models.FindroidImages(),
                chapters = emptyList(),
                trickplayInfo = null,
            )
        val decoded =
            dev.jdtech.jellyfin.betterfin.home.HomeRowSnapshot.decode(
                dev.jdtech.jellyfin.betterfin.home.HomeRowSnapshot.encode(listOf(movie)),
            )
        assertEquals(true, decoded.single().favorite)
        assertTrue(
            dev.jdtech.jellyfin.betterfin.favorite.FavoriteAction.addLabel(favorite = false),
        )
        assertFalse(
            dev.jdtech.jellyfin.betterfin.favorite.FavoriteAction.addLabel(favorite = true),
        )
    }

    @Test
    fun userInitialsFollowNameRules() {
        assertEquals("AL", UserInitials.from("Alex Lee"))
        assertEquals("SU", UserInitials.from("SampleUser"))
        assertEquals("AL", UserInitials.from("Alex"))
        assertEquals("?", UserInitials.from(" "))
        assertEquals("?", UserInitials.from(null))
    }
}
