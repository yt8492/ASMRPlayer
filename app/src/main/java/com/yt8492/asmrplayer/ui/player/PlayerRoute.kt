package com.yt8492.asmrplayer.ui.player

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yt8492.asmrplayer.R
import com.yt8492.asmrplayer.di.appContainer
import com.yt8492.asmrplayer.di.playerFactory
import com.yt8492.asmrplayer.playback.currentPlaybackQueue
import com.yt8492.asmrplayer.playback.loop.setABLoop
import com.yt8492.asmrplayer.playback.model.PlaybackQueue
import com.yt8492.asmrplayer.playback.model.title
import com.yt8492.asmrplayer.playback.preparePlaybackQueue
import com.yt8492.asmrplayer.ui.common.rememberPlaybackConnectionState

@Composable
fun PlayerRoute(
    queue: PlaybackQueue,
    startTrackId: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    startPlaylistTrackId: Long? = null,
    startIndexHint: Int? = null,
    openCurrent: Boolean = false,
) {
    val context = LocalContext.current
    val connection by rememberPlaybackConnectionState()
    val controller = connection.controller
    if (controller == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (connection.connectionFailed) {
                Text(text = stringResource(id = R.string.player_connection_error))
            } else {
                CircularProgressIndicator()
            }
        }
        return
    }

    // 接続を待ってから、通知・ミニプレイヤー経由の場合だけ現在のキューを採用する。
    // サービスが終了していた場合は、通知に含めた再生要求から復元する。
    val current = remember(controller, openCurrent) {
        if (openCurrent) controller.currentPlaybackQueue() else null
    }
    val source = current?.queue ?: queue
    val viewModel: PlayerViewModel = viewModel(
        factory = context.appContainer().playerFactory(
            source, startTrackId, startPlaylistTrackId, startIndexHint, current?.items,
        ),
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isInitialQueuePrepared by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(uiState.errorMessage) {
        val message = uiState.errorMessage ?: return@LaunchedEffect
        if (uiState.queueItems.isNotEmpty()) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.consumeError()
        }
    }

    LaunchedEffect(controller, uiState.queueItems, uiState.startIndex) {
        if (current != null || uiState.queueItems.isEmpty()) return@LaunchedEffect
        if (isInitialQueuePrepared && controller.mediaItemCount > 0) return@LaunchedEffect
        controller.preparePlaybackQueue(source, uiState.queueItems.map { it.mediaItem }, uiState.startIndex)
        isInitialQueuePrepared = true
    }

    PlayerScreen(
        player = controller,
        activeLoop = connection.activeLoop,
        onSetLoop = { trackId, range -> controller.setABLoop(trackId, range) },
        uiState = uiState,
        queueTitle = source.title,
        queueArtworkLabel = source.artworkLabel(),
        onBack = onBack,
        onCurrentTrackChanged = viewModel::onCurrentTrackChanged,
        onSaveTrackLoop = viewModel::saveTrackLoop,
        onDeleteTrackLoop = viewModel::deleteTrackLoop,
        onSaveTrackArtwork = viewModel::saveTrackArtwork,
        onDeleteTrackArtwork = viewModel::deleteTrackArtwork,
        onSaveQueueArtwork = viewModel::saveQueueArtwork,
        onDeleteQueueArtwork = viewModel::deleteQueueArtwork,
        onMoveQueueItem = viewModel::moveQueueItem,
        modifier = modifier,
    )
}
