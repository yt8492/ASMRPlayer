package com.yt8492.asmrplayer.ui.preview

import com.google.common.io.CountingInputStream
import java.io.Closeable
import java.io.InputStream
import java.io.InputStreamReader
import java.io.PushbackReader
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

enum class TextEncoding(val label: String) {
    AUTO("自動"), UTF8("UTF-8"), UTF16_LE("UTF-16 LE"), UTF16_BE("UTF-16 BE"), SHIFT_JIS("Shift_JIS"),
}

internal const val TEXT_PAGE_CHARS = 8192
// 履歴の本文はUTF-16で最大5MiB。StaticLayoutを作るのは表示中のページだけ。
private const val HISTORY_PAGES = 5 * 1024 * 1024 / (TEXT_PAGE_CHARS * 2)

internal data class TextPage(val index: Int, val text: String, val hasNext: Boolean)

/** 1文字先まで読み、改行のないファイルでも1ページ分で区切る。 */
internal fun PushbackReader.readTextPage(index: Int, checkActive: () -> Unit): TextPage {
    val chars = CharArray(TEXT_PAGE_CHARS + 1)
    var count = 0
    while (count < chars.size) {
        checkActive()
        val n = read(chars, count, chars.size - count)
        if (n < 0) break
        count += n
    }
    val hasNext = count > TEXT_PAGE_CHARS
    if (hasNext) {
        // なるべく改行で区切り、CRLFとサロゲートペアは次のページへまとめて送る。
        var end = TEXT_PAGE_CHARS
        val newline = (end - 1 downTo end / 2).firstOrNull { chars[it] == '\n' }
        if (newline != null) end = newline + 1
        if (chars[end - 1].isHighSurrogate() || (chars[end - 1] == '\r' && chars[end] == '\n')) end--
        unread(chars, end, count - end)
        count = end
    }
    val text = String(chars, 0, count).replace("\r\n", "\n").replace('\r', '\n')
    return TextPage(index, text, hasNext)
}

/** ファイルごとに直列executorで使用する。シークできない入力にも対応する。 */
internal class TextPreviewReader(
    private val requested: TextEncoding,
    private val open: () -> InputStream,
) : Closeable {
    private val history = ArrayDeque<TextPage>()
    private var reader: PushbackReader? = null
    private var input: CountingInputStream? = null
    private var tryShiftJis = false
    var encoding = requested
        private set
    var byteCount: Long? = null
        private set

    fun page(index: Int, checkActive: () -> Unit = {}): TextPage {
        require(index >= 0)
        try {
            checkActive()
            return try {
                readTo(index, checkActive)
            } catch (error: CharacterCodingException) {
                if (!tryShiftJis) throw error
                // 後続ページでUTF-8として読めなかった場合も先頭から判定し直す。
                close()
                checkActive()
                encoding = TextEncoding.SHIFT_JIS
                readTo(index, checkActive)
            }
        } catch (error: Exception) {
            close()
            throw error
        }
    }

    private fun readTo(index: Int, checkActive: () -> Unit): TextPage {
        // 履歴よりも前に戻る場合だけ開き直す。幅の変更時には同じページを使う。
        if (history.isNotEmpty() && index < history.first().index) close()
        if (history.isEmpty()) openReader()
        var next = (history.lastOrNull()?.index ?: -1) + 1
        while (reader != null && next <= index) {
            val page = checkNotNull(reader).readTextPage(next, checkActive)
            if (history.size == HISTORY_PAGES) history.removeFirst()
            history.addLast(page)
            if (!page.hasNext) {
                byteCount = input?.count
                closeInput()
            }
            next++
        }
        // 文字コードの再判定でページ数が減ることがある。
        return history[minOf(index, history.last().index) - history.first().index]
    }

    private fun openReader() {
        byteCount = null
        val counted = CountingInputStream(open())
        input = counted
        val stream = counted.buffered()
        stream.mark(3)
        val first = stream.read()
        val second = stream.read()
        val bom = when {
            first == 0xef && second == 0xbb && stream.read() == 0xbf -> TextEncoding.UTF8
            first == 0xff && second == 0xfe -> TextEncoding.UTF16_LE
            first == 0xfe && second == 0xff -> TextEncoding.UTF16_BE
            else -> null
        }
        tryShiftJis = requested == TextEncoding.AUTO && bom == null && encoding != TextEncoding.SHIFT_JIS
        if (requested == TextEncoding.AUTO && encoding != TextEncoding.SHIFT_JIS) {
            encoding = bom ?: TextEncoding.UTF8
        }
        if (encoding != bom) stream.reset()
        val charset = when (encoding) {
            TextEncoding.UTF8 -> Charsets.UTF_8
            TextEncoding.UTF16_LE -> Charsets.UTF_16LE
            TextEncoding.UTF16_BE -> Charsets.UTF_16BE
            TextEncoding.SHIFT_JIS -> Charset.forName("windows-31j")
            TextEncoding.AUTO -> error("自動判定は解決済み")
        }
        val decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        reader = PushbackReader(InputStreamReader(stream, decoder), TEXT_PAGE_CHARS)
    }

    private fun closeInput() {
        val current: Closeable? = reader ?: input
        reader = null
        input = null
        current?.close()
    }

    override fun close() {
        history.clear()
        closeInput()
    }
}
