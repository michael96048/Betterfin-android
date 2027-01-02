package dev.jdtech.jellyfin.player.local.domain

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player

class SeekForwardingPlayer(
    player: Player,
    private val onSeek: (positionMs: Long) -> Boolean,
) : ForwardingPlayer(player) {
    override fun seekTo(positionMs: Long) {
        if (onSeek(positionMs)) return
        super.seekTo(positionMs)
    }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        if (mediaItemIndex == currentMediaItemIndex && onSeek(positionMs)) return
        super.seekTo(mediaItemIndex, positionMs)
    }
}
