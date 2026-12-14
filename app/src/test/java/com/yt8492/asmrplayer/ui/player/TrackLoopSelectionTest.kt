package com.yt8492.asmrplayer.ui.player

import com.yt8492.asmrplayer.data.model.TrackLoop
import com.yt8492.asmrplayer.playback.loop.ABLoopButtonState
import com.yt8492.asmrplayer.playback.loop.TrackLoopRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackLoopSelectionTest {
    private val saved = TrackLoop(10, 100, 800)

    @Test
    fun 保存区間だけでは開始せず実行中はサービスの区間を優先する() {
        val selection = TrackLoopSelection(10, saved)
        assertEquals(ABLoopButtonState(100, 800, false), selection.buttonState(null))
        val active = TrackLoop(10, 200, 700)
        assertEquals(ABLoopButtonState(200, 700, true), selection.buttonState(active))
        assertEquals(ABLoopButtonState(200, 700, true), TrackLoopSelection(10, null).buttonState(active))
        assertEquals(ABLoopButtonState(100, 800, false), selection.buttonState(null))
    }

    @Test
    fun 別の曲の保存区間や実行状態は表示しない() {
        val selection = TrackLoopSelection(11, saved)
        assertEquals(ABLoopButtonState(null, null, false), selection.buttonState(saved))
    }

    @Test
    fun 曲の長さが未確定なら保存区間でシークしない() {
        val selection = TrackLoopSelection(10, saved)
        selection.onClick(
            button = selection.buttonState(null),
            positionMs = 800,
            durationMs = -1,
            setLoop = { _, _ -> error("ループ操作が発生した") },
            save = { _, _, _ -> error("保存が発生した") },
        )
        assertEquals(ABLoopButtonState(100, 800, false), selection.buttonState(null))
    }

    @Test
    fun B点決定時だけ保存して停止と長押し解除を区別する() {
        val selection = TrackLoopSelection(10, null)
        val requests = mutableListOf<Pair<Long, TrackLoopRange?>>()
        val saves = mutableListOf<TrackLoop>()
        val setLoop: (Long, TrackLoopRange?) -> Unit = { id, range -> requests.add(id to range) }
        fun click(positionMs: Long, active: TrackLoop? = null) {
            selection.onClick(selection.buttonState(active), positionMs, 1000, setLoop) { id, start, end ->
                saves.add(TrackLoop(id, start, end))
            }
        }
        click(100)
        assertTrue(requests.isEmpty())
        assertNull(selection.buttonState(null).endMs)
        click(800)
        assertEquals(10L to TrackLoopRange(100, 800), requests.single())
        click(400, saved)
        assertEquals(10L to null, requests.last())
        assertEquals(ABLoopButtonState(100, 800, false), selection.buttonState(null))
        click(500)
        assertEquals(10L to TrackLoopRange(100, 800), requests.last())
        assertEquals(listOf(saved), saves)
        var deleted: Long? = null
        selection.clear(setLoop) { deleted = it }
        assertEquals(10L, deleted)
        assertEquals(10L to null, requests.last())
        assertEquals(ABLoopButtonState(null, null, false), selection.buttonState(null))
    }
}
