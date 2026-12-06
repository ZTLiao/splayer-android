package com.splayer.android.playback

import android.content.Context
import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import com.splayer.android.data.api.NeteaseApi
import com.splayer.android.data.api.PlatformApi
import com.splayer.android.data.model.Quality
import com.splayer.android.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.IOException

class PlayerDataSourceFactory(
    context: Context,
    private val api: NeteaseApi,
    private val qualityProvider: () -> Quality,
    private val platformApi: PlatformApi? = null
) {
    private val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent("Mozilla/5.0 (Linux; Android 14) SPlayer/1.0")
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(20_000)
        .setReadTimeoutMs(30_000)
        .setDefaultRequestProperties(
            mapOf(
                "Referer" to "https://music.163.com/",
                "User-Agent" to "Mozilla/5.0 (Linux; Android 14) SPlayer/1.0"
            )
        )

    private val baseFactory = DefaultDataSource.Factory(context, httpFactory)

    /** 下一首预解析的直链缓存，避免切歌时重复请求加密接口。 */
    private val urlCache = object : LinkedHashMap<String, String>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 24
    }

    val factory: DataSource.Factory = ResolvingDataSource.Factory(baseFactory) { dataSpec ->
        resolve(dataSpec)
    }

    private fun cacheKey(song: Song, quality: Quality): String =
        "${song.source}:${song.id}:${quality.apiValue}"

    @Synchronized
    private fun cached(song: Song, quality: Quality): String? = urlCache[cacheKey(song, quality)]

    @Synchronized
    private fun remember(song: Song, quality: Quality, url: String) {
        urlCache[cacheKey(song, quality)] = url
    }

    private fun resolveUrl(song: Song, quality: Quality): String? {
        val source = song.source
        if (source == "qqmusic" || source == "kugou") {
            val url = platformApi?.songUrlBlocking(source, song, quality.apiValue)
            if (!url.isNullOrBlank()) return url
            // 第三方平台受版权/登录限制时，按歌名匹配网易云音源兜底，保证可播放
            val fallback = runBlocking { api.search(song.name, 1, 5, 0) }.songs.firstOrNull()
                ?: return null
            for (candidate in Quality.fallbackChain(quality)) {
                val fallbackUrl = runBlocking { api.songUrl(fallback.id, candidate) }
                if (!fallbackUrl.isNullOrBlank()) return fallbackUrl
            }
            return null
        }
        for (candidate in Quality.fallbackChain(quality)) {
            val url = runBlocking { api.songUrl(song.id, candidate) }
            if (!url.isNullOrBlank()) return url
        }
        return null
    }

    /** 在后台提前解析下一首直链，切歌时直接命中缓存。 */
    suspend fun preload(song: Song, quality: Quality) = withContext(Dispatchers.IO) {
        if (song.isLocal || song.isSubsonic || song.source == "jellyfin" || song.source == "emby") return@withContext
        if (cached(song, quality) != null) return@withContext
        runCatching { resolveUrl(song, quality) }.getOrNull()?.let { remember(song, quality, it) }
    }

    private fun resolve(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        if (uri.scheme != "splayer") return dataSpec
        if (uri.host.orEmpty() != "song") return dataSpec
        val requested = Quality.from(uri.getQueryParameter("level") ?: qualityProvider().apiValue)
        val source = uri.getQueryParameter("source").orEmpty()
        val song = if (source == "qqmusic" || source == "kugou") {
            Song.fromJson(uri.getQueryParameter("payload")) ?: throw IOException("第三方音源信息缺失，请重新搜索")
        } else {
            Song(id = uri.lastPathSegment?.toLongOrNull() ?: throw IOException("无效的歌曲地址"))
        }
        cached(song, requested)?.let { return dataSpec.withUri(Uri.parse(it)) }
        val url = resolveUrl(song, requested)
        if (!url.isNullOrBlank()) {
            remember(song, requested, url)
            return dataSpec.withUri(Uri.parse(url))
        }
        throw IOException("该歌曲暂时无法播放，可能没有版权或需要登录")
    }
}
