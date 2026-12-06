package com.splayer.android.ui.screens

import android.widget.Toast
import com.splayer.android.util.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.splayer.android.ui.theme.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.splayer.android.data.api.heartRateList
import com.splayer.android.data.model.Playlist
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.AddToPlaylistDialog
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.SongRow
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun PlaylistScreen(
    container: AppContainer,
    id: Long,
    onBack: () -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenComments: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var playlist by remember { mutableStateOf<Playlist?>(null) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var editDialog by remember { mutableStateOf(false) }
    var addSongs by remember { mutableStateOf<List<Song>?>(null) }
    var heartRate by remember { mutableStateOf(false) }
    val snapshot by container.player.snapshot.collectAsState()
    val account by container.account.state.collectAsState()

    fun load() {
        loading = true
        error = null
        scope.launch {
            runCatching {
                coroutineScope {
                    val p = async { container.api.playlistDetail(id) }
                    val s = async { container.api.playlistTracks(id) }
                    p.await() to s.await()
                }
            }.onSuccess { (p, s) ->
                playlist = p
                songs = s
            }.onFailure { error = it.message ?: "加载失败" }
            loading = false
        }
    }

    LaunchedEffect(id) { load() }

    when {
        loading -> Loading()
        error != null -> Column(Modifier.fillMaxSize()) {
            BackButton(onBack)
            ErrorPane(error!!) { load() }
        }
        playlist != null -> {
            val p = playlist!!
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        BackButton(onBack)
                        TextButton(onClick = {
                            heartRate = !heartRate
                            if (heartRate) {
                                scope.launch {
                                    runCatching {
                                        container.api.heartRateList(id, id, songs.firstOrNull()?.id)
                                    }.onSuccess { list ->
                                        if (list.isNotEmpty()) songs = list
                                    }.onFailure {
                                        heartRate = false
                                        Toast.makeText(context, it.message ?: "心动模式不可用", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            } else {
                                load()
                            }
                        }) { Text(if (heartRate) "普通模式" else "心动模式") }
                        Spacer(Modifier.weight(1f))
                        if (p.creatorId != 0L && p.creatorId == account.user?.id) {
                            IconButton(onClick = { editDialog = true }) { Icon(Icons.Filled.Edit, "编辑") }
                            IconButton(onClick = {
                                scope.launch {
                                    if (container.api.deletePlaylist(id)) {
                                        Toast.makeText(context, "已删除歌单", Toast.LENGTH_SHORT).show()
                                        onBack()
                                    }
                                }
                            }) { Icon(Icons.Filled.Delete, "删除") }
                        }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Cover(p.coverUrl, Modifier.size(200.dp), 20.dp)
                        Spacer(Modifier.height(16.dp))
                        Text(p.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (p.creatorName.isNotBlank()) {
                                Text(p.creatorName, modifier = Modifier.clickable { onOpenArtist(p.creatorId) }, color = MaterialTheme.colorScheme.primary)
                                Text(" · ", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${songs.size} 首歌曲", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        }
                        p.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { container.player.playSongs(songs) }) {
                                Icon(Icons.Filled.PlayArrow, null)
                                Spacer(Modifier.width(4.dp))
                                Text("播放全部")
                            }
                            IconButton(onClick = {
                                container.playlists.toggleFavoritePlaylist(id)
                                scope.launch { container.api.subscribePlaylist(id, !p.subscribed) }
                            }) {
                                Icon(
                                    if (container.playlists.isPlaylistFavorite(id)) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                    "收藏"
                                )
                            }
                            IconButton(onClick = { onOpenComments(id) }) { Icon(Icons.Filled.MoreVert, "评论") }
                            IconButton(onClick = {
                                songs.forEach { container.downloads.download(it, container.settings.settings.value.downloadQuality) }
                                Toast.makeText(context, "已添加 ${songs.size} 首到下载队列", Toast.LENGTH_SHORT).show()
                            }) { Icon(Icons.Filled.Download, "下载全部") }
                        }
                    }
                }
                itemsIndexed(songs) { index, song ->
                    var expanded by remember(song.id) { mutableStateOf(false) }
                    val isPlaying = snapshot.song?.id == song.id && snapshot.song?.source == song.source
                    SongRow(song, index, isPlaying, onClick = {
                        container.player.playSongs(songs, index)
                    }, trailing = {
                        Box {
                            IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.MoreVert, "更多") }
                            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                DropdownMenuItem(text = { Text("添加到歌单") }, onClick = { addSongs = listOf(song); expanded = false })
                                DropdownMenuItem(text = { Text(if (container.playlists.isFavorite(song.id)) "取消收藏" else "收藏") }, onClick = {
                                    container.playlists.toggleFavorite(song); expanded = false
                                })
                                DropdownMenuItem(text = { Text("下一首播放") }, onClick = {
                                    container.player.addToQueue(song, true); expanded = false
                                })
                            }
                        }
                    })
                }
                if (songs.isEmpty()) item { Text("歌单暂时是空的", Modifier.padding(32.dp)) }
            }
        }
    }

    if (editDialog && playlist != null) {
        var name by remember { mutableStateOf(playlist!!.name) }
        var desc by remember { mutableStateOf(playlist!!.description.orEmpty()) }
        AlertDialog(
            onDismissRequest = { editDialog = false },
            title = { Text("编辑歌单") },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("简介") }, minLines = 2, maxLines = 4, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        if (container.api.updatePlaylist(id, name, desc)) {
                            playlist = playlist!!.copy(name = name, description = desc)
                            editDialog = false
                        }
                    }
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editDialog = false }) { Text("取消") } }
        )
    }

    addSongs?.let { list ->
        AddToPlaylistDialog(container, list, onDismiss = { addSongs = null }) { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun LocalPlaylistScreen(
    container: AppContainer,
    id: String,
    onBack: () -> Unit
) {
    val data by container.playlists.data.collectAsState()
    val snapshot by container.player.snapshot.collectAsState()
    val playlist = if (id == com.splayer.android.data.local.PlaylistStore.FAVORITES_ID) {
        container.playlists.favorites
    } else data.playlists.firstOrNull { it.id == id }
    var editing by remember { mutableStateOf(false) }
    var addSongs by remember { mutableStateOf<List<Song>?>(null) }
    var heartRate by remember { mutableStateOf(false) }
    val context = LocalContext.current

    if (playlist == null) {
        Column(Modifier.fillMaxSize()) { BackButton(onBack); Text("歌单不存在", Modifier.padding(24.dp)) }
        return
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Spacer(Modifier.weight(1f))
                if (id != com.splayer.android.data.local.PlaylistStore.FAVORITES_ID) {
                    IconButton(onClick = { editing = true }) { Icon(Icons.Filled.Edit, "重命名") }
                    IconButton(onClick = {
                        container.playlists.deletePlaylist(id)
                        onBack()
                    }) { Icon(Icons.Filled.Delete, "删除") }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Cover(playlist.coverUrl, Modifier.size(180.dp), 18.dp)
                Spacer(Modifier.height(12.dp))
                Text(playlist.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("${playlist.songs.size} 首歌曲", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { container.player.playSongs(playlist.songs) }, modifier = Modifier.padding(top = 10.dp)) {
                    Text("播放全部")
                }
            }
        }
        itemsIndexed(playlist.songs) { index, song ->
            val isPlaying = snapshot.song?.id == song.id && snapshot.song?.source == song.source
            SongRow(song, index, isPlaying, onClick = {
                container.player.playSongs(playlist.songs, index)
            }, trailing = {
                IconButton(onClick = {
                    container.playlists.removeSong(id, song)
                }) { Icon(Icons.Filled.Delete, "移除") }
            })
        }
        if (playlist.songs.isEmpty()) item { Text("歌单暂时是空的", Modifier.padding(32.dp)) }
    }

    if (editing) {
        var name by remember { mutableStateOf(playlist.name) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("重命名歌单") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    container.playlists.renamePlaylist(id, name)
                    editing = false
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("取消") } }
        )
    }
    addSongs?.let {
        AddToPlaylistDialog(container, it, onDismiss = { addSongs = null }) { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}