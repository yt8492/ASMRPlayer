package com.yt8492.asmrplayer.ui.common

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@UnstableApi
class PlayPauseButtonTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var player: ExoPlayer

    @Before fun prepare() {
        compose.runOnUiThread {
            player = ExoPlayer.Builder(ApplicationProvider.getApplicationContext()).build()
            player.setMediaItem(MediaItem.fromUri("content://test/audio"), 500L)
            player.playWhenReady = true
        }
    }

    @After fun release() = compose.runOnUiThread { player.release() }

    // バッファリングの長さに依存しないよう、状態だけを固定する。操作とイベントはExoPlayerに委譲する。
    private fun show(state: Int) {
        val control = compose.runOnUiThread {
            object : ForwardingPlayer(player) {
                override fun getPlaybackState() = state
            }
        }
        compose.setContent { PlayPauseButton(control) }
    }

    @Test fun バッファリング中に一時停止と再生を切り替えられる() {
        show(Player.STATE_BUFFERING)
        compose.onNodeWithContentDescription("一時停止").performClick()
        compose.runOnIdle { assertFalse(player.playWhenReady) }
        compose.onNodeWithContentDescription("再生").performClick()
        compose.runOnIdle { assertTrue(player.playWhenReady) }
        compose.onNodeWithContentDescription("一時停止").assertExists()
    }

    @Test fun 再生終了後は先頭から再生できる() {
        show(Player.STATE_ENDED)
        compose.onNodeWithContentDescription("再生").performClick()
        compose.runOnIdle {
            assertEquals(0L, player.currentPosition)
            assertTrue(player.playWhenReady)
        }
    }
}
