package com.yt8492.asmrplayer.playback.loop

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/** 再生中のキューの1行にだけB点の通知を登録し、停止時に解除する。 */
@OptIn(UnstableApi::class)
internal class ABLoop(
    private val player: ExoPlayer,
    private val range: TrackLoopRange,
    private val onStop: () -> Unit,
) : Player.Listener, AutoCloseable {
    private val endMessage = player.createMessage { _, _ -> player.seekTo(range.startMs) }
        .setLooper(player.applicationLooper)
        .setPosition(if (range.endMs == player.duration) C.TIME_END_OF_SOURCE else range.endMs)
        .setDeleteAfterDelivery(false)
        .send()

    init {
        player.addListener(this)
        player.seekTo(range.startMs)
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK &&
            TrackLoopRangeFactory.shouldStopLoopAfterUserSeek(range, newPosition.positionMs)
        ) {
            onStop()
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        onStop()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_IDLE) {
            onStop()
        }
    }

    override fun close() {
        endMessage.cancel()
        player.removeListener(this)
    }
}
