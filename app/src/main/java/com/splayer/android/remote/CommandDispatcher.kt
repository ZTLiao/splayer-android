package com.splayer.android.remote

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.splayer.android.SPlayerApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** HTTP / MCP / Broadcast Intent 共用的播放指令分发器。 */
object CommandDispatcher {

    /** MediaController 必须由主线程访问；网络搜索单独切到 IO。 */
    suspend fun execute(app: SPlayerApplication, json: JsonObject?): JsonObject =
        withContext(Dispatchers.Main.immediate) { executeOnMain(app, json) }

    private suspend fun executeOnMain(app: SPlayerApplication, json: JsonObject?): JsonObject {
        val action = json?.get("action")?.asString?.trim().orEmpty()
        val player = app.container.player
        return when (action) {
            "status" -> {
                val snap = player.snapshot.value
                ok("ok",
                    "title" to (snap.song?.name.orEmpty()),
                    "artist" to (snap.song?.artistText.orEmpty()),
                    "position" to snap.position,
                    "duration" to snap.duration,
                    "playing" to snap.isPlaying
                )
            }
            "play" -> { player.play(); ok("playing") }
            "pause" -> { player.pause(); ok("paused") }
            "toggle" -> { player.toggle(); ok("toggled") }
            "next" -> { player.next(); ok("next") }
            "previous", "prev" -> { player.previous(); ok("previous") }
            "seek" -> {
                val ms = json?.get("position")?.asLong ?: json?.get("ms")?.asLong ?: 0L
                player.seekTo(ms)
                ok("seeked", "position" to ms)
            }
            "index" -> {
                val index = json?.get("index")?.asInt ?: 0
                player.seekToIndex(index)
                ok("index", "index" to index)
            }
            "search" -> {
                val query = json?.get("query")?.asString.orEmpty()
                val songs = if (query.isBlank()) emptyList() else withContext(Dispatchers.IO) {
                    runCatching { app.container.api.search(query, 1, 20, 0).songs }.getOrDefault(emptyList())
                }
                val array = JsonArray()
                songs.forEach { song ->
                    array.add(JsonObject().apply {
                        addProperty("id", song.id)
                        addProperty("title", song.name)
                        addProperty("artist", song.artistText)
                        addProperty("album", song.album.name)
                        addProperty("source", song.source)
                    })
                }
                JsonObject().apply { add("ok", array) }
            }
            "play_query" -> {
                val query = json?.get("query")?.asString.orEmpty()
                val song = if (query.isBlank()) null else withContext(Dispatchers.IO) {
                    runCatching { app.container.api.search(query, 1, 5, 0).songs.firstOrNull() }.getOrNull()
                }
                if (song == null) fail("未找到歌曲：$query")
                else {
                    player.playSong(song, listOf(song))
                    ok("playing", "title" to song.name, "artist" to song.artistText)
                }
            }
            "clear_queue" -> { player.clearQueue(); ok("cleared") }
            "set_pitch" -> {
                val value = json?.get("semitones")?.asFloat ?: 0f
                player.setPitchFine(value)
                ok("pitch", "semitones" to value.toDouble())
            }
            "set_speed" -> {
                val value = json?.get("speed")?.asFloat ?: 1f
                player.setSpeed(value)
                ok("speed", "speed" to value.toDouble())
            }
            "set_eq" -> {
                val gains = json?.getAsJsonArray("gains")
                val raw = if (gains != null && gains.size() == 10) {
                    (0 until 10).joinToString(",") { gains[it].asFloat.toString() }
                } else "0,0,0,0,0,0,0,0,0,0"
                app.container.settings.update { it.copy(eqEnabled = true, eqGains = raw) }
                ok("eq", "gains" to raw)
            }
            else -> fail("未知指令：$action")
        }
    }

    private fun ok(status: String, vararg extra: Pair<String, Any>): JsonObject = JsonObject().apply {
        addProperty("ok", true)
        addProperty("status", status)
        extra.forEach { (k, v) ->
            when (v) {
                is String -> addProperty(k, v)
                is Number -> addProperty(k, v)
                is Boolean -> addProperty(k, v)
                else -> addProperty(k, v.toString())
            }
        }
    }

    private fun fail(message: String): JsonObject = JsonObject().apply {
        addProperty("ok", false)
        addProperty("error", message)
    }
}

private fun JsonObject?.getAsJsonArray(name: String): com.google.gson.JsonArray? =
    this?.get(name)?.takeIf { it.isJsonArray }?.asJsonArray
