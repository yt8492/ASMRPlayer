package com.yt8492.asmrplayer.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.yt8492.asmrplayer.playback.model.PlaybackQueue

internal data class CurrentPlaybackQueue(val queue: PlaybackQueue, val items: List<MediaItem>)

/** 再表示ではサービス上の並び順を読み取るだけにし、再生位置や一時停止を変更しない。 */
internal fun Player.currentPlaybackQueue(): CurrentPlaybackQueue? {
    val queue = currentMediaItem?.mediaMetadata?.extras?.toPlaybackQueue() ?: return null
    return CurrentPlaybackQueue(queue, List(mediaItemCount) { getMediaItemAt(it) })
}

/** 一覧から選択されたトラックを再生する。同じ曲を含むプレイリストでは行IDも比較する。 */
internal fun Player.preparePlaybackQueue(queue: PlaybackQueue, items: List<MediaItem>, index: Int) {
    if (items.isEmpty()) return
    val startIndex = index.takeIf { it in items.indices } ?: 0
    val sameQueue = mediaItemCount == items.size && items.indices.all { i ->
        val existing = getMediaItemAt(i)
        existing.mediaId == items[i].mediaId && existing.queueItemId == items[i].queueItemId &&
            existing.mediaMetadata.extras?.toPlaybackQueue() == queue
    }
    if (sameQueue) {
        if (currentMediaItemIndex != startIndex) {
            seekTo(startIndex, 0)
            play()
        }
        return
    }
    setMediaItems(items)
    seekTo(startIndex, 0)
    prepare()
    playWhenReady = true
}
