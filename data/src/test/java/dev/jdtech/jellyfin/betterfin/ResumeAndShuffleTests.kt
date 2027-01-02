package dev.jdtech.jellyfin.betterfin

import dev.jdtech.jellyfin.betterfin.favorite.FavoriteAction
import dev.jdtech.jellyfin.betterfin.playback.PlaybackTarget
import dev.jdtech.jellyfin.betterfin.playback.PlayerControlTouch
import dev.jdtech.jellyfin.betterfin.playback.ResumeStart
import dev.jdtech.jellyfin.betterfin.playback.StreamStart
import dev.jdtech.jellyfin.betterfin.search.SearchIndexSession
import dev.jdtech.jellyfin.betterfin.server.ServerDisplayName
import dev.jdtech.jellyfin.betterfin.session.LaunchSession
import dev.jdtech.jellyfin.betterfin.session.SetupNavReset
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleResume
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleSession
import dev.jdtech.jellyfin.betterfin.shuffle.ShuffleResumePoint
import dev.jdtech.jellyfin.betterfin.status.LoadStatusState
import dev.jdtech.jellyfin.betterfin.status.LoadStatusText
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumeAndShuffleTests {
    @Test
    fun episodeAndMovieStartUseSavedTicksUnlessRestartOrShuffle() {
        val ticks = 200_000L * 10_000L
        assertEquals(200_000L, ResumeStart.startPositionMs(ticks, false, shuffleActive = false))
        assertEquals(0L, ResumeStart.startPositionMs(ticks, true, shuffleActive = false))
        assertEquals(0L, ResumeStart.startPositionMs(ticks, false, shuffleActive = true))
        assertEquals(
            45_000L,
            ResumeStart.startPositionMs(
                ticks,
                startFromBeginning = true,
                shuffleActive = true,
                shuffleResumeMs = 45_000L,
            ),
        )
    }

    @Test
    fun failedResumeDoesNotReportProgressFromZero() {
        assertTrue(ResumeStart.shouldHoldProgressReport(0L, 500_000L, resumeSettled = false))
        assertFalse(ResumeStart.shouldHoldProgressReport(500_000L, 500_000L, resumeSettled = false))
        assertFalse(ResumeStart.shouldHoldProgressReport(0L, 500_000L, resumeSettled = true))
        assertFalse(ResumeStart.shouldHoldProgressReport(0L, 0L, resumeSettled = false))
        assertTrue(ResumeStart.shouldSeekToSaved(0L, 200_000L))
        assertEquals(120_000_000L, ResumeStart.resolvedTicks(null, 120_000_000L))
        assertEquals(80_000_000L, ResumeStart.resolvedTicks(80_000_000L, 120_000_000L))
    }

    @Test
    fun hlsUrlsNeverCarryStartTimeTicksAndMkvResumeStaysDirectPlay() {
        assertFalse(ResumeStart.shouldServerStart(true, "mkv", 200_000L))
        assertFalse(ResumeStart.shouldServerStart(true, "mp4", 200_000L))
        assertTrue(ResumeStart.shouldServerStart(false, "mkv", 200_000L))
        assertTrue(
            ResumeStart.shouldFallbackToServerStream(
                directPlay = true,
                seekFailed = true,
                alreadyFellBack = false,
            ),
        )
        val hls =
            StreamStart.playerUrl(
                "https://media.example/videos/1/master.m3u8?StartTimeTicks=1900000000&PlaySessionId=old&foo=1",
                "session-2",
            )
        assertFalse(hls.contains("StartTimeTicks"))
        assertTrue(hls.contains("PlaySessionId=session-2"))
        assertFalse(StreamStart.allowsStartTimeTicks(hls))
        assertTrue(StreamStart.isHls(hls))
        val progressive = "https://media.example/videos/1/stream?Static=false&StartTimeTicks=5"
        assertFalse(StreamStart.playerUrl(progressive, "session-2").contains("StartTimeTicks"))
    }

    @Test
    fun resumeThenTapDoesNotReturnToTheResumePoint() {
        val target = PlaybackTarget()
        val resumeGeneration = target.beginItem(200_000L)
        assertTrue(target.shouldCorrectResume(resumeGeneration))
        assertTrue(target.shouldHoldReport(0L))
        target.markResumeCorrectionApplied()
        val tapGeneration = target.userSeek(84_000L)
        assertFalse(target.shouldCorrectResume(resumeGeneration))
        assertFalse(target.shouldCorrectResume(tapGeneration))
        assertEquals(84_000L, target.desiredMs)
        target.notePosition(84_000L)
        assertFalse(target.shouldHoldReport(84_000L))
    }

    @Test
    fun tapThenQuickDragKeepsOnlyTheDragTarget() {
        val target = PlaybackTarget()
        target.beginItem(0L)
        target.userSeek(332_000L)
        target.userSeek(919_000L)
        assertEquals(919_000L, target.desiredMs)
        assertTrue(target.shouldHoldReport(659_000L))
        assertFalse(target.shouldCorrectResume(target.generation))
    }

    @Test
    fun skipWhilePausedUsesThePendingTarget() {
        val target = PlaybackTarget()
        target.beginItem(0L)
        target.userSeek(659_000L)
        assertEquals(674_000L, target.skipTargetMs(42_000L, 15_000L, 3_600_000L))
        assertFalse(ResumeStart.playWhenReadyAfterSeek(wasPlaying = false))
    }

    @Test
    fun readyAfterUserSeekDoesNotRestoreTheOldResumePoint() {
        val target = PlaybackTarget()
        val load = target.beginItem(600_000L)
        target.markResumeCorrectionApplied()
        target.userSeek(120_000L)
        assertFalse(target.shouldCorrectResume(load))
        assertFalse(target.shouldCorrectResume(target.generation))
        assertEquals(120_000L, target.desiredMs)
        assertTrue(target.shouldHoldReport(0L))
        assertTrue(target.shouldHoldReport(600_000L))
    }

    @Test
    fun seekKeepsPausedStateAndDragEndUsesDragPosition() {
        assertFalse(ResumeStart.playWhenReadyAfterSeek(wasPlaying = false))
        assertTrue(ResumeStart.playWhenReadyAfterSeek(wasPlaying = true))
        assertEquals(84_000L, ResumeStart.dragSeekPositionMs(84_000L, 1_200_000L))
        assertEquals(1_200_000L, ResumeStart.dragSeekPositionMs(1_500_000L, 1_200_000L))
        assertTrue(ResumeStart.shouldHoldProgressReport(0L, 200_000L, resumeSettled = false))
    }

    @Test
    fun fireTvStartRequestsRemuxTenSecondsEarlyAndLoadsServerStreamsAtZero() {
        assertEquals(600_000L, ResumeStart.requestStartMs(600_000L, directPlay = true))
        assertEquals(590_000L, ResumeStart.requestStartMs(600_000L, directPlay = false))
        assertEquals(600_000L, ResumeStart.mediaStartMs(600_000L, directPlay = true))
        assertEquals(0L, ResumeStart.mediaStartMs(600_000L, directPlay = false))
        assertTrue(
            ResumeStart.shouldRemuxDirectPlay(
                directPlay = true,
                container = "mkv",
                seekableKnown = true,
                seekable = false,
                positionMs = 300_000L,
            ),
        )
        assertFalse(
            ResumeStart.shouldRemuxDirectPlay(
                directPlay = true,
                container = "mkv",
                seekableKnown = true,
                seekable = true,
                positionMs = 300_000L,
            ),
        )
        assertEquals(200_000L, ResumeStart.reportedPositionMs(0L, 200_000L, settled = false))
        assertEquals(200_000L, ResumeStart.reportedPositionMs(200_000L, 200_000L, settled = true))
        assertTrue(ResumeStart.shouldCorrectEarlySeek(10_000L, 14_000L, alreadyCorrected = false))
        assertFalse(ResumeStart.shouldCorrectEarlySeek(10_000L, 14_000L, alreadyCorrected = true))
    }

    @Test
    fun relativeRemuxTimelineSeeksByTheEarlyOffset() {
        assertTrue(ResumeStart.timelineRelativeToRequest(false, 610_000L, 1_200_000L, 590_000L))
        assertEquals(10_000L, ResumeStart.playerSeekTargetMs(600_000L, 590_000L, true))
        assertEquals(600_000L, ResumeStart.playerSeekTargetMs(600_000L, 590_000L, false))
        assertEquals(600_000L, ResumeStart.absolutePositionMs(10_000L, 590_000L, true))
        assertTrue(ResumeStart.shouldHoldProgressReport(0L, 200_000L, resumeSettled = false))
    }

    @Test
    fun shuffleResumePointIsNotReplacedByAnEarlierLanding() {
        assertFalse(ShowShuffleResume.shouldReplaceResumePoint(354_500_000L, 211_000_000L))
        assertTrue(ShowShuffleResume.shouldReplaceResumePoint(354_500_000L, 360_000_000L))
        assertTrue(ShowShuffleResume.shouldReplaceResumePoint(null, 211_000_000L))
    }

    @Test
    fun shuffleResumePromptOnlyForUnfinishedLocalPosition() {
        val unfinished =
            ShuffleResumePoint(
                shuffleKey = "show:abc",
                episodeId = "episode",
                positionTicks = 200L * 10_000_000L,
                runtimeTicks = 1_200L * 10_000_000L,
            )
        assertTrue(ShowShuffleResume.shouldPrompt(unfinished))
        assertFalse(ShowShuffleResume.shouldPrompt(null))
        assertFalse(ShowShuffleResume.shouldPrompt(unfinished.copy(positionTicks = 0L)))
        assertFalse(
            ShowShuffleResume.shouldPrompt(
                unfinished.copy(positionTicks = 1_100L * 10_000_000L),
            ),
        )
    }

    @Test
    fun shuffleResumeAndNewEpisodeQueuesStayDistinct() {
        val resumeId = UUID.fromString("11111111-1111-1111-1111-111111111111")
        val nextId = UUID.fromString("22222222-2222-2222-2222-222222222222")
        val fresh = listOf(nextId, resumeId)
        assertEquals(listOf(resumeId, nextId), ShowShuffleResume.queueForResume(resumeId, fresh))
        assertEquals(listOf(nextId), ShowShuffleResume.queueForNewEpisode(resumeId, fresh))
    }

    @Test
    fun shuffleSessionResumeAppliesOnlyToTheChosenEpisode() {
        val resumeId = UUID.fromString("11111111-1111-1111-1111-111111111111")
        val otherId = UUID.fromString("22222222-2222-2222-2222-222222222222")
        ShowShuffleSession.begin(
            episodeIds = listOf(resumeId, otherId),
            shuffleKey = "library:one",
            resumeStartMs = 45_000L,
            resumeEpisodeId = resumeId,
        )
        assertEquals(0L, ShowShuffleSession.consumeResumeStartMs(otherId))
        assertEquals(45_000L, ShowShuffleSession.consumeResumeStartMs(resumeId))
        assertEquals(0L, ShowShuffleSession.consumeResumeStartMs(resumeId))
        ShowShuffleSession.end()
        assertFalse(ShowShuffleSession.forcesStartAtZero())
    }

    @Test
    fun seekBarTouchesForwardOnlyInsideTheVisibleTimeBar() {
        assertTrue(
            PlayerControlTouch.shouldForwardToTimeBar(
                controlsVisible = true,
                timeBarVisible = true,
                x = 120f,
                y = 640f,
                left = 40,
                top = 620,
                right = 1000,
                bottom = 668,
                slopPx = 24,
            ),
        )
        assertFalse(
            PlayerControlTouch.shouldForwardToTimeBar(
                controlsVisible = true,
                timeBarVisible = true,
                x = 120f,
                y = 300f,
                left = 40,
                top = 620,
                right = 1000,
                bottom = 668,
                slopPx = 24,
            ),
        )
        assertFalse(
            PlayerControlTouch.shouldForwardToTimeBar(
                controlsVisible = false,
                timeBarVisible = true,
                x = 120f,
                y = 640f,
                left = 40,
                top = 620,
                right = 1000,
                bottom = 668,
                slopPx = 24,
            ),
        )
    }

    @Test
    fun favoriteMenuOffersAddOrRemoveAndSkipsLibraryFolders() {
        assertTrue(FavoriteAction.addLabel(favorite = false))
        assertFalse(FavoriteAction.addLabel(favorite = true))
        val library =
            dev.jdtech.jellyfin.models.FindroidCollection(
                id = UUID.randomUUID(),
                name = "Movies",
                type = dev.jdtech.jellyfin.models.CollectionType.Movies,
                images = dev.jdtech.jellyfin.models.FindroidImages(),
            )
        assertFalse(FavoriteAction.supported(library))
    }

    @Test
    fun loadingStatusExplainsSearchIndexAndSlowServer() {
        val started = 1_000_000L
        val state =
            LoadStatusState(
                indexRunning = true,
                indexDone = 3_200,
                indexTotal = 9_180,
                indexStartedAtMs = started,
                homeTasks = listOf("Refreshing Continue Watching"),
                waitingSinceMs = started,
            )
        val lines = LoadStatusText.lines(state, started + 20_000L)
        assertTrue(
            lines[0].startsWith("Building your title list for fast search: 3,200 of 9,180 titles"),
        )
        assertTrue(lines[0].contains("s left"))
        assertTrue(lines.contains("Refreshing Continue Watching"))
        assertTrue(lines.contains("Waiting for server response (20 s)"))
    }

    @Test
    fun librarySetupBannerIsAnnouncedOncePerBuild() {
        val before =
            dev.jdtech.jellyfin.betterfin.status.LoadStatus.state.value.libraryBannerGeneration
        dev.jdtech.jellyfin.betterfin.status.LoadStatus.indexStarted(announceLibrarySetup = true)
        val after =
            dev.jdtech.jellyfin.betterfin.status.LoadStatus.state.value.libraryBannerGeneration
        assertEquals(before + 1, after)
        dev.jdtech.jellyfin.betterfin.status.LoadStatus.markLibraryBannerShown(after)
        assertEquals(
            after,
            dev.jdtech.jellyfin.betterfin.status.LoadStatus.shownLibraryBannerGeneration,
        )
        dev.jdtech.jellyfin.betterfin.status.LoadStatus.indexFinished()
    }

    @Test
    fun launchSkipsUserPickerOnlyWhenSavedSessionIsValid() {
        assertFalse(LaunchSession.shouldShowUserPicker("user", "token"))
        assertTrue(LaunchSession.shouldShowUserPicker(null, "token"))
        assertTrue(LaunchSession.shouldShowUserPicker("user", null))
        assertTrue(LaunchSession.shouldShowUserPicker("user", ""))
    }

    @Test
    fun serverCaptionUsesReportedNameAndHidesAddresses() {
        assertEquals("Living Room", ServerDisplayName.choose("Living Room", "Saved"))
        assertEquals("Saved", ServerDisplayName.choose(" ", "Saved"))
        assertEquals("", ServerDisplayName.choose("https://media.example", "https://media.example"))
        assertEquals("Saved", ServerDisplayName.choose("media.example", "Saved"))
    }

    @Test
    fun signOutResetsUsersRouteOnceAndDoesNotRestoreTheSignedOutUser() {
        assertEquals(listOf("UsersRoute"), SetupNavReset.singleUsersStack())
        assertEquals(
            listOf("HomeRoute", "UsersRoute"),
            SetupNavReset.launchSingleTop(listOf("HomeRoute", "UsersRoute"), "UsersRoute"),
        )
        assertEquals(
            listOf("HomeRoute", "SettingsRoute", "UsersRoute"),
            SetupNavReset.launchSingleTop(listOf("HomeRoute", "SettingsRoute"), "UsersRoute"),
        )
        assertFalse(LaunchSession.shouldRestoreLastUser(signedOut = true, savedUserCount = 1))
        assertTrue(LaunchSession.shouldRestoreLastUser(signedOut = false, savedUserCount = 1))
    }

    @Test
    fun searchIndexIsKeptWhenStartupSessionIsBrieflyMissing() {
        assertFalse(SearchIndexSession.shouldSync(serverId = "server", userId = null))
        assertFalse(
            SearchIndexSession.shouldClear(
                sessionMissing = true,
                explicitSignOut = false,
                userSwitched = false,
                serverChanged = false,
            ),
        )
        assertTrue(
            SearchIndexSession.shouldClear(
                sessionMissing = true,
                explicitSignOut = true,
                userSwitched = false,
                serverChanged = false,
            ),
        )
    }

    @Test
    fun savedUserWithNoTokenGoesToPasswordEntry() {
        assertTrue(LaunchSession.requiresPassword(null))
        assertTrue(LaunchSession.requiresPassword(""))
        assertFalse(LaunchSession.requiresPassword("token"))
        assertTrue(LaunchSession.shouldShowUserPicker("user", null))
    }

    @Test
    fun loadingIndicatorClearsWhenHomeTasksFinishEvenIfAWaitWasNoted() {
        val status =
            LoadStatusState(
                homeTasks = emptyList(),
                waitingSinceMs = 1_000L,
            )
        assertFalse(status.busy)
        assertFalse(LaunchSession.shouldRestoreLastUser(signedOut = true, savedUserCount = 1))
    }
}
