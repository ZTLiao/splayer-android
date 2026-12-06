package com.splayer.android.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.splayer.android.data.model.LastFmSession
import com.splayer.android.data.model.Quality
import com.splayer.android.data.model.Song
import com.splayer.android.data.model.StreamingServer
import com.splayer.android.data.model.SubsonicServer
import com.splayer.android.data.model.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private val Context.settingsDataStore by preferencesDataStore(name = "splayer_settings")

data class Settings(
    val apiBaseUrl: String = "https://music.163.com",
    val realIp: String = "",
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val language: String = com.splayer.android.util.L10n.ZH,
    val dynamicColor: Boolean = false,
    val coverColor: Boolean = true,
    val localOnly: Boolean = false,
    val quality: Quality = Quality.EXHIGH,
    val downloadQuality: Quality = Quality.LOSSLESS,
    val fade: Boolean = true,
    val fadeSeconds: Int = 1,
    val automix: Boolean = false,
    val skipKeywords: String = "",
    val skipExplicit: Boolean = false,
    val immersiveMode: Boolean = false,
    val savedQueue: List<Song> = emptyList(),
    val savedQueueIndex: Int = 0,
    val playbackSpeed: Float = 1f,
    val pitchSemitones: Int = 0,
    val playerVisualStyle: Int = 0,
    val lyricFontScale: Float = 1f,
    val lyricTranslation: Boolean = true,
    val lyricTraditional: Boolean = false,
    val lyricWordByWord: Boolean = true,
    val lyricAutoScroll: Boolean = true,
    val floatingLyric: Boolean = false,
    val floatingLocked: Boolean = false,
    val floatingFontScale: Float = 1f,
    val statusBarLyric: Boolean = true,
    val scrobbleEnabled: Boolean = false,
    val lastFm: LastFmSession = LastFmSession(),
    val subsonicServers: List<SubsonicServer> = emptyList(),
    val lastSubsonicId: String = "",
    val streamingServers: List<StreamingServer> = emptyList(),
    val lastStreamingId: String = "",
    val recentSearches: List<String> = emptyList(),
    val showSpectrum: Boolean = true,
    val volumeNormalization: Boolean = false,
    // 专业音频链
    val eqEnabled: Boolean = false,
    val eqGains: String = "0,0,0,0,0,0,0,0,0,0",
    val targetLufs: Float = -14f,
    val limiterEnabled: Boolean = true,
    val pitchFine: Float = 0f,
    // 桌面能力 Android 形态
    val widgetLyric: Boolean = true,
    val listenBrainzToken: String = "",
    val remoteEnabled: Boolean = false,
    val remotePort: Int = 17890,
    val remoteToken: String = ""
)

class SettingsStore(context: Context, scope: CoroutineScope) {
    private val store = context.settingsDataStore
    private val gson = Gson()
    private val key = stringPreferencesKey("settings_json")

    private val _settings = MutableStateFlow(loadBlocking())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    init {
        scope.launch {
            store.data.collect { prefs ->
                val raw = prefs[key] ?: return@collect
                runCatching {
                    gson.fromJson(raw, Settings::class.java)
                }.getOrNull()?.let { parsed ->
                    if (parsed != _settings.value) _settings.value = parsed
                }
            }
        }
    }

    private fun loadBlocking(): Settings = runCatching {
        val raw = runBlocking { store.data.first()[key] }
        if (raw.isNullOrBlank()) Settings() else gson.fromJson(raw, Settings::class.java)
    }.getOrDefault(Settings())

    fun update(transform: (Settings) -> Settings) {
        val next = transform(_settings.value)
        _settings.value = next
        scopeLaunchWrite(next)
    }

    fun set(settings: Settings) {
        _settings.value = settings
        scopeLaunchWrite(settings)
    }

    private fun scopeLaunchWrite(value: Settings) {
        writeScope.launch {
            store.edit { it[key] = gson.toJson(value) }
        }
    }

    private val writeScope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    fun addRecentSearch(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        update { s ->
            s.copy(recentSearches = (listOf(q) + s.recentSearches.filter { it != q }).take(12))
        }
    }

    fun clearRecentSearches() = update { it.copy(recentSearches = emptyList()) }
}