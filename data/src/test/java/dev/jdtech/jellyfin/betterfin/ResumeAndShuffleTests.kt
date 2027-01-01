package dev.jdtech.jellyfin.betterfin

import dev.jdtech.jellyfin.betterfin.playback.PlayerControlTouch
import dev.jdtech.jellyfin.betterfin.playback.ResumeStart
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleResume
import dev.jdtech.jellyfin.betterfin.shuffle.ShowShuffleSession
import dev.jdtech.jellyfin.betterfin.shuffle.ShuffleResumePoint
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
}
