package com.yt8492.asmrplayer.ui.player

import android.net.Uri
import androidx.media3.common.MediaItem
import com.yt8492.asmrplayer.data.model.TrackLoop

data class PlayerUiState(
    val isLoading: Boolean = false,
    val queueItems: List<PlayerQueueItem> = emptyList(),
    val startIndex: Int = 0,
    val currentTrackLoop: TrackLoop? = null,
    val currentTrackArtworkUri: Uri? = null,
    val queueArtworkUri: Uri? = null,
    val errorMessage: String? = null,
)

data class PlayerQueueItem(
    val queueItemId: Long,
    val mediaItem: MediaItem,
)
