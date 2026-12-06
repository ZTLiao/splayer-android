package com.splayer.android.playback

import android.content.Context
import android.os.Environment
import com.splayer.android.data.api.NeteaseApi
import com.splayer.android.data.local.PlaylistStore
import com.splayer.android.data.model.DownloadState
import com.splayer.android.data.model.DownloadTask
import com.splayer.android.data.model.Quality
import com.splayer.android.data.model.Song
import com.splayer.android.data.prefs.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

class DownloadManager(
    private val context: Context,
    private val api: NeteaseApi,
    private val settings: SettingsStore,
    private val playlists: PlaylistStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .dns(com.splayer.android.util.DohDns.shared)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    fun download(song: Song, quality: Quality = settings.settings.value.downloadQuality) {
        if (_tasks.value.any { it.song.id == song.id && it.song.source == song.source && it.state in listOf(DownloadState.QUEUED, DownloadState.DOWNLOADING) }) return
        val task = DownloadTask(
            id = "${song.source}_${song.id}_${System.currentTimeMillis()}",
            song = song, quality = quality, state = DownloadState.QUEUED
        )
        _tasks.value = _tasks.value + task
        scope.launch { runDownload(task) }
    }

    fun cancel(taskId: String) {
        _tasks.value = _tasks.value.map {
            if (it.id == taskId && it.state in listOf(DownloadState.QUEUED, DownloadState.DOWNLOADING)) it.copy(state = DownloadState.CANCELLED)
            else it
        }
    }

    fun clearFinished() {
        _tasks.value = _tasks.value.filterNot { it.state == DownloadState.DONE || it.state == DownloadState.FAILED || it.state == DownloadState.CANCELLED }
    }

    private fun update(id: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.value = _tasks.value.map { if (it.id == id) transform(it) else it }
    }

    private suspend fun runDownload(task: DownloadTask) {
        try {
            val url = when {
                task.song.isLocal && task.song.localPath != null -> {
                    val path = task.song.localPath
                    File(path).absolutePath
                }
                task.song.isSubsonic -> task.song.streamUrl
                    ?: return fail(task, "无法获取流媒体地址")
                else -> api.songDownloadUrl(task.song.id, task.quality)
                    ?: api.songUrl(task.song.id, task.quality)
                    ?: return fail(task, "该歌曲暂无版权或无法获取下载地址")
            }
            if (task.song.isLocal) {
                update(task.id) { it.copy(state = DownloadState.DONE, progress = 100, path = url) }
                playlists.addDownload(task.song)
                return
            }
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir, "SPlayer")
            if (!dir.exists()) dir.mkdirs()
            val ext = extensionOf(url, task.quality)
            val baseName = sanitize("${task.song.artistText} - ${task.song.name}")
            var file = File(dir, "$baseName.$ext")
            var counter = 1
            while (file.exists()) file = File(dir, "$baseName (${counter++}).$ext")
            update(task.id) { it.copy(state = DownloadState.DOWNLOADING, progress = 0) }

            val request = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return fail(task, "下载失败 (${response.code})")
                val body = response.body ?: return fail(task, "下载内容为空")
                val total = body.contentLength()
                file.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var read: Long = 0
                        var lastUpdate = 0L
                        while (true) {
                            if (_tasks.value.firstOrNull { it.id == task.id }?.state == DownloadState.CANCELLED) {
                                file.delete()
                                return
                            }
                            val count = input.read(buffer)
                            if (count < 0) break
                            out.write(buffer, 0, count)
                            read += count
                            val now = System.currentTimeMillis()
                            if (now - lastUpdate > 200) {
                                lastUpdate = now
                                val p = if (total > 0) ((read * 100) / total).toInt() else 0
                                update(task.id) { it.copy(progress = p.coerceIn(0, 99)) }
                            }
                        }
                    }
                }
            }
            val downloaded = task.song.copy(
                source = "download",
                localPath = file.absolutePath,
                localUri = file.toURI().toString(),
                streamUrl = file.toURI().toString(),
                quality = task.quality.apiValue,
                fileSize = file.length()
            )
            update(task.id) { it.copy(state = DownloadState.DONE, progress = 100, path = file.absolutePath) }
            playlists.addDownload(downloaded)
        } catch (e: Exception) {
            fail(task, e.message ?: "下载失败")
        }
    }

    private fun fail(task: DownloadTask, message: String) {
        update(task.id) { it.copy(state = DownloadState.FAILED, error = message) }
    }

    private fun extensionOf(url: String, quality: Quality): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".flac") -> "flac"
            path.endsWith(".m4a") -> "m4a"
            path.endsWith(".mp3") -> "mp3"
            path.endsWith(".ogg") -> "ogg"
            path.endsWith(".wav") -> "wav"
            quality.ordinal >= Quality.LOSSLESS.ordinal -> "flac"
            else -> "mp3"
        }
    }

    private fun sanitize(name: String): String = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80)
}