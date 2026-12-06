package com.splayer.android.util

/**
 * 轻量多语言框架：中文 / 英文词条表，后续新增语言只需扩展此处。
 * 目前覆盖通用导航与设置标题，业务页面可按需逐步接入。
 */
object L10n {
    const val ZH = "zh"
    const val EN = "en"

    private val entries = mapOf(
        "settings" to ("设置" to "Settings"),
        "network" to ("网络与账号" to "Network & Account"),
        "playback" to ("播放" to "Playback"),
        "lyric" to ("歌词" to "Lyrics"),
        "streaming" to ("流媒体" to "Streaming"),
        "other" to ("其他" to "Other"),
        "search" to ("搜索" to "Search"),
        "songs" to ("歌曲" to "Songs"),
        "albums" to ("专辑" to "Albums"),
        "artists" to ("歌手" to "Artists"),
        "playlists" to ("歌单" to "Playlists"),
        "favorites" to ("我喜欢的音乐" to "Favorite Songs"),
        "history" to ("最近播放" to "Listening History"),
        "local" to ("本地音乐" to "Local Music"),
        "downloads" to ("已下载" to "Downloads"),
        "stats" to ("听歌统计" to "Listening Stats"),
        "language" to ("界面语言" to "App Language"),
        "home" to ("首页" to "Home"),
        "cloud" to ("云盘" to "Cloud"),
        "mine" to ("我的" to "Mine")
    )

    fun text(key: String, language: String): String =
        entries[key]?.let { if (language == EN) it.second else it.first } ?: key

    fun supported(): List<Pair<String, String>> = listOf(ZH to "简体中文", EN to "English")
}
