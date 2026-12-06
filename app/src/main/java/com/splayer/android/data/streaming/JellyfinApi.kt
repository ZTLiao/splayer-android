package com.splayer.android.data.streaming

import com.google.gson.JsonObject
import com.splayer.android.data.model.Album
import com.splayer.android.data.model.AlbumRef
import com.splayer.android.data.model.Artist
import com.splayer.android.data.model.ArtistRef
import com.splayer.android.data.model.Playlist
import com.splayer.android.data.model.SearchResult
import com.splayer.android.data.model.Song
import com.splayer.android.data.model.StreamingServer
import com.splayer.android.data.model.arr
import com.splayer.android.data.model.int
import com.splayer.android.data.model.long
import com.splayer.android.data.model.obj
import com.splayer.android.data.model.objList
import com.splayer.android.data.model.parseJson
import com.splayer.android.data.model.str
import com.splayer.android.data.model.strOrNull
import com.splayer.android.data.prefs.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

data class StreamingPing(
    val ok: Boolean,
    val name: String = "",
    val version: String = "",
    val error: String? = null
)

/** Jellyfin / Emby 同源协议客户端，对齐 SPlayer-Next 的 streaming 服务。 */
class JellyfinApi(private val settings: SettingsStore) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    val servers: List<StreamingServer> get() = settings.settings.value.streamingServers

    fun server(id: String?): StreamingServer? =
        servers.firstOrNull { it.id == id } ?: servers.firstOrNull()

    fun addServer(server: StreamingServer) {
        settings.update { s ->
            s.copy(
                streamingServers = s.streamingServers.filterNot { it.id == server.id } + server,
                lastStreamingId = server.id
            )
        }
    }

    fun removeServer(id: String) {
        settings.update { s ->
            s.copy(
                streamingServers = s.streamingServers.filterNot { it.id == id },
                lastStreamingId = if (s.lastStreamingId == id) "" else s.lastStreamingId
            )
        }
    }

    private fun baseUrl(server: StreamingServer): String =
        server.url.trim().trimEnd('/').takeIf { it.startsWith("http") }
            ?: throw IllegalArgumentException("服务器地址必须以 http:// 或 https:// 开头")

    private fun authHeader(server: StreamingServer, withToken: Boolean = true): String {
        val parts = mutableListOf(
            "Client=\"SPlayer\"",
            "Device=\"SPlayer Android\"",
            "DeviceId=\"splayer-android-${server.id}\"",
            "Version=\"1.0.0\""
        )
        if (withToken && server.accessToken.isNotBlank()) parts += "Token=\"${server.accessToken}\""
        return "MediaBrowser ${parts.joinToString(", ")}"
    }

    private fun authHeaderName(server: StreamingServer): String =
        if (server.type == "emby") "X-Emby-Authorization" else "Authorization"

    private fun execute(
        server: StreamingServer,
        path: String,
        query: Map<String, String> = emptyMap(),
        postBody: String? = null,
        withToken: Boolean = true
    ): JsonObject? {
        val builder = (baseUrl(server) + "/" + path.trimStart('/')).toHttpUrlOrNull()
            ?: throw IllegalArgumentException("服务器地址格式不正确")
        val url = builder.newBuilder().apply {
            query.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        val request = Request.Builder().url(url)
            .header(authHeaderName(server), authHeader(server, withToken))
            .header("Accept", "application/json")
        if (postBody != null) request.post(postBody.toRequestBody(jsonType))
        client.newCall(request.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("$path: HTTP ${response.code}")
            }
            val text = response.body?.string().orEmpty()
            if (text.isBlank()) return null
            return runCatching { parseJson(text) }.getOrElse { JsonObject() }
        }
    }

    suspend fun ping(server: StreamingServer): StreamingPing = withContext(Dispatchers.IO) {
        runCatching {
            val info = execute(server, "/System/Info/Public", withToken = false)
                ?: return@withContext StreamingPing(false, error = "空响应")
            StreamingPing(
                ok = true,
                name = info.str("ServerName").ifBlank { info.str("ProductName") },
                version = info.str("Version")
            )
        }.getOrElse { StreamingPing(false, error = it.message ?: "连接失败") }
    }

    suspend fun authenticate(server: StreamingServer): StreamingServer = withContext(Dispatchers.IO) {
        val body = com.google.gson.JsonObject().apply {
            addProperty("Username", server.username)
            addProperty("Pw", server.password)
        }.toString()
        val result = execute(server, "/Users/AuthenticateByName", postBody = body, withToken = false)
            ?: throw IllegalStateException("登录响应为空")
        val token = result.strOrNull("AccessToken").takeIf { !it.isNullOrBlank() }
            ?: throw IllegalStateException("登录失败：未返回 AccessToken")
        val userId = result.obj("User")?.str("Id").orEmpty()
        val connected = server.copy(accessToken = token, userId = userId, connected = true)
        addServer(connected)
        connected
    }

    suspend fun connect(serverId: String?): StreamingServer? {
        val current = server(serverId) ?: return null
        val probe = ping(current)
        if (!probe.ok) throw IllegalStateException(probe.error ?: "无法连接服务器")
        return if (current.accessToken.isNotBlank() && current.userId.isNotBlank()) {
            addServer(current.copy(connected = true, lastUsed = System.currentTimeMillis()))
            current.copy(connected = true)
        } else {
            authenticate(current)
        }
    }

    private suspend fun items(
        serverId: String?,
        extra: Map<String, String>,
        limit: Int = 60
    ): List<JsonObject> = withContext(Dispatchers.IO) {
        val server = server(serverId) ?: return@withContext emptyList()
        val query = linkedMapOf(
            "UserId" to server.userId,
            "Format" to "json",
            "Recursive" to "true",
            "StartIndex" to "0",
            "Limit" to limit.toString(),
            "Fields" to "MediaSources,UserData,ImageTags,AlbumPrimaryImageTag,DateCreated"
        ).apply { putAll(extra) }
        val root = execute(server, "/Items", query) ?: return@withContext emptyList()
        root.objList("Items")
    }

    private fun song(server: StreamingServer, item: JsonObject): Song? {
        val id = item.str("Id").takeIf { it.isNotBlank() } ?: return null
        val artists = item.objList("ArtistItems").mapNotNull { artist ->
            val name = artist.str("Name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ArtistRef(id = artist.str("Id").hashCode().toLong() and Long.MAX_VALUE, name = name)
        }.ifEmpty {
            item.arr("Artists")?.mapNotNull { runCatching { it.asString }.getOrNull() }
                ?.filter { it.isNotBlank() }
                ?.map { ArtistRef(it.hashCode().toLong() and Long.MAX_VALUE, it) } ?: emptyList()
        }
        val imageTag = item.obj("ImageTags")?.str("Primary").orEmpty()
        val albumId = item.str("AlbumId")
        return Song(
            id = id.hashCode().toLong() and Long.MAX_VALUE,
            name = item.str("Name"),
            artists = artists,
            album = AlbumRef(albumId.hashCode().toLong() and Long.MAX_VALUE, item.str("Album")),
            duration = item.long("RunTimeTicks") / 10_000L,
            coverUrl = coverUrl(server, id, imageTag.ifBlank { item.str("AlbumPrimaryImageTag") }),
            source = server.type,
            streamUrl = streamUrl(server, id),
            platformId = id
        )
    }

    fun streamUrl(server: StreamingServer, itemId: String): String {
        val params = mutableListOf("UserId=${server.userId}")
        if (server.accessToken.isNotBlank()) params += "api_key=${server.accessToken}"
        return "${baseUrl(server)}/Audio/$itemId/stream?${params.joinToString("&")}"
    }

    fun coverUrl(server: StreamingServer, itemId: String, imageTag: String? = null): String {
        val params = mutableListOf("maxWidth=400", "maxHeight=400")
        if (!imageTag.isNullOrBlank()) params += "tag=$imageTag"
        if (server.accessToken.isNotBlank()) params += "api_key=${server.accessToken}"
        return "${baseUrl(server)}/Items/$itemId/Images/Primary?${params.joinToString("&")}"
    }

    suspend fun recentSongs(serverId: String? = null, limit: Int = 60): List<Song> {
        val server = server(serverId) ?: return emptyList()
        return items(serverId, mapOf(
            "IncludeItemTypes" to "Audio",
            "SortBy" to "DateCreated",
            "SortOrder" to "Descending"
        ), limit).mapNotNull { song(server, it) }
    }

    suspend fun search(serverId: String? = null, keyword: String, limit: Int = 40): SearchResult {
        val server = server(serverId) ?: return SearchResult()
        val found = items(serverId, mapOf(
            "IncludeItemTypes" to "Audio",
            "SearchTerm" to keyword,
            "SortBy" to "Name",
            "SortOrder" to "Ascending"
        ), limit).mapNotNull { song(server, it) }
        return SearchResult(songs = found)
    }

    suspend fun albums(serverId: String? = null, limit: Int = 60): List<Album> {
        val server = server(serverId) ?: return emptyList()
        return items(serverId, mapOf(
            "IncludeItemTypes" to "Album",
            "SortBy" to "DateCreated",
            "SortOrder" to "Descending"
        ), limit).mapNotNull { item ->
            val id = item.str("Id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val tag = item.obj("ImageTags")?.str("Primary").orEmpty()
            Album(
                id = id.hashCode().toLong() and Long.MAX_VALUE,
                name = item.str("Name"),
                artist = ArtistRef(name = item.str("AlbumArtist")),
                coverUrl = coverUrl(server, id, tag),
                publishTime = item.int("ProductionYear").toLong(),
                streamingId = id
            )
        }
    }

    suspend fun artists(serverId: String? = null, limit: Int = 60): List<Artist> {
        val server = server(serverId) ?: return emptyList()
        return items(serverId, mapOf(
            "IncludeItemTypes" to "MusicArtist",
            "SortBy" to "Name",
            "SortOrder" to "Ascending"
        ), limit).mapNotNull { item ->
            val id = item.str("Id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val tag = item.obj("ImageTags")?.str("Primary").orEmpty()
            Artist(
                id = id.hashCode().toLong() and Long.MAX_VALUE,
                name = item.str("Name"),
                coverUrl = coverUrl(server, id, tag),
                streamingId = id
            )
        }
    }

    suspend fun playlists(serverId: String? = null, limit: Int = 60): List<Playlist> {
        val server = server(serverId) ?: return emptyList()
        return items(serverId, mapOf(
            "IncludeItemTypes" to "Playlist",
            "SortBy" to "DateCreated",
            "SortOrder" to "Descending"
        ), limit).mapNotNull { item ->
            val id = item.str("Id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val tag = item.obj("ImageTags")?.str("Primary").orEmpty()
            Playlist(
                id = id.hashCode().toLong() and Long.MAX_VALUE,
                name = item.str("Name"),
                coverUrl = coverUrl(server, id, tag),
                trackCount = item.int("ChildCount"),
                streamingId = id
            )
        }
    }

    suspend fun playlistSongs(serverId: String?, playlistId: String, limit: Int = 200): List<Song> {
        val server = server(serverId) ?: return emptyList()
        val root = withContext(Dispatchers.IO) {
            execute(server, "/Playlists/$playlistId/Items", mapOf(
                "UserId" to server.userId,
                "StartIndex" to "0",
                "Limit" to limit.toString(),
                "Fields" to "MediaSources,UserData,ImageTags"
            ))
        } ?: return emptyList()
        return root.objList("Items").mapNotNull { song(server, it) }
    }

    suspend fun favorite(serverId: String?, itemId: String, favorite: Boolean): Boolean {
        val server = server(serverId) ?: return false
        return runCatching {
            withContext(Dispatchers.IO) {
                val request = Request.Builder()
                    .url("${baseUrl(server)}/Users/${server.userId}/FavoriteItems/$itemId")
                    .header(authHeaderName(server), authHeader(server))
                    .method(if (favorite) "POST" else "DELETE", null)
                    .build()
                client.newCall(request).execute().use { it.isSuccessful }
            }
        }.getOrDefault(false)
    }
}
