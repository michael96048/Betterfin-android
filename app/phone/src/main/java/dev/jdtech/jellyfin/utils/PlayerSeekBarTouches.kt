package dev.jdtech.jellyfin.utils

import android.view.MotionEvent
import android.view.View
import androidx.core.view.isVisible
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.PlayerView
import dev.jdtech.jellyfin.betterfin.playback.PlayerControlTouch

object PlayerSeekBarTouches {
    fun forward(playerView: PlayerView, event: MotionEvent): Boolean {
        val timeBar =
            playerView.findViewById<View>(androidx.media3.ui.R.id.exo_progress) ?: return false
        val playerLoc = IntArray(2)
        val barLoc = IntArray(2)
        playerView.getLocationOnScreen(playerLoc)
        timeBar.getLocationOnScreen(barLoc)
        val x = event.x + playerLoc[0]
        val y = event.y + playerLoc[1]
        val slop = (24 * playerView.resources.displayMetrics.density).toInt()
        if (
            !PlayerControlTouch.shouldForwardToTimeBar(
                controlsVisible = playerView.isControllerFullyVisible,
                timeBarVisible = timeBar.isVisible,
                x = x,
                y = y,
                left = barLoc[0],
                top = barLoc[1],
                right = barLoc[0] + timeBar.width,
                bottom = barLoc[1] + timeBar.height,
                slopPx = slop,
            )
        ) {
            return false
        }
        val duration = playerView.player?.duration ?: 0L
        if (duration > 0L && timeBar is DefaultTimeBar) {
            timeBar.setDuration(duration)
            timeBar.isEnabled = true
        }
        val forwarded = MotionEvent.obtain(event)
        forwarded.offsetLocation(
            (playerLoc[0] - barLoc[0]).toFloat(),
            (playerLoc[1] - barLoc[1]).toFloat(),
        )
        val handled = timeBar.dispatchTouchEvent(forwarded)
        forwarded.recycle()
        return handled
    }
}
