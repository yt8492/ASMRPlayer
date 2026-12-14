package com.yt8492.asmrplayer.playback.loop

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.yt8492.asmrplayer.data.model.TrackLoop

private val startLoopCommand = SessionCommand("com.yt8492.asmrplayer.START_AB_LOOP", Bundle.EMPTY)
private val stopLoopCommand = SessionCommand("com.yt8492.asmrplayer.STOP_AB_LOOP", Bundle.EMPTY)
private const val ACTIVE_LOOP = "com.yt8492.asmrplayer.ACTIVE_AB_LOOP"
private const val TRACK_ID = "trackId"
private const val INDEX = "index"
private const val START_MS = "startMs"
private const val END_MS = "endMs"

internal fun MediaController.setABLoop(trackId: Long, range: TrackLoopRange?): ListenableFuture<SessionResult> {
    val args = loopData(trackId, range).apply { putInt(INDEX, currentMediaItemIndex) }
    return sendCustomCommand(if (range == null) stopLoopCommand else startLoopCommand, args)
}

private fun loopData(trackId: Long, range: TrackLoopRange?) = Bundle().apply {
    putLong(TRACK_ID, trackId)
    if (range != null) {
        putLong(START_MS, range.startMs)
        putLong(END_MS, range.endMs)
    }
}

/** 接続し直した画面でも、保存区間と実際にループ中の区間を区別できるようにする。 */
internal fun Bundle.activeABLoop(): TrackLoop? {
    val loop = getBundle(ACTIVE_LOOP) ?: return null
    return TrackLoop(loop.getLong(TRACK_ID), loop.getLong(START_MS), loop.getLong(END_MS))
}

@OptIn(UnstableApi::class)
internal class ABLoopSession(
    private val player: ExoPlayer,
    private val packageName: String,
) : MediaSession.Callback, AutoCloseable {
    private var loop: ABLoop? = null

    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        if (controller.packageName != packageName) {
            return super.onConnect(session, controller)
        }
        val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
            .add(startLoopCommand)
            .add(stopLoopCommand)
            .build()
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(commands)
            .build()
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> {
        if (customCommand != startLoopCommand && customCommand != stopLoopCommand) {
            return super.onCustomCommand(session, controller, customCommand, args)
        }
        // コマンド送信後に別の曲や同じ曲の別の行へ移った場合は適用しない。
        val trackId = args.getLong(TRACK_ID, -1)
        if (player.currentMediaItem?.mediaId != trackId.toString() ||
            player.currentMediaItemIndex != args.getInt(INDEX, -1)
        ) {
            return Futures.immediateFuture(SessionResult(SessionError.ERROR_INVALID_STATE))
        }
        if (customCommand == startLoopCommand) {
            val range = TrackLoopRangeFactory.create(
                startMs = args.getLong(START_MS, -1).takeIf { it >= 0 },
                endMs = args.getLong(END_MS, -1),
                durationMs = player.duration,
            ) ?: return Futures.immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
            loop?.close()
            loop = ABLoop(player, range) { stop(session) }
            session.setSessionExtras(
                Bundle(session.sessionExtras).apply { putBundle(ACTIVE_LOOP, loopData(trackId, range)) },
            )
        } else {
            stop(session)
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    private fun stop(session: MediaSession) {
        close()
        session.setSessionExtras(Bundle(session.sessionExtras).apply { remove(ACTIVE_LOOP) })
    }

    override fun close() {
        loop?.close()
        loop = null
    }
}
