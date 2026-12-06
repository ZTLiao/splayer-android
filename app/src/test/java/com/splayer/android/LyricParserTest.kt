package com.splayer.android

import com.splayer.android.lyric.LyricParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricParserTest {

    @Test
    fun parsesLrcWithTranslations() {
        val lrc = """
            [00:00.00]Hello
            [00:03.50]World
        """.trimIndent()
        val translation = """
            [00:00.00]你好
            [00:03.50]世界
        """.trimIndent()
        val doc = LyricParser.parse(lrc, translation, null)
        assertEquals(2, doc.lines.size)
        assertEquals("Hello", doc.lines[0].text)
        assertEquals("你好", doc.lines[0].translation)
        assertEquals(3500, doc.lines[1].time)
        assertTrue(doc.hasTranslation)
    }

    @Test
    fun parsesNeteaseYrcPitchFormatWithoutDigitWords() {
        // 网易云真实 YRC：第三字段是音高数字，歌词字在右括号之后。
        val yrc = "[1000,4000](0,1800,0)我(1800,2200,0)爱(4000,0,0)"
        val doc = LyricParser.parse(null, null, yrc)
        assertEquals(1, doc.lines.size)
        assertEquals("我爱", doc.lines[0].text)
        assertEquals(2, doc.lines[0].words.size)
        assertEquals("我", doc.lines[0].words[0].text)
        assertEquals("爱", doc.lines[0].words[1].text)
        assertTrue(doc.lines[0].words.none { it.text.all { c -> c.isDigit() } })
    }

    @Test
    fun usesLrcTextForSpacingWithYrcTiming() {
        val lrc = "[00:21.00]SPlayer for Android"
        val yrc = "[21000,4000](0,1800,SPlayer)(1800,2200,for Android)"
        val doc = LyricParser.parse(lrc, null, yrc)
        assertEquals(1, doc.lines.size)
        assertEquals("SPlayer for Android", doc.lines[0].text)
        assertTrue(doc.lines[0].words.isNotEmpty())
        assertTrue(doc.hasWordByWord)
    }

    @Test
    fun findsCurrentLine() {
        val doc = LyricParser.parse("[00:00.00]A\n[00:05.00]B\n[00:10.00]C", null, null)
        assertEquals(-1, LyricParser.findLineIndex(doc.lines, -1))
        assertEquals(0, LyricParser.findLineIndex(doc.lines, 100))
        assertEquals(0, LyricParser.findLineIndex(doc.lines, 1000))
        assertEquals(1, LyricParser.findLineIndex(doc.lines, 5000))
        assertEquals(2, LyricParser.findLineIndex(doc.lines, 12000))
    }

    @Test
    fun parsesQrcWordByWord() {
        val lrc = "[00:01.00]你好世界"
        val qrc = "[1000,4000](0,900,0)你(900,900,0)好(1800,1100,0)世(2900,1100,0)界"
        val doc = LyricParser.parse(lrc, null, null, null, qrc)
        assertEquals(1, doc.lines.size)
        assertEquals("你好世界", doc.lines[0].text)
        assertEquals(4, doc.lines[0].words.size)
        assertEquals("qrc", doc.source)
        assertTrue(doc.hasWordByWord)
    }

    @Test
    fun handlesOffsetAndMultipleTimestamps() {
        val doc = LyricParser.parse("[offset:-500]\n[00:01.00][00:02.00]Repeat", null, null)
        assertEquals(2, doc.lines.size)
        assertEquals(500, doc.lines[0].time)
        assertEquals(1500, doc.lines[1].time)
    }

    @Test
    fun parsesAssSubtitle() {
        val raw = """
            [Script Info]
            Title: demo
            [Events]
            Dialogue: 0,0:00:01.00,0:00:04.00,Default,,0,0,0,,Hello\NAss
        """.trimIndent()
        val doc = LyricParser.parseAny(raw, "ass")
        assertEquals(1, doc.lines.size)
        assertEquals(1000, doc.lines[0].time)
        assertEquals("Hello Ass", doc.lines[0].text)
    }

    @Test
    fun parsesSrtSubtitle() {
        val raw = """
            1
            00:00:02,000 --> 00:00:05,000
            Hello SRT
        """.trimIndent()
        val doc = LyricParser.parseAny(raw, "srt")
        assertEquals(1, doc.lines.size)
        assertEquals(2000, doc.lines[0].time)
        assertEquals("Hello SRT", doc.lines[0].text)
    }

    @Test
    fun parsesTtmlSubtitle() {
        val raw = """
            <tt xmlns="http://www.w3.org/ns/ttml"><body><div>
            <p begin="00:00:03.00" end="00:00:06.00">Hello <span begin="3s" end="3.5s">TTML</span></p>
            </div></body></tt>
        """.trimIndent()
        val doc = LyricParser.parseAny(raw, "ttml")
        assertEquals(1, doc.lines.size)
        assertEquals(3000, doc.lines[0].time)
        assertTrue(doc.lines[0].words.isNotEmpty())
        assertEquals("ttml", doc.source)
    }
}