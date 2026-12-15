package com.yt8492.asmrplayer.ui.preview

import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.charset.Charset
import java.nio.charset.CharacterCodingException
import org.junit.Assert.*
import org.junit.Test

class TextPreviewDecoderTest {
    private val text = "日本語の説明です。\n次の行"
    private val sjis = Charset.forName("windows-31j")

    private fun reader(bytes: ByteArray, encoding: TextEncoding = TextEncoding.AUTO) =
        TextPreviewReader(encoding) { bytes.inputStream() }

    @Test fun BOM付きUTF8とUTF16およびShiftJISを読み込める() {
        val examples = listOf(
            text.toByteArray(),
            byteArrayOf(0xef.toByte(), 0xbb.toByte(), 0xbf.toByte()) + text.toByteArray(),
            byteArrayOf(0xff.toByte(), 0xfe.toByte()) + text.toByteArray(Charsets.UTF_16LE),
            byteArrayOf(0xfe.toByte(), 0xff.toByte()) + text.toByteArray(Charsets.UTF_16BE),
            text.toByteArray(sjis),
        )
        val expectedEncodings = listOf(TextEncoding.UTF8, TextEncoding.UTF8, TextEncoding.UTF16_LE,
            TextEncoding.UTF16_BE, TextEncoding.SHIFT_JIS)
        examples.zip(expectedEncodings).forEach { (bytes, expectedEncoding) ->
            reader(bytes).use {
                assertEquals(TextPage(0, text, false), it.page(0))
                assertEquals(expectedEncoding, it.encoding)
                assertEquals(bytes.size.toLong(), it.byteCount)
            }
        }
    }

    @Test fun 自動判定と手動の文字コード指定を切り替えられる() {
        val bytes = text.toByteArray(sjis)
        reader(bytes, TextEncoding.SHIFT_JIS).use { assertEquals(text, it.page(0).text) }
        assertThrows(CharacterCodingException::class.java) {
            reader(bytes, TextEncoding.UTF8).use { it.page(0) }
        }
        assertThrows(CharacterCodingException::class.java) {
            reader(byteArrayOf(0x81.toByte())).use { it.page(0) }
        }
        assertThrows(CharacterCodingException::class.java) {
            reader(byteArrayOf(0xef.toByte(), 0xbb.toByte(), 0xbf.toByte()) + bytes).use { it.page(0) }
        }
    }

    @Test fun 空ファイルと改行形式を扱える() {
        reader(byteArrayOf()).use { assertEquals("", it.page(0).text) }
        reader("a\r\nb\rc".toByteArray()).use { assertEquals("a\nb\nc", it.page(0).text) }
    }

    @Test fun ページ境界の改行とサロゲートペアとバイト境界の日本語を壊さない() {
        val head = "a".repeat(TEXT_PAGE_CHARS - 1)
        for (suffix in listOf("\r\n末尾", "😀末尾", "あいう", "z", "z\n")) {
            val bytes = (head + suffix).toByteArray()
            reader(bytes).use {
                val first = it.page(0)
                assertFalse(first.text.last().isHighSurrogate())
                assertEquals(suffix.length > 1, first.hasNext)
                val tail = if (first.hasNext) it.page(1).text else ""
                assertEquals(head + suffix.replace("\r\n", "\n"), first.text + tail)
                assertEquals(first, it.page(0))
            }
        }
    }

    @Test fun 後続ページでUTF8に失敗した場合は先頭からShiftJISで読み直す() {
        val prefix = "x".repeat(TEXT_PAGE_CHARS * 4)
        val bytes = (prefix + text).toByteArray(sjis)
        reader(bytes).use {
            assertTrue(it.page(0).hasNext)
            assertEquals(TextEncoding.UTF8, it.encoding)
            assertEquals(text, it.page(4).text)
            assertEquals(TextEncoding.SHIFT_JIS, it.encoding)
            assertTrue(it.page(0).hasNext)
            assertEquals(bytes.size.toLong(), it.byteCount)
        }
    }

    @Test fun 後半の改行で区切ってもページ間に欠落や重複がない() {
        val head = "あ".repeat(6000) + "\n"
        val tail = "い".repeat(6000)
        reader((head + tail).toByteArray()).use {
            assertEquals(TextPage(0, head, true), it.page(0))
            assertEquals(TextPage(1, tail, false), it.page(1))
            assertEquals(head, it.page(0).text)
        }
    }

    @Test fun 長い一行を全件読み込まずに表示し履歴の範囲外にも戻れる() {
        val bytes = ByteArray(5 * 1024 * 1024 + 1) { 'x'.code.toByte() }
        var opens = 0
        var closes = 0
        val input = object : ByteArrayInputStream(bytes) {
            override fun close() { closes++ }
        }
        TextPreviewReader(TextEncoding.AUTO) { opens++; input.reset(); input }.use {
            val first = it.page(0)
            assertTrue(input.available() > bytes.size / 2)
            assertEquals(TEXT_PAGE_CHARS, first.text.length)
            assertNull(it.byteCount)
            val last = it.page(640)
            assertEquals(TextPage(640, "x", false), last)
            assertEquals(1, closes)
            assertEquals(639, it.page(639).index)
            assertEquals(1, opens)
            assertEquals(first, it.page(0))
            assertEquals(2, opens)
        }
        assertEquals(2, closes)
    }

    @Test fun 読み込み途中のキャンセルで入力を閉じる() {
        var closed = false
        val input = object : ByteArrayInputStream(ByteArray(TEXT_PAGE_CHARS * 4)) {
            override fun close() { closed = true }
        }
        val reader = TextPreviewReader(TextEncoding.AUTO) { input }
        var checks = 0
        assertThrows(IOException::class.java) {
            reader.page(2) { if (++checks > 2) throw IOException("中止") }
        }
        assertTrue(closed)
    }
}
