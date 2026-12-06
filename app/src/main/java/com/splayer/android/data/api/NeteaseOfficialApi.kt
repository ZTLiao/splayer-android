package com.splayer.android.data.api

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.splayer.android.data.model.parseJson
import com.splayer.android.data.model.strOrNull
import com.splayer.android.data.prefs.PersistentCookieJar
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.UUID

/** SPlayer-Next 使用的官方 API 加密协议。xeapi 仅用于游客注册，此处不依赖。 */
internal enum class OfficialCrypto { EAPI, WEAPI, API }

internal data class OfficialCall(
    val name: String,
    val path: String,
    val data: JsonObject = JsonObject(),
    val crypto: OfficialCrypto = OfficialCrypto.EAPI,
    val synthetic: JsonObject? = null,
    val cacheable: Boolean = true
)

/**
 * SPlayer-Next 官方 API 请求层。
 *
 * - 直连 music.163.com / interfacepc.music.163.com / interface.music.163.com
 * - 默认 eapi（客户端协议），登录相关接口走 weapi
 * - 不在请求里放 timestamp，缓存 key 由业务名 + 参数 hash 组成
 */
internal class NeteaseOfficialApi(
    private val client: OkHttpClient,
    private val cookieJar: PersistentCookieJar,
    private val webUserAgent: String,
    private val realIpProvider: () -> String = { "" }
) {
    companion object {
        private const val WEB_DOMAIN = "https://music.163.com"
        private const val API_DOMAIN = "https://interface.music.163.com"
        private const val EAPI_DOMAIN = "https://interfacepc.music.163.com"
        private const val API_USER_AGENT =
            "NeteaseMusic 9.0.90/5038 (iPhone; iOS 16.2; zh_CN)"

        private val NON_CACHEABLE = setOf(
            "login", "login_cellphone", "login_qr_check", "login_qr_create", "login_qr_key",
            "login_refresh", "login_status", "logout", "register_anonimous",
            "captcha_sent", "captcha_verify", "song_url", "song_download_url",
            "scrobble", "like", "likelist", "song_like", "artist_sub", "album_sub",
            "playlist_create", "playlist_delete", "playlist_tracks", "playlist_subscribe",
            "playlist_name_update", "playlist_desc_update", "playlist_detail",
            "user_playlist", "user_record", "user_cloud", "user_cloud_del", "cloud_match",
            "recommend_songs", "personal_fm", "fm_trash", "playmode_intelligence"
        )

        /** 雷达歌单固定 id，与 SPlayer-Next 首页保持一致 */
        val RADAR_PLAYLIST_IDS = listOf(
            "3136952023", "8402996200", "5320167908",
            "5327906368", "5362359247", "5300458264", "5341776086"
        )
    }

    private val deviceId: String = (UUID.randomUUID().toString().replace("-", "") +
        UUID.randomUUID().toString().replace("-", "")).uppercase().take(52)

    // 进程级稳定设备指纹：对齐参考项目 processCookieObject 的行为，
    // 让官方 API 请求携带一致的设备标识，降低被风控误判的概率。
    private val nuid: String = UUID.randomUUID().toString().replace("-", "") +
        UUID.randomUUID().toString().replace("-", "")
    private val nnid: String = "$nuid,${System.currentTimeMillis()}"
    private val wnmcid: String = buildString { repeat(6) { append(('a'..'z').random()) } }
        .let { "$it.${System.currentTimeMillis()}.01.0" }
    private val nmtid: String = "00O" + buildString {
        repeat(38) { append(((0..255).random()).toString(16).padStart(2, '0')) }
    }.take(38)

    fun isCacheable(name: String): Boolean = name !in NON_CACHEABLE

    fun cacheKey(call: OfficialCall, params: Map<String, String>): String {
        val stable = params.entries.sortedBy { it.key }
            .joinToString("&") { "${it.key}=${it.value}" }
        return "${call.name}|${NeteaseCrypto.md5Hex(stable)}"
    }

    private fun JsonObject.put(name: String, value: String?) {
        if (!value.isNullOrBlank()) addProperty(name, value)
    }

    private fun JsonObject.putInt(name: String, value: String?, default: Int? = null) {
        val parsed = value?.toIntOrNull() ?: default ?: return
        addProperty(name, parsed)
    }

    private fun JsonObject.putLong(name: String, value: String?, default: Long? = null) {
        val parsed = value?.toLongOrNull() ?: default ?: return
        addProperty(name, parsed)
    }

    private fun JsonObject.putBool(name: String, value: Boolean) = addProperty(name, value)

    private fun JsonObject.putIds(name: String, value: String?) {
        val raw = value?.trim()?.removePrefix("[")?.removeSuffix("]") ?: return
        val array = JsonArray()
        raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { id ->
            val numeric = id.toLongOrNull()
            if (numeric != null) array.add(numeric) else array.add(id)
        }
        add(name, array)
    }

    private fun Map<String, String>.v(key: String): String? = this[key]?.takeIf { it.isNotBlank() }

    private fun unsupported(name: String): OfficialCall = OfficialCall(
        name = name,
        path = "",
        synthetic = JsonObject().apply {
            addProperty("code", 404)
            addProperty("message", "SPlayer-Next 官方接口不支持该功能")
        },
        cacheable = false
    )

    /** 把当前 App 的旧接口路径映射为 SPlayer-Next 的官方接口名、路径和参数。 */
    fun map(path: String, params: Map<String, String>): OfficialCall {
        val p = path.trim()
        return when (p) {
            // ---------------- Auth ----------------
            "/login/status" -> OfficialCall(
                "login_status", "/api/w/nuser/account/get", JsonObject(), OfficialCrypto.WEAPI,
                cacheable = false
            )
            "/user/account" -> OfficialCall(
                "user_account", "/api/nuser/account/get", JsonObject(), OfficialCrypto.WEAPI,
                cacheable = false
            )
            "/user/detail" -> OfficialCall(
                "user_detail", "/api/v1/user/detail/${params.v("uid").orEmpty()}",
                JsonObject(), OfficialCrypto.EAPI
            )
            // 登录统一走 Cookie 导入，扫码/手机号登录的官方路径映射已移除。
            "/logout" -> OfficialCall("logout", "/api/logout", JsonObject(), cacheable = false)
            "/login/refresh" -> OfficialCall(
                "login_refresh", "/api/login/token/refresh", JsonObject(), cacheable = false
            )

            // ---------------- Discover ----------------
            "/recommend/songs" -> OfficialCall(
                "recommend_songs", "/api/v3/discovery/recommend/songs", JsonObject(),
                cacheable = false
            )
            "/recommend/resource" -> OfficialCall(
                "recommend_resource", "/api/v1/discovery/recommend/resource", JsonObject()
            )
            "/personalized" -> OfficialCall(
                "personalized", "/api/personalized/playlist",
                JsonObject().apply {
                    putInt("limit", params.v("limit"), 30)
                    putBool("total", true)
                    putInt("n", null, 1000)
                }
            )
            "/personalized/newsong" -> OfficialCall(
                "personalized_newsong", "/api/personalized/newsong",
                JsonObject().apply { putInt("limit", params.v("limit"), 30) }
            )
            "/toplist" -> OfficialCall("toplist", "/api/toplist", JsonObject())
            "/banner" -> OfficialCall(
                "banner", "", JsonObject(),
                synthetic = JsonObject().apply {
                    addProperty("code", 200)
                    add("banners", JsonArray())
                },
                cacheable = false
            )

            // ---------------- Search ----------------
            "/search" -> OfficialCall(
                "cloudsearch", "/api/cloudsearch/pc",
                JsonObject().apply {
                    put("s", params.v("keywords"))
                    putInt("type", params.v("type"), 1)
                    putInt("limit", params.v("limit"), 30)
                    putInt("offset", params.v("offset"), 0)
                    putBool("total", true)
                }
            )
            "/cloudsearch" -> OfficialCall(
                "cloudsearch", "/api/cloudsearch/pc",
                JsonObject().apply {
                    put("s", params.v("keywords") ?: params.v("s"))
                    putInt("type", params.v("type"), 1)
                    putInt("limit", params.v("limit"), 30)
                    putInt("offset", params.v("offset"), 0)
                    putBool("total", true)
                }
            )
            "/search/suggest" -> OfficialCall(
                "search_suggest", "/api/search/suggest/keyword",
                JsonObject().apply { put("s", params.v("keywords")) }
            )
            "/search/default" -> OfficialCall(
                "search_default", "/api/search/defaultkeyword/get", JsonObject()
            )
            "/search/multimatch" -> OfficialCall(
                "search_multimatch", "/api/search/suggest/multimatch",
                JsonObject().apply { put("s", params.v("keywords")) }
            )
            "/search/match" -> OfficialCall(
                "search_match", "/api/search/match/new",
                JsonObject().apply { put("s", params.v("keywords") ?: params.v("keyword")) }
            )

            // ---------------- Song / URL / Lyric ----------------
            "/song/detail" -> OfficialCall(
                "song_detail", "/api/v3/song/detail",
                JsonObject().apply {
                    val ids = params.v("ids").orEmpty().split(",")
                        .map { it.trim() }.filter { it.isNotEmpty() }
                    val c = ids.joinToString(",") { "{\"id\":$it}" }
                    addProperty("c", "[$c]")
                }
            )
            "/song/url", "/song/url/v1" -> OfficialCall(
                "song_url", "/api/song/enhance/player/url/v1",
                JsonObject().apply {
                    val id = params.v("id") ?: params.v("ids").orEmpty()
                    addProperty("ids", "[$id]")
                    put("level", params.v("level") ?: "exhigh")
                    addProperty("encodeType", "flac")
                }, cacheable = false
            )
            "/song/download/url/v1" -> OfficialCall(
                "song_download_url", "/api/song/enhance/download/url/v1",
                JsonObject().apply {
                    put("id", params.v("id"))
                    put("level", params.v("level") ?: "exhigh")
                }, cacheable = false
            )
            "/lyric", "/lyric/new" -> OfficialCall(
                "lyric_new", "/api/song/lyric/v1",
                JsonObject().apply {
                    put("id", params.v("id"))
                    putInt("tv", null, 0)
                    putInt("lv", null, 0)
                    putInt("rv", null, 0)
                    putInt("kv", null, 0)
                    putInt("yv", null, 0)
                    putInt("ytv", null, 0)
                    putInt("yrv", null, 0)
                }
            )
            "/simi/song" -> OfficialCall(
                "song_simi", "/api/simi/song",
                JsonObject().apply { put("id", params.v("id")) }
            )

            // ---------------- Playlist ----------------
            "/playlist/detail" -> OfficialCall(
                "playlist_detail", "/api/v6/playlist/detail",
                JsonObject().apply {
                    put("id", params.v("id"))
                    putInt("n", null, 100000)
                    putInt("s", null, 8)
                }, cacheable = false
            )
            "/playlist/track/all" -> OfficialCall(
                "playlist_detail", "/api/v6/playlist/detail",
                JsonObject().apply {
                    put("id", params.v("id"))
                    putInt("n", null, 100000)
                    putInt("s", null, 8)
                }, cacheable = false
            )
            "/playlist/create" -> OfficialCall(
                "playlist_create", "/api/playlist/create",
                JsonObject().apply {
                    put("name", params.v("name"))
                    putInt("privacy", null, 0)
                    addProperty("type", "NORMAL")
                }, cacheable = false
            )
            "/playlist/update/name" -> OfficialCall(
                "playlist_name_update", "/api/playlist/update/name",
                JsonObject().apply {
                    put("id", params.v("id"))
                    put("name", params.v("name"))
                }, cacheable = false
            )
            "/playlist/update/desc" -> OfficialCall(
                "playlist_desc_update", "/api/playlist/desc/update",
                JsonObject().apply {
                    put("id", params.v("id"))
                    put("desc", params.v("desc") ?: "")
                }, cacheable = false
            )
            "/playlist/update" -> OfficialCall(
                "playlist_name_update", "/api/playlist/update/name",
                JsonObject().apply {
                    put("id", params.v("id"))
                    put("name", params.v("name"))
                }, cacheable = false
            )
            "/playlist/delete" -> OfficialCall(
                "playlist_delete", "/api/playlist/remove",
                JsonObject().apply {
                    val id = params.v("id").orEmpty()
                    addProperty("ids", "[$id]")
                }, cacheable = false
            )
            "/playlist/tracks" -> OfficialCall(
                "playlist_tracks", "/api/playlist/manipulate/tracks",
                JsonObject().apply {
                    put("op", params.v("op"))
                    put("pid", params.v("pid"))
                    val tracks = params.v("tracks").orEmpty().split(",")
                        .map { it.trim() }.filter { it.isNotEmpty() }
                    addProperty("trackIds", JsonArray().apply { tracks.forEach { add(it) } }.toString())
                    addProperty("imme", "true")
                }, OfficialCrypto.WEAPI, cacheable = false
            )
            "/playlist/subscribe" -> OfficialCall(
                "playlist_subscribe",
                if (params.v("t") == "2") "/api/playlist/unsubscribe" else "/api/playlist/subscribe",
                JsonObject().apply { put("id", params.v("id")) }, cacheable = false
            )
            "/user/playlist" -> OfficialCall(
                "user_playlist", "/api/user/playlist",
                JsonObject().apply {
                    put("uid", params.v("uid"))
                    putInt("limit", params.v("limit"), 100)
                    putInt("offset", params.v("offset"), 0)
                }, cacheable = false
            )
            "/user/record" -> OfficialCall(
                "user_record", "/api/v1/play/record",
                JsonObject().apply {
                    put("uid", params.v("uid"))
                    putInt("type", params.v("type"), 0)
                    putInt("offset", params.v("offset"), 0)
                    putBool("total", true)
                    putInt("limit", params.v("limit"), 120)
                }, OfficialCrypto.WEAPI, cacheable = false
            )
            "/likelist" -> OfficialCall(
                "likelist", "/api/song/like/get",
                JsonObject().apply { put("uid", params.v("uid")) }, cacheable = false
            )
            "/like" -> OfficialCall(
                "like", "/api/radio/like",
                JsonObject().apply {
                    addProperty("alg", "itembased")
                    addProperty("trackId", params.v("id").orEmpty())
                    putBool("like", params.v("like") != "false")
                    addProperty("time", "3")
                }, OfficialCrypto.WEAPI, cacheable = false
            )

            // ---------------- Cloud ----------------
            "/user/cloud" -> OfficialCall(
                "user_cloud", "/api/v1/cloud/get",
                JsonObject().apply {
                    putInt("limit", params.v("limit"), 200)
                    putInt("offset", params.v("offset"), 0)
                }, cacheable = false
            )
            "/user/cloud/del" -> OfficialCall(
                "user_cloud_del", "/api/cloud/del",
                JsonObject().apply { put("id", params.v("id")) }, cacheable = false
            )
            "/cloud/match" -> OfficialCall(
                "cloud_match", "/api/cloud/user/song/match",
                JsonObject().apply {
                    put("uid", params.v("uid"))
                    put("sid", params.v("sid") ?: params.v("id"))
                    put("asid", params.v("asid") ?: params.v("mid"))
                }, cacheable = false
            )

            // ---------------- DJ / Radio ----------------
            // /dj/sublist 是 NeteaseCloudMusicApi 的扩展路径，官方没有 /api/dj/sublist，
            // 直译会返回「接口未找到!」。对齐 SPlayer-Next 官方协议：weapi 订阅电台列表。
            "/dj/sublist" -> OfficialCall(
                "dj_sublist", "/api/djradio/get/subed",
                JsonObject().apply {
                    putInt("limit", params.v("limit"), 50)
                    putInt("offset", params.v("offset"), 0)
                    putBool("total", true)
                }, OfficialCrypto.WEAPI, cacheable = false
            )
            "/dj/catelist" -> OfficialCall(
                "dj_catelist", "/api/djradio/category/get", JsonObject(),
                OfficialCrypto.WEAPI
            )
            "/dj/recommend" -> OfficialCall(
                "dj_recommend", "/api/djradio/recommend/v1", JsonObject(),
                OfficialCrypto.WEAPI
            )
            "/dj/toplist" -> OfficialCall(
                "dj_toplist", "/api/djradio/hot",
                JsonObject().apply {
                    put("cateId", params.v("type") ?: "hot")
                    putInt("limit", params.v("limit"), 20)
                    putInt("offset", params.v("offset"), 0)
                }, OfficialCrypto.WEAPI
            )
            "/dj/detail" -> OfficialCall(
                "dj_detail", "/api/dj/radio/detail",
                JsonObject().apply { put("id", params.v("rid") ?: params.v("id")) },
                OfficialCrypto.WEAPI
            )
            "/dj/program" -> OfficialCall(
                "dj_program", "/api/dj/program/byradio",
                JsonObject().apply {
                    put("radioId", params.v("rid") ?: params.v("id"))
                    putInt("limit", params.v("limit"), 30)
                    putInt("offset", params.v("offset"), 0)
                    putBool("asc", false)
                }, OfficialCrypto.WEAPI
            )
            "/dj/program/detail" -> OfficialCall(
                "dj_program_detail", "/api/dj/program/detail",
                JsonObject().apply { put("id", params.v("id")) },
                OfficialCrypto.WEAPI
            )
            "/dj/sub" -> OfficialCall(
                "dj_sub",
                if (params.v("t") == "0") "/api/dj/sub/cancel" else "/api/dj/sub",
                JsonObject().apply { put("id", params.v("rid") ?: params.v("id")) },
                OfficialCrypto.WEAPI, cacheable = false
            )

            // ---------------- Comments ----------------
            "/comment/music", "/comment/album", "/comment/playlist", "/comment/mv", "/comment/new" -> {
                // /comment/new 是 NeteaseCloudMusicApi 的扩展路径，官方没有 /api/comment/new，
                // 直接打过去会返回「接口未找到」。按 type 映射到官方 resource/comments 接口；
                // 官方响应没有 data 包裹，业务层同时兼容 data 与顶层两种结构。
                val type = when (p) {
                    "/comment/mv" -> "R_MV_"
                    "/comment/album" -> "R_AL_"
                    "/comment/playlist" -> "A_PL_0_"
                    else -> {
                        val numeric = when (params.v("type")) {
                            "1" -> "R_MV_"
                            "2" -> "R_AL_"
                            "3" -> "A_PL_0_"
                            else -> "R_SO_4_"
                        }
                        numeric
                    }
                }
                val id = params.v("id").orEmpty()
                val pageNo = params.v("pageNo")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val pageSize = params.v("pageSize")?.toIntOrNull() ?: params.v("limit")?.toIntOrNull() ?: 30
                OfficialCall(
                    "comment_music", "/api/v1/resource/comments/$type$id",
                    JsonObject().apply {
                        put("rid", id)
                        putInt("limit", pageSize.toString(), 30)
                        putInt("offset", ((pageNo - 1) * pageSize).toString(), 0)
                        putInt("beforeTime", null, 0)
                    }
                )
            }
            "/comment" -> unsupported("comment")

            // ---------------- MV / Artist / Album ----------------
            "/mv/detail" -> OfficialCall(
                "mv_detail", "/api/mv/detail",
                JsonObject().apply { put("mvid", params.v("mvid") ?: params.v("id")) }
            )
            "/mv/url" -> OfficialCall(
                "mv_url", "/api/mv/url",
                JsonObject().apply {
                    put("id", params.v("id"))
                    putInt("r", params.v("r"), 1080)
                }
            )
            "/artist/detail", "/artists" -> OfficialCall(
                "artists", "/api/v1/artist/${params.v("id").orEmpty()}", JsonObject()
            )
            "/artist/songs" -> OfficialCall(
                "artist_songs", "/api/v1/artist/songs",
                JsonObject().apply {
                    put("id", params.v("id"))
                    addProperty("private_cloud", "true")
                    putInt("work_type", null, 1)
                    put("order", params.v("order") ?: "hot")
                    putInt("offset", params.v("offset"), 0)
                    putInt("limit", params.v("limit"), 50)
                }
            )
            "/artist/album", "/artist/albums" -> OfficialCall(
                "artist_album", "/api/artist/albums/${params.v("id").orEmpty()}",
                JsonObject().apply {
                    putInt("limit", params.v("limit"), 30)
                    putInt("offset", params.v("offset"), 0)
                    putBool("total", true)
                }
            )
            "/artist/sub" -> OfficialCall(
                "artist_sub",
                if (params.v("t") == "0") "/api/artist/unsub" else "/api/artist/sub",
                JsonObject().apply {
                    put("artistId", params.v("id"))
                    val id = params.v("id").orEmpty()
                    addProperty("artistIds", "[$id]")
                }, cacheable = false
            )
            "/album" -> OfficialCall(
                "album", "/api/v1/album/${params.v("id").orEmpty()}", JsonObject()
            )
            "/album/new" -> OfficialCall(
                "album_new", "/api/album/new",
                JsonObject().apply {
                    addProperty("area", "ALL")
                    putInt("offset", params.v("offset"), 0)
                    putBool("total", true)
                    putInt("limit", params.v("limit"), 30)
                }
            )
            "/personal_fm", "/personal/fm" -> OfficialCall(
                "personal_fm", "/api/v1/radio/get", JsonObject(), cacheable = false
            )
            "/fm_trash" -> OfficialCall(
                "fm_trash", "/api/radio/trash/add",
                JsonObject().apply {
                    put("songId", params.v("id"))
                    addProperty("alg", "RT")
                    putInt("time", params.v("time"), 25)
                }, cacheable = false
            )
            "/top/artists" -> OfficialCall(
                "top_artists", "/api/artist/top",
                JsonObject().apply { putInt("limit", params.v("limit"), 50) }
            )

            // 明确不属于网易云官方接口的扩展能力，直接失败而不是打到官方域名。
            else -> {
                if (p.contains("qqmusic") || p.contains("unblock") || p.contains("/api/qqmusic")) {
                    unsupported("unsupported_${p.trimStart('/').replace('/', '_')}")
                } else if (p.startsWith("/api/")) {
                    val data = JsonObject()
                    params.forEach { (k, v) -> data.put(k, v) }
                    OfficialCall(
                        p.trimStart('/').replace('/', '_'), p, data,
                        cacheable = !p.contains("login") && !p.contains("like") &&
                            !p.contains("sub") && !p.contains("scrobble")
                    )
                } else {
                    val data = JsonObject()
                    params.forEach { (k, v) -> data.put(k, v) }
                    OfficialCall(
                        p.trimStart('/').replace('/', '_'), "/api$p", data,
                        cacheable = !p.contains("login") && !p.contains("like")
                    )
                }
            }
        }
    }

    private fun cookieMap(): MutableMap<String, String> {
        val map = LinkedHashMap<String, String>()
        cookieJar.cookieHeader().split(";").forEach { part ->
            val pair = part.trim().split("=", limit = 2)
            if (pair.size == 2 && pair[0].isNotBlank()) map[pair[0]] = pair[1]
        }
        return map
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun buildHeader(cookie: Map<String, String>): JsonObject = JsonObject().apply {
        addProperty("osver", "14")
        addProperty("deviceId", deviceId)
        addProperty("os", "android")
        addProperty("appver", "9.0.90")
        addProperty("versioncode", "140")
        addProperty("mobilename", "")
        addProperty("buildver", "1400000000")
        addProperty("resolution", "1920x1080")
        addProperty("__csrf", cookie["__csrf"].orEmpty())
        addProperty("channel", "distribution")
        addProperty("requestId", "${System.currentTimeMillis()}_${(1000..9999).random()}")
        cookie["MUSIC_U"]?.let { addProperty("MUSIC_U", it) }
        cookie["MUSIC_A"]?.let { addProperty("MUSIC_A", it) }
        addProperty("NMTID", cookie["NMTID"] ?: nmtid)
        addProperty("_ntes_nuid", cookie["_ntes_nuid"] ?: nuid)
    }

    private fun cookieString(header: JsonObject, base: Map<String, String>): String {
        val map = LinkedHashMap<String, String>(base)
        header.entrySet().forEach { map[it.key] = it.value.asString }
        // 对齐参考项目：所有请求注入同一套稳定设备指纹，让验证码发送与登录会话一致。
        if (!map.containsKey("_ntes_nuid")) map["_ntes_nuid"] = nuid
        if (!map.containsKey("_ntes_nnid")) map["_ntes_nnid"] = nnid
        if (!map.containsKey("WNMCID")) map["WNMCID"] = wnmcid
        if (!map.containsKey("NMTID")) map["NMTID"] = nmtid
        if (!map.containsKey("deviceId")) map["deviceId"] = deviceId
        map["__remember_me"] = "true"
        map["ntes_kaola_ad"] = "1"
        map["WEVNSM"] = "1.0.0"
        map["os"] = "android"
        map["osver"] = "14"
        map["appver"] = "9.0.90"
        return map.entries.joinToString("; ") { "${encode(it.key)}=${encode(it.value)}" }
    }

    /** 执行官方 API 请求，返回原始业务 JSON。 */
    fun execute(call: OfficialCall): JsonObject {
        call.synthetic?.let { return it }

        val cookies = cookieMap()
        val requestBuilder = Request.Builder()
        val formBuilder = FormBody.Builder()

        when (call.crypto) {
            OfficialCrypto.EAPI -> {
                val data = runCatching { parseJson(call.data.toString()) }.getOrDefault(JsonObject())
                val header = buildHeader(cookies)
                data.add("header", header)
                val encrypted = NeteaseCrypto.eapi(call.path, data.toString())
                formBuilder.add("params", encrypted)
                requestBuilder
                    .url("$EAPI_DOMAIN/eapi/${call.path.removePrefix("/api/")}")
                    .header("User-Agent", API_USER_AGENT)
                    .header("Cookie", cookieString(header, cookies))
            }
            OfficialCrypto.WEAPI -> {
                val data = runCatching { parseJson(call.data.toString()) }.getOrDefault(JsonObject())
                data.addProperty("csrf_token", cookies["__csrf"].orEmpty())
                val (params, encSecKey) = NeteaseCrypto.weapi(data.toString())
                formBuilder.add("params", params)
                formBuilder.add("encSecKey", encSecKey)
                requestBuilder
                    .url("$WEB_DOMAIN/weapi/${call.path.removePrefix("/api/")}")
                    .header("User-Agent", webUserAgent)
                    .header("Referer", "$WEB_DOMAIN/")
                    .header("Cookie", cookieString(JsonObject(), cookies))
            }
            OfficialCrypto.API -> {
                call.data.entrySet().forEach { formBuilder.add(it.key, it.value.asString) }
                requestBuilder
                    .url("$API_DOMAIN${call.path}")
                    .header("User-Agent", API_USER_AGENT)
                    .header("Cookie", cookieString(JsonObject(), cookies))
            }
        }

        val realIp = realIpProvider().trim()
        if (realIp.isNotBlank()) {
            requestBuilder.header("X-Real-IP", realIp).header("X-Forwarded-For", realIp)
        }

        val request = requestBuilder
            .header("Content-Type", "application/x-www-form-urlencoded")
            .post(formBuilder.build())
            .build()

        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val json = runCatching { parseJson(text) }.getOrNull()
                ?: throw ApiException(response.code, "官方 API 响应无法解析 (${response.code})")
            // 登录态接口通过 Set-Cookie 下发 MUSIC_U / __csrf，OkHttp CookieJar 会自动保存；
            // 这里额外兼容部分接口只在 JSON 中返回 cookie 字符串的情况。
            json.strOrNull("cookie")?.takeIf { it.isNotBlank() }?.let(cookieJar::setCookieString)
            response.headers("Set-Cookie").forEach { raw ->
                val pair = raw.substringBefore(";").trim().split("=", limit = 2)
                if (pair.size == 2 && pair[0].isNotBlank()) {
                    cookieJar.setCookieString("${pair[0]}=${pair[1]}")
                }
            }
            return json
        }
    }
}
