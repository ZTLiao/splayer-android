package com.splayer.android.lyric

import com.splayer.android.data.model.LyricDoc
import com.splayer.android.data.model.LyricLine
import com.splayer.android.data.model.LyricWord

/**
 * AMLL TTML 解析器，对应 SPlayer 的 songLyricTTML 链路。
 * 支持 <p begin="12.34" end="15.6"> 行级时间与 <span begin end> 逐字时间。
 */
object TtmlParser {

    private val lineRegex = Regex(
        """<p\b([^>]*)>(.*?)</p>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val spanRegex = Regex(
        """<span\b([^>]*)>(.*?)</span>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )
    private val beginRegex = Regex("\\bbegin\\s*=\\s*\"([^\"]+)\"")
    private val endRegex = Regex("\\bend\\s*=\\s*\"([^\"]+)\"")

    fun parse(text: String): LyricDoc? {
        if (text.isBlank()) return null
        val lines = mutableListOf<LyricLine>()
        var hasWord = false
        lineRegex.findAll(text).forEach { match ->
            val attrs = match.groupValues[1]
            val inner = match.groupValues[2]
            val begin = timeOf(attrs, beginRegex) ?: return@forEach
            val end = timeOf(attrs, endRegex) ?: begin
            val words = mutableListOf<LyricWord>()
            spanRegex.findAll(inner).forEach { span ->
                val spanAttrs = span.groupValues[1]
                val spanBegin = timeOf(spanAttrs, beginRegex) ?: return@forEach
                val spanEnd = timeOf(spanAttrs, endRegex) ?: spanBegin
                val wordText = span.groupValues[2].stripTags()
                if (wordText.isNotEmpty()) {
                    words.add(LyricWord(spanBegin, (spanEnd - spanBegin).coerceAtLeast(0), wordText))
                }
            }
            val lineText = if (words.isNotEmpty()) {
                hasWord = true
                words.joinToString("") { it.text }
            } else inner.stripTags()
            if (lineText.isBlank()) return@forEach
            lines.add(
                LyricLine(
                    index = lines.size,
                    time = begin,
                    text = lineText,
                    words = words,
                    endTime = end
                )
            )
        }
        if (lines.isEmpty()) return null
        return LyricDoc(
            lines = lines.sortedBy { it.time },
            rawLrc = text,
            hasWordByWord = hasWord,
            source = "ttml"
        )
    }

    private fun timeOf(attrs: String, regex: Regex): Long? {
        val raw = regex.find(attrs)?.groupValues?.get(1) ?: return null
        return parseTime(raw)
    }

    private fun parseTime(raw: String): Long? {
        val value = raw.trim().removeSuffix("s")
        return runCatching {
            if (value.contains(":")) {
                val parts = value.split(":")
                var ms = 0.0
                parts.forEach { part -> ms = ms * 60 + part.toDouble() }
                (ms * 1000).toLong()
            } else {
                (value.toDouble() * 1000).toLong()
            }
        }.getOrNull()
    }

    private fun String.stripTags(): String = replace(Regex("""<[^>]+>"""), "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .trim()
}