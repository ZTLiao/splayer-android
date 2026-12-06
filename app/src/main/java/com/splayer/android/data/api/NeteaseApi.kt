package com.splayer.android.data.api

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.splayer.android.data.model.Album
import com.splayer.android.data.model.AlbumRef
import com.splayer.android.data.model.Artist
import com.splayer.android.data.model.ArtistRef
import com.splayer.android.data.model.Banner
import com.splayer.android.data.model.CloudSong
import com.splayer.android.data.model.Comment
import com.splayer.android.data.model.HomeData
import com.splayer.android.data.model.LyricDoc
import com.splayer.android.data.model.Mv
import com.splayer.android.data.model.Playlist
import com.splayer.android.data.model.Quality
import com.splayer.android.data.model.SearchResult
import com.splayer.android.data.model.SearchSuggestion
import com.splayer.android.data.model.Song
import com.splayer.android.data.model.UserProfile
import com.splayer.android.data.model.arr
import com.splayer.android.data.model.bool
import com.splayer.android.data.model.firstLong
import com.splayer.android.data.model.firstObject
import com.splayer.android.data.model.firstString
import com.splayer.android.data.model.int
import com.splayer.android.data.model.long
import com.splayer.android.data.model.obj
import com.splayer.android.data.model.objList
import com.splayer.android.data.model.objOrNull
import com.splayer.android.data.model.parseJson
import com.splayer.android.data.model.str
import com.splayer.android.data.model.strOrNull
import com.splayer.android.data.prefs.PersistentCookieJar
import com.splayer.android.data.prefs.SettingsStore
import com.splayer.android.lyric.LyricParser
import com.splayer.android.lyric.TtmlParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, message: String) : Exception(message)

private val PUBLIC_BASES = listOf(
    "https://neteasecloudmusicapi-main-api.vercel.app",
    "https://ncm-api.vercel.app",
    "https://musicapi.uncley.cc"
)

/** AMLL TTML DB 默认镜像，与 SPlayer 设置中的默认值一致 */
private const val AMLL_TTML_SERVER = "https://amlldb.bikonoo.com/ncm-lyrics/%s.ttml"

class NeteaseApi(
    private val settingsStore: SettingsStore,
    val cookieJar: PersistentCookieJar,
    private val apiCache: com.splayer.android.util.ApiCache? = null
) {
    internal val client = OkHttpClient.Builder()
        .dns(com.splayer.android.util.DohDns.shared)
        .cookieJar(cookieJar)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .connectionPool(okhttp3.ConnectionPool(8, 5, TimeUnit.MINUTES))
        .build()

    internal val userAgent = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    private val responseCache = object : LinkedHashMap<String, Pair<Long, JsonObject>>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, JsonObject>>?): Boolean = size > 200
    }
    // SPlayer-Next 官方 API 内存缓存 2 分钟 + LRU 200；磁盘缓存仅作为冷启动兜底
    private val cacheTtl = 2 * 60 * 1000L

    private val officialApi = NeteaseOfficialApi(client, cookieJar, userAgent) {
        settingsStore.settings.value.realIp
    }

    private fun useOfficialApi(): Boolean {
        val configured = baseUrl
        return configured.isBlank() || configured in PUBLIC_BASES ||
            configured == "https://music.163.com" || configured == "https://interface.music.163.com"
    }

    private fun shouldCache(path: String): Boolean = !listOf(
        "/login", "/captcha", "/logout", "/comment", "/resource/like", "/like",
        "/subscribe", "/artist/sub", "/scrobble", "/daily", "/yunbei", "/cloud",
        "/playlist/delete", "/playlist/update", "/playlist/tracks", "/playlist/create",
        "/playlist/privacy", "/playlist/count", "/fm_trash", "/recommend/songs/dislike",
        "/song/order/update", "/user/cloud/del", "/dj/sub", "/album/sub", "/artist/subscribe"
    ).any { path.contains(it) }

    val baseUrl: String get() = settingsStore.settings.value.apiBaseUrl.trim().trimEnd('/')

    fun hasApi(): Boolean = useOfficialApi() || baseUrl.isNotBlank()

    private fun candidateBases(): List<String> {
        val primary = baseUrl
        if (primary.isBlank()) return emptyList()
        if (!cookieJar.hasLogin() && primary in PUBLIC_BASES) {
            return (listOf(primary) + PUBLIC_BASES.filter { it != primary }).distinct()
        }
        return listOf(primary)
    }

    private fun urlOf(base: String, path: String, params: Map<String, String>): HttpUrl {
        val parsed = base.toHttpUrlOrNull() ?: throw ApiException(-1, "API 地址格式不正确")
        val builder = parsed.newBuilder().addPathSegments(path.trimStart('/'))
        params.forEach { (k, v) -> if (v.isNotEmpty()) builder.addQueryParameter(k, v) }
        builder.addQueryParameter("timestamp", System.currentTimeMillis().toString())
        val ip = settingsStore.settings.value.realIp.trim()
        if (ip.isNotEmpty()) builder.addQueryParameter("realIP", ip)
        return builder.build()
    }

    private fun request(
        method: String,
        path: String,
        params: Map<String, String> = emptyMap(),
        body: okhttp3.RequestBody? = null
    ): JsonObject {
        if (useOfficialApi()) return requestOfficial(method, path, params, body)
        val bases = candidateBases()
        if (bases.isEmpty()) throw ApiException(-1, "请先在设置中配置网易云 API 地址")
        // 缓存 key 不含 timestamp（timestamp 每次都变，含它会使缓存永久失效）
        val cacheKey = if (method == "GET" && shouldCache(path)) {
            path + params.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }
        } else null

        // 1) 内存缓存
        if (cacheKey != null) {
            synchronized(responseCache) {
                responseCache[cacheKey]?.let { (time, json) ->
                    if (System.currentTimeMillis() - time < cacheTtl) return json
                    responseCache.remove(cacheKey)
                }
            }
            // 2) 磁盘缓存（冷启动命中，避免首页全部重发）
            apiCache?.get(cacheKey)?.let { raw ->
                runCatching { parseJson(raw) }.getOrNull()?.let { json ->
                    synchronized(responseCache) {
                        responseCache[cacheKey] = System.currentTimeMillis() to json
                    }
                    return json
                }
            }
        }

        var lastError: Exception? = null
        // 3) 网络请求：节点降级 + 单节点内重试（对齐 SPlayer axios-retry 3 次）
        for (base in bases) {
            repeat(RETRY_COUNT) { attempt ->
                if (lastError != null && attempt > 0) Thread.sleep(150L * attempt)
                try {
                    val json = requestOnce(base, method, path, params, body)
                    if (cacheKey != null) {
                        synchronized(responseCache) {
                            responseCache[cacheKey] = System.currentTimeMillis() to json
                        }
                        apiCache?.put(cacheKey, json.toString(), cacheTtlOf(path))
                    }
                    lastError = null
                    return json
                } catch (e: ApiException) {
                    lastError = e
                    // 4xx 业务错误不重试；5xx 换节点
                    if (e.code in 400..499 && e.code !in 500..599) throw e
                    return@repeat
                } catch (e: java.io.IOException) {
                    lastError = e
                }
            }
            if (lastError is ApiException && (lastError as ApiException).code in 400..499) throw lastError!!
        }
        val detail = lastError?.message.orEmpty()
        // 网络失败时，若有过期磁盘缓存则降级返回，保证首页仍能展示内容
        if (cacheKey != null) {
            apiCache?.getStale(cacheKey)?.let { raw ->
                runCatching { parseJson(raw) }.getOrNull()?.let { return it }
            }
        }
        val hint = if (detail.contains("resolve host", true) || detail.contains("Unable to resolve", true)) {
            "域名解析失败，已尝试 DoH 解析。请检查网络，或在设置中更换 API 地址。($detail)"
        } else {
            detail.ifBlank { "API 请求失败，请检查网络或在设置中更换 API 地址" }
        }
        throw ApiException(-1, hint)
    }

    private fun formAsMap(body: okhttp3.RequestBody?): Map<String, String> {
        if (body !is FormBody) return emptyMap()
        return (0 until body.size).associate { body.name(it) to body.value(it) }
    }

    /**
     * SPlayer-Next 官方 API 通道：直连网易云官方域名。
     * 缓存 key 不含 timestamp，且只缓存业务 code=200 的响应。
     */
    private fun requestOfficial(
        method: String,
        path: String,
        params: Map<String, String>,
        body: okhttp3.RequestBody?
    ): JsonObject {
        val merged = params + formAsMap(body)
        val call = officialApi.map(path, merged)
        val cacheKey = if (call.cacheable && officialApi.isCacheable(call.name)) {
            officialApi.cacheKey(call, merged)
        } else null

        if (cacheKey != null) {
            synchronized(responseCache) {
                responseCache[cacheKey]?.let { (time, json) ->
                    if (System.currentTimeMillis() - time < cacheTtl) return json
                    responseCache.remove(cacheKey)
                }
            }
            apiCache?.get(cacheKey)?.let { raw ->
                runCatching { parseJson(raw) }.getOrNull()?.let { json ->
                    synchronized(responseCache) { responseCache[cacheKey] = System.currentTimeMillis() to json }
                    return json
                }
            }
        }

        var lastError: Exception? = null
        repeat(RETRY_COUNT) { attempt ->
            if (attempt > 0) Thread.sleep(150L * attempt)
            try {
                val json = officialApi.execute(call)
                val code = json.int("code", 200)
                val special = code in 800..803
                // 301 是官方接口的「需要登录」语义，交给业务层决定降级策略
                if (code in 400..599 && !special) {
                    val msg = json.firstString("message", "msg").ifBlank { "官方 API 请求失败 ($code)" }
                    throw ApiException(code, msg)
                }
                if (cacheKey != null && code == 200) {
                    synchronized(responseCache) { responseCache[cacheKey] = System.currentTimeMillis() to json }
                    apiCache?.put(cacheKey, json.toString(), com.splayer.android.util.ApiCache.TTL_SHORT)
                }
                lastError = null
                return json
            } catch (e: ApiException) {
                lastError = e
                if (e.code in 400..499 && e.code !in 800..803) throw e
            } catch (e: java.io.IOException) {
                lastError = e
            }
        }

        if (cacheKey != null) {
            apiCache?.getStale(cacheKey)?.let { raw ->
                runCatching { parseJson(raw) }.getOrNull()?.let { return it }
            }
        }
        val detail = lastError?.message.orEmpty()
        val hint = if (detail.contains("resolve host", true) || detail.contains("Unable to resolve", true)) {
            "官方 API 域名解析失败，已尝试 DoH 解析。请检查网络。($detail)"
        } else {
            detail.ifBlank { "官方 API 请求失败，请检查网络" }
        }
        throw ApiException(-1, hint)
    }

    private fun cacheTtlOf(path: String): Long = when {
        path.contains("banner") -> com.splayer.android.util.ApiCache.TTL_LONG
        path.contains("radar") || path.contains("playlist/detail") -> com.splayer.android.util.ApiCache.TTL_MEDIUM
        else -> com.splayer.android.util.ApiCache.TTL_SHORT
    }

    companion object {
        private const val RETRY_COUNT = 2
    }

    private fun requestOnce(
        base: String,
        method: String,
        path: String,
        params: Map<String, String>,
        body: okhttp3.RequestBody?
    ): JsonObject {
        val requestBuilder = Request.Builder()
            .url(urlOf(base, path, params))
            .header("User-Agent", userAgent)
            .header("Referer", "https://music.163.com/")
            .header("Origin", "https://music.163.com")
        if (method == "POST") {
            requestBuilder.post(body ?: FormBody.Builder().build())
        }
        client.newCall(requestBuilder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val json = runCatching { parseJson(text) }.getOrNull()
            if (!response.isSuccessful) {
                // 网易云 API 常用 301 表示「需要登录」，此时响应体仍是 JSON，需要把真实提示透出
                val apiCode = json?.int("code", response.code) ?: response.code
                val apiMessage = json?.firstString("message", "msg").orEmpty()
                if (json != null && apiMessage.isNotBlank()) {
                    throw ApiException(apiCode, apiMessage)
                }
                throw ApiException(response.code, "API 请求失败 (${response.code})")
            }
            if (json == null) throw ApiException(-2, "API 返回内容无法解析")
            val cookie = json.strOrNull("cookie")
            if (!cookie.isNullOrBlank()) cookieJar.setCookieString(cookie)
            return json
        }
    }

    suspend fun getRaw(path: String, params: Map<String, String> = emptyMap()): JsonObject =
        withContext(Dispatchers.IO) { request("GET", path, params) }

    suspend fun postRaw(path: String, params: Map<String, String> = emptyMap(), form: Map<String, String> = emptyMap()): JsonObject =
        withContext(Dispatchers.IO) {
            val builder = FormBody.Builder()
            form.forEach { (k, v) -> builder.add(k, v) }
            request("POST", path, params, builder.build())
        }

    private suspend fun get(path: String, params: Map<String, String> = emptyMap()): JsonObject =
        withContext(Dispatchers.IO) { request("GET", path, params) }

    private suspend fun post(path: String, params: Map<String, String> = emptyMap(), form: Map<String, String> = emptyMap()): JsonObject =
        withContext(Dispatchers.IO) {
            val builder = FormBody.Builder()
            form.forEach { (k, v) -> builder.add(k, v) }
            request("POST", path, params, builder.build())
        }

    private fun check(json: JsonObject): JsonObject {
        val code = json.int("code", 200)
        if (code != 200 && code != 800 && code != 801 && code != 802 && code != 803) {
            val data = json.obj("data")
            val msg = json.firstString("message", "msg")
                .ifBlank { data?.firstString("blockText", "message").orEmpty() }
                .ifBlank { "请求失败 ($code)" }
            throw ApiException(code, msg)
        }
        return json
    }

    // ---------------- Auth ----------------

    suspend fun loginStatus(): UserProfile? {
        val json = get("/login/status")
        val data = json.obj("data") ?: json
        val account = data.obj("account")
        if (account == null || account.long("id") == 0L) return null
        val profile = data.obj("profile")
        return if (profile != null) parseUser(profile) else UserProfile(id = account.long("id"))
    }

    suspend fun account(): UserProfile? {
        val json = check(get("/user/account"))
        val profile = json.obj("profile") ?: return null
        return parseUser(profile)
    }

    suspend fun userDetail(uid: Long): UserProfile {
        val json = get("/user/detail", mapOf("uid" to uid.toString()))
        return parseUser(json.obj("profile") ?: json)
    }

    // 登录统一走「我的 → 账号 → Cookie 导入」：扫码与手机号登录受网易云
    // 原生层风控限制（验证页要求官方 App 的 MNB 桥接），第三方客户端无法可靠完成，
    // 因此移除相关 API，仅保留 Cookie 登录能力。

    suspend fun logout(): Boolean {
        cookieJar.clear()
        return runCatching { check(get("/logout")); true }.getOrDefault(true)
    }

    suspend fun dailySignin(): String = withContext(Dispatchers.IO) {
        val endpoints = listOf(
            "/dailySignin" to mapOf("type" to "0"),
            "/daily_signin" to mapOf("type" to "0"),
            "/yunbei/sign" to emptyMap()
        )
        for ((path, params) in endpoints) {
            val result = runCatching { request("GET", path, params) }
            val json = result.getOrNull() ?: continue
            val code = json.int("code", 200)
            if (code in listOf(404, 405)) continue
            if (code == 200 || code == 301) {
                return@withContext json.firstString("message", "msg").ifBlank { "签到成功" }
            }
            throw ApiException(code, json.firstString("message", "msg").ifBlank { "签到失败" })
        }
        "当前 API 不支持签到接口"
    }

    // ---------------- Discover ----------------

    suspend fun recommendSongs(): List<Song> {
        val json = runCatching { get("/recommend/songs") }.getOrNull() ?: JsonObject()
        val code = json.int("code", 200)
        // 官方每日推荐需要登录；匿名态退回官方新歌推荐，避免首页空一块
        if (useOfficialApi() && code == 301) return personalizedNewSongs(30)
        check(json)
        val data = json.obj("data")
        val list = data?.objList("dailySongs").orEmpty().ifEmpty { data?.objList("recommendReasons").orEmpty() }
        return list.mapNotNull(::parseSong)
    }

    suspend fun recommendPlaylists(limit: Int = 12): List<Playlist> {
        if (useOfficialApi() && !cookieJar.hasLogin()) return personalizedPlaylists(limit)
        val json = get("/recommend/resource")
        return json.objList("recommend").take(limit).mapNotNull(::parsePlaylist)
    }

    suspend fun personalizedPlaylists(limit: Int = 12): List<Playlist> {
        val json = get("/personalized", mapOf("limit" to limit.toString()))
        return json.objList("result").mapNotNull(::parsePlaylist)
    }

    suspend fun personalizedNewSongs(limit: Int = 12): List<Song> {
        val json = get("/personalized/newsong", mapOf("limit" to limit.toString()))
        return json.objList("result").mapNotNull { item ->
            item.obj("song")?.let(::parseSong) ?: parseSong(item)
        }
    }

    suspend fun topPlaylists(cat: String = "全部", limit: Int = 12): List<Playlist> {
        // SPlayer-Next 首页用固定雷达歌单详情代替分类榜，匿名态也能稳定拿到数据
        if (useOfficialApi()) {
            return coroutineScope {
                NeteaseOfficialApi.RADAR_PLAYLIST_IDS.map { id ->
                    async { runCatching { playlistDetail(id.toLong()) }.getOrNull() }
                }.mapNotNull { it.await() }.take(limit)
            }
        }
        val json = get("/top/playlist", mapOf("cat" to cat, "limit" to limit.toString()))
        return json.objList("playlists").mapNotNull(::parsePlaylist)
    }

    suspend fun toplists(): List<Playlist> {
        val json = get("/toplist")
        return json.objList("list").mapNotNull(::parsePlaylist)
    }

    suspend fun banners(): List<Banner> {
        // SPlayer-Next 官方接口已不再使用 banner，避免为可选数据多等一个慢请求
        if (useOfficialApi()) return emptyList()
        val json = get("/banner", mapOf("type" to "0"))
        return json.objList("banners").mapNotNull { b ->
            val image = b.firstString("imageUrl", "pic")
            if (image.isBlank()) null else Banner(
                imageUrl = image,
                title = b.str("title"),
                targetId = b.firstLong("targetId", "target"),
                targetType = b.int("targetType"),
                url = b.strOrNull("url")
            )
        }
    }

    suspend fun homeData(): HomeData = coroutineScope {
        suspend fun <T> safe(block: suspend () -> T): T? = runCatching { block() }.getOrNull()
        val songs = async { safe { recommendSongs() } ?: emptyList() }
        val playlists = async { safe { recommendPlaylists() } ?: safe { personalizedPlaylists() } ?: emptyList() }
        val top = async { safe { topPlaylists(limit = 6) } ?: emptyList() }
        val newSongs = async { safe { personalizedNewSongs() } ?: emptyList() }
        val topList = async { safe { toplists() } ?: emptyList() }
        val bannerList = async { safe { banners() } ?: emptyList() }
        HomeData(
            recommendSongs = songs.await(),
            recommendPlaylists = playlists.await(),
            topPlaylists = top.await(),
            newSongs = newSongs.await(),
            toplists = topList.await(),
            banners = bannerList.await()
        )
    }

    suspend fun personalFm(): List<Song> {
        val json = runCatching { get("/personal_fm") }.getOrNull()
            ?: runCatching { get("/personal/fm") }.getOrNull() ?: return emptyList()
        return json.objList("data").mapNotNull(::parseSong)
    }

    // ---------------- Search ----------------

    suspend fun search(keywords: String, type: Int = 1, limit: Int = 30, offset: Int = 0): SearchResult {
        val json = check(get("/search", mapOf(
            "keywords" to keywords, "type" to type.toString(),
            "limit" to limit.toString(), "offset" to offset.toString()
        )))
        val result = json.obj("result") ?: json
        return SearchResult(
            songs = result.objList("songs").mapNotNull(::parseSong),
            artists = result.objList("artists").mapNotNull(::parseArtist),
            albums = result.objList("albums").mapNotNull(::parseAlbum),
            playlists = result.objList("playlists").mapNotNull(::parsePlaylist),
            mvs = (result.objList("mvs") + result.objList("videos")).mapNotNull(::parseMv),
            radios = (result.objList("radios") + result.objList("djRadios")).mapNotNull(::parseRadio)
        )
    }

    suspend fun searchSuggest(keywords: String): SearchSuggestion {
        val json = get("/search/suggest", mapOf("keywords" to keywords, "type" to "mobile"))
        val result = json.obj("result") ?: return SearchSuggestion()
        return SearchSuggestion(
            songs = result.objList("songs").mapNotNull(::parseSong),
            artists = result.objList("artists").mapNotNull(::parseArtist),
            albums = result.objList("albums").mapNotNull(::parseAlbum),
            keywords = result.arr("songs")?.mapNotNull { it.objOrNull()?.strOrNull("name") }.orEmpty()
        )
    }

    suspend fun hotSearch(): List<String> {
        val json = get("/search/hot/detail")
        return json.objList("data").mapNotNull { it.strOrNull("searchWord")?.takeIf(String::isNotBlank) }
    }

    suspend fun searchDefault(): String {
        val json = get("/search/default")
        return json.obj("data")?.str("showKeyword").orEmpty()
    }

    // ---------------- Songs / URLs / Lyrics ----------------

    suspend fun songDetail(ids: List<Long>): List<Song> {
        if (ids.isEmpty()) return emptyList()
        val json = check(get("/song/detail", mapOf("ids" to ids.joinToString(","))))
        return json.objList("songs").mapNotNull(::parseSong)
    }

    suspend fun songUrl(id: Long, quality: Quality = Quality.EXHIGH): String? = withContext(Dispatchers.IO) {
        songUrlBlocking(id, quality)
    }

    fun songUrlBlocking(id: Long, quality: Quality): String? {
        // 杜比全景声沿用旧版接口并传入特殊参数，与 SPlayer 保持一致
        if (quality == Quality.DOLBY) {
            val legacy = runCatching {
                request("GET", "/song/url", mapOf(
                    "id" to id.toString(), "br" to "999000", "immerseType" to "c51"
                ))
            }.getOrNull()
            legacy?.let(::extractUrl)?.let { return it }
        }
        val json = runCatching {
            request("GET", "/song/url/v1", mapOf("id" to id.toString(), "level" to quality.apiValue))
        }.getOrNull()
        val url = json?.let(::extractUrl)
        if (url != null) return url
        // 部分接口只实现了旧版 /song/url，做一次兜底
        val legacy = runCatching {
            request("GET", "/song/url", mapOf("id" to id.toString(), "br" to "320000"))
        }.getOrNull()
        legacy?.let(::extractUrl)?.let { return it }
        // 公共 API 对部分版权歌曲返回 404，改用 Meting 公共代理直接取音频地址
        return metingUrl(id)
    }

    /**
     * Meting 公共实例，对应 SPlayer 的 /api/unblock 思路：
     * 服务端解析版权受限歌曲并 302 跳转到可播放音频流，客户端无需自建服务。
     */
    private fun metingUrl(id: Long, br: Int = 320000): String =
        "https://api.injahow.cn/meting/?server=netease&type=url&id=$id&br=$br"

    private fun extractUrl(json: JsonObject): String? {
        val first = json.arr("data")?.firstOrNull()?.objOrNull() ?: return null
        return first.strOrNull("url")?.takeIf { it.isNotBlank() }
    }

    suspend fun songDownloadUrl(id: Long, quality: Quality): String? = withContext(Dispatchers.IO) {
        val json = runCatching {
            request("GET", "/song/download/url/v1", mapOf("id" to id.toString(), "level" to quality.apiValue))
        }.getOrNull() ?: return@withContext null
        extractUrl(json)
    }

    /**
     * 解锁灰色歌曲，对应 SPlayer 的 /api/unblock/{server} 代理。
     * 公共 API 实例不一定提供该能力，失败时由调用方回退。
     */
    suspend fun unlockSongUrl(
        id: Long,
        keyword: String,
        server: String = "netease",
        songName: String? = null,
        artist: String? = null
    ): String? = withContext(Dispatchers.IO) {
        val base = baseUrl.ifBlank { PUBLIC_BASES.first() }
        val parsed = base.toHttpUrlOrNull() ?: return@withContext null
        val builder = parsed.newBuilder().addPathSegments("api/unblock/$server")
        if (server == "netease") builder.addQueryParameter("id", id.toString())
        else {
            builder.addQueryParameter("keyword", keyword)
            songName?.let { builder.addQueryParameter("songName", it) }
            artist?.let { builder.addQueryParameter("artist", it) }
        }
        builder.addQueryParameter("timestamp", System.currentTimeMillis().toString())
        val json = runCatching {
            client.newCall(
                Request.Builder().url(builder.build()).header("User-Agent", userAgent).get().build()
            ).execute().use { response ->
                if (!response.isSuccessful) null else parseJson(response.body?.string().orEmpty())
            }
        }.getOrNull() ?: return@withContext null
        json.strOrNull("url")?.takeIf { it.startsWith("http") }
            ?: extractUrl(json)
    }

    /**
     * 从 AMLL TTML DB 获取逐行 / 逐字 TTML 歌词，对应 SPlayer 的 songLyricTTML。
     */
    suspend fun lyricTtml(id: Long): LyricDoc? = withContext(Dispatchers.IO) {
        val url = String.format(AMLL_TTML_SERVER, id)
        val text = runCatching {
            client.newCall(Request.Builder().url(url).header("User-Agent", userAgent).get().build())
                .execute().use { response ->
                    if (!response.isSuccessful) null else response.body?.string()
                }
        }.getOrNull() ?: return@withContext null
        TtmlParser.parse(text)
    }

    suspend fun lyric(id: Long, localPath: String? = null): LyricDoc = withContext(Dispatchers.IO) {
        if (localPath != null) {
            val sidecar = File(localPath).parentFile?.let { File(it, File(localPath).nameWithoutExtension + ".lrc") }
            if (sidecar?.exists() == true) {
                return@withContext LyricParser.parse(sidecar.readText(), null, null)
            }
        }
        val json = runCatching { request("GET", "/lyric/new", mapOf("id" to id.toString())) }.getOrNull()
            ?: runCatching { request("GET", "/lyric", mapOf("id" to id.toString())) }.getOrNull()
        if (json == null) return@withContext LyricDoc()
        val lrc = json.obj("lrc")?.strOrNull("lyric")
        val tlrc = json.obj("tlyric")?.strOrNull("lyric")
        val yrc = json.obj("yrc")?.strOrNull("lyric")
        val qrc = json.obj("qrc")?.strOrNull("lyric")
        val roma = json.obj("romalrc")?.strOrNull("lyric")
        LyricParser.parse(lrc, tlrc, yrc, roma, qrc)
    }

    suspend fun simiSongs(id: Long): List<Song> {
        val json = runCatching { get("/simi/song", mapOf("id" to id.toString())) }.getOrNull() ?: return emptyList()
        return json.objList("songs").mapNotNull(::parseSong)
    }

    // ---------------- Playlist ----------------

    suspend fun playlistDetail(id: Long): Playlist? {
        val json = check(get("/playlist/detail", mapOf("id" to id.toString())))
        return json.obj("playlist")?.let(::parsePlaylist)
    }

    suspend fun playlistTracks(id: Long, limit: Int = 1000, offset: Int = 0): List<Song> {
        val json = runCatching { get("/playlist/track/all", mapOf("id" to id.toString(), "limit" to limit.toString(), "offset" to offset.toString())) }.getOrNull()
        if (json != null) {
            val songs = json.objList("songs")
            if (songs.isNotEmpty()) return songs.mapNotNull(::parseSong)
        }
        val detail = get("/playlist/detail", mapOf("id" to id.toString()))
        return detail.obj("playlist")?.objList("tracks").orEmpty().mapNotNull(::parseSong)
    }

    suspend fun createPlaylist(name: String): Long {
        val json = check(get("/playlist/create", mapOf("name" to name)))
        return json.firstLong("id", "playlistId")
    }

    suspend fun updatePlaylist(id: Long, name: String, desc: String): Boolean {
        if (useOfficialApi()) {
            val renamed = runCatching {
                check(get("/playlist/update/name", mapOf("id" to id.toString(), "name" to name)))
            }.isSuccess
            val described = desc.isBlank() || runCatching {
                check(get("/playlist/update/desc", mapOf("id" to id.toString(), "desc" to desc)))
            }.isSuccess
            return renamed && described
        }
        return runCatching {
            check(get("/playlist/update", mapOf("id" to id.toString(), "name" to name, "desc" to desc)))
        }.recoverCatching {
            check(get("/playlist/update/name", mapOf("id" to id.toString(), "name" to name)))
        }.isSuccess
    }

    suspend fun renamePlaylist(id: Long, name: String): Boolean = runCatching {
        check(get("/playlist/update/name", mapOf("id" to id.toString(), "name" to name)))
    }.isSuccess

    suspend fun deletePlaylist(id: Long): Boolean = runCatching {
        check(get("/playlist/delete", mapOf("id" to id.toString())))
    }.isSuccess

    suspend fun addTracksToPlaylist(pid: Long, trackIds: List<Long>): Boolean = runCatching {
        check(get("/playlist/tracks", mapOf("op" to "add", "pid" to pid.toString(), "tracks" to trackIds.joinToString(","))))
    }.isSuccess

    suspend fun removeTracksFromPlaylist(pid: Long, trackIds: List<Long>): Boolean = runCatching {
        check(get("/playlist/tracks", mapOf("op" to "del", "pid" to pid.toString(), "tracks" to trackIds.joinToString(","))))
    }.isSuccess

    suspend fun subscribePlaylist(id: Long, subscribe: Boolean): Boolean = runCatching {
        check(get("/playlist/subscribe", mapOf("id" to id.toString(), "t" to if (subscribe) "1" else "2")))
    }.isSuccess

    suspend fun userPlaylists(uid: Long, limit: Int = 100): List<Playlist> {
        val json = check(get("/user/playlist", mapOf("uid" to uid.toString(), "limit" to limit.toString())))
        return json.objList("playlist").mapNotNull(::parsePlaylist)
    }

    suspend fun userRecord(uid: Long, allTime: Boolean = false): List<Song> {
        val json = get("/user/record", mapOf("uid" to uid.toString(), "type" to if (allTime) "0" else "1"))
        return json.objList(if (allTime) "allData" else "weekData").mapNotNull { it.obj("song")?.let(::parseSong) }
    }

    suspend fun likedSongIds(uid: Long): List<Long> {
        val json = runCatching { get("/likelist", mapOf("uid" to uid.toString())) }.getOrNull() ?: return emptyList()
        return json.arr("ids")?.mapNotNull { runCatching { it.asLong }.getOrNull() }.orEmpty()
    }

    suspend fun followArtist(id: Long, follow: Boolean): Boolean = runCatching {
        check(get("/artist/sub", mapOf("id" to id.toString(), "t" to if (follow) "1" else "0")))
    }.recoverCatching {
        check(get("/artist/subscribe", mapOf("id" to id.toString(), "t" to if (follow) "1" else "0")))
    }.isSuccess

    suspend fun yunbeiSignin(): String = withContext(Dispatchers.IO) {
        val endpoints = listOf("/yunbei/sign", "/yunbei/tasks/receipt")
        for (path in endpoints) {
            val json = runCatching { request("GET", path) }.getOrNull() ?: continue
            val code = json.int("code", 200)
            if (code == 404 || code == 405) continue
            if (code == 200) return@withContext json.firstString("message", "msg").ifBlank { "云贝签到成功" }
            throw ApiException(code, json.firstString("message", "msg").ifBlank { "云贝签到失败" })
        }
        "当前 API 不支持云贝签到"
    }

    suspend fun likeSong(id: Long, like: Boolean): Boolean = runCatching {
        check(get("/like", mapOf("id" to id.toString(), "like" to like.toString())))
    }.isSuccess

    // ---------------- Cloud ----------------

    suspend fun cloudSongs(limit: Int = 200, offset: Int = 0): List<CloudSong> {
        val json = check(get("/user/cloud", mapOf("limit" to limit.toString(), "offset" to offset.toString())))
        val list = json.objList("data")
        return list.mapNotNull { item ->
            val simple = item.obj("simpleSong") ?: item.obj("song")
            val song = simple?.let(::parseSong) ?: return@mapNotNull null
            CloudSong(
                song = song.copy(id = item.firstLong("songId", "id").takeIf { it > 0 } ?: song.id),
                fileName = item.firstString("fileName", "name"),
                fileSize = item.firstLong("fileSize", "size"),
                addTime = item.firstLong("addTime"),
                bitrate = item.int("bitrate"),
                matchCorrected = item.int("matchCorrected") == 1
            )
        }
    }

    suspend fun deleteCloudSong(id: Long): Boolean = runCatching {
        check(get("/user/cloud/del", mapOf("id" to id.toString())))
    }.isSuccess

    suspend fun matchCloudSong(sid: Long, uid: Long, asid: Long): Boolean = runCatching {
        check(get("/cloud/match", mapOf(
            "uid" to uid.toString(), "sid" to sid.toString(), "asid" to asid.toString()
        )))
    }.recoverCatching {
        // 部分旧版实现使用 id / mid 参数名
        check(get("/cloud/match", mapOf(
            "uid" to uid.toString(), "id" to sid.toString(), "mid" to asid.toString()
        )))
    }.isSuccess

    suspend fun uploadCloudSong(file: File, songId: Long? = null): JsonObject = withContext(Dispatchers.IO) {
        val base = baseUrl.ifBlank { throw ApiException(-1, "请先在设置中配置网易云 API 地址") }
        val urlBuilder = base.toHttpUrlOrNull()!!.newBuilder().addPathSegments("cloud")
            .addQueryParameter("timestamp", System.currentTimeMillis().toString())
        val bodyBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("songFile", file.name, file.asRequestBody("audio/*".toMediaType()))
        if (songId != null) bodyBuilder.addFormDataPart("songid", songId.toString())
        val request = Request.Builder().url(urlBuilder.build())
            .header("User-Agent", userAgent)
            .post(bodyBuilder.build()).build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw ApiException(response.code, "上传失败 (${response.code})")
            check(parseJson(text))
        }
    }

    // ---------------- Comments ----------------

    suspend fun comments(type: String, id: Long, limit: Int = 30, offset: Int = 0): List<Comment> {
        val path = when (type) {
            "mv" -> "/comment/mv"
            "album" -> "/comment/album"
            "playlist" -> "/comment/playlist"
            else -> "/comment/music"
        }
        val json = get(path, mapOf("id" to id.toString(), "limit" to limit.toString(), "offset" to offset.toString()))
        return (json.objList("hotComments") + json.objList("comments")).mapNotNull(::parseComment)
    }

    suspend fun sendComment(type: Int, id: Long, content: String): Boolean = runCatching {
        check(post("/comment", form = mapOf(
            "t" to "1", "type" to type.toString(), "id" to id.toString(), "content" to content
        )))
    }.isSuccess

    suspend fun likeComment(type: Int, commentId: Long, like: Boolean): Boolean = runCatching {
        check(get("/resource/like", mapOf(
            "t" to if (like) "1" else "0", "type" to type.toString(),
            "id" to commentId.toString()
        )))
    }.isSuccess

    // ---------------- MV / Artist / Album ----------------

    suspend fun mvDetail(id: Long): Mv? {
        val json = runCatching { get("/mv/detail", mapOf("mvid" to id.toString())) }.getOrNull() ?: return null
        return json.obj("data")?.let(::parseMv)
    }

    suspend fun mvUrl(id: Long, r: Int = 1080): String? {
        val json = runCatching { get("/mv/url", mapOf("id" to id.toString(), "r" to r.toString())) }.getOrNull() ?: return null
        return json.obj("data")?.strOrNull("url")
    }

    suspend fun artistDetail(id: Long): Artist? {
        val json = runCatching { get("/artist/detail", mapOf("id" to id.toString())) }.getOrNull()
        val direct = json?.obj("data")?.obj("artist")?.let(::parseArtist)
        if (direct != null && (direct.id == id || direct.id == 0L)) return direct
        val fallback = runCatching { get("/artists", mapOf("id" to id.toString())) }.getOrNull()
        return fallback?.obj("artist")?.let(::parseArtist) ?: direct
    }

    suspend fun artistSongs(id: Long, limit: Int = 50, offset: Int = 0, order: String = "hot"): List<Song> {
        val json = runCatching {
            get("/artist/songs", mapOf(
                "id" to id.toString(), "limit" to limit.toString(),
                "offset" to offset.toString(), "order" to order
            ))
        }.getOrNull() ?: return emptyList()
        return json.objList("songs").mapNotNull(::parseSong)
    }

    suspend fun artistAlbums(id: Long, limit: Int = 30): List<Album> {
        val json = runCatching { get("/artist/album", mapOf("id" to id.toString(), "limit" to limit.toString())) }.getOrNull()
            ?: runCatching { get("/artist/albums", mapOf("id" to id.toString(), "limit" to limit.toString())) }.getOrNull()
            ?: return emptyList()
        return (json.objList("hotAlbums") + json.objList("albums")).distinctBy { it.str("id") }.mapNotNull(::parseAlbum)
    }

    suspend fun album(id: Long): Pair<Album?, List<Song>> {
        val json = runCatching { get("/album", mapOf("id" to id.toString())) }.getOrNull() ?: return null to emptyList()
        return json.obj("album")?.let(::parseAlbum) to json.objList("songs").mapNotNull(::parseSong)
    }

    // ---------------- Parsers ----------------

    fun parseSong(o: JsonObject): Song? {
        val id = o.firstLong("id", "songId", "sid")
        if (id <= 0) return null
        val artistArray = o.arr("ar") ?: o.arr("artists") ?: o.arr("artist")
        val artists = artistArray?.mapNotNull { e ->
            val a = e.objOrNull() ?: return@mapNotNull null
            ArtistRef(id = a.long("id"), name = a.firstString("name", "nickname"))
        }.orEmpty().filter { it.name.isNotBlank() }
        val albumObj = o.firstObject("al", "album")
        val album = AlbumRef(
            id = albumObj?.firstLong("id", "albumId") ?: 0,
            name = albumObj?.firstString("name", "albumName").orEmpty().ifBlank { o.firstString("albumName", "album") },
            coverUrl = albumObj?.firstString("picUrl", "blurPicUrl", "coverUrl").orEmpty().ifBlank { null }
        )
        val duration = o.firstLong("dt", "duration", "length")
        val alias = o.arr("alia")?.mapNotNull { it.objOrNull()?.strOrNull("name") ?: runCatching { it.asString }.getOrNull() }.orEmpty()
        val trans = o.arr("tns")?.firstOrNull()?.let { runCatching { it.asString }.getOrNull() }
        val privilege = o.obj("privilege")
        val st = privilege?.int("st") ?: o.int("st", 0)
        val fee = privilege?.int("fee") ?: o.int("fee", 0)
        return Song(
            id = id,
            name = o.firstString("name", "songName").ifBlank { "未知歌曲" },
            artists = artists,
            album = album,
            duration = duration,
            mvId = o.firstLong("mv", "mvid"),
            alias = alias,
            translatedName = trans?.takeIf { it.isNotBlank() },
            fee = fee,
            available = st >= 0,
            coverUrl = o.firstString("picUrl", "coverUrl", "img1v1Url").takeIf { it.isNotBlank() } ?: album.coverUrl,
            fileSize = o.firstLong("size", "fileSize"),
            explicit = o.bool("explicit") || o.firstString("name", "songName").contains("[Explicit]", true) ||
                (o.obj("privilege")?.bool("explicit") == true)
        )
    }

    fun parseUser(o: JsonObject): UserProfile = UserProfile(
        id = o.long("userId").takeIf { it > 0 } ?: o.long("id"),
        nickname = o.firstString("nickname", "userName"),
        avatarUrl = o.firstString("avatarUrl", "avatar", "picUrl").takeIf { it.isNotBlank() },
        backgroundUrl = o.strOrNull("backgroundUrl"),
        signature = o.strOrNull("signature"),
        vipType = o.int("vipType"),
        level = o.int("level"),
        follows = o.int("follows"),
        fans = o.int("fans"),
        playlistCount = o.int("playlistCount")
    )

    fun parsePlaylist(o: JsonObject): Playlist = Playlist(
        id = o.firstLong("id", "playlistId"),
        name = o.firstString("name", "title").ifBlank { "未命名歌单" },
        coverUrl = o.firstString("coverImgUrl", "picUrl", "coverUrl").takeIf { it.isNotBlank() },
        creatorName = o.obj("creator")?.firstString("nickname", "userName").orEmpty(),
        creatorId = o.obj("creator")?.firstLong("userId", "id") ?: 0,
        trackCount = o.int("trackCount"),
        description = o.strOrNull("description"),
        subscribed = o.bool("subscribed"),
        playCount = o.firstLong("playCount", "playcount"),
        createTime = o.firstLong("createTime"),
        updateTime = o.firstLong("updateTime")
    )

    fun parseArtist(o: JsonObject): Artist = Artist(
        id = o.firstLong("id", "artistId"),
        name = o.firstString("name", "artistName", "nickname"),
        coverUrl = o.firstString("picUrl", "avatar", "coverUrl", "cover", "img1v1Url").takeIf { it.isNotBlank() },
        avatarUrl = o.firstString("avatar", "avatarUrl", "img1v1Url").takeIf { it.isNotBlank() },
        albumSize = o.int("albumSize"),
        musicSize = o.int("musicSize"),
        alias = o.arr("alias")?.mapNotNull { runCatching { it.asString }.getOrNull() }.orEmpty(),
        briefDesc = o.strOrNull("briefDesc"),
        followed = o.bool("followed")
    )

    fun parseAlbum(o: JsonObject): Album {
        val artists = o.objList("artists").map { ArtistRef(it.long("id"), it.str("name")) }
        return Album(
            id = o.firstLong("id", "albumId"),
            name = o.firstString("name", "albumName"),
            artist = o.obj("artist")?.let { ArtistRef(it.long("id"), it.str("name")) }
                ?: artists.firstOrNull() ?: ArtistRef(),
            artists = artists,
            coverUrl = o.firstString("picUrl", "blurPicUrl", "coverUrl").takeIf { it.isNotBlank() },
            publishTime = o.firstLong("publishTime"),
            description = o.strOrNull("description"),
            trackCount = o.int("size").takeIf { it > 0 } ?: o.int("trackCount"),
            company = o.strOrNull("company"),
            subscribed = o.bool("subscribed")
        )
    }

    fun parseMv(o: JsonObject): Mv = Mv(
        id = o.firstLong("id", "mvid"),
        name = o.firstString("name", "title"),
        artistName = o.firstString("artistName", "nickname").ifBlank { o.obj("artist")?.str("name").orEmpty() },
        coverUrl = o.firstString("cover", "picUrl", "imgurl").takeIf { it.isNotBlank() },
        duration = o.firstLong("duration", "dt"),
        playCount = o.firstLong("playCount", "playcount")
    )

    fun parseComment(o: JsonObject): Comment {
        val user = o.obj("user")
        val replied = o.objList("beReplied").firstOrNull()?.obj("user")
        return Comment(
            id = o.firstLong("commentId", "id"),
            userId = user?.firstLong("userId", "id") ?: 0,
            nickname = user?.firstString("nickname", "userName").orEmpty(),
            avatarUrl = user?.firstString("avatarUrl", "avatar").takeIf { !it.isNullOrBlank() },
            content = o.str("content"),
            time = o.firstLong("time"),
            likedCount = o.int("likedCount"),
            liked = o.bool("liked"),
            repliedNickname = replied?.firstString("nickname"),
            replyCount = o.int("replyCount")
        )
    }
}