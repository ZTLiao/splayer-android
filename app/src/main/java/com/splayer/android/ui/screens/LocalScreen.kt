package com.splayer.android.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.core.content.ContextCompat
import com.splayer.android.data.local.AudioTags
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.AddToPlaylistDialog
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.SongRow
import com.splayer.android.ui.components.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class LocalTab(val label: String) { SONGS("歌曲"), FOLDERS("文件夹"), ALBUMS("专辑"), ARTISTS("歌手") }

@Composable
fun LocalScreen(container: AppContainer, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val state by container.localMusic.state.collectAsState()
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission()) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) container.localMusic.scan()
    }
    LaunchedEffect(granted) { if (granted) container.localMusic.scan() }

    var tab by remember { mutableStateOf(LocalTab.SONGS) }
    var search by remember { mutableStateOf("") }
    var groupFilter by remember { mutableStateOf<Pair<String, List<Song>>?>(null) }
    var menuSong by remember { mutableStateOf<Song?>(null) }
    var tagSong by remember { mutableStateOf<Song?>(null) }
    var addSongs by remember { mutableStateOf<List<Song>?>(null) }

    if (!granted) {
        Box(Modifier.fillMaxSize()) {
            // 作为独立页面进入时，无权限态也要能返回，避免用户被困在此页。
            if (onBack != null) {
                com.splayer.android.ui.components.BackButton(
                    onBack,
                    modifier = Modifier.padding(4.dp).align(Alignment.TopStart)
                )
            }
            Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("需要读取音频文件权限才能扫描本地音乐", style = MaterialTheme.typography.bodyLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { launcher.launch(audioPermission()) }) { Text("授权并扫描") }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 4.dp else 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                com.splayer.android.ui.components.BackButton(onBack)
                Spacer(Modifier.width(4.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("本地音乐", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("${state.songs.size} 首歌曲", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { container.localMusic.scan() }) { Icon(Icons.Filled.Refresh, "重新扫描") }
        }
        if (groupFilter == null) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("筛选本地歌曲") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true
            )
            TabRow(selectedTabIndex = tab.ordinal) {
                LocalTab.entries.forEach { t -> Tab(selected = tab == t, onClick = { tab = t }, text = { Text(t.label) }) }
            }
        }

        when {
            state.loading -> Loading()
            state.error != null -> ErrorPane(state.error!!) { container.localMusic.scan() }
            else -> {
                val filter = groupFilter
                if (filter != null) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { groupFilter = null }) { Text("← 返回") }
                        Text(filter.first, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.weight(1f))
                        Text("${filter.second.size} 首", style = MaterialTheme.typography.labelSmall)
                    }
                    SongList(container, filter.second.filter { it.matches(search) }, onMenu = { menuSong = it }, onAdd = { addSongs = listOf(it) })
                } else when (tab) {
                    LocalTab.SONGS -> {
                        val songs = state.songs.filter { it.matches(search) }
                        if (songs.isEmpty()) EmptyPane("没有扫描到本地歌曲") else
                            SongList(container, songs, onMenu = { menuSong = it }, onAdd = { addSongs = listOf(it) })
                    }
                    LocalTab.FOLDERS -> GroupList(state.folders.filter { it.first.contains(search, true) }) { groupFilter = it }
                    LocalTab.ALBUMS -> GroupList(state.albums.filter { it.first.contains(search, true) }) { groupFilter = it }
                    LocalTab.ARTISTS -> GroupList(state.artists.filter { it.first.contains(search, true) }) { groupFilter = it }
                }
            }
        }
    }

    menuSong?.let { song ->
        var expanded by remember(song.id) { mutableStateOf(true) }
        Box {
            DropdownMenu(expanded = expanded, onDismissRequest = { menuSong = null }) {
                DropdownMenuItem(text = { Text("添加到歌单") }, onClick = { addSongs = listOf(song); menuSong = null })
                DropdownMenuItem(text = { Text("收藏") }, onClick = {
                    container.playlists.toggleFavorite(song)
                    menuSong = null
                })
                if (song.localPath?.let { File(it).extension.lowercase() in listOf("mp3", "flac") } == true) {
                    DropdownMenuItem(text = { Text("编辑标签与封面") }, onClick = { tagSong = song; menuSong = null })
                }
                DropdownMenuItem(text = { Text("查看歌曲信息") }, onClick = {
                    Toast.makeText(context, "${song.name}\n${song.localPath}", Toast.LENGTH_LONG).show()
                    menuSong = null
                })
            }
        }
    }

    tagSong?.let { song ->
        TagEditDialog(container, song, onDismiss = { tagSong = null })
    }

    addSongs?.let { songs ->
        AddToPlaylistDialog(container, songs, onDismiss = { addSongs = null }) { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}

private fun audioPermission(): String =
    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

private fun Song.matches(query: String): Boolean =
    query.isBlank() || name.contains(query, true) || artistText.contains(query, true) || album.name.contains(query, true)

@Composable
private fun SongList(
    container: AppContainer,
    songs: List<Song>,
    onMenu: (Song) -> Unit,
    onAdd: (Song) -> Unit
) {
    val snapshot by container.player.snapshot.collectAsState()
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        itemsIndexed(songs) { index, song ->
            val isPlaying = snapshot.song?.id == song.id && snapshot.song?.source == song.source
            SongRow(song, index, isPlaying, onClick = {
                container.player.playSongs(songs, index)
                container.playlists.addHistory(song)
            }, trailing = {
                IconButton(onClick = { onMenu(song) }) { Icon(Icons.Filled.MoreVert, "更多") }
            })
        }
    }
}

@Composable
private fun GroupList(groups: List<Pair<String, List<Song>>>, onClick: (Pair<String, List<Song>>) -> Unit) {
    if (groups.isEmpty()) {
        EmptyPane("没有内容")
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        items(groups) { group ->
            Row(
                Modifier.fillMaxWidth().clickable { onClick(group) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Cover(group.second.firstOrNull()?.cover, Modifier.size(48.dp), 8.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(group.first, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${group.second.size} 首歌曲", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun TagEditDialog(container: AppContainer, song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val path = song.localPath ?: return
    var tags by remember { mutableStateOf<AudioTags?>(null) }
    var title by remember { mutableStateOf(song.name) }
    var artist by remember { mutableStateOf(song.artistText) }
    var album by remember { mutableStateOf(song.album.name) }
    var coverBytes by remember { mutableStateOf<ByteArray?>(null) }
    var coverMime by remember { mutableStateOf("image/jpeg") }
    var coverUri by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(song.id) {
        val loaded = runCatching { withContext(Dispatchers.IO) { container.tagEditor.read(File(path)) } }.getOrNull()
        if (loaded == null) {
            error = "无法读取文件，可能没有访问权限"
            tags = AudioTags(title = song.name, artist = song.artistText, album = song.album.name)
        } else {
            tags = loaded
            title = loaded.title.ifBlank { song.name }
            artist = loaded.artist.ifBlank { song.artistText }
            album = loaded.album.ifBlank { song.album.name }
            coverBytes = loaded.coverBytes
            coverMime = loaded.coverMime
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            coverUri = uri.toString()
            val pair = container.tagEditor.readCoverFromUri(uri)
            if (pair != null) {
                coverBytes = pair.first
                coverMime = pair.second
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑音乐标签") },
        text = {
            if (tags == null) Loading()
            else Column(Modifier.height(420.dp).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cover(coverUri ?: song.cover, Modifier.size(72.dp), 10.dp)
                    Spacer(Modifier.width(12.dp))
                    TextButton(onClick = { picker.launch("image/*") }) { Text("更换封面") }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("标题") }, singleLine = true)
                OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("歌手") }, singleLine = true, modifier = Modifier.padding(top = 8.dp))
                OutlinedTextField(value = album, onValueChange = { album = it }, label = { Text("专辑") }, singleLine = true, modifier = Modifier.padding(top = 8.dp))
                Text(File(path).name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && tags != null, onClick = {
                saving = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        container.tagEditor.write(File(path), AudioTags(title, artist, album), coverBytes, coverMime)
                    }
                    saving = false
                    result.onSuccess {
                        Toast.makeText(context, "标签已保存", Toast.LENGTH_SHORT).show()
                        container.localMusic.scan()
                        onDismiss()
                    }.onFailure {
                        error = it.message ?: "保存失败，可能需要文件访问权限"
                    }
                }
            }) { Text(if (saving) "保存中…" else "保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}