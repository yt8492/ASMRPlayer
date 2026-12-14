package com.yt8492.asmrplayer.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.yt8492.asmrplayer.data.model.Track
import com.yt8492.asmrplayer.playback.PlaybackContract.EXTRA_QUEUE_ITEM_ID
import com.yt8492.asmrplayer.playback.model.PlaybackQueue
import com.yt8492.asmrplayer.playback.model.title

internal fun Track.toMediaItem(queue: PlaybackQueue, playlistTrackId: Long? = null): MediaItem = MediaItem.Builder()
    .setUri(uri)
    .setMediaId(id.toString())
    .setMediaMetadata(MediaMetadata.Builder()
        .setTitle(title).setArtist(artist).setAlbumTitle(albumTitle.ifEmpty { queue.title })
        .setDurationMs(durationMs)
        .setArtworkUri(albumArtUri)
        .setExtras(queue.toExtras(id, playlistTrackId))
        .build())
    .build()

internal val MediaItem.queueItemId: Long?
    get() = mediaMetadata.extras?.getLong(EXTRA_QUEUE_ITEM_ID, -1L)?.takeIf { it >= 0 }
