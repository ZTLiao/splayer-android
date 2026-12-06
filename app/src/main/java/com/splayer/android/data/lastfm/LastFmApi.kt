package com.splayer.android.data.lastfm

import com.google.gson.JsonObject
import com.splayer.android.data.model.LastFmSession
import com.splayer.android.data.model.Song
import com.splayer.android.data.model.firstString
import com.splayer.android.data.model.int
import com.splayer.android.data.model.obj
import com.splayer.android.data.model.parseJson
import com.splayer.android.data.model.str
import com.splayer.android.data.model.strOrNull
import com.splayer.android.data.prefs.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class LastFmApi(private val settingsStore: SettingsStore) {
    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    private val endpoint = "https://ws.audioscrobbler.com/2.0/"

    val session: LastFmSession get() = settingsStore.settings.value.lastFm

    fun apiKey(): String = session.apiKey.ifBlank { DEFAULT_API_KEY }
    fun apiSecret(): String = session.apiSecret.ifBlank { DEFAULT_API_SECRET }

    val isLoggedIn: Boolean get() = session.sessionKey.isNotBlank()

    suspend fun getToken(): String = withContext(Dispatchers.IO) {
        val json = call(mapOf("method" to "auth.getToken", "api_key" to apiKey()), signed = false)
        json.str("token")
    }

    fun authUrl(token: String): String =
        "https://www.last.fm/api/auth/?api_key=${encode(apiKey())}&token=${encode(token)}"

    suspend fun completeAuth(token: String): LastFmSession = withContext(Dispatchers.IO) {
        val json = call(mapOf(
            "method" to "auth.getSession", "api_key" to apiKey(), "token" to token
        ), signed = true, secret = apiSecret())
        val s = json.obj("session")
        val next = session.copy(
            sessionKey = s?.str("key").orEmpty(),
            username = s?.str("name").orEmpty(),
            apiKey = apiKey(),
            apiSecret = apiSecret()
        )
        settingsStore.update { it.copy(lastFm = next, scrobbleEnabled = true) }
        next
    }

    fun logout() {
        settingsStore.update { it.copy(lastFm = LastFmSession(apiKey = it.lastFm.apiKey, apiSecret = it.lastFm.apiSecret), scrobbleEnabled = false) }
    }

    suspend fun updateNowPlaying(song: Song) = withContext(Dispatchers.IO) {
        if (!isLoggedIn) return@withContext
        runCatching {
            call(mapOf(
                "method" to "track.updateNowPlaying",
                "artist" to song.artistText,
                "track" to song.name,
                "album" to song.album.name,
                "duration" to (song.duration / 1000).toString(),
                "api_key" to apiKey(),
                "sk" to session.sessionKey
            ))
        }
    }

    suspend fun scrobble(song: Song, timestamp: Long = System.currentTimeMillis() / 1000) = withContext(Dispatchers.IO) {
        if (!isLoggedIn) return@withContext
        runCatching {
            call(mapOf(
                "method" to "track.scrobble",
                "artist" to song.artistText,
                "track" to song.name,
                "album" to song.album.name,
                "timestamp" to timestamp.toString(),
                "api_key" to apiKey(),
                "sk" to session.sessionKey
            ))
        }
    }

    suspend fun love(song: Song, love: Boolean) = withContext(Dispatchers.IO) {
        if (!isLoggedIn) return@withContext
        runCatching {
            call(mapOf(
                "method" to if (love) "track.love" else "track.unlove",
                "artist" to song.artistText,
                "track" to song.name,
                "api_key" to apiKey(),
                "sk" to session.sessionKey
            ))
        }
    }

    private fun call(params: Map<String, String>, signed: Boolean = true, secret: String = apiSecret()): JsonObject {
        val all = params.toMutableMap()
        if (signed) {
            all["api_sig"] = signature(all, secret)
        }
        all["format"] = "json"
        val form = FormBody.Builder()
        all.forEach { (k, v) -> form.add(k, v) }
        val request = Request.Builder().url(endpoint).post(form.build()).build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val json = runCatching { parseJson(text) }.getOrElse {
                throw IllegalStateException("Last.fm 返回格式异常")
            }
            val error = json.int("error")
            if (error != 0) throw IllegalStateException(json.firstString("message").ifBlank { "Last.fm 请求失败 ($error)" })
            return json
        }
    }

    private fun signature(params: Map<String, String>, secret: String): String {
        val raw = params.toSortedMap().entries.joinToString("") { (k, v) -> k + v } + secret
        val bytes = MessageDigest.getInstance("MD5").digest(raw.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun encode(v: String): String = URLEncoder.encode(v, "UTF-8")

    companion object {
        const val DEFAULT_API_KEY = ""
        const val DEFAULT_API_SECRET = ""
    }
}