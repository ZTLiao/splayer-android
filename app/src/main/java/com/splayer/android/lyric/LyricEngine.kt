package com.splayer.android.lyric

import android.content.Context
import com.splayer.android.data.api.NeteaseApi
import com.splayer.android.data.api.PlatformApi
import com.splayer.android.data.api.qqMusicLyric
import com.splayer.android.data.local.LocalMusicRepository
import com.splayer.android.data.model.LyricDoc
import com.splayer.android.data.model.LyricLine
import com.splayer.android.data.model.Song
import com.splayer.android.data.model.obj
import com.splayer.android.data.model.strOrNull
import com.splayer.android.data.prefs.SettingsStore
import com.splayer.android.playback.PlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class LyricEngine(
    private val context: Context,
    private val api: NeteaseApi,
    private val settings: SettingsStore,
    private val player: PlayerManager,
    private val localMusic: LocalMusicRepository,
    private val platformApi: PlatformApi? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val cache = object : LinkedHashMap<String, LyricDoc>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LyricDoc>?): Boolean = size > 24
    }

    private val _doc = MutableStateFlow(LyricDoc())
    val doc: StateFlow<LyricDoc> = _doc.asStateFlow()

    private val _currentIndex = MutableStateFlow(-1)
    val currentIndex: StateFlow<Int> = _currentIndex.asStateFlow()

    private val _currentLine = MutableStateFlow<LyricLine?>(null)
    val currentLine: StateFlow<LyricLine?> = _currentLine.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _offsetMs = MutableStateFlow(0L)
    val offsetMs: StateFlow<Long> = _offsetMs.asStateFlow()

    private var currentKey: String = ""

    init {
        scope.launch {
            player.snapshot.map { it.song }
                .distinctUntilChanged { a, b -> a?.source == b?.source && a?.id == b?.id }
                .collectLatest { song ->
                    loadLyric(song)
                }
        }
        scope.launch {
            player.snapshot.collect { snap ->
                val lines = _doc.value.lines
                if (lines.isEmpty()) {
                    if (_currentIndex.value != -1) {
                        _currentIndex.value = -1
                        _currentLine.value = null
                    }
                    return@collect
                }
                val pos = snap.position + _offsetMs.value
                val index = LyricParser.findLineIndex(lines, pos)
                if (index != _currentIndex.value) {
                    _currentIndex.value = index
                    _currentLine.value = lines.getOrNull(index)
                }
            }
        }
    }

    /** 本地歌词库：同名多格式歌词按优先级查找并统一解析。 */
    private fun readLocalLyric(path: String): LyricDoc {
        val file = File(path)
        val dir = file.parentFile ?: return LyricDoc()
        val base = file.nameWithoutExtension
        for (ext in listOf("lrc", "qrc", "yrc", "ttml", "lys", "ass", "srt")) {
            val sidecar = File(dir, "$base.$ext")
            if (!sidecar.exists()) continue
            val doc = runCatching {
                LyricParser.parseAny(sidecar.readText(Charsets.UTF_8), ext)
            }.getOrNull() ?: continue
            if (!doc.isEmpty) return doc
        }
        return LyricDoc()
    }

    private suspend fun loadLyric(song: Song?) {
        if (song == null) {
            _doc.value = LyricDoc()
            _currentIndex.value = -1
            _currentLine.value = null
            currentKey = ""
            return
        }
        val key = "${song.source}:${song.id}"
        if (key == currentKey && _doc.value.lines.isNotEmpty()) return
        currentKey = key
        _doc.value = LyricDoc()
        _currentIndex.value = -1
        _currentLine.value = null
        cache[key]?.let {
            _doc.value = it
            return
        }
        _loading.value = true
        val s = settings.settings.value
        val result = withContext(Dispatchers.IO) {
            when {
                song.isLocal -> {
                    val local = song.localPath?.let(::readLocalLyric) ?: LyricDoc()
                    if (!local.isEmpty) local
                    else if (!s.localOnly && song.source == "download" && api.hasApi()) {
                        runCatching { api.lyric(song.id) }.getOrDefault(LyricDoc())
                    } else LyricDoc()
                }
                song.source == "subsonic" -> LyricDoc()
                song.source == "qqmusic" || song.source == "kugou" -> {
                    val custom = platformApi?.lyric(song.source, song)
                    if (custom != null) {
                        LyricParser.parse(
                            custom.strOrNull("lrc"),
                            custom.strOrNull("trans"),
                            null,
                            custom.strOrNull("roma"),
                            custom.strOrNull("qrc")
                        )
                    } else LyricDoc()
                }
                s.localOnly -> LyricDoc()
                else -> runCatching { api.lyric(song.id) }.getOrDefault(LyricDoc())
            }
        }
        if (key != currentKey) return
        _loading.value = false
        var finalResult = result
        if (finalResult.lines.isEmpty() && (song.source == "qqmusic" || song.source == "kugou") && !s.localOnly) {
            // 第三方音源无逐字歌词时，按歌名匹配网易云版本兜底
            val match = runCatching { api.search(song.name, 1, 5, 0) }.getOrNull()?.songs?.firstOrNull()
            if (match != null) {
                finalResult = runCatching { api.lyric(match.id) }.getOrDefault(finalResult)
            }
        }
        if (finalResult.lines.isEmpty() && !s.localOnly && song.source == "netease" && api.hasApi()) {
            // 对应 SPlayer 的 AMLL TTML 兜底链路
            finalResult = runCatching { api.lyricTtml(song.id) }.getOrNull() ?: finalResult
        }
        if (finalResult.lines.isEmpty() && !s.localOnly && song.source == "netease" && api.hasApi()) {
            // SPlayer-Next 的 QQ 音乐歌词兜底：lrc / qrc / trans 统一交给 LyricParser
            val qq = runCatching { api.qqMusicLyric(song.id, song.name, song.artistText) }.getOrNull()
            if (qq != null) {
                val lrc = qq.obj("lrc")?.strOrNull("lyric")
                val qrc = qq.obj("qrc")?.strOrNull("lyric")
                val trans = qq.obj("trans")?.strOrNull("lyric")
                if (!lrc.isNullOrBlank() || !qrc.isNullOrBlank()) {
                    finalResult = LyricParser.parse(lrc, trans, null, null, qrc)
                }
            }
        }
        if (key != currentKey) return
        if (finalResult.lines.isNotEmpty()) cache[key] = finalResult
        _doc.value = finalResult
    }

    fun seekToLine(line: LyricLine) {
        player.seekTo((line.time - _offsetMs.value).coerceAtLeast(0))
    }

    fun setOffset(offsetMs: Long) {
        _offsetMs.value = offsetMs.coerceIn(-10_000, 10_000)
        val lines = _doc.value.lines
        if (lines.isNotEmpty()) {
            val index = LyricParser.findLineIndex(lines, player.snapshot.value.position + _offsetMs.value)
            _currentIndex.value = index
            _currentLine.value = lines.getOrNull(index)
        }
    }

    fun adjustOffset(delta: Long) = setOffset(_offsetMs.value + delta)

    fun currentLineText(): String {
        val line = _currentLine.value ?: return ""
        return line.text
    }

    fun nextLineText(): String {
        val lines = _doc.value.lines
        val idx = _currentIndex.value
        return lines.getOrNull(idx + 1)?.text.orEmpty()
    }
}