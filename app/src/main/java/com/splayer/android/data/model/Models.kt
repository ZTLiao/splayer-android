package com.splayer.android.data.model

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

data class ArtistRef(
    val id: Long = 0,
    val name: String = "",
    val avatarUrl: String? = null
)

data class AlbumRef(
    val id: Long = 0,
    val name: String = "",
    val coverUrl: String? = null
)

data class Song(
    val id: Long = 0,
    val name: String = "",
    val artists: List<ArtistRef> = emptyList(),
    val album: AlbumRef = AlbumRef(),
    val duration: Long = 0,
    val mvId: Long = 0,
    val alias: List<String> = emptyList(),
    val translatedName: String? = null,
    val fee: Int = 0,
    val available: Boolean = true,
    val coverUrl: String? = null,
    val streamUrl: String? = null,
    val source: String = "netease",
    val localPath: String? = null,
    val localUri: String? = null,
    val quality: String? = null,
    val fileSize: Long = 0,
    val addedAt: Long = 0,
    val subsonicServerId: String? = null,
    val subsonicSongId: String? = null,
    /** QQ 音乐 mid / 酷狗 hash 等非网易云数字 ID */
    val platformId: String = "",
    /** QQ 音乐 media_mid 等播放链接解析所需字段 / 酷狗 audio_id */
    val mediaId: String = "",
    /** 酷狗专辑 ID，播放链接解析需要 */
    val platformAlbumId: String = "",
    /** QQ 音乐数字歌曲 ID，歌词接口需要 */
    val platformNumericId: String = "",
    /** 显式内容（脏标）标记 */
    val explicit: Boolean = false
) {
    val artistText: String get() = artists.joinToString(" / ") { it.name }.ifBlank { "未知歌手" }
    val displayName: String get() = translatedName?.takeIf { it.isNotBlank() } ?: name
    val cover: String? get() = coverUrl ?: album.coverUrl
    val isLocal: Boolean get() = source == "local" || source == "download"
    val isSubsonic: Boolean get() = source == "subsonic"

    fun toJson(): String = Gson().toJson(this)

    companion object {
        fun fromJson(json: String?): Song? = runCatching {
            Gson().fromJson(json, Song::class.java)
        }.getOrNull()
    }
}

data class Playlist(
    val id: Long = 0,
    val name: String = "",
    val coverUrl: String? = null,
    val creatorName: String = "",
    val creatorId: Long = 0,
    val trackCount: Int = 0,
    val description: String? = null,
    val subscribed: Boolean = false,
    val playCount: Long = 0,
    val createTime: Long = 0,
    val updateTime: Long = 0,
    val isLocal: Boolean = false,
    val subsonicId: String? = null,
    val streamingId: String? = null
) {
    fun toJson(): String = Gson().toJson(this)
    companion object {
        fun fromJson(json: String?): Playlist? = runCatching {
            Gson().fromJson(json, Playlist::class.java)
        }.getOrNull()
    }
}

data class LocalPlaylist(
    val id: String = "",
    val name: String = "",
    val coverUrl: String? = null,
    val songs: List<Song> = emptyList(),
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val isFavorites: Boolean = false
)

data class UserProfile(
    val id: Long = 0,
    val nickname: String = "",
    val avatarUrl: String? = null,
    val backgroundUrl: String? = null,
    val signature: String? = null,
    val vipType: Int = 0,
    val level: Int = 0,
    val follows: Int = 0,
    val fans: Int = 0,
    val playlistCount: Int = 0
)

data class Album(
    val id: Long = 0,
    val name: String = "",
    val artist: ArtistRef = ArtistRef(),
    val artists: List<ArtistRef> = emptyList(),
    val coverUrl: String? = null,
    val publishTime: Long = 0,
    val description: String? = null,
    val trackCount: Int = 0,
    val company: String? = null,
    val subscribed: Boolean = false,
    val subsonicId: String? = null,
    val streamingId: String? = null
)

data class Artist(
    val id: Long = 0,
    val name: String = "",
    val coverUrl: String? = null,
    val avatarUrl: String? = null,
    val albumSize: Int = 0,
    val musicSize: Int = 0,
    val alias: List<String> = emptyList(),
    val briefDesc: String? = null,
    val followed: Boolean = false,
    val streamingId: String? = null
) {
    val displayName: String get() = (listOf(name) + alias).filter { it.isNotBlank() }.joinToString(" / ")
}

data class Comment(
    val id: Long = 0,
    val userId: Long = 0,
    val nickname: String = "",
    val avatarUrl: String? = null,
    val content: String = "",
    val time: Long = 0,
    val likedCount: Int = 0,
    val liked: Boolean = false,
    val repliedNickname: String? = null,
    val replyCount: Int = 0
)

data class Mv(
    val id: Long = 0,
    val name: String = "",
    val artistName: String = "",
    val coverUrl: String? = null,
    val duration: Long = 0,
    val playCount: Long = 0,
    val url: String? = null
)

data class SearchResult(
    val songs: List<Song> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val mvs: List<Mv> = emptyList(),
    val radios: List<Radio> = emptyList(),
    val videos: List<Video> = emptyList()
)

data class SearchSuggestion(
    val songs: List<Song> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
    val keywords: List<String> = emptyList()
)

data class HomeData(
    val recommendSongs: List<Song> = emptyList(),
    val recommendPlaylists: List<Playlist> = emptyList(),
    val topPlaylists: List<Playlist> = emptyList(),
    val newSongs: List<Song> = emptyList(),
    val toplists: List<Playlist> = emptyList(),
    val banners: List<Banner> = emptyList()
)

data class Banner(
    val imageUrl: String = "",
    val title: String = "",
    val targetId: Long = 0,
    val targetType: Int = 0,
    val url: String? = null
)

data class CloudSong(
    val song: Song,
    val fileName: String = "",
    val fileSize: Long = 0,
    val addTime: Long = 0,
    val bitrate: Int = 0,
    val matchCorrected: Boolean = false
)

enum class Quality(val apiValue: String, val labelZh: String, val labelEn: String) {
    STANDARD("standard", "标准", "Standard"),
    HIGHER("higher", "较高", "Higher"),
    EXHIGH("exhigh", "极高", "High"),
    LOSSLESS("lossless", "无损", "Lossless"),
    HIRES("hires", "Hi-Res", "Hi-Res"),
    JYEFFECT("jyeffect", "高清臻音", "Spatial"),
    SKY("sky", "沉浸环绕", "Sky"),
    DOLBY("dolby", "杜比全景", "Dolby"),
    JYMASTER("jymaster", "超清母带", "Master");

    companion object {
        fun from(value: String?): Quality = entries.firstOrNull { it.apiValue == value } ?: EXHIGH
        fun fallbackChain(q: Quality): List<Quality> {
            val ordered = listOf(STANDARD, HIGHER, EXHIGH, LOSSLESS, HIRES, JYEFFECT, SKY, DOLBY, JYMASTER)
            return ordered.filter { it.ordinal <= q.ordinal }.reversed()
        }
    }
}

enum class ThemeMode { LIGHT, DARK, AUTO }

data class LyricWord(val start: Long, val duration: Long, val text: String)

data class LyricLine(
    val index: Int,
    val time: Long,
    val text: String,
    val translation: String? = null,
    val words: List<LyricWord> = emptyList(),
    val endTime: Long = 0
) {
    val isWordByWord: Boolean get() = words.isNotEmpty()
}

data class LyricDoc(
    val lines: List<LyricLine> = emptyList(),
    val rawLrc: String = "",
    val hasTranslation: Boolean = false,
    val hasWordByWord: Boolean = false,
    val source: String = "none"
) {
    val isEmpty: Boolean get() = lines.isEmpty()
}

data class SubsonicServer(
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val username: String = "",
    val password: String = "",
    val lastUsed: Long = 0
)

data class StreamingServer(
    val id: String = "",
    val name: String = "",
    /** jellyfin 或 emby */
    val type: String = "jellyfin",
    val url: String = "",
    val username: String = "",
    val password: String = "",
    val accessToken: String = "",
    val userId: String = "",
    val connected: Boolean = false,
    val lastUsed: Long = 0
)

data class LastFmSession(
    val sessionKey: String = "",
    val username: String = "",
    val apiKey: String = "",
    val apiSecret: String = ""
)

data class DownloadTask(
    val id: String = "",
    val song: Song = Song(),
    val quality: Quality = Quality.EXHIGH,
    val progress: Int = 0,
    val state: DownloadState = DownloadState.QUEUED,
    val path: String? = null,
    val error: String? = null
)

enum class DownloadState { QUEUED, DOWNLOADING, DONE, FAILED, CANCELLED }

data class HistoryEntry(val song: Song, val playedAt: Long)
data class Radio(
    val id: Long = 0,
    val name: String = "",
    val coverUrl: String? = null,
    val description: String? = null,
    val programCount: Int = 0,
    val subCount: Long = 0,
    val category: String = "",
    val categoryId: Int = 0,
    val creatorName: String = "",
    val subscribed: Boolean = false
)

data class RadioProgram(
    val id: Long = 0,
    val name: String = "",
    val coverUrl: String? = null,
    val duration: Long = 0,
    val radioId: Long = 0,
    val radioName: String = "",
    val mainSong: Song? = null,
    val description: String? = null,
    val createTime: Long = 0,
    val listenerCount: Long = 0
)

data class Video(
    val id: Long = 0,
    val name: String = "",
    val coverUrl: String? = null,
    val artistName: String = "",
    val duration: Long = 0,
    val playCount: Long = 0,
    val description: String? = null,
    val publishTime: Long = 0,
    val type: String = "mv"
)

data class UserLevel(
    val level: Int = 0,
    val nowPlayCount: Long = 0,
    val nowLoginCount: Int = 0,
    val nextPlayCount: Long = 0,
    val nextLoginCount: Int = 0
)

data class UserSubcount(
    val likedSongs: Int = 0,
    val likedPlaylists: Int = 0,
    val subscribedAlbums: Int = 0,
    val subscribedArtists: Int = 0,
    val subscribedMvs: Int = 0,
    val subscribedDjs: Int = 0
)

data class WikiBlock(
    val code: String = "",
    val title: String = "",
    val items: List<String> = emptyList()
)

data class WikiData(
    val blocks: List<WikiBlock> = emptyList(),
    val story: String? = null
)
