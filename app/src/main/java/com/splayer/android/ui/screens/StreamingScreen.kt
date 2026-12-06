package com.splayer.android.ui.screens

import com.splayer.android.util.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.splayer.android.data.model.Album
import com.splayer.android.data.model.Artist
import com.splayer.android.data.model.Playlist
import com.splayer.android.data.model.Song
import com.splayer.android.data.model.StreamingServer
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.SongRow
import kotlinx.coroutines.launch

private enum class StreamingTab(val label: String) { SONGS("最近歌曲"), ALBUMS("专辑"), ARTISTS("歌手"), PLAYLISTS("歌单") }

@Composable
fun StreamingScreen(container: AppContainer, onBack: () -> Unit, onOpenSettings: () -> Unit) {
    val settings by container.settings.settings.collectAsState()
    val servers = settings.streamingServers
    val scope = rememberCoroutineScope()
    var serverId by remember { mutableStateOf(servers.firstOrNull { it.connected }?.id ?: servers.firstOrNull()?.id ?: "") }
    var tab by remember { mutableStateOf(StreamingTab.SONGS) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var artists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var listTitle by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun load() {
        if (serverId.isBlank()) return
        loading = true
        error = null
        scope.launch {
            runCatching {
                when (tab) {
                    StreamingTab.SONGS -> songs = container.streaming.recentSongs(serverId)
                    StreamingTab.ALBUMS -> albums = container.streaming.albums(serverId)
                    StreamingTab.ARTISTS -> artists = container.streaming.artists(serverId)
                    StreamingTab.PLAYLISTS -> playlists = container.streaming.playlists(serverId)
                }
            }.onFailure { error = it.message }
            loading = false
        }
    }

    fun search() {
        if (query.isBlank()) return
        loading = true
        error = null
        scope.launch {
            runCatching { container.streaming.search(serverId, query) }
                .onSuccess { result ->
                    songs = result.songs
                    listTitle = "搜索：$query"
                }
                .onFailure { error = it.message }
            loading = false
        }
    }

    fun openPlaylist(playlist: Playlist) {
        loading = true
        scope.launch {
            runCatching { container.streaming.playlistSongs(serverId, playlist.streamingId.orEmpty()) }
                .onSuccess { result ->
                    songs = result
                    listTitle = playlist.name
                }
                .onFailure { error = it.message }
            loading = false
        }
    }

    LaunchedEffect(serverId, tab) { if (serverId.isNotBlank()) load() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Column(Modifier.weight(1f)) {
                Text("Jellyfin / Emby", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${servers.size} 个服务器", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onOpenSettings) { Text("设置") }
        }
        if (servers.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                EmptyPane("还没有配置 Jellyfin / Emby 服务器")
                Spacer(Modifier.height(12.dp))
                Button(onClick = onOpenSettings) { Text("前往添加") }
            }
            return
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(servers) { server ->
                AssistChip(onClick = { serverId = server.id; listTitle = null }, label = { Text(server.name) })
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StreamingTab.entries.forEach { value ->
                FilterChip(selected = tab == value, onClick = { tab = value; listTitle = null }, label = { Text(value.label) })
            }
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text("搜索服务器音乐") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = { if (query.isNotBlank()) TextButton(onClick = { search() }) { Text("搜索") } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
        )
        val current = container.streaming.server(serverId)
        if (current != null && !current.connected) {
            TextButton(onClick = {
                scope.launch {
                    loading = true
                    runCatching { container.streaming.connect(serverId) }
                        .onFailure { error = it.message }
                    loading = false
                }
            }) { Text("连接并登录服务器") }
        }

        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!) { load() }
            listTitle != null -> {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { listTitle = null; load() }) { Text("← 返回") }
                    Text(listTitle!!, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                    itemsIndexed(songs) { index, song ->
                        SongRow(song, index) { container.player.playSongs(songs, index) }
                    }
                    if (songs.isEmpty()) item { EmptyPane("没有歌曲") }
                }
            }
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                when (tab) {
                    StreamingTab.SONGS -> {
                        itemsIndexed(songs) { index, song ->
                            SongRow(song, index) { container.player.playSongs(songs, index) }
                        }
                        if (songs.isEmpty()) item { EmptyPane("服务器暂无最近歌曲") }
                    }
                    StreamingTab.ALBUMS -> {
                        items(albums.chunked(2)) { row ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                                row.forEach { album ->
                                    Column(Modifier.weight(1f).padding(8.dp)) {
                                        Cover(album.coverUrl, Modifier.fillMaxWidth().height(150.dp), 12.dp)
                                        Spacer(Modifier.height(6.dp))
                                        Text(album.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(album.artist.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        if (albums.isEmpty()) item { EmptyPane("服务器暂无专辑") }
                    }
                    StreamingTab.ARTISTS -> {
                        items(artists) { artist ->
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(artist.coverUrl, Modifier.height(48.dp), 24.dp)
                                Spacer(Modifier.padding(horizontal = 6.dp))
                                Text(artist.name, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        if (artists.isEmpty()) item { EmptyPane("服务器暂无歌手") }
                    }
                    StreamingTab.PLAYLISTS -> {
                        items(playlists) { playlist ->
                            Row(
                                Modifier.fillMaxWidth().clickable { openPlaylist(playlist) }.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Cover(playlist.coverUrl, Modifier.height(56.dp), 8.dp)
                                Spacer(Modifier.padding(horizontal = 8.dp))
                                Column {
                                    Text(playlist.name, style = MaterialTheme.typography.bodyLarge)
                                    Text("${playlist.trackCount} 首", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (playlists.isEmpty()) item { EmptyPane("服务器暂无歌单") }
                    }
                }
            }
        }
    }
}

@Composable
fun AddStreamingServerDialog(container: AppContainer, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("jellyfin") }
    var testing by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加 Jellyfin / Emby 服务器") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == "jellyfin", onClick = { type = "jellyfin" }, label = { Text("Jellyfin") })
                    FilterChip(selected = type == "emby", onClick = { type = "emby" }, label = { Text("Emby") })
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("服务器地址") }, placeholder = { Text("http://192.168.1.2:8096") }, singleLine = true)
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("用户名") }, singleLine = true)
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("密码") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val candidate = StreamingServer(
                    id = System.currentTimeMillis().toString(),
                    name = name.ifBlank { url },
                    type = type,
                    url = url.trim(),
                    username = username,
                    password = password
                )
                testing = true
                scope.launch {
                    runCatching {
                        val probe = container.streaming.ping(candidate)
                        if (!probe.ok) throw IllegalStateException(probe.error ?: "连接失败")
                        val connected = container.streaming.authenticate(candidate)
                        Toast.makeText(context, "已连接 ${probe.name.ifBlank { connected.name }}", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, "连接失败：${it.message}", Toast.LENGTH_LONG).show()
                    }
                    testing = false
                    onDismiss()
                }
            }, enabled = !testing && url.isNotBlank()) { Text(if (testing) "连接中..." else "添加并连接") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
