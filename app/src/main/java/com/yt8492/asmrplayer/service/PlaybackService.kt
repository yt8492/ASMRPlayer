package com.yt8492.asmrplayer.service

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.yt8492.asmrplayer.MainActivity
import com.yt8492.asmrplayer.R
import com.yt8492.asmrplayer.playback.loop.ABLoopSession
import com.yt8492.asmrplayer.playback.putPlaybackRequest
import com.yt8492.asmrplayer.playback.toPlaybackRequest

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var abLoopSession: ABLoopSession? = null
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        // 既存の通知チャンネルを維持し、通知とフォアグラウンドの管理はMediaSessionServiceに任せる。
        val provider = DefaultMediaNotificationProvider.Builder(this)
            .setNotificationId(1)
            .setChannelId("asmrplayer_playback")
            .setChannelName(R.string.notification_channel_name)
            .build()
        provider.setSmallIcon(R.drawable.ic_launcher_foreground)
        setMediaNotificationProvider(provider)

        val player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            setHandleAudioBecomingNoisy(true)
        }
        val loops = ABLoopSession(player, packageName)
        abLoopSession = loops
        val session = MediaSession.Builder(this, player).setCallback(loops).build()
        mediaSession = session
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                // 同じ曲を再生したままキューを並べ替えた場合もインデックスを更新する。
                if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED)) {
                    session.setSessionActivity(playerActivity(player))
                }
            }
        })
    }

    private fun playerActivity(player: Player): PendingIntent? {
        val request = player.currentMediaItem?.toPlaybackRequest(player.currentMediaItemIndex) ?: return null
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putPlaybackRequest(request)
        }
        return PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        abLoopSession?.close()
        abLoopSession = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
