package com.splayer.android.data.api

import com.google.gson.JsonObject
import com.splayer.android.data.model.Album
import com.splayer.android.data.model.Artist
import com.splayer.android.data.model.Comment
import com.splayer.android.data.model.Mv
import com.splayer.android.data.model.Radio
import com.splayer.android.data.model.RadioProgram
import com.splayer.android.data.model.Song
import com.splayer.android.data.model.UserLevel
import com.splayer.android.data.model.UserSubcount
import com.splayer.android.data.model.Video
import com.splayer.android.data.model.WikiBlock
import com.splayer.android.data.model.WikiData
import com.splayer.android.data.model.arr
import com.splayer.android.data.model.bool
import com.splayer.android.data.model.firstLong
import com.splayer.android.data.model.firstString
import com.splayer.android.data.model.int
import com.splayer.android.data.model.long
import com.splayer.android.data.model.obj
import com.splayer.android.data.model.objList
import com.splayer.android.data.model.str
import com.splayer.android.data.model.strOrNull
import com.splayer.android.data.model.parseJson
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/**
 * SPlayer 前端 src/api 中全部网易云接口的原生复刻。
 * 这些方法让 Android 端不再依赖任何网页容器，同时保持与 Web/Electron 版一致的参数语义。
 */
suspend fun NeteaseApi.searchCloud(
    keywords: String,
    type: Int = 1018,
    limit: Int = 50,
    offset: Int = 0
): JsonObject = getRaw("/cloudsearch", mapOf(
    "keywords" to keywords, "type" to type.toString(),
    "limit" to limit.toString(), "offset" to offset.toString()
))

suspend fun NeteaseApi.searchMultimatch(keywords: String): JsonObject =
    getRaw("/search/multimatch", mapOf("keywords" to keywords))

suspend fun NeteaseApi.countryList(): JsonObject = getRaw("/countries/code/list")

suspend fun NeteaseApi.refreshLogin(): JsonObject = getRaw("/login/refresh")

suspend fun NeteaseApi.albumDynamic(id: Long): JsonObject =
    getRaw("/album/detail/dynamic", mapOf("id" to id.toString()))

suspend fun NeteaseApi.likeAlbum(id: Long, like: Boolean): Boolean = runCatching {
    getRaw("/album/sub", mapOf("id" to id.toString(), "t" to if (like) "1" else "2"))
}.isSuccess

suspend fun NeteaseApi.artistTypeList(
    type: Int = -1, area: Int = -1, initial: String = "-1", offset: Int = 0, limit: Int = 50
): List<Artist> {
    val json = getRaw("/artist/list", mapOf(
        "type" to type.toString(), "area" to area.toString(),
        "initial" to initial, "offset" to offset.toString(), "limit" to limit.toString()
    ))
    return json.objList("artists").mapNotNull { parseArtist(it) }
}

suspend fun NeteaseApi.artistHotSongs(id: Long): List<Song> {
    val json = getRaw("/artists", mapOf("id" to id.toString()))
    return json.objList("hotSongs").mapNotNull { parseSong(it) }
}

suspend fun NeteaseApi.artistVideos(id: Long, limit: Int = 50, offset: Int = 0): List<Mv> {
    val json = getRaw("/artist/mv", mapOf("id" to id.toString(), "limit" to limit.toString(), "offset" to offset.toString()))
    return json.objList("mvs").mapNotNull { parseMv(it) }
}

suspend fun NeteaseApi.searchArtist(keyword: String, limit: Int = 10): List<Artist> {
    val json = getRaw("/ugc/artist/search", mapOf("keyword" to keyword, "limit" to limit.toString()))
    val data = json.obj("data") ?: json
    return (data.objList("artists") + data.objList("list")).mapNotNull { parseArtist(it) }
}

suspend fun NeteaseApi.topArtists(limit: Int = 30): List<Artist> {
    val json = getRaw("/top/artists", mapOf("limit" to limit.toString()))
    return json.objList("artists").mapNotNull { parseArtist(it) }
}

suspend fun NeteaseApi.newSongs(type: Int = 0): List<Song> {
    val json = getRaw("/top/song", mapOf("type" to type.toString()))
    return json.objList("data").mapNotNull { parseSong(it) }
}

suspend fun NeteaseApi.newAlbums(cat: String = "ALL", limit: Int = 30, offset: Int = 0): List<Album> {
    val json = getRaw("/album/new", mapOf("cat" to cat, "limit" to limit.toString(), "offset" to offset.toString()))
    return json.objList("albums").mapNotNull { parseAlbum(it) }
}

suspend fun NeteaseApi.likeArtist(id: Long, follow: Boolean): Boolean = runCatching {
    getRaw("/artist/sub", mapOf("id" to id.toString(), "t" to if (follow) "1" else "2"))
}.isSuccess

suspend fun NeteaseApi.recommendDislike(id: Long): Boolean = runCatching {
    getRaw("/recommend/songs/dislike", mapOf("id" to id.toString()))
}.isSuccess

suspend fun NeteaseApi.fmTrash(id: Long): Boolean = runCatching {
    getRaw("/fm_trash", mapOf("id" to id.toString()))
}.isSuccess

suspend fun NeteaseApi.playlistCategories(hq: Boolean = false): JsonObject =
    getRaw(if (hq) "/playlist/highquality/tags" else "/playlist/catlist")

suspend fun NeteaseApi.highQualityPlaylists(
    cat: String = "全部", limit: Int = 50, offset: Int = 0, before: Long = 0
): List<com.splayer.android.data.model.Playlist> {
    val params = mutableMapOf("cat" to cat, "limit" to limit.toString(), "offset" to offset.toString())
    if (before > 0) params["before"] = before.toString()
    val json = getRaw("/top/playlist/highquality", params)
    return json.objList("playlists").mapNotNull { parsePlaylist(it) }
}

suspend fun NeteaseApi.toplistDetail(): List<com.splayer.android.data.model.Playlist> {
    val json = getRaw("/toplist/detail")
    return json.objList("list").mapNotNull { parsePlaylist(it) }
}

suspend fun NeteaseApi.updatePlaylistPrivacy(id: Long): Boolean = runCatching {
    getRaw("/playlist/privacy", mapOf("id" to id.toString()))
}.isSuccess

suspend fun NeteaseApi.songOrderUpdate(pid: Long, ids: List<Long>): Boolean = runCatching {
    postRaw("/song/order/update",
        mapOf("timestamp" to System.currentTimeMillis().toString()),
        mapOf("pid" to pid.toString(), "ids" to ids.joinToString(",", "[", "]")))
}.isSuccess

suspend fun NeteaseApi.heartRateList(id: Long, pid: Long, sid: Long? = null): List<Song> {
    val params = mutableMapOf("id" to id.toString(), "pid" to pid.toString())
    if (sid != null) params["sid"] = sid.toString()
    val json = getRaw("/playmode/intelligence/list", params)
    return json.objList("data").mapNotNull { item ->
        item.obj("songInfo")?.let { parseSong(it) } ?: parseSong(item)
    }
}

suspend fun NeteaseApi.songQualityDetail(id: Long): JsonObject = getRaw("/song/music/detail", mapOf("id" to id.toString()))

suspend fun NeteaseApi.songWikiSummary(id: Long): WikiData {
    val json = getRaw("/song/wiki/summary", mapOf("id" to id.toString()))
    val data = json.obj("data") ?: return WikiData()
    val blocks = data.objList("blocks").map { block ->
        val title = block.obj("uiElement")?.obj("mainTitle")?.str("title").orEmpty()
        val items = mutableListOf<String>()
        block.objList("creatives").forEach { creative ->
            val ui = creative.obj("uiElement")
            ui?.obj("mainTitle")?.str("title")?.takeIf { it.isNotBlank() }?.let(items::add)
            ui?.objList("textLinks").orEmpty().forEach { link ->
                link.str("text").takeIf { it.isNotBlank() }?.let(items::add)
            }
            creative.objList("resources").forEach { res ->
                res.obj("uiElement")?.obj("mainTitle")?.str("title")?.takeIf { it.isNotBlank() }?.let(items::add)
            }
        }
        WikiBlock(block.str("code"), title, items.distinct().take(20))
    }.filter { it.title.isNotBlank() || it.items.isNotEmpty() }
    return WikiData(blocks = blocks)
}

suspend fun NeteaseApi.songChorus(id: Long): JsonObject? = runCatching {
    getRaw("/song/chorus", mapOf("id" to id.toString()))
}.getOrNull()

suspend fun NeteaseApi.songSheetList(id: Long): JsonObject? = runCatching {
    getRaw("/sheet/list", mapOf("id" to id.toString()))
}.getOrNull()

suspend fun NeteaseApi.songSheetPreview(id: Long): JsonObject? = runCatching {
    getRaw("/sheet/preview", mapOf("id" to id.toString()))
}.getOrNull()

suspend fun NeteaseApi.firstListenInfo(id: Long): JsonObject? = runCatching {
    getRaw("/music/first/listen/info", mapOf("id" to id.toString()))
}.getOrNull()

suspend fun NeteaseApi.songDynamicCover(id: Long): String? = runCatching {
    getRaw("/song/dynamic/cover", mapOf("id" to id.toString()))
        .obj("data")?.objList("images").orEmpty().firstOrNull()?.strOrNull("url")
}.getOrNull()

suspend fun NeteaseApi.matchSong(title: String, artist: String, album: String, duration: Long, md5: String): JsonObject? =
    runCatching {
        getRaw("/search/match", mapOf(
            "title" to title, "artist" to artist, "album" to album,
            "duration" to duration.toString(), "md5" to md5
        ))
    }.getOrNull()

suspend fun NeteaseApi.scrobble(id: Long, sourceId: Long = 0, seconds: Long = 0): Boolean = runCatching {
    getRaw("/scrobble", mapOf(
        "id" to id.toString(), "sourceid" to sourceId.toString(), "time" to seconds.toString()
    ))
    true
}.getOrDefault(false)

suspend fun NeteaseApi.userLevel(): UserLevel? = runCatching {
    val json = getRaw("/user/level")
    val data = json.obj("data") ?: json
    UserLevel(
        level = data.int("level"),
        nowPlayCount = data.firstLong("nowPlayCount"),
        nowLoginCount = data.int("nowLoginCount"),
        nextPlayCount = data.firstLong("nextPlayCount"),
        nextLoginCount = data.int("nextLoginCount")
    )
}.getOrNull()

suspend fun NeteaseApi.userSubcount(): UserSubcount? = runCatching {
    val json = getRaw("/user/subcount")
    UserSubcount(
        likedSongs = json.int("likedSongs"),
        likedPlaylists = json.firstLong("likedPlaylists").toInt(),
        subscribedAlbums = json.int("subscribedAlbums"),
        subscribedArtists = json.int("subscribedArtists"),
        subscribedMvs = json.int("subscribedMvs"),
        subscribedDjs = json.int("subscribedDjs")
    )
}.getOrNull()

suspend fun NeteaseApi.userAlbums(limit: Int = 50, offset: Int = 0): List<Album> {
    val json = getRaw("/album/sublist", mapOf("limit" to limit.toString(), "offset" to offset.toString()))
    return json.objList("data").mapNotNull { parseAlbum(it) }
}

suspend fun NeteaseApi.userArtists(limit: Int = 50, offset: Int = 0): List<Artist> {
    val json = getRaw("/artist/sublist", mapOf("limit" to limit.toString(), "offset" to offset.toString()))
    return json.objList("data").mapNotNull { parseArtist(it) }
}

suspend fun NeteaseApi.userMvs(limit: Int = 50, offset: Int = 0): List<Mv> {
    val json = getRaw("/mv/sublist", mapOf("limit" to limit.toString(), "offset" to offset.toString()))
    return json.objList("data").mapNotNull { parseMv(it) }
}

suspend fun NeteaseApi.userRadios(limit: Int = 50, offset: Int = 0): List<Radio> {
    val json = getRaw("/dj/sublist", mapOf("limit" to limit.toString(), "offset" to offset.toString()))
    // 官方 /api/djradio/get/subed 返回顶层 djRadios；自建服务可能包在 data 里
    val radios = json.objList("djRadios").ifEmpty { json.obj("data")?.objList("djRadios").orEmpty() }
    return radios.mapNotNull(::parseRadio)
}

suspend fun NeteaseApi.commentNew(
    id: Long, type: Int = 0, pageNo: Int = 1, pageSize: Int = 30, sortType: Int = 1, cursor: Long = 0
): List<Comment> {
    val json = getRaw("/comment/new", mapOf(
        "id" to id.toString(), "type" to type.toString(), "pageNo" to pageNo.toString(),
        "pageSize" to pageSize.toString(), "sortType" to sortType.toString(),
        "cursor" to if (cursor > 0) cursor.toString() else ""
    ))
    // 官方 /api/v1/resource/comments 返回顶层 comments / hotComments / topComments；
    // 自建 NeteaseCloudMusicApi 的 /comment/new 返回 data 包裹。两种都兼容。
    val data = json.obj("data")
    val comments = (data?.objList("comments") ?: emptyList()) +
        (data?.objList("hotComments") ?: emptyList()) +
        json.objList("comments") +
        json.objList("hotComments") +
        json.objList("topComments")
    return comments.distinctBy { it.firstLong("commentId", "id") }
        .mapNotNull(::parseComment)
}

suspend fun NeteaseApi.commentHot(id: Long, type: Int = 0, limit: Int = 20, offset: Int = 0): List<Comment> {
    val json = getRaw("/comment/hot", mapOf(
        "id" to id.toString(), "type" to type.toString(),
        "limit" to limit.toString(), "offset" to offset.toString()
    ))
    return (json.objList("hotComments") + json.objList("comments")).mapNotNull(::parseComment)
}

suspend fun NeteaseApi.commentLikeSPlayer(id: Long, type: Int, like: Boolean): Boolean = runCatching {
    getRaw("/resource/like", mapOf(
        "id" to id.toString(), "type" to type.toString(), "t" to if (like) "1" else "0"
    ))
    true
}.getOrDefault(false)

suspend fun NeteaseApi.hugComment(uid: Long, cid: Long, sid: Long): Boolean = runCatching {
    getRaw("/hug/comment", mapOf("uid" to uid.toString(), "cid" to cid.toString(), "sid" to sid.toString()))
    true
}.getOrDefault(false)

suspend fun NeteaseApi.commentHugList(uid: Long, cid: Long, sid: Long, page: Int = 1): JsonObject? = runCatching {
    getRaw("/comment/hug/list", mapOf(
        "uid" to uid.toString(), "cid" to cid.toString(), "sid" to sid.toString(), "page" to page.toString()
    ))
}.getOrNull()

suspend fun NeteaseApi.mvAll(
    area: String = "全部", type: String = "全部", order: String = "上升最快",
    limit: Int = 30, offset: Int = 0
): List<Mv> {
    val json = getRaw("/mv/all", mapOf(
        "area" to area, "type" to type, "order" to order,
        "limit" to limit.toString(), "offset" to offset.toString()
    ))
    return json.objList("data").mapNotNull(::parseMv)
}

suspend fun NeteaseApi.videoDetail(id: Long, type: String = "video"): Video? {
    val json = getRaw("/$type/detail", if (type == "mv") mapOf("mvid" to id.toString()) else mapOf("id" to id.toString()))
    val data = json.obj("data") ?: return null
    return parseVideo(data, type)
}

suspend fun NeteaseApi.videoUrl(id: Long, type: String = "video", r: Int = 1080): String? {
    val json = runCatching { getRaw("/$type/url", mapOf("id" to id.toString(), "r" to r.toString())) }.getOrNull() ?: return null
    return json.obj("data")?.strOrNull("url") ?: json.obj("data")?.objList("urls").orEmpty().firstOrNull()?.strOrNull("url")
}

suspend fun NeteaseApi.videoDetailInfo(id: Long, type: String = "video"): JsonObject? = runCatching {
    getRaw("/$type/detail/info",
        if (type == "mv") mapOf("mvid" to id.toString()) else mapOf("vid" to id.toString()))
}.getOrNull()

suspend fun NeteaseApi.radioCatList(): List<Pair<String, Int>> {
    val json = getRaw("/dj/catelist")
    return json.objList("categories").mapNotNull { c ->
        c.strOrNull("name")?.let { it to c.int("id") }
    }
}

suspend fun NeteaseApi.radioRecommend(): List<Radio> {
    val json = getRaw("/dj/recommend")
    return json.objList("djRadios").mapNotNull(::parseRadio)
}

suspend fun NeteaseApi.radioToplist(type: String = "hot", limit: Int = 20, offset: Int = 0): List<Radio> {
    val json = getRaw("/dj/toplist", mapOf("type" to type, "limit" to limit.toString(), "offset" to offset.toString()))
    return (json.objList("djRadios") + json.objList("toplist")).mapNotNull(::parseRadio)
}

suspend fun NeteaseApi.radioPersonalized(): List<Radio> {
    val json = runCatching { getRaw("/dj/personalize/recommend") }.getOrNull() ?: return emptyList()
    return json.objList("djRadios").mapNotNull(::parseRadio)
}

suspend fun NeteaseApi.radioTypes(): List<Pair<String, Int>> {
    val json = runCatching { getRaw("/dj/category/recommend") }.getOrNull() ?: return emptyList()
    return json.objList("categories").mapNotNull { c -> c.strOrNull("name")?.let { it to c.int("id") } }
}

suspend fun NeteaseApi.radioCategoryHot(cateId: Int, limit: Int = 50, offset: Int = 0): List<Radio> {
    val json = runCatching {
        getRaw("/dj/radio/hot", mapOf("cateId" to cateId.toString(), "limit" to limit.toString(), "offset" to offset.toString()))
    }.getOrNull() ?: return emptyList()
    val data = json.obj("data") ?: json
    return (data.objList("radios") + data.objList("djRadios")).mapNotNull(::parseRadio)
}

suspend fun NeteaseApi.radioRecommendByType(type: Int): List<Radio> {
    val json = runCatching { getRaw("/dj/recommend/type", mapOf("type" to type.toString())) }.getOrNull() ?: return emptyList()
    return json.objList("djRadios").mapNotNull(::parseRadio)
}

suspend fun NeteaseApi.radioDetail(id: Long): Radio? {
    val json = getRaw("/dj/detail", mapOf("rid" to id.toString()))
    return json.obj("data")?.let(::parseRadio)
}

suspend fun NeteaseApi.radioPrograms(id: Long, limit: Int = 50, offset: Int = 0): List<RadioProgram> {
    val json = getRaw("/dj/program", mapOf("rid" to id.toString(), "limit" to limit.toString(), "offset" to offset.toString()))
    return json.objList("programs").mapNotNull(::parseProgram)
}

suspend fun NeteaseApi.radioProgramDetail(id: Long): RadioProgram? {
    val json = getRaw("/dj/program/detail", mapOf("id" to id.toString()))
    return json.obj("program")?.let(::parseProgram)
}

suspend fun NeteaseApi.radioSubscribe(id: Long, subscribe: Boolean): Boolean = runCatching {
    getRaw("/dj/sub", mapOf("rid" to id.toString(), "t" to if (subscribe) "1" else "0"))
}.isSuccess

suspend fun NeteaseApi.personalDj(): JsonObject? = runCatching { getRaw("/aidj/content/rcmd") }.getOrNull()

suspend fun NeteaseApi.cloudImport(
    song: String, fileType: String, fileSize: Long, bitrate: Int, md5: String,
    id: Long? = null, artist: String? = null, album: String? = null
): Boolean = runCatching {
    val params = mutableMapOf(
        "song" to song, "fileType" to fileType, "fileSize" to fileSize.toString(),
        "bitrate" to bitrate.toString(), "md5" to md5
    )
    if (id != null) params["id"] = id.toString()
    if (!artist.isNullOrBlank()) params["artist"] = artist
    if (!album.isNullOrBlank()) params["album"] = album
    getRaw("/cloud/import", params)
    true
}.getOrDefault(false)


// ---------------- SPlayer 其余接口复刻 ----------------

/**
 * 推荐内容，对应 SPlayer 的 personalized(type, limit)。
 * type 支持 playlist / mv / newsong / djprogram / privatecontent。
 */
suspend fun NeteaseApi.personalized(type: String = "playlist", limit: Int = 50): JsonObject =
    getRaw(
        if (type == "playlist") "/personalized" else "/personalized/$type",
        mapOf("limit" to limit.toString())
    )

/**
 * 雷达歌单，对应 SPlayer 的 radarPlaylist。
 * 使用固定的雷达歌单 id 逐个请求 /playlist/detail。
 */
suspend fun NeteaseApi.radarPlaylists(): List<com.splayer.android.data.model.Playlist> {
    val ids = listOf(3136952023L, 8402996200L, 5320167908L, 3136952024L, 8402996201L)
    return ids.mapNotNull { id ->
        runCatching { getRaw("/playlist/detail", mapOf("id" to id.toString())) }
            .getOrNull()?.obj("playlist")?.let { parsePlaylist(it) }
    }
}

/** MV 互动数据，对应 SPlayer 的 videoDetailInfo(id, "mv") */
suspend fun NeteaseApi.mvDetailInfo(id: Long): JsonObject? = runCatching {
    getRaw("/mv/detail/info", mapOf("mvid" to id.toString()))
}.getOrNull()

/** 仓库更新日志，对应 SPlayer 的 updateLog */
suspend fun NeteaseApi.updateLog(): JsonObject? = runCatching {
    val base = "https://api.github.com".toHttpUrlOrNull() ?: return@runCatching null
    val url = base.newBuilder()
        .addPathSegments("repos/SPlayer-Dev/SPlayer/releases")
        .addQueryParameter("noCookie", "true")
        .build()
    client.newCall(
        Request.Builder().url(url).header("User-Agent", "SPlayer-Android").get().build()
    ).execute().use { response ->
        if (!response.isSuccessful) null else parseJson(response.body?.string().orEmpty())
    }
}.getOrNull()

// ---------------- QQ 音乐歌词兜底 ----------------

/** QQ 音乐模糊匹配歌词，对应 SPlayer 的 /api/qqmusic/match */
suspend fun NeteaseApi.qqMusicMatch(keyword: String): JsonObject? = runCatching {
    getRaw("/api/qqmusic/match", mapOf("keyword" to keyword))
}.getOrNull()

/** QQ 音乐搜索，对应 SPlayer 的 /api/qqmusic/search */
suspend fun NeteaseApi.qqMusicSearch(keyword: String, page: Int = 1, pageSize: Int = 20): JsonObject? = runCatching {
    getRaw("/api/qqmusic/search", mapOf(
        "keyword" to keyword, "page" to page.toString(), "pageSize" to pageSize.toString()
    ))
}.getOrNull()

/**
 * QQ 音乐歌词，对应 SPlayer 的 /api/qqmusic/lyric。
 * 返回 lrc / qrc / trans / roma 原始内容。
 */
suspend fun NeteaseApi.qqMusicLyric(id: Long, name: String? = null, artist: String? = null): JsonObject? =
    runCatching {
        val params = mutableMapOf("id" to id.toString())
        name?.takeIf { it.isNotBlank() }?.let { params["name"] = it }
        artist?.takeIf { it.isNotBlank() }?.let { params["artist"] = it }
        getRaw("/api/qqmusic/lyric", params)
    }.getOrNull()

fun NeteaseApi.parseRadio(o: JsonObject): Radio = Radio(
    id = o.firstLong("id", "rid"),
    name = o.firstString("name"),
    coverUrl = o.firstString("picUrl", "picUrlStr", "coverUrl").takeIf { it.isNotBlank() },
    description = o.strOrNull("desc") ?: o.strOrNull("description"),
    programCount = o.int("programCount"),
    subCount = o.firstLong("subCount", "subscriCount"),
    category = o.strOrNull("category") ?: o.obj("category")?.str("name").orEmpty(),
    categoryId = o.firstLong("categoryId").toInt(),
    creatorName = o.obj("dj")?.firstString("nickname").orEmpty(),
    subscribed = o.bool("subscribed")
)

fun NeteaseApi.parseProgram(o: JsonObject): RadioProgram? {
    val mainSong = o.obj("mainSong")?.let { parseSong(it) }
    val id = o.firstLong("id", "programId")
    if (id <= 0) return null
    return RadioProgram(
        id = id,
        name = o.firstString("name", "title"),
        coverUrl = o.firstString("coverUrl", "cover", "picUrl").takeIf { it.isNotBlank() }
            ?: mainSong?.cover,
        duration = o.firstLong("duration").takeIf { it > 0 } ?: mainSong?.duration ?: 0,
        radioId = o.obj("radio")?.firstLong("id") ?: 0,
        radioName = o.obj("radio")?.str("name").orEmpty(),
        mainSong = mainSong,
        description = o.strOrNull("description"),
        createTime = o.firstLong("createTime"),
        listenerCount = o.firstLong("listenerCount", "playCount")
    )
}

fun NeteaseApi.parseVideo(o: JsonObject, type: String): Video = Video(
    id = o.firstLong("id", "vid"),
    name = o.firstString("name", "title"),
    coverUrl = o.firstString("cover", "picUrl", "coverUrl").takeIf { it.isNotBlank() },
    artistName = o.firstString("artistName", "creator", "nickname"),
    duration = o.firstLong("duration"),
    playCount = o.firstLong("playCount"),
    description = o.strOrNull("description") ?: o.strOrNull("desc"),
    publishTime = o.firstLong("publishTime"),
    type = type
)