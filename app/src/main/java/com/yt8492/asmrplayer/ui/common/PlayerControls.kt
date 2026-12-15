package com.yt8492.asmrplayer.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import com.yt8492.asmrplayer.R

@Composable
internal fun PlayPauseButton(
    player: Player,
    modifier: Modifier = Modifier,
    iconModifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    // バッファリング中も、再生を予約している間は一時停止できる。
    var showPlay by remember(player) { mutableStateOf(Util.shouldShowPlayButton(player)) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                showPlay = Util.shouldShowPlayButton(player)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    IconButton(
        onClick = { Util.handlePlayPauseButtonAction(player) },
        modifier = modifier,
    ) {
        Icon(
            imageVector = if (showPlay) Icons.Filled.PlayArrow else Icons.Filled.Pause,
            contentDescription = stringResource(if (showPlay) R.string.player_play else R.string.player_pause),
            modifier = iconModifier,
            tint = tint,
        )
    }
}
