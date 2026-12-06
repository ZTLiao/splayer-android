package com.splayer.android.di

import android.content.Context
import com.splayer.android.data.AccountRepository
import com.splayer.android.data.api.NeteaseApi
import com.splayer.android.data.api.PlatformApi
import com.splayer.android.data.lastfm.LastFmApi
import com.splayer.android.data.listenbrainz.ListenBrainzApi
import com.splayer.android.data.local.LocalMusicRepository
import com.splayer.android.data.local.PlaylistStore
import com.splayer.android.data.local.TagEditor
import com.splayer.android.data.prefs.PersistentCookieJar
import com.splayer.android.data.prefs.SettingsStore
import com.splayer.android.data.streaming.JellyfinApi
import com.splayer.android.data.subsonic.SubsonicApi
import com.splayer.android.lyric.LyricEngine
import com.splayer.android.lyric.LyricNotificationManager
import com.splayer.android.playback.DownloadManager
import com.splayer.android.playback.PlayerDataSourceFactory
import com.splayer.android.playback.PlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppContainer(val context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings = SettingsStore(context, appScope)
    val cookies = PersistentCookieJar(context)
    val apiCache = com.splayer.android.util.ApiCache(context)
    val api = NeteaseApi(settings, cookies, apiCache)
    val platformApi = PlatformApi(api.client)
    val playlists = PlaylistStore(context)
    val localMusic = LocalMusicRepository(context)
    val subsonic = SubsonicApi(settings)
    val streaming = JellyfinApi(settings)
    val lastFm = LastFmApi(settings)
    val listenBrainz = ListenBrainzApi(settings)
    val account = AccountRepository(api, cookies, playlists, settings)
    val tagEditor = TagEditor(context)
    val downloads = DownloadManager(context, api, settings, playlists)
    val playerDataSourceFactory = PlayerDataSourceFactory(context, api, { settings.settings.value.quality }, platformApi)
    val player = PlayerManager(context, api, settings, playlists, lastFm, subsonic, playerDataSourceFactory, listenBrainz)
    val lyrics = LyricEngine(context, api, settings, player, localMusic, platformApi)
    val lyricNotification = LyricNotificationManager(context, settings, player, lyrics)

    fun initialize() {
        if (settings.settings.value.floatingLyric) {
            com.splayer.android.lyric.FloatingLyricService.start(context)
        }
        com.splayer.android.widget.LyricWidgetUpdater.start(context)
        if (settings.settings.value.remoteEnabled) {
            com.splayer.android.remote.RemoteControlService.sync(context)
        }
    }
}