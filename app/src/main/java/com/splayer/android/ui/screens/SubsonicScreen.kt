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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.splayer.android.data.model.Album
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.SongRow
import kotlinx.coroutines.launch

@Composable
fun SubsonicScreen(container: AppContainer, onBack: () -> Unit) {
    val settings by container.settings.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val servers = settings.subsonicServers
    var serverId by remember { mutableStateOf(servers.firstOrNull()?.id ?: "") }
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var albumTitle by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var showAddServer by remember { mutableStateOf(false) }

    fun loadAlbums() {
        if (serverId.isBlank()) return
        loading = true
        error = null
        scope.launch {
            runCatching { container.subsonic.albumList(serverId, "newest", 60) }
                .onSuccess { albums = it }
                .onFailure { error = it.message }
            loading = false
        }
    }
    LaunchedEffect(serverId) { if (serverId.isNotBlank()) loadAlbums() }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Column(Modifier.weight(1f)) {
                Text("Subsonic", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${servers.size} 个服务器", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (servers.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                EmptyPane("还没有配置 Subsonic / Navidrome 服务器")
                Spacer(Modifier.height(12.dp))
                Button(onClick = { showAddServer = true }) { Text("添加服务器") }
            }
            if (showAddServer) AddServerDialog(container) { showAddServer = false }
            return
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(servers) { server ->
                AssistChip(onClick = { serverId = server.id; albumTitle = null }, label = { Text(server.name) })
            }
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text("搜索音乐") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
        )
        if (query.isNotBlank()) {
            TextButton(onClick = {
                scope.launch {
                    loading = true
                    runCatching { container.subsonic.search(serverId, query) }
                        .onSuccess { songs = it; albumTitle = "搜索：$query" }
                        .onFailure { error = it.message }
                    loading = false
                }
            }) { Text("搜索") }
        }

        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!) { loadAlbums() }
            albumTitle != null -> {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { albumTitle = null; songs = emptyList() }) { Text("← 返回专辑") }
                    Text(albumTitle!!, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                    itemsIndexed(songs) { index, song ->
                        SongRow(song, index) { container.player.playSongs(songs, index) }
                    }
                    if (songs.isEmpty()) item { EmptyPane("没有歌曲") }
                }
            }
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                items(albums.chunked(2)) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        row.forEach { album ->
                            Column(
                                Modifier.weight(1f).clickable {
                                    scope.launch {
                                        loading = true
                                        runCatching { container.subsonic.album(serverId, album.subsonicId ?: "") }
                                            .onSuccess { (a, s) ->
                                                songs = s
                                                albumTitle = a?.name ?: album.name
                                            }.onFailure { error = it.message }
                                        loading = false
                                    }
                                }.padding(8.dp)
                            ) {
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
        }
    }
}