package com.splayer.android.data.api

import java.util.Base64
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.splayer.android.data.model.Album
import com.splayer.android.data.model.AlbumRef
import com.splayer.android.data.model.Artist
import com.splayer.android.data.model.ArtistRef
import com.splayer.android.data.model.Playlist
import com.splayer.android.data.model.SearchResult
import com.splayer.android.data.model.Song
import com.splayer.android.data.model.arr
import com.splayer.android.data.model.bool
import com.splayer.android.data.model.int
import com.splayer.android.data.model.obj
import com.splayer.android.data.model.objOrNull
import com.splayer.android.data.model.parseJson
import com.splayer.android.data.model.str
import com.splayer.android.data.model.strOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/** QQ 音乐 / 酷狗第三方音源，协议与 SPlayer-Next 主进程实现对齐。 */
class PlatformApi(private val client: OkHttpClient) {

    companion object {
        private const val QQ_API = "https://u.y.qq.com/cgi-bin/musics.fcg"
        private const val QQ_MUSIC_API = "https://u.y.qq.com/cgi-bin/musicu.fcg"
        private const val KG_MOBILE_CDN = "http://mobilecdn.kugou.com/api/v3/search/song"
        private const val KG_GATEWAY = "https://gateway.kugou.com"
        private const val KG_APP_ID = 1005
        private const val KG_CLIENT_VER = 20489
        // MD5("splayer-next-kugou-device-mid") 转十进制，与 SPlayer-Next 设备标识一致
        private const val KG_MID = "313977252576711075203126132950927082200"
        private const val KG_LYRIC_SEARCH = "http://lyrics.kugou.com/search"
        private const val KG_LYRIC_DOWNLOAD = "http://lyrics.kugou.com/download"
        private const val WEB_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        private val QRC_KEY = "!@#)(*$%123ZXC!@!@#)(NHL".toByteArray(StandardCharsets.UTF_8)
        private val KRC_KEY = byteArrayOf(
            0x40.toByte(), 0x47, 0x61, 0x77, 0x5e, 0x32, 0x74, 0x47,
            0x51, 0x36, 0x31, 0x2d, 0xce.toByte(), 0xd2.toByte(), 0x6e, 0x69
        )

        fun stableId(value: String): Long =
            (value.hashCode().toLong() and Long.MAX_VALUE).takeIf { it > 0 } ?: 1L
    }

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun cleanKg(text: String): String = text.trim()
        .removePrefix("<!--KG_TAG_RES_START-->")
        .removeSuffix("<!--KG_TAG_RES_END-->")

    private fun JsonArray.strings(): List<String> = mapNotNull { runCatching { it.asString }.getOrNull() }

    private fun String?.orEmpty(): String = this ?: ""

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun qqComm(): JsonObject = JsonObject().apply {
        addProperty("ct", 11)
        addProperty("cv", 14090008)
        addProperty("v", 14090008)
        addProperty("chid", "10003505")
        addProperty("os_ver", "15")
        addProperty("phonetype", "24122RKC7C")
        addProperty("tmeAppID", "qqmusic")
        addProperty("nettype", "NETWORK_WIFI")
        addProperty("udid", "0")
        addProperty("OpenUDID", "0")
        addProperty("QIMEI36", "0")
        addProperty("uin", "0")
    }

    private fun postJson(url: String, body: String, headers: Map<String, String> = emptyMap()): JsonObject {
        val builder = Request.Builder().url(url)
            .header("Content-Type", "application/json")
            .header("User-Agent", "QQMusic 14090008(android 15)")
            .header("Referer", "https://y.qq.com")
            .header("Cookie", "tmeLoginType=-1;")
            .post(body.toRequestBody(jsonType))
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            return runCatching { parseJson(text) }.getOrElse { JsonObject() }
        }
    }

    private fun qqRequest(module: String, method: String, param: JsonObject): JsonObject {
        val body = JsonObject().apply {
            add("comm", qqComm())
            add("request", JsonObject().apply {
                addProperty("module", module)
                addProperty("method", method)
                add("param", param)
            })
        }
        val text = body.toString()
        val url = "$QQ_API?sign=${encode(PlatformCrypto.qqSign(text))}"
        val json = postJson(url, text)
        val code = json.int("code", -1)
        val inner = json.obj("request")?.int("code", -1) ?: -1
        if (code != 0 || inner != 0) {
            throw IllegalStateException("QQ API 错误 outer=$code inner=$inner")
        }
        return json.obj("request")?.obj("data") ?: JsonObject()
    }

    private fun qqCover(mid: String?): String? = mid?.takeIf { it.isNotBlank() }
        ?.let { "https://y.gtimg.cn/music/photo_new/T002R300x300M000$it.jpg" }

    private fun qqSong(o: JsonObject): Song? {
        val mid = o.str("mid").orEmpty()
        if (mid.isBlank()) return null
        val artists = (o.arr("singer") ?: JsonArray()).mapNotNull { e ->
            val a = e.asJsonObject
            ArtistRef(id = stableId(a.str("mid").orEmpty()), name = a.str("name").orEmpty())
        }.filter { it.name.isNotBlank() }
        val albumObj = o.obj("album")
        val albumMid = albumObj?.str("mid").orEmpty()
        val mediaMid = o.obj("file")?.str("media_mid").orEmpty()
        return Song(
            id = stableId(mid),
            name = o.str("name").ifBlank { o.str("title") },
            artists = artists,
            album = AlbumRef(stableId(albumMid), albumObj?.str("name").orEmpty(), qqCover(albumMid)),
            duration = (o.int("interval", 0) * 1000L),
            coverUrl = qqCover(albumMid),
            source = "qqmusic",
            platformId = mid,
            mediaId = mediaMid,
            platformNumericId = o.str("id").ifBlank { o.int("id", 0).takeIf { it > 0 }?.toString().orEmpty() },
            explicit = o.bool("explicit") || o.str("name").contains("[Explicit]", true)
        )
    }

    private fun qqSearch(keyword: String, type: Int, page: Int, limit: Int): SearchResult {
        val searchType = when (type) { 8 -> 2; 9 -> 1; 2 -> 3; else -> 0 }
        val requestLimit = if (searchType == 1) limit.coerceAtMost(30) else limit
        val param = JsonObject().apply {
            addProperty("search_id", "${System.currentTimeMillis()}${(100..999).random()}")
            addProperty("remoteplace", "search.android.keyboard")
            addProperty("query", keyword)
            addProperty("page_num", page)
            addProperty("num_per_page", requestLimit)
            addProperty("search_type", searchType)
            addProperty("highlight", 0)
            addProperty("nqc_flag", 0)
            addProperty("page_id", 1)
            addProperty("grp", 1)
        }
        val body = qqRequest("music.search.SearchCgiService", "DoSearchForQQMusicLite", param)
            .obj("body") ?: JsonObject()
        return when (searchType) {
            0 -> SearchResult(songs = (body.arr("item_song") ?: JsonArray())
                .mapNotNull { runCatching { qqSong(it.asJsonObject) }.getOrNull() })
            2 -> SearchResult(albums = (body.arr("item_album") ?: JsonArray())
                .mapNotNull { e ->
                    val a = e.asJsonObject
                    val mid = a.str("mid").orEmpty()
                    Album(id = stableId(mid), name = a.str("name"),
                        artist = ArtistRef(name = a.arr("singer_list")
                            ?.firstOrNull()?.asJsonObject?.str("name").orEmpty()),
                        coverUrl = qqCover(mid))
                })
            1 -> SearchResult(artists = (body.arr("singer") ?: JsonArray())
                .mapNotNull { e ->
                    val a = e.asJsonObject
                    val mid = a.str("singerMID").orEmpty()
                    Artist(id = stableId(mid), name = a.str("singerName"),
                        coverUrl = a.str("singerPic").ifBlank { a.str("iconurl") }.takeIf { it.isNotBlank() })
                })
            3 -> SearchResult(playlists = (body.arr("item_songlist") ?: JsonArray())
                .mapNotNull { e ->
                    val p = e.asJsonObject
                    Playlist(id = stableId(p.str("dissid").orEmpty()), name = p.str("dissname"),
                        coverUrl = p.str("logo").ifBlank { p.str("layer_url") }.takeIf { it.isNotBlank() },
                        creatorName = p.str("nickname"), playCount = p.int("listennum", 0).toLong())
                })
            else -> SearchResult()
        }
    }

    private fun kgGet(url: String, headers: Map<String, String> = emptyMap()): JsonObject {
        val builder = Request.Builder().url(url).header("User-Agent", "Android15-1070-11083-46-0-DiscoveryDRADProtocol-wifi")
        headers.forEach { (k, v) -> builder.header(k, v) }
        client.newCall(builder.build()).execute().use { response ->
            val text = cleanKg(response.body?.string().orEmpty())
            if (!response.isSuccessful) throw IllegalStateException("KG HTTP ${response.code}")
            return runCatching { parseJson(text) }.getOrElse { JsonObject() }
        }
    }

    private fun kgGateway(path: String, params: Map<String, String>, router: String): JsonObject {
        val clientTime = (System.currentTimeMillis() / 1000).toString()
        val all = linkedMapOf(
            "dfid" to "-", "mid" to KG_MID, "uuid" to "-",
            "appid" to KG_APP_ID.toString(), "clientver" to KG_CLIENT_VER.toString(),
            "clienttime" to clientTime
        ).apply { putAll(params) }
        all["signature"] = PlatformCrypto.kgSign(all)
        val query = all.entries.joinToString("&") { "${it.key}=${encode(it.value)}" }
        return kgGet("$KG_GATEWAY$path?$query", mapOf(
            "dfid" to "-", "clienttime" to clientTime, "mid" to KG_MID,
            "kg-rc" to "1", "kg-thash" to "5d816a0", "kg-rec" to "1",
            "kg-rf" to "B9EDA08A64250DEFFBCADDEE00F8F25F", "x-router" to router
        ))
    }

    private fun kgSong(o: JsonObject): Song? {
        val hash = o.str("hash").ifBlank { o.str("FileHash") }
        if (hash.isBlank()) return null
        val audioId = o.str("audio_id").ifBlank { o.str("Audioid") }
        val albumId = o.str("album_id").ifBlank { o.str("AlbumID") }
        val duration = o.int("duration", 0).takeIf { it > 0 }
            ?: o.int("Duration", 0)
        val artists = (o.str("singername").ifBlank { o.str("Singers") })
            .split("/").map { it.trim() }.filter { it.isNotBlank() }
            .map { ArtistRef(id = stableId(it), name = it) }
        val coverTemplate = o.obj("trans_param")?.str("union_cover").orEmpty()
        return Song(
            id = stableId(if (audioId.isNotBlank()) audioId else hash),
            name = o.str("songname").ifBlank { o.str("SongName") },
            artists = artists,
            album = AlbumRef(stableId(albumId), o.str("album_name").ifBlank { o.str("AlbumName") }),
            duration = duration * 1000L,
            coverUrl = coverTemplate.replace("{size}", "300").replace("http://", "https://")
                .takeIf { it.isNotBlank() },
            source = "kugou",
            platformId = hash,
            platformAlbumId = albumId,
            mediaId = audioId,
            explicit = o.bool("explicit") || o.str("songname").contains("[Explicit]", true)
        )
    }

    private fun kgSearch(keyword: String, type: Int, page: Int, limit: Int): SearchResult = when (type) {
        0 -> {
            val url = "$KG_MOBILE_CDN?keyword=${encode(keyword)}&page=$page&pagesize=$limit&format=json&showtype=1"
            val body = kgGet(url)
            val items = body.obj("data")?.arr("info") ?: JsonArray()
            val songs = mutableListOf<Song>()
            val seen = HashSet<String>()
            fun add(item: JsonObject) {
                val song = kgSong(item) ?: return
                if (seen.add(song.platformId)) songs.add(song)
            }
            items.forEach { e ->
                val item = e.asJsonObject
                add(item)
                item.arr("group")?.forEach { g -> add(g.asJsonObject) }
            }
            SearchResult(songs = songs)
        }
        8 -> {
            val body = kgGateway("/v1/search/album", mapOf(
                "keyword" to keyword, "page" to page.toString(), "pagesize" to limit.toString(),
                "platform" to "AndroidFilter", "iscorrection" to "1", "albumhide" to "0", "nocollect" to "0"
            ), "complexsearch.kugou.com")
            val items = body.obj("data")?.let { it.arr("lists") ?: it.arr("info") }?.mapNotNull { e -> e.objOrNull() } ?: emptyList()
            SearchResult(albums = items.mapNotNull { e ->
                val a = e
                val id = a.str("albumid").orEmpty()
                Album(id = stableId(id), name = a.str("albumname"),
                    artist = ArtistRef(name = a.str("singer")),
                    coverUrl = a.str("img").replace("{size}", "300").replace("http://", "https://").takeIf { it.isNotBlank() })
            })
        }
        9 -> {
            val body = kgGateway("/v1/search/author", mapOf(
                "keyword" to keyword, "page" to page.toString(), "pagesize" to limit.toString(),
                "platform" to "AndroidFilter", "iscorrection" to "1"
            ), "complexsearch.kugou.com")
            val items = body.obj("data")?.let { it.arr("lists") ?: it.arr("info") }?.mapNotNull { e -> e.objOrNull() } ?: emptyList()
            SearchResult(artists = items.mapNotNull { e ->
                val a = e
                val id = a.str("AuthorId").orEmpty()
                Artist(id = stableId(id), name = a.str("AuthorName"),
                    coverUrl = a.str("Avatar").ifBlank { a.str("FirstFrameImage") }
                        .takeIf { it.isNotBlank() })
            })
        }
        2 -> {
            val body = kgGateway("/v1/search/special", mapOf(
                "keyword" to keyword, "page" to page.toString(), "pagesize" to limit.toString(),
                "platform" to "AndroidFilter", "iscorrection" to "1"
            ), "complexsearch.kugou.com")
            val items = body.obj("data")?.let { it.arr("lists") ?: it.arr("info") }?.mapNotNull { e -> e.objOrNull() } ?: emptyList()
            SearchResult(playlists = items.mapNotNull { e ->
                val p = e
                val id = p.str("gid").ifBlank { p.str("specialid") }
                Playlist(id = stableId(id), name = p.str("specialname"),
                    coverUrl = p.str("img").replace("{size}", "300").replace("http://", "https://").takeIf { it.isNotBlank() },
                    creatorName = p.str("nickname"), trackCount = p.int("song_count", 0))
            })
        }
        else -> SearchResult()
    }

    suspend fun search(platform: String, keyword: String, type: Int, page: Int = 1, limit: Int = 30): SearchResult =
        withContext(Dispatchers.IO) {
            when (platform) {
                "qqmusic" -> qqSearch(keyword, type, page, limit)
                "kugou" -> kgSearch(keyword, type, page, limit)
                else -> SearchResult()
            }
        }

    /** QQ 音乐播放链接解析：GetVkey 多码率候选。 */
    private fun qqSongUrl(id: String, mediaId: String, level: String): String? {
        val fileBase = mediaId.ifBlank { id + id }
        val candidates = when (level) {
            "lossless" -> listOf("F000" to ".flac", "M800" to ".mp3", "M500" to ".mp3", "C400" to ".m4a")
            "hires" -> listOf("AI00" to ".flac", "F000" to ".flac", "M800" to ".mp3", "M500" to ".mp3")
            "standard" -> listOf("C400" to ".m4a", "M500" to ".mp3")
            else -> listOf("M800" to ".mp3", "M500" to ".mp3", "C400" to ".m4a")
        }
        val filenames = candidates.map { "${it.first}$fileBase${it.second}" }
        val gtk = PlatformCrypto.qqHash33("")
        val body = JsonObject().apply {
            add("comm", JsonObject().apply {
                addProperty("uin", "")
                addProperty("format", "json")
                addProperty("ct", 24)
                addProperty("cv", 4747474)
                addProperty("platform", "yqq.json")
                addProperty("chid", "0")
                addProperty("g_tk", gtk)
                addProperty("g_tk_new_20200303", gtk)
                addProperty("inCharset", "utf-8")
                addProperty("outCharset", "utf-8")
                addProperty("notice", 0)
                addProperty("needNewCode", 1)
            })
            add("req_0", JsonObject().apply {
                addProperty("module", "music.vkey.GetVkey")
                addProperty("method", "UrlGetVkey")
                add("param", JsonObject().apply {
                    addProperty("guid", PlatformCrypto.randomGuid())
                    add("songmid", JsonArray().apply { repeat(filenames.size) { add(id) } })
                    add("filename", JsonArray().apply { filenames.forEach { add(it) } })
                    add("songtype", JsonArray().apply { repeat(filenames.size) { add(0) } })
                    addProperty("uin", "")
                    addProperty("ctx", 0)
                })
            })
        }
        val json = postJson(QQ_MUSIC_API, body.toString(), mapOf(
            "User-Agent" to WEB_UA, "Origin" to "https://y.qq.com"
        ))
        val data = json.obj("req_0")?.obj("data") ?: return null
        val infos: JsonArray = data.arr("midurlinfo") ?: JsonArray()
        val sip = data.arr("sip")?.strings()?.firstOrNull { it.startsWith("http") }
            ?: "https://isure.stream.qqmusic.qq.com/"
        for (filename in filenames) {
            val found = infos.firstOrNull { it.asJsonObject.str("filename") == filename }?.asJsonObject
            val purl = found?.str("purl").orEmpty()
            if (purl.isNotBlank()) return if (purl.startsWith("http")) purl else "$sip$purl"
        }
        return null
    }

    /** 酷狗播放链接解析：网关签名 + 按音质降档。 */
    private fun kugouSongUrl(hash: String, albumId: String, audioId: String, level: String): String? {
        val preferred = when (level) {
            "hires" -> "high"
            "lossless" -> "flac"
            "standard", "higher" -> "128"
            else -> "320"
        }
        val chain = listOf("high", "flac", "320", "128")
        val start = chain.indexOf(preferred).coerceAtLeast(0)
        for (quality in chain.subList(0, start + 1).reversed()) {
            val params = linkedMapOf(
                "album_id" to albumId, "area_code" to "1", "hash" to hash,
                "ssa_flag" to "is_fromtrack", "version" to "11430", "page_id" to "151369488",
                "quality" to quality, "album_audio_id" to audioId, "behavior" to "play",
                "pid" to "2", "cmd" to "26", "pidversion" to "3001", "IsFreePart" to "0",
                "ppage_id" to "463467626,350369493,788954147", "cdnBackup" to "1",
                "module" to "", "clientver" to "11430",
                "key" to PlatformCrypto.kgSignKey(hash, KG_MID)
            )
            val body = kgGateway("/v5/url", params, "trackercdn.kugou.com")
            val url = body.arr("url")?.strings()?.firstOrNull { it.isNotBlank() }
                ?: runCatching { body.str("url") }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: body.arr("backup_url")?.strings()?.firstOrNull { it.isNotBlank() }
                ?: body.arr("backupUrl")?.strings()?.firstOrNull { it.isNotBlank() }
            if (!url.isNullOrBlank()) return url
        }
        return null
    }

    fun songUrlBlocking(platform: String, song: Song, level: String): String? = runCatching {
        when (platform) {
            "qqmusic" -> qqSongUrl(song.platformId, song.mediaId, level)
            "kugou" -> kugouSongUrl(song.platformId, song.platformAlbumId, song.mediaId, level)
            else -> null
        }
    }.getOrNull()

    // ------------------------------------------------------------------
    // 歌词：QQ QRC（3DES + zlib）与酷狗 KRC（XOR + zlib），对齐 SPlayer-Next
    // ------------------------------------------------------------------

    private fun qqMusicu(module: String, method: String, param: JsonObject): JsonObject? = runCatching {
        val body = JsonObject().apply {
            add("comm", qqComm())
            add("request", JsonObject().apply {
                addProperty("module", module)
                addProperty("method", method)
                add("param", param)
            })
        }
        val json = postJson(QQ_MUSIC_API, body.toString(), mapOf(
            "User-Agent" to WEB_UA, "Origin" to "https://y.qq.com"
        ))
        if (json.int("code", -1) != 0 || (json.obj("request")?.int("code", -1) ?: -1) != 0) return null
        json.obj("request")?.obj("data")
    }.getOrNull()

    private fun inflateText(bytes: ByteArray): String? {
        for (nowrap in booleanArrayOf(false, true)) {
            runCatching {
                val inflater = Inflater(nowrap)
                inflater.setInput(bytes)
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (!inflater.finished()) {
                    val count = inflater.inflate(buffer)
                    if (count <= 0) break
                    out.write(buffer, 0, count)
                }
                inflater.end()
                val text = String(out.toByteArray(), StandardCharsets.UTF_8)
                if (text.contains("[") || text.contains("<")) return text
            }
        }
        return null
    }

    private fun decryptQrc(hex: String?): String? {
        if (hex.isNullOrBlank()) return null
        return runCatching {
            val encrypted = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            val cipher = Cipher.getInstance("DESede/ECB/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(QRC_KEY, "DESede"))
            inflateText(cipher.doFinal(encrypted))
        }.getOrNull()
    }

    private fun b64(text: String): String = Base64.getEncoder().encodeToString(text.toByteArray(StandardCharsets.UTF_8))

    private fun lrcTime(ms: Long): String {
        val totalSec = ms / 1000
        return "%02d:%02d.%02d".format(totalSec / 60, totalSec % 60, (ms % 1000) / 10)
    }

    private fun qqLyric(song: Song): JsonObject? {
        val param = JsonObject().apply {
            addProperty("albumName", b64(song.album.name))
            addProperty("crypt", 1)
            addProperty("ct", 19)
            addProperty("cv", 2111)
            addProperty("interval", (song.duration / 1000).toInt())
            addProperty("lrc_t", 0)
            addProperty("qrc", 1)
            addProperty("qrc_t", 0)
            addProperty("roma", 1)
            addProperty("roma_t", 0)
            addProperty("singerName", b64(song.artistText))
            addProperty("songID", song.platformNumericId.toLongOrNull() ?: 0L)
            addProperty("songName", b64(song.name))
            addProperty("trans", 1)
            addProperty("trans_t", 0)
            addProperty("type", 0)
        }
        val data = qqMusicu("music.musichallSong.PlayLyricInfo", "GetPlayLyricInfo", param)
            ?: return null
        val main = decryptQrc(data.strOrNull("lyric"))
        val isQrc = data.int("qrc_t", 0) == 1
        val result = JsonObject()
        if (main != null) {
            if (isQrc) result.addProperty("qrc", main) else result.addProperty("lrc", main)
        }
        if (isQrc && !result.has("lrc")) {
            param.addProperty("qrc", 0)
            val lrcData = qqMusicu("music.musichallSong.PlayLyricInfo", "GetPlayLyricInfo", param)
            decryptQrc(lrcData?.strOrNull("lyric"))?.let { result.addProperty("lrc", it) }
        }
        decryptQrc(data.strOrNull("trans"))?.let { result.addProperty("trans", it) }
        decryptQrc(data.strOrNull("roma"))?.let { result.addProperty("roma", it) }
        return result.takeIf { it.entrySet().isNotEmpty() }
    }

    internal fun decodeKrc(content: String?): String? {
        if (content.isNullOrBlank()) return null
        val raw = runCatching { Base64.getDecoder().decode(content) }.getOrNull() ?: return null
        if (raw.size <= 4) return null
        val payload = raw.copyOfRange(4, raw.size)
        for (i in payload.indices) {
            payload[i] = (payload[i].toInt() xor KRC_KEY[i % KRC_KEY.size].toInt()).toByte()
        }
        return inflateText(payload)
    }

    private fun stripKrcTags(text: String): String {
        val withoutTags = Regex("""<[^>]*>""").replace(text, "")
        return withoutTags.replace("&nbsp;", " ").replace("&amp;", "&")
            .replace("&lt;", "<").replace("&gt;", ">").trim()
    }

    internal fun parseKrc(raw: String): JsonObject? {
        val cleaned = raw.replace("\r", "")
            .replace(Regex("^.*\\[id:\\$\\w+]\\n"), "")
        val lineRegex = Regex("""^\[(\d+),(\d+)](.*)$""")
        val wordRegex = Regex("""<(\d+),(\d+),(\d+)>([\s\S])""")
        val main = StringBuilder()
        val trans = StringBuilder()
        val roma = StringBuilder()
        cleaned.lineSequence().forEach { line ->
            val match = lineRegex.matchEntire(line.trim()) ?: return@forEach
            val start = match.groupValues[1].toLongOrNull() ?: return@forEach
            val duration = match.groupValues[2]
            val body = match.groupValues[3]
            val words = wordRegex.findAll(body).toList()
            if (words.isEmpty()) {
                val text = stripKrcTags(body)
                if (text.isNotBlank()) main.appendLine("[${lrcTime(start)}]$text")
                return@forEach
            }
            fun build(flag: String): String = words.filter { it.groupValues[3] == flag }
                .joinToString("") { "(${it.groupValues[1]},${it.groupValues[2]},0)${it.groupValues[4]}" }
            val mainWords = build("0")
            if (mainWords.isNotBlank()) main.appendLine("[$start,$duration]$mainWords")
            val transText = stripKrcTags(build("1"))
            if (transText.isNotBlank()) trans.appendLine("[${lrcTime(start)}]$transText")
            val romaText = stripKrcTags(build("2"))
            if (romaText.isNotBlank()) roma.appendLine("[${lrcTime(start)}]$romaText")
        }
        val result = JsonObject()
        if (main.isNotBlank()) result.addProperty("qrc", main.toString().trimEnd())
        if (trans.isNotBlank()) result.addProperty("trans", trans.toString().trimEnd())
        if (roma.isNotBlank()) result.addProperty("roma", roma.toString().trimEnd())
        return result.takeIf { it.entrySet().isNotEmpty() }
    }

    private fun kgLyric(song: Song): JsonObject? {
        val hash = song.platformId
        if (hash.isBlank()) return null
        val seconds = song.duration / 1000
        val searchUrl = "$KG_LYRIC_SEARCH?ver=1&man=yes&client=pc&lrctxt=1" +
            "&keyword=${encode(song.name)}&hash=${encode(hash)}&timelength=$seconds"
        val search = kgGet(searchUrl, mapOf(
            "KG-RC" to "1", "KG-THash" to "expand_search_manager.cpp:852736169:451",
            "User-Agent" to "KuGou2012-9020-ExpandSearchManager"
        ))
        val candidates = search.arr("candidates") ?: return null
        val candidate = candidates.firstOrNull()?.asJsonObject ?: return null
        val id = candidate.str("id").orEmpty()
        val accessKey = candidate.str("accesskey").orEmpty()
        if (id.isBlank() || accessKey.isBlank()) return null
        val format = if (candidate.int("krctype", 0) == 1 && candidate.int("contenttype", 0) != 1) "krc" else "lrc"
        val downloadUrl = "$KG_LYRIC_DOWNLOAD?ver=1&client=pc&charset=utf8" +
            "&id=${encode(id)}&accesskey=${encode(accessKey)}&fmt=$format"
        val downloaded = kgGet(downloadUrl, mapOf(
            "KG-RC" to "1", "KG-THash" to "expand_search_manager.cpp:852736169:451",
            "User-Agent" to "KuGou2012-9020-ExpandSearchManager"
        ))
        val content = downloaded.str("content").orEmpty()
        if (content.isBlank()) return null
        if (format == "krc") {
            return decodeKrc(content)?.let { parseKrc(it) }
        }
        return JsonObject().apply {
            addProperty("lrc", runCatching {
                String(Base64.getDecoder().decode(content), StandardCharsets.UTF_8)
            }.getOrDefault(content))
        }
    }

    suspend fun lyric(platform: String, song: Song): JsonObject? = withContext(Dispatchers.IO) {
        runCatching {
            when (platform) {
                "qqmusic" -> qqLyric(song)
                "kugou" -> kgLyric(song)
                else -> null
            }
        }.getOrNull()
    }
}
