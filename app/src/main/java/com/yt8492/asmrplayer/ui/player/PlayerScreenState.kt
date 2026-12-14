package com.yt8492.asmrplayer.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import com.yt8492.asmrplayer.data.model.TrackLoop
import com.yt8492.asmrplayer.playback.loop.ABLoopButtonAction
import com.yt8492.asmrplayer.playback.loop.ABLoopButtonState
import com.yt8492.asmrplayer.playback.loop.ABLoopButtonStateMachine
import com.yt8492.asmrplayer.playback.loop.TrackLoopRange
import kotlinx.coroutines.delay

/** 再生位置の定期更新は表示専用。ループの監視はPlaybackServiceが行う。 */
internal class PlayerScreenState(player: Player) {
    var isPlaying by mutableStateOf(player.isPlaying)
    var currentIndex by mutableIntStateOf(player.currentMediaItemIndex)
    var positionMs by mutableLongStateOf(0)
    var durationMs by mutableLongStateOf(0)
    var repeatMode by mutableIntStateOf(player.repeatMode)

    fun update(player: Player) {
        isPlaying = player.isPlaying
        currentIndex = player.currentMediaItemIndex
        durationMs = player.duration.coerceAtLeast(0)
        repeatMode = player.repeatMode
    }

    fun tick(player: Player) {
        positionMs = player.currentPosition.coerceAtLeast(0)
        durationMs = player.duration.coerceAtLeast(0)
    }
}

/** 選択中の区間だけを画面に保持し、実行中かどうかは常にセッションから取得する。 */
internal class TrackLoopSelection(private val trackId: Long?, saved: TrackLoop?) {
    private var selection by mutableStateOf(
        saved?.takeIf { it.trackId == trackId }?.let { ABLoopButtonState(it.startMs, it.endMs, false) }
            ?: ABLoopButtonState(null, null, false),
    )

    fun buttonState(active: TrackLoop?): ABLoopButtonState {
        return if (active != null && active.trackId == trackId) {
            ABLoopButtonState(active.startMs, active.endMs, true)
        } else {
            selection
        }
    }

    fun onClick(
        button: ABLoopButtonState,
        positionMs: Long,
        durationMs: Long,
        setLoop: (Long, TrackLoopRange?) -> Unit,
        save: (Long, Long, Long) -> Unit,
    ) {
        val id = trackId ?: return
        when (val action = ABLoopButtonStateMachine.onClick(button, positionMs, durationMs)) {
            is ABLoopButtonAction.SetStart -> {
                selection = ABLoopButtonState(action.startMs, null, false)
            }
            is ABLoopButtonAction.SetEndAndStartLoop -> {
                selection = ABLoopButtonState(action.range.startMs, action.range.endMs, false)
                save(id, action.range.startMs, action.range.endMs)
                setLoop(id, action.range)
            }
            is ABLoopButtonAction.StartLoop -> setLoop(id, action.range)
            ABLoopButtonAction.StopLoop -> setLoop(id, null)
            ABLoopButtonAction.Clear, ABLoopButtonAction.None -> Unit
        }
    }

    fun clear(setLoop: (Long, TrackLoopRange?) -> Unit, delete: (Long) -> Unit) {
        val id = trackId ?: return
        setLoop(id, null)
        delete(id)
        selection = ABLoopButtonState(null, null, false)
    }
}

@Composable
internal fun rememberPlayerScreenState(player: Player): PlayerScreenState {
    val state = remember(player) { PlayerScreenState(player) }
    DisposableEffect(player, state) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                state.update(player)
                if (events.contains(Player.EVENT_POSITION_DISCONTINUITY)) {
                    state.tick(player)
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    LaunchedEffect(player, state) {
        while (true) {
            state.tick(player)
            delay(500)
        }
    }
    return state
}
