package com.splayer.android

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.SPlayerApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SPlayerApplication).container
        intent?.getStringExtra("api_base")?.takeIf { it.isNotBlank() }?.let { base ->
            container.settings.update { it.copy(apiBaseUrl = base) }
        }
        intent?.takeIf { it.action == Intent.ACTION_VIEW && it.data != null }?.let { incoming ->
            if (incoming.data?.scheme == "splayer") handleDeepLink(container, incoming.data!!)
            else openExternalAudio(container, incoming.data!!)
        }
        setContent { SPlayerApp(container) }
    }

    /** 对齐 SPlayer-Next 的外部文件打开能力：从文件管理器/其他 App 分享音频进来直接播放。 */
    private fun openExternalAudio(container: AppContainer, uri: Uri) {
        val isAudio = intent?.type?.startsWith("audio/") == true ||
            listOf("mp3", "flac", "wav", "aac", "ogg", "m4a", "ape").any {
                (uri.lastPathSegment ?: "").endsWith(it, ignoreCase = true)
            }
        if (!isAudio) return
        runCatching {
            if (intent?.flags?.and(Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0) {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val displayName = runCatching {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "外部音频"
        val song = Song(
            id = uri.toString().hashCode().toLong() and Long.MAX_VALUE,
            name = displayName.substringBeforeLast('.', displayName),
            source = "local",
            localUri = uri.toString()
        )
        container.player.playSong(song)
    }

    /** splayer:// 深链：Tasker / 快捷指令 / 浏览器均可调用，等价于全局快捷键。 */
    private fun handleDeepLink(container: AppContainer, uri: Uri) {
        when (uri.host) {
            "play" -> {
                val query = uri.getQueryParameter("query")
                if (!query.isNullOrBlank()) {
                    lifecycleScope.launch {
                        val song = runCatching { container.api.search(query, 1, 5, 0).songs.firstOrNull() }.getOrNull()
                        song?.let { container.player.playSong(it, listOf(it)) }
                    }
                } else container.player.play()
            }
            "pause" -> container.player.pause()
            "toggle" -> container.player.toggle()
            "next" -> container.player.next()
            "previous", "prev" -> container.player.previous()
            "seek" -> container.player.seekTo(uri.getQueryParameter("ms")?.toLongOrNull() ?: 0L)
            "pitch" -> container.player.setPitchFine(uri.getQueryParameter("value")?.toFloatOrNull() ?: 0f)
            "command" -> {
                val extras = android.os.Bundle().apply {
                    putString("action", uri.getQueryParameter("action") ?: "toggle")
                    uri.getQueryParameter("query")?.let { putString("query", it) }
                }
                sendBroadcast(Intent(com.splayer.android.remote.RemoteCommandReceiver.ACTION).putExtras(extras))
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val container = (application as SPlayerApplication).container
        if (intent.data?.scheme == "splayer") handleDeepLink(container, intent.data!!)
    }

    override fun onResume() {
        super.onResume()
        val container = (application as SPlayerApplication).container
        if (container.settings.settings.value.floatingLyric &&
            android.provider.Settings.canDrawOverlays(this)
        ) {
            com.splayer.android.lyric.FloatingLyricService.start(this)
        }
    }
}