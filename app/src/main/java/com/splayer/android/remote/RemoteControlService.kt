package com.splayer.android.remote

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.splayer.android.R
import com.splayer.android.SPlayerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * 局域网遥控服务：HTTP REST + MCP Streamable HTTP + 网页控制台。
 * 纯 Kotlin 实现，不引入第三方 HTTP server，避免额外依赖与体积。
 */
class RemoteControlService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var server: ServerSocket? = null
    private var port: Int = 17890

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        startForeground(NOTIFICATION_ID, notification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as SPlayerApplication
        val newPort = app.container.settings.settings.value.remotePort.coerceIn(1024, 65535)
        if (port != newPort || server == null) {
            stopServer()
            port = newPort
            startServer()
        }
        return START_STICKY
    }

    private fun startServer() {
        scope.launch {
            runCatching {
                val socket = ServerSocket()
                socket.reuseAddress = true
                socket.bind(InetSocketAddress("0.0.0.0", port))
                server = socket
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handle(client) }
                }
            }.onFailure {
                android.util.Log.w("RemoteControl", "启动失败: ${it.message}")
            }
        }
    }

    private fun stopServer() {
        runCatching { server?.close() }
        server = null
    }

    private fun authorized(path: String, auth: String?): Boolean {
        val app = application as SPlayerApplication
        val token = app.container.settings.settings.value.remoteToken.trim()
        if (token.isBlank()) return true
        val queryToken = path.substringAfter('?', "").split("&")
            .firstOrNull { it.startsWith("token=") }?.removePrefix("token=")
        return auth == "Bearer $token" || queryToken == token
    }

    private suspend fun handle(client: java.net.Socket) {
        val app = application as SPlayerApplication
        try {
            client.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase(Locale.ROOT)
            val rawPath = parts[1]
            val path = rawPath.substringBefore('?')
            var contentLength = 0
            var auth: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Content-Length:", true)) {
                    contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                }
                if (line.startsWith("Authorization:", true)) {
                    auth = line.substringAfter(':').trim()
                }
            }
            val body = if (contentLength > 0) {
                val chars = CharArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val n = reader.read(chars, read, contentLength - read)
                    if (n < 0) break
                    read += n
                }
                String(chars, 0, read)
            } else ""

            if (!authorized(rawPath, auth)) {
                respond(client, 401, "application/json; charset=utf-8", "{\"error\":\"unauthorized\"}")
                return
            }

            if (method == "OPTIONS") {
                respond(client, 204, "text/plain", "")
                return
            }

            when {
                path == "/" -> respond(client, 200, "text/html; charset=utf-8", CONTROL_PAGE)
                path == "/status" -> respondJson(client, status(app))
                path == "/queue" -> respondJson(client, queue(app))
                path == "/lyric" -> respondJson(client, lyric(app))
                path == "/command" && method == "POST" -> {
                    val json = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
                    respondJson(client, CommandDispatcher.execute(app, json))
                }
                path == "/mcp" && method == "POST" -> {
                    val json = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
                    respondJson(client, McpBridge.handle(app, json))
                }
                else -> respondJson(client, JsonObject().apply { addProperty("error", "not_found"); addProperty("path", path) }, 404)
            }
        } catch (e: Exception) {
            runCatching { respondJson(client, JsonObject().apply { addProperty("error", e.message ?: "internal") }, 500) }
        } finally {
            runCatching { client.close() }
        }
    }

    private fun status(app: SPlayerApplication): JsonObject {
        val snap = app.container.player.snapshot.value
        return JsonObject().apply {
            addProperty("playing", snap.isPlaying)
            addProperty("title", snap.song?.name.orEmpty())
            addProperty("artist", snap.song?.artistText.orEmpty())
            addProperty("album", snap.song?.album?.name.orEmpty())
            addProperty("position", snap.position)
            addProperty("duration", snap.duration)
            addProperty("index", snap.currentIndex)
            addProperty("pitch", app.container.player.pitch.value.toDouble())
            addProperty("speed", app.container.player.speed.value.toDouble())
            addProperty("error", snap.error ?: "")
        }
    }

    private fun queue(app: SPlayerApplication): JsonObject {
        val songs = JsonArray()
        app.container.player.queue.value.forEachIndexed { index, song ->
            songs.add(JsonObject().apply {
                addProperty("index", index)
                addProperty("id", song.id)
                addProperty("title", song.name)
                addProperty("artist", song.artistText)
                addProperty("source", song.source)
            })
        }
        return JsonObject().apply { add("queue", songs) }
    }

    private fun lyric(app: SPlayerApplication): JsonObject = JsonObject().apply {
        addProperty("current", app.container.lyrics.currentLine.value?.text.orEmpty())
        addProperty("translation", app.container.lyrics.currentLine.value?.translation.orEmpty())
        addProperty("next", app.container.lyrics.nextLineText())
    }

    private fun respondJson(client: java.net.Socket, json: JsonObject, code: Int = 200) =
        respond(client, code, "application/json; charset=utf-8", json.toString())

    private fun respond(client: java.net.Socket, code: Int, contentType: String, body: String) {
        if (client.isClosed) return
        val data = body.toByteArray(StandardCharsets.UTF_8)
        val reason = if (code == 200) "OK" else if (code == 401) "Unauthorized" else if (code == 404) "Not Found" else "Error"
        val header = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${data.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Headers: Content-Type, Authorization\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Connection: close\r\n\r\n")
        }
        client.getOutputStream().apply {
            write(header.toByteArray(StandardCharsets.UTF_8))
            write(data)
            flush()
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "局域网遥控", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun notification(): android.app.Notification {
        val intent = Intent(this, Class.forName("com.splayer.android.MainActivity"))
        val pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_note)
            .setContentTitle("SPlayer 局域网遥控已开启")
            .setContentText("HTTP / MCP 控制服务运行中")
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        stopServer()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "splayer_remote"
        private const val NOTIFICATION_ID = 2049

        fun sync(context: Context) {
            val enabled = runCatching {
                (context.applicationContext as SPlayerApplication).container.settings.settings.value.remoteEnabled
            }.getOrDefault(false)
            val intent = Intent(context, RemoteControlService::class.java)
            if (enabled) {
                androidx.core.content.ContextCompat.startForegroundService(context, intent)
            } else {
                context.stopService(intent)
            }
        }
    }
}

private val CONTROL_PAGE = """
<!doctype html><html lang="zh"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>SPlayer Remote</title>
<style>body{font-family:system-ui;background:#12121a;color:#eee;max-width:520px;margin:40px auto;padding:20px}
button{background:#6c5ce7;color:#fff;border:0;border-radius:10px;padding:12px 18px;margin:4px;font-size:16px}
input{width:100%;padding:12px;border-radius:10px;border:1px solid #444;background:#1e1e2a;color:#fff;box-sizing:border-box}
pre{background:#1e1e2a;padding:16px;border-radius:10px;overflow:auto} h1{font-size:22px}</style></head>
<body><h1>SPlayer 遥控</h1><div id="status">加载中…</div>
<p><button onclick="cmd('toggle')">播放/暂停</button><button onclick="cmd('next')">下一首</button><button onclick="cmd('previous')">上一首</button></p>
<input id="q" placeholder="搜索歌曲"><button onclick="searchAndPlay()">搜索并播放</button>
<pre id="lyric"></pre>
<script>
async function refresh(){const s=await (await fetch('/status')).json();document.getElementById('status').innerText=(s.playing?'▶ ':'⏸ ')+s.title+' — '+s.artist+'  '+Math.floor(s.position/1000)+'/'+Math.floor(s.duration/1000)+'s';const l=await (await fetch('/lyric')).json();document.getElementById('lyric').innerText=l.current+'\n'+(l.next||'');}
async function cmd(action){await fetch('/command',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({action})});setTimeout(refresh,200);}
async function searchAndPlay(){const q=document.getElementById('q').value;await fetch('/command',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({action:'play_query',query:q})});setTimeout(refresh,600);}
setInterval(refresh,2000);refresh();
</script></body></html>
""".trimIndent()
