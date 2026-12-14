package com.yt8492.asmrplayer.ui.player

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yt8492.asmrplayer.data.model.Track
import com.yt8492.asmrplayer.data.model.TrackLoop
import com.yt8492.asmrplayer.playback.Media3PlaybackConnection
import com.yt8492.asmrplayer.playback.loop.TrackLoopRange
import com.yt8492.asmrplayer.playback.loop.setABLoop
import com.yt8492.asmrplayer.playback.model.PlaybackQueue
import com.yt8492.asmrplayer.playback.preparePlaybackQueue
import com.yt8492.asmrplayer.playback.toMediaItem
import com.yt8492.asmrplayer.service.PlaybackService
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerScreenStateTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val wav = File.createTempFile("ab-loop", ".wav", context.cacheDir)
    private val track = Track(
        id = 10,
        title = "無音",
        artist = "",
        durationMs = 2000,
        fileSizeBytes = null,
        trackNumber = 1,
        uri = Uri.fromFile(wav),
    )
    private val queue = PlaybackQueue.Playlist(5, "テスト")
    private val range = TrackLoopRange(100, 800)
    private val expected = TrackLoop(track.id, range.startMs, range.endMs)
    private lateinit var connection: Media3PlaybackConnection
    private val controller: MediaController get() = checkNotNull(connection.state.value.controller)

    @Before
    fun prepare() {
        // モノラル16bit、16kHz、2秒。利用者の音源やライブラリには触れない。
        wav.writeBytes(ByteBuffer.allocate(44 + 64000).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()).putInt(36 + 64000).put("WAVEfmt ".toByteArray())
            putInt(16).putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
            put("data".toByteArray()).putInt(64000)
        }.array())
        connection = connect()
        compose.runOnUiThread {
            val item = track.toMediaItem(queue)
            controller.pause()
            controller.setMediaItems(listOf(item, item), 0, range.startMs)
            controller.prepare()
        }
        compose.waitUntil(10_000) { compose.runOnUiThread { controller.playbackState == Player.STATE_READY } }
    }

    private fun connect(): Media3PlaybackConnection {
        val result = compose.runOnUiThread { Media3PlaybackConnection.connect(context) }
        compose.waitUntil(10_000) { result.state.value.controller != null }
        return result
    }

    @After
    fun release() {
        compose.runOnUiThread {
            if (::connection.isInitialized) {
                connection.state.value.controller?.stop()
                connection.close()
            }
        }
        context.stopService(Intent(context, PlaybackService::class.java))
        wav.delete()
    }

    @Test
    fun 再生画面を閉じても複数回ループし再表示後に停止できる() {
        val visible = mutableStateOf(true)
        val saved = mutableStateOf<TrackLoop?>(null)
        compose.setContent {
            val playback by connection.state.collectAsState()
            val player = playback.controller
            if (visible.value && player != null) {
                PlayerScreen(
                    player = player,
                    uiState = PlayerUiState(
                        queueItems = listOf(PlayerQueueItem(1, track), PlayerQueueItem(2, track)),
                        currentTrackLoop = saved.value,
                    ),
                    queueTitle = "テスト",
                    queueArtworkLabel = null,
                    onBack = { visible.value = false },
                    onCurrentTrackChanged = {},
                    activeLoop = playback.activeLoop,
                    onSetLoop = { id, value -> player.setABLoop(id, value) },
                    onSaveTrackLoop = { id, start, end -> saved.value = TrackLoop(id, start, end) },
                    onDeleteTrackLoop = { saved.value = null },
                    onSaveTrackArtwork = { _, _ -> },
                    onDeleteTrackArtwork = {},
                    onSaveQueueArtwork = {},
                    onDeleteQueueArtwork = {},
                    onMoveQueueItem = { _, _ -> },
                )
            }
        }
        compose.onNodeWithContentDescription("A点を設定").performClick()
        compose.runOnIdle { controller.seekTo(range.endMs) }
        compose.onNodeWithContentDescription("B点を設定してループ開始").performClick()
        compose.waitUntil(5_000) { connection.state.value.activeLoop == expected }
        assertEquals(expected, saved.value)
        compose.runOnIdle { controller.play() }
        compose.waitUntil(5_000) { connection.state.value.isPlaying }
        compose.onNodeWithContentDescription("戻る").performClick()
        compose.onNodeWithContentDescription("A-Bループ停止").assertDoesNotExist()

        assertRepeats()
        compose.runOnIdle { visible.value = true }
        compose.onNodeWithContentDescription("A-Bループ停止").performClick()
        compose.waitUntil(5_000) { connection.state.value.activeLoop == null }
        compose.onNodeWithContentDescription("A-Bループ開始").assertExists()
        // 表示だけが停止状態になり、古いB点の通知が残る退行を防ぐ。
        compose.runOnIdle {
            controller.seekTo(range.startMs)
            controller.play()
        }
        compose.waitUntil(5_000) {
            compose.runOnUiThread { controller.currentMediaItemIndex == 0 && controller.currentPosition > 1100 }
        }
    }

    @Test
    fun コントローラーを解放して同じキューに再接続してもループが続く() {
        startLoop(range)
        compose.runOnUiThread { controller.play() }
        compose.waitUntil(5_000) { connection.state.value.isPlaying }
        compose.runOnUiThread { connection.close() }
        connection = connect()
        assertEquals(expected, connection.state.value.activeLoop)
        compose.runOnUiThread {
            controller.preparePlaybackQueue(queue, listOf(track, track), track.id, 0)
        }
        assertRepeats()
    }

    @Test
    fun 区間内のシークでは継続し区間外へのシークと同じ曲の別行への移動では停止する() {
        startLoop(range)
        compose.runOnUiThread { controller.seekTo(400) }
        val stale = compose.runOnUiThread { controller.setABLoop(11, range) }.get(5, TimeUnit.SECONDS)
        assertNotEquals(SessionResult.RESULT_SUCCESS, stale.resultCode)
        assertEquals(expected, connection.state.value.activeLoop)
        compose.runOnUiThread { controller.seekTo(900) }
        compose.waitUntil(5_000) { connection.state.value.activeLoop == null }
        startLoop(range)
        compose.runOnUiThread { controller.seekTo(1, 400) }
        compose.waitUntil(5_000) { connection.state.value.activeLoop == null }
        assertEquals(1, connection.state.value.index)
    }

    @Test
    fun B点が曲末でも次の行へ進まずループする() {
        startLoop(TrackLoopRange(1400, 2000))
        compose.runOnUiThread { controller.play() }
        assertRepeats()
        assertEquals(0, connection.state.value.index)
    }

    private fun startLoop(value: TrackLoopRange) {
        val result = compose.runOnUiThread { controller.setABLoop(track.id, value) }.get(5, TimeUnit.SECONDS)
        assertEquals(SessionResult.RESULT_SUCCESS, result.resultCode)
        compose.waitUntil(5_000) { connection.state.value.activeLoop == TrackLoop(track.id, value.startMs, value.endMs) }
    }

    private fun assertRepeats() {
        val start = checkNotNull(connection.state.value.activeLoop).startMs
        val returns = CountDownLatch(2)
        val listener = object : Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (newPosition.positionMs == start && oldPosition.positionMs > start) {
                    returns.countDown()
                }
            }
        }
        compose.runOnUiThread { controller.addListener(listener) }
        assertTrue("B点からA点へ2回戻ること", returns.await(8, TimeUnit.SECONDS))
        compose.runOnUiThread {
            controller.pause()
            controller.removeListener(listener)
        }
    }
}
