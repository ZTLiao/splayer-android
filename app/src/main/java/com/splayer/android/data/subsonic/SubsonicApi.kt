package com.splayer.android.data.subsonic

import com.google.gson.JsonObject
import com.splayer.android.data.model.Album
import com.splayer.android.data.model.AlbumRef
import com.splayer.android.data.model.Artist
import com.splayer.android.data.model.ArtistRef
import com.splayer.android.data.model.Playlist
import com.splayer.android.data.model.Song
import com.splayer.android.data.model.SubsonicServer
import com.splayer.android.data.model.arr
import com.splayer.android.data.model.bool
import com.splayer.android.data.model.firstLong
import com.splayer.android.data.model.firstString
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
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class SubsonicApi(private val settingsStore: SettingsStore) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val servers: List<SubsonicServer> get() = settingsStore.settings.value.subsonicServers

    fun server(id: String?): SubsonicServer? =
        servers.firstOrNull { it.id == id } ?: servers.firstOrNull()

    fun addServer(server: SubsonicServer) {
        settingsStore.update { s ->
            val list = s.subsonicServers.filterNot { it.id == server.id } + server
            s.copy(subsonicServers = list, lastSubsonicId = server.id)
        }
    }

    fun removeServer(id: String) {
        settingsStore.update { s ->
            s.copy(subsonicServers = s.subsonicServers.filterNot { it.id == id },
                lastSubsonicId = if (s.lastSubsonicId == id) "" else s.lastSubsonicId)
        }
    }

    private fun authParams(server: SubsonicServer): Map<String, String> {
        val salt = (System.currentTimeMillis() % 1_000_000).toString()
        val token = md5(server.password + salt)
        return mapOf(
            "u" to server.username,
            "t" to token,
            "s" to salt,
            "v" to "1.16.1",
            "c" to "SPlayer",
            "f" to "json"
        )
    }

    private fun buildUrl(server: SubsonicServer, endpoint: String, params: Map<String, String> = emptyMap()): HttpUrl {
        val base = server.url.trim().trimEnd('/').let { if (it.endsWith("/rest")) it else "$it/rest" }
        val parsed = base.toHttpUrlOrNull() ?: throw IllegalArgumentException("服务器地址格式不正确")
        val builder = parsed.newBuilder().addPathSegments("$endpoint.view")
        authParams(server).forEach { (k, v) -> builder.addQueryParameter(k, v) }
        params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build()
    }

    fun streamUrl(serverId: String?, songId: String, maxBitRate: Int = 320): String {
        val server = server(serverId) ?: return ""
        return buildUrl(server, "stream", mapOf("id" to songId, "maxBitRate" to maxBitRate.toString())).toString()
    }

    fun coverUrl(serverId: String?, coverArtId: String?): String? {
        if (coverArtId.isNullOrBlank()) return null
        val server = server(serverId) ?: return null
        return buildUrl(server, "getCoverArt", mapOf("id" to coverArtId, "size" to "600")).toString()
    }

    suspend fun ping(server: SubsonicServer): Boolean = withContext(Dispatchers.IO) {
        runCatching { call(server, "ping") }.isSuccess
    }

    private fun call(server: SubsonicServer, endpoint: String, params: Map<String, String> = emptyMap()): JsonObject {
        val request = Request.Builder().url(buildUrl(server, endpoint, params)).build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("Subsonic 请求失败 (${response.code})")
            val root = parseJson(text).obj("subsonic-response")
                ?: throw IllegalStateException("Subsonic 返回格式异常")
            if (root.str("status") != "ok") {
                throw IllegalStateException(root.obj("error")?.str("message") ?: "Subsonic 请求失败")
            }
            return root
        }
    }

    suspend fun albumList(serverId: String?, type: String = "newest", size: Int = 50): List<Album> = withContext(Dispatchers.IO) {
        val server = server(serverId) ?: return@withContext emptyList()
        val root = call(server, "getAlbumList2", mapOf("type" to type, "size" to size.toString()))
        root.obj("albumList2")?.objList("album").orEmpty().mapNotNull {
            parseAlbum(server, it)
        }
    }

    suspend fun album(serverId: String?, id: String): Pair<Album?, List<Song>> = withContext(Dispatchers.IO) {
        val server = server(serverId) ?: return@withContext null to emptyList()
        val root = call(server, "getAlbum", mapOf("id" to id))
        val albumObj = root.obj("album") ?: return@withContext null to emptyList()
        val songs = albumObj.objList("song").mapNotNull { parseSong(server, it) }
        parseAlbum(server, albumObj) to songs
    }

    suspend fun artists(serverId: String?): List<Artist> = withContext(Dispatchers.IO) {
        val server = server(serverId) ?: return@withContext emptyList()
        val root = call(server, "getArtists")
        root.obj("artists")?.objList("index").orEmpty().flatMap { index ->
            index.objList("artist").map { a ->
                Artist(
                    id = a.str("id").hashCode().toLong(),
                    name = a.str("name"),
                    coverUrl = coverUrl(server.id, a.strOrNull("coverArt")),
                    albumSize = a.int("albumCount")
                )
            }
        }.orEmpty()
    }

    suspend fun artistAlbums(serverId: String?, artistId: String): List<Album> = withContext(Dispatchers.IO) {
        val server = server(serverId) ?: return@withContext emptyList()
        val root = call(server, "getArtist", mapOf("id" to artistId))
        root.obj("artist")?.objList("album").orEmpty().mapNotNull { parseAlbum(server, it) }
    }

    suspend fun playlists(serverId: String?): List<Playlist> = withContext(Dispatchers.IO) {
        val server = server(serverId) ?: return@withContext emptyList()
        val root = call(server, "getPlaylists")
        root.obj("playlists")?.objList("playlist").orEmpty().map {
            Playlist(
                id = it.str("id").hashCode().toLong(),
                name = it.str("name"),
                coverUrl = coverUrl(server.id, it.strOrNull("coverArt")),
                creatorName = it.str("owner"),
                trackCount = it.int("songCount"),
                description = it.strOrNull("comment"),
                subsonicId = it.str("id")
            )
        }
    }

    suspend fun playlistSongs(serverId: String?, playlistId: String): Pair<Playlist?, List<Song>> = withContext(Dispatchers.IO) {
        val server = server(serverId) ?: return@withContext null to emptyList()
        val root = call(server, "getPlaylist", mapOf("id" to playlistId))
        val pl = root.obj("playlist") ?: return@withContext null to emptyList()
        val playlist = Playlist(
            id = pl.str("id").hashCode().toLong(),
            name = pl.str("name"),
            coverUrl = coverUrl(server.id, pl.strOrNull("coverArt")),
            creatorName = pl.str("owner"),
            trackCount = pl.int("songCount"),
            subsonicId = pl.str("id")
        )
        playlist to pl.objList("entry").mapNotNull { parseSong(server, it) }
    }

    suspend fun search(serverId: String?, query: String): List<Song> = withContext(Dispatchers.IO) {
        val server = server(serverId) ?: return@withContext emptyList()
        val root = call(server, "search3", mapOf(
            "query" to query, "songCount" to "50", "albumCount" to "0", "artistCount" to "0"
        ))
        root.obj("searchResult3")?.objList("song").orEmpty().mapNotNull { parseSong(server, it) }
    }

    suspend fun scrobble(serverId: String?, songId: String, submission: Boolean = true) {
        withContext(Dispatchers.IO) {
            val server = server(serverId) ?: return@withContext
            runCatching {
                call(server, "scrobble", mapOf("id" to songId, "submission" to submission.toString()))
            }
        }
    }

    suspend fun star(serverId: String?, songId: String, star: Boolean) {
        withContext(Dispatchers.IO) {
            val server = server(serverId) ?: return@withContext
            runCatching { call(server, if (star) "star" else "unstar", mapOf("id" to songId)) }
        }
    }

    private fun parseAlbum(server: SubsonicServer, o: JsonObject): Album? {
        val id = o.str("id").ifBlank { return null }
        val artistName = o.str("artist")
        return Album(
            id = id.hashCode().toLong(),
            name = o.str("name"),
            artist = ArtistRef(0, artistName),
            coverUrl = coverUrl(server.id, o.strOrNull("coverArt") ?: id),
            publishTime = runCatching { java.time.Instant.parse(o.str("created")).toEpochMilli() }.getOrDefault(0),
            trackCount = o.int("songCount"),
            description = o.strOrNull("notes"),
            subsonicId = id
        )
    }

    fun parseSong(server: SubsonicServer, o: JsonObject): Song? {
        val id = o.str("id").ifBlank { return null }
        val durationSec = o.long("duration")
        val albumId = o.strOrNull("albumId")
        return Song(
            id = id.hashCode().toLong(),
            name = o.str("title").ifBlank { o.str("name") },
            artists = listOf(ArtistRef(0, o.str("artist").ifBlank { "未知歌手" })),
            album = AlbumRef(
                id = albumId?.hashCode()?.toLong() ?: 0,
                name = o.str("album"),
                coverUrl = coverUrl(server.id, o.strOrNull("coverArt") ?: albumId)
            ),
            duration = durationSec * 1000,
            coverUrl = coverUrl(server.id, o.strOrNull("coverArt") ?: albumId),
            source = "subsonic",
            streamUrl = streamUrl(server.id, id),
            subsonicServerId = server.id,
            subsonicSongId = id,
            quality = o.strOrNull("suffix")
        )
    }

    companion object {
        fun md5(input: String): String {
            val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray())
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    }
}