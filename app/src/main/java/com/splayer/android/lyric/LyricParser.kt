package com.splayer.android.lyric

import com.splayer.android.data.model.LyricDoc
import com.splayer.android.data.model.LyricLine
import com.splayer.android.data.model.LyricWord

object LyricParser {

    private val lrcTimeRegex = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val yrcLineRegex = Regex("""^\[(\d+),(\d+)](.*)$""")
    // 网易云 YRC/QRC 逐字格式：(起始ms,时长ms,音高)字，字在右括号之后，第三个字段是音高数字。
    // 早期部分样本把字写在括号内第三字段，这里两种都兼容：优先取括号后的字，
    // 若其后是下一个词的 '(' 或行尾，则回退到第三字段。
    private val yrcWordRegex = Regex("""\((\d+),(\d+),([^)]*)\)([\s\S]?)""")
    private val qrcLineRegex = Regex("""^\[(\d+),(\d+)](.*)$""")
    private val qrcWordRegex = Regex("""\((\d+),(\d+),\d+\)([\s\S])""")

    /** 从逐字标记中提取文字，兼容「字在括号后」与「字在第三字段」两种格式。 */
    private fun wordText(match: MatchResult): String {
        val inside = match.groupValues[3]
        val after = match.groupValues.getOrNull(4).orEmpty()
        return when {
            after.isNotBlank() && after != "(" && after != ")" -> after
            // 括号内纯数字是音高，不是歌词，绝不能当文字显示
            inside.isNotBlank() && !inside.all { it.isDigit() } -> inside
            else -> ""
        }
    }

    fun parse(
        lrcRaw: String?,
        tLrcRaw: String?,
        yrcRaw: String?,
        romaRaw: String? = null,
        qrcRaw: String? = null
    ): LyricDoc {
        val translations = parseTimestamped(tLrcRaw).associate { it.first to it.second }
        val roma = parseTimestamped(romaRaw).associate { it.first to it.second }
        val lrcMap = parseTimestamped(lrcRaw)

        val yrcLines = parseYrc(yrcRaw)
        val qrcLines = parseQrc(qrcRaw)
        val base = when {
            yrcLines.isNotEmpty() -> yrcLines
            qrcLines.isNotEmpty() -> qrcLines
            else -> parseTimestamped(lrcRaw)
        }
        if (base.isEmpty()) return LyricDoc()

        val sorted = base.sortedBy { it.first }
        val lines = sorted.mapIndexed { index, (time, text) ->
            val next = sorted.getOrNull(index + 1)?.first ?: (time + 6000)
            val wordList = parseYrcWords(yrcRaw, time).ifEmpty { parseQrcWords(qrcRaw, time) }
            val lrcText = lrcMap.minByOrNull { kotlin.math.abs(it.first - time) }?.takeIf { kotlin.math.abs(it.first - time) < 100 }?.second
            LyricLine(
                index = index,
                time = time,
                text = (lrcText ?: text).ifBlank { "♪" },
                translation = translations[time] ?: translations.minByOrNull { kotlin.math.abs(it.key - time) }?.takeIf {
                    kotlin.math.abs(it.key - time) < 300
                }?.value,
                words = wordList,
                endTime = next
            )
        }
        return LyricDoc(
            lines = lines,
            rawLrc = lrcRaw ?: "",
            hasTranslation = lines.any { !it.translation.isNullOrBlank() },
            hasWordByWord = lines.any { it.words.isNotEmpty() },
            source = when {
                yrcLines.isNotEmpty() -> "yrc"
                qrcLines.isNotEmpty() -> "qrc"
                else -> "lrc"
            }
        )
    }

    fun parseTimestamped(raw: String?): List<Pair<Long, String>> {
        if (raw.isNullOrBlank()) return emptyList()
        val result = mutableListOf<Pair<Long, String>>()
        var offset = 0L
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("[offset:")) {
                offset = trimmed.removePrefix("[offset:").removeSuffix("]").trim().toLongOrNull() ?: 0L
            }
            val matches = lrcTimeRegex.findAll(trimmed).toList()
            if (matches.isEmpty()) return@forEach
            val text = trimmed.substring(matches.last().range.last + 1).trim()
            if (text.isEmpty() && !trimmed.contains("]")) return@forEach
            matches.forEach { m ->
                val min = m.groupValues[1].toLongOrNull() ?: 0
                val sec = m.groupValues[2].toLongOrNull() ?: 0
                val fracRaw = m.groupValues.getOrNull(3)?.takeIf { it.isNotEmpty() }
                val frac = when {
                    fracRaw == null -> 0L
                    fracRaw.length == 1 -> fracRaw.toLong() * 100
                    fracRaw.length == 2 -> fracRaw.toLong() * 10
                    else -> fracRaw.take(3).toLong()
                }
                result.add((min * 60_000 + sec * 1000 + frac + offset).coerceAtLeast(0) to text)
            }
        }
        return result.filter { it.second.isNotBlank() }
    }

    private fun parseYrc(raw: String?): List<Pair<Long, String>> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = mutableListOf<Pair<Long, String>>()
        raw.lineSequence().forEach { line ->
            val match = yrcLineRegex.find(line.trim()) ?: return@forEach
            val time = match.groupValues[1].toLongOrNull() ?: 0
            val content = match.groupValues[3]
            val text = yrcWordRegex.findAll(content).map(::wordText).joinToString("").trim()
            if (text.isNotBlank()) out.add(time to text)
        }
        return out
    }

    private fun parseYrcWords(raw: String?, lineTime: Long): List<LyricWord> {
        if (raw.isNullOrBlank()) return emptyList()
        val line = raw.lineSequence().firstOrNull {
            val m = yrcLineRegex.find(it.trim())
            m != null && (m.groupValues[1].toLongOrNull() ?: -1) == lineTime
        } ?: return emptyList()
        val content = yrcLineRegex.find(line.trim())?.groupValues?.get(3) ?: return emptyList()
        val words = yrcWordRegex.findAll(content).mapNotNull { m ->
            val start = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val dur = m.groupValues[2].toLongOrNull() ?: 0
            val text = wordText(m)
            if (text.isEmpty()) null else LyricWord(start, dur, text)
        }.toList()
        return words
    }

    private fun parseQrc(raw: String?): List<Pair<Long, String>> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = mutableListOf<Pair<Long, String>>()
        raw.lineSequence().forEach { line ->
            val match = qrcLineRegex.find(line.trim()) ?: return@forEach
            val time = match.groupValues[1].toLongOrNull() ?: return@forEach
            val text = qrcWordRegex.findAll(match.groupValues[3])
                .map { it.groupValues[3] }.joinToString("").trim()
            if (text.isNotBlank()) out.add(time to text)
        }
        return out
    }

    private fun parseQrcWords(raw: String?, lineTime: Long): List<LyricWord> {
        if (raw.isNullOrBlank()) return emptyList()
        val line = raw.lineSequence().firstOrNull {
            val m = qrcLineRegex.find(it.trim())
            m != null && (m.groupValues[1].toLongOrNull() ?: -1) == lineTime
        } ?: return emptyList()
        val content = qrcLineRegex.find(line.trim())?.groupValues?.get(3) ?: return emptyList()
        return qrcWordRegex.findAll(content).mapNotNull { m ->
            val start = m.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val dur = m.groupValues[2].toLongOrNull() ?: 0
            val text = m.groupValues[3]
            if (text.isEmpty()) null else LyricWord(start, dur, text)
        }.toList()
    }

    /**
     * 本地歌词库统一入口：LRC / QRC / YRC / TTML / LYS / ASS / SRT 自动识别。
     * extension 为文件扩展名，缺省时按内容猜测。
     */
    fun parseAny(raw: String, extension: String? = null): LyricDoc {
        val text = raw.trim()
        if (text.isBlank()) return LyricDoc()
        val kind = extension?.lowercase().orEmpty().ifBlank {
            when {
                text.startsWith("<tt") || text.contains("<p begin=") -> "ttml"
                text.contains("Dialogue:") -> "ass"
                text.contains("-->") -> "srt"
                text.contains("],[") || text.contains("],") -> "qrc"
                else -> "lrc"
            }
        }
        return when (kind) {
            "ttml" -> TtmlParser.parse(text) ?: LyricDoc()
            "qrc", "lys" -> parse(null, null, null, null, text)
            "yrc" -> parse(null, null, text)
            "ass" -> parseAss(text)
            "srt" -> parseSrt(text)
            else -> {
                val standard = parse(text, null, null)
                if (standard.isEmpty) parse(null, null, null, null, text) else standard
            }
        }
    }

    private fun formatLrcTime(ms: Long): String {
        val total = ms / 1000
        return "%02d:%02d.%02d".format(total / 60, total % 60, (ms % 1000) / 10)
    }

    private fun parseAss(raw: String): LyricDoc {
        val builder = StringBuilder()
        raw.lineSequence().forEach { line ->
            if (!line.startsWith("Dialogue:", ignoreCase = true)) return@forEach
            val fields = line.split(",", limit = 10)
            if (fields.size < 10) return@forEach
            val start = assTime(fields[1]) ?: return@forEach
            val text = fields[9]
                .replace(Regex("""\{[^{}]*\}"""), "")
                .replace("\\N", " ").replace("\\n", " ").trim()
            if (text.isNotBlank()) builder.appendLine("[${formatLrcTime(start)}]$text")
        }
        return parse(builder.toString(), null, null)
    }

    private fun assTime(raw: String): Long? = runCatching {
        val parts = raw.trim().split(":")
        if (parts.size != 3) return null
        ((parts[0].toLong() * 3600) + (parts[1].toLong() * 60) + parts[2].toDouble()) * 1000
    }.getOrNull()?.toLong()

    private fun parseSrt(raw: String): LyricDoc {
        val builder = StringBuilder()
        raw.split(Regex("""\r?\n\r?\n""")).forEach { block ->
            val lines = block.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            val arrow = lines.indexOfFirst { it.contains("-->") }
            if (arrow < 0) return@forEach
            val start = srtTime(lines[arrow].substringBefore("-->").trim()) ?: return@forEach
            val text = lines.drop(arrow + 1).joinToString(" ").trim()
            if (text.isNotBlank()) builder.appendLine("[${formatLrcTime(start)}]$text")
        }
        return parse(builder.toString(), null, null)
    }

    private fun srtTime(raw: String): Long? = runCatching {
        val parts = raw.split(":", ",")
        if (parts.size != 4) return null
        ((parts[0].toLong() * 3600) + (parts[1].toLong() * 60) + parts[2].toLong()) * 1000 + parts[3].toLong()
    }.getOrNull()

    fun findLineIndex(lines: List<LyricLine>, position: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var ans = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].time <= position) {
                ans = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return if (position < lines[0].time) -1 else ans
    }
}