package com.splayer.android.data.listenbrainz

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.splayer.android.data.model.Song
import com.splayer.android.data.prefs.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** ListenBrainz scrobble，等价于 Discord RPC 的“正在播放”状态外发。 */
class ListenBrainzApi(private val settings: SettingsStore) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val token: String get() = settings.settings.value.listenBrainzToken.trim()
    val isLoggedIn: Boolean get() = token.isNotBlank()

    suspend fun updateNowPlaying(song: Song) = submit(song, "playing_now")

    suspend fun scrobble(song: Song, listenedAt: Long = System.currentTimeMillis() / 1000) =
        submit(song, "single", listenedAt)

    private suspend fun submit(song: Song, listenType: String, listenedAt: Long? = null) =
        withContext(Dispatchers.IO) {
            if (!isLoggedIn) return@withContext
            runCatching {
                val metadata = JsonObject().apply {
                    addProperty("artist_name", song.artistText)
                    addProperty("track_name", song.name)
                    addProperty("release_name", song.album.name)
                    val info = JsonObject().apply {
                        if (song.duration > 0) addProperty("duration_ms", song.duration)
                        addProperty("submission_client", "SPlayer Android")
                    }
                    add("additional_info", info)
                }
                val payloadItem = JsonObject().apply {
                    listenedAt?.let { addProperty("listened_at", it) }
                    add("track_metadata", metadata)
                }
                val payload = JsonArray().apply { add(payloadItem) }
                val body = JsonObject().apply {
                    addProperty("listen_type", listenType)
                    add("payload", payload)
                }
                val request = Request.Builder()
                    .url("https://api.listenbrainz.org/1/submit-listens")
                    .header("Authorization", "Token $token")
                    .header("Content-Type", "application/json")
                    .post(body.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("ListenBrainz ${response.code}")
                }
            }
        }
}
