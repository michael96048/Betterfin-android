package dev.jdtech.jellyfin.betterfin.playback

object PlayerControlTouch {
    fun shouldForwardToTimeBar(
        controlsVisible: Boolean,
        timeBarVisible: Boolean,
        x: Float,
        y: Float,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        slopPx: Int,
    ): Boolean {
        if (!controlsVisible || !timeBarVisible) return false
        if (right <= left || bottom <= top) return false
        return x >= left - slopPx &&
            x <= right + slopPx &&
            y >= top - slopPx &&
            y <= bottom + slopPx
    }
}
