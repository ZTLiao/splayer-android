package com.splayer.android.data

import com.splayer.android.data.api.NeteaseApi
import com.splayer.android.data.local.PlaylistStore
import com.splayer.android.data.model.Playlist
import com.splayer.android.data.model.Song
import com.splayer.android.data.model.UserProfile
import com.splayer.android.data.prefs.PersistentCookieJar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AccountState(
    val user: UserProfile? = null,
    val playlists: List<Playlist> = emptyList(),
    val likedIds: Set<Long> = emptySet(),
    val loading: Boolean = false,
    val error: String? = null
) {
    val loggedIn: Boolean get() = user != null
}

class AccountRepository(
    private val api: NeteaseApi,
    private val cookies: PersistentCookieJar,
    private val store: PlaylistStore,
    private val settings: com.splayer.android.data.prefs.SettingsStore
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(AccountState())
    val state: StateFlow<AccountState> = _state.asStateFlow()

    init {
        if (cookies.hasLogin() && !settings.settings.value.localOnly) refresh()
    }

    fun refresh() {
        if (!api.hasApi() || settings.settings.value.localOnly) return
        _state.value = _state.value.copy(loading = true)
        scope.launch {
            runCatching {
                val user = api.account() ?: api.loginStatus()
                if (user == null) {
                    _state.value = AccountState()
                    return@runCatching
                }
                val playlists = api.userPlaylists(user.id, 200)
                val liked = api.likedSongIds(user.id).toSet()
                _state.value = AccountState(user = user, playlists = playlists, likedIds = liked)
            }.onFailure {
                _state.value = _state.value.copy(loading = false, error = it.message)
            }
        }
    }

    suspend fun logout() {
        api.logout()
        _state.value = AccountState()
    }

    suspend fun loginSuccess() {
        refresh()
        withContext(Dispatchers.IO) {
            // Wait briefly for the refresh coroutine to populate the profile.
            repeat(20) {
                if (_state.value.user != null) return@withContext
                kotlinx.coroutines.delay(150)
            }
        }
    }

    fun isLiked(id: Long): Boolean = _state.value.likedIds.contains(id)

    suspend fun toggleLike(song: Song): Boolean {
        val next = !store.isFavorite(song.id)
        store.toggleFavorite(song)
        if (_state.value.loggedIn && song.source == "netease") {
            runCatching {
                api.likeSong(song.id, next)
                _state.value = _state.value.copy(
                    likedIds = if (next) _state.value.likedIds + song.id else _state.value.likedIds - song.id
                )
            }
        }
        return next
    }

    suspend fun likeOnServer(song: Song, like: Boolean) {
        if (!_state.value.loggedIn || song.source != "netease") return
        runCatching {
            api.likeSong(song.id, like)
            _state.value = _state.value.copy(
                likedIds = if (like) _state.value.likedIds + song.id else _state.value.likedIds - song.id
            )
        }
    }
}