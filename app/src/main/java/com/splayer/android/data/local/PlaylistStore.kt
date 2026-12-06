package com.splayer.android.data.local

import android.content.Context
import com.google.gson.Gson
import com.splayer.android.data.model.HistoryEntry
import com.splayer.android.data.model.LocalPlaylist
import com.splayer.android.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class LibraryStoreData(
    val playlists: List<LocalPlaylist> = emptyList(),
    val favoriteSongs: List<Song> = emptyList(),
    val favoritePlaylists: List<Long> = emptyList(),
    val history: List<HistoryEntry> = emptyList(),
    val downloads: List<Song> = emptyList()
)

class PlaylistStore(context: Context) {
    private val file = File(context.filesDir, "library.json")
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _data = MutableStateFlow(load())
    val data: StateFlow<LibraryStoreData> = _data.asStateFlow()

    private fun load(): LibraryStoreData = runCatching {
        if (file.exists()) gson.fromJson(file.readText(), LibraryStoreData::class.java) else null
    }.getOrNull() ?: LibraryStoreData()

    private fun persist(next: LibraryStoreData) {
        _data.value = next
        scope.launch {
            runCatching {
                val tmp = File(file.parentFile, "library.json.tmp")
                tmp.writeText(gson.toJson(next))
                tmp.renameTo(file)
            }
        }
    }

    val favorites: LocalPlaylist
        get() = LocalPlaylist(
            id = FAVORITES_ID,
            name = "我喜欢的音乐",
            coverUrl = _data.value.favoriteSongs.firstOrNull()?.cover,
            songs = _data.value.favoriteSongs,
            isFavorites = true
        )

    fun isFavorite(songId: Long): Boolean = _data.value.favoriteSongs.any { it.id == songId }

    fun toggleFavorite(song: Song): Boolean {
        val current = _data.value
        val exists = current.favoriteSongs.any { it.id == song.id && it.source == song.source }
        val next = if (exists) current.favoriteSongs.filterNot { it.id == song.id && it.source == song.source }
        else listOf(song) + current.favoriteSongs
        persist(current.copy(favoriteSongs = next))
        return !exists
    }

    fun isPlaylistFavorite(id: Long): Boolean = _data.value.favoritePlaylists.contains(id)

    fun toggleFavoritePlaylist(id: Long) {
        val current = _data.value
        val next = if (current.favoritePlaylists.contains(id)) current.favoritePlaylists - id
        else current.favoritePlaylists + id
        persist(current.copy(favoritePlaylists = next))
    }

    fun createPlaylist(name: String, songs: List<Song> = emptyList()): LocalPlaylist {
        val now = System.currentTimeMillis()
        val playlist = LocalPlaylist(
            id = "local_$now",
            name = name.ifBlank { "新建歌单" },
            coverUrl = songs.firstOrNull()?.cover,
            songs = songs,
            createdAt = now,
            updatedAt = now
        )
        persist(_data.value.copy(playlists = _data.value.playlists + playlist))
        return playlist
    }

    fun renamePlaylist(id: String, name: String) {
        persist(_data.value.copy(playlists = _data.value.playlists.map {
            if (it.id == id) it.copy(name = name, updatedAt = System.currentTimeMillis()) else it
        }))
    }

    fun deletePlaylist(id: String) {
        persist(_data.value.copy(playlists = _data.value.playlists.filterNot { it.id == id }))
    }

    fun addSongs(playlistId: String, songs: List<Song>): Int {
        val current = _data.value
        val target = current.playlists.firstOrNull { it.id == playlistId } ?: return 0
        val existing = target.songs.map { it.source + ":" + it.id }.toSet()
        val newSongs = songs.filterNot { (it.source + ":" + it.id) in existing }
        val updated = target.copy(
            songs = target.songs + newSongs,
            coverUrl = target.coverUrl ?: newSongs.firstOrNull()?.cover,
            updatedAt = System.currentTimeMillis()
        )
        persist(current.copy(playlists = current.playlists.map { if (it.id == playlistId) updated else it }))
        return newSongs.size
    }

    fun removeSong(playlistId: String, song: Song) {
        val current = _data.value
        if (playlistId == FAVORITES_ID) {
            persist(current.copy(favoriteSongs = current.favoriteSongs.filterNot { it.id == song.id && it.source == song.source }))
            return
        }
        persist(current.copy(playlists = current.playlists.map {
            if (it.id == playlistId) it.copy(songs = it.songs.filterNot { s -> s.id == song.id && s.source == song.source })
            else it
        }))
    }

    fun getLocalPlaylist(id: String): LocalPlaylist? {
        if (id == FAVORITES_ID) return favorites
        return _data.value.playlists.firstOrNull { it.id == id }
    }

    fun addHistory(song: Song) {
        val current = _data.value
        val entry = HistoryEntry(song, System.currentTimeMillis())
        val next = (listOf(entry) + current.history.filterNot { it.song.id == song.id && it.song.source == song.source }).take(300)
        persist(current.copy(history = next))
    }

    fun clearHistory() = persist(_data.value.copy(history = emptyList()))

    fun addDownload(song: Song) {
        val current = _data.value
        if (current.downloads.any { it.id == song.id && it.source == song.source }) return
        persist(current.copy(downloads = listOf(song) + current.downloads))
    }

    fun removeDownload(songId: Long, source: String) {
        persist(_data.value.copy(downloads = _data.value.downloads.filterNot { it.id == songId && it.source == source }))
    }

    companion object {
        const val FAVORITES_ID = "favorites"
    }
}