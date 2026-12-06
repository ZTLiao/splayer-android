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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import com.splayer.android.ui.theme.TextButton
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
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
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.splayer.android.data.model.Album
import com.splayer.android.data.model.Artist
import com.splayer.android.data.model.Mv
import com.splayer.android.data.api.albumDynamic
import com.splayer.android.data.api.artistVideos
import com.splayer.android.data.api.likeAlbum
import com.splayer.android.data.model.bool
import com.splayer.android.data.model.int
import com.splayer.android.data.model.Playlist
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.PlaylistCard
import com.splayer.android.ui.components.SongRow
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun AlbumScreen(
    container: AppContainer,
    id: Long,
    onBack: () -> Unit,
    onOpenArtist: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    var album by remember { mutableStateOf<Album?>(null) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var liked by remember { mutableStateOf(false) }
    var commentCount by remember { mutableStateOf(0) }
    var shareCount by remember { mutableStateOf(0) }
    val snapshot by container.player.snapshot.collectAsState()

    fun load() {
        loading = true
        scope.launch {
            runCatching { container.api.album(id) }
                .onSuccess { (a, s) -> album = a; songs = s }
                .onFailure { error = it.message }
            runCatching {
                val dyn = container.api.albumDynamic(id)
                liked = dyn.bool("isSub")
                commentCount = dyn.int("commentCount")
                shareCount = dyn.int("shareCount")
            }
            loading = false
        }
    }
    LaunchedEffect(id) { load() }

    when {
        loading -> Loading()
        error != null -> Column(Modifier.fillMaxSize()) { BackButton(onBack); ErrorPane(error!!) { load() } }
        album != null -> {
            val a = album!!
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item { Row(Modifier.fillMaxWidth().padding(8.dp)) { BackButton(onBack) } }
                item {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Cover(a.coverUrl, Modifier.size(200.dp), 20.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(a.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text(
                            a.artist.name,
                            modifier = Modifier.clickable { onOpenArtist(a.artist.id) }.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text("${songs.size} 首歌曲 · ${a.company ?: ""}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (commentCount > 0 || shareCount > 0) {
                            Text("${commentCount} 评论 · ${shareCount} 分享", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = { container.player.playSongs(songs) }) {
                                Icon(Icons.Filled.PlayArrow, null)
                                Spacer(Modifier.width(4.dp))
                                Text("播放全部")
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    if (container.api.likeAlbum(id, !liked)) liked = !liked
                                }
                            }) { Icon(if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "收藏专辑") }
                        }
                        a.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, modifier = Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                itemsIndexed(songs) { index, song ->
                    val isPlaying = snapshot.song?.id == song.id && snapshot.song?.source == song.source
                    SongRow(song, index, isPlaying) { container.player.playSongs(songs, index) }
                }
            }
        }
    }
}

@Composable
fun ArtistScreen(
    container: AppContainer,
    id: Long,
    onBack: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenMv: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var artist by remember { mutableStateOf<Artist?>(null) }
    var followed by remember { mutableStateOf(false) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var videos by remember { mutableStateOf<List<Mv>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableStateOf(0) }
    val snapshot by container.player.snapshot.collectAsState()

    fun load() {
        loading = true
        scope.launch {
            runCatching {
                coroutineScope {
                    val a = async { container.api.artistDetail(id) }
                    val s = async { container.api.artistSongs(id) }
                    val al = async { container.api.artistAlbums(id) }
                    val vd = async { runCatching { container.api.artistVideos(id) }.getOrDefault(emptyList()) }
                    Triple(a.await(), s.await(), al.await()) to vd.await()
                }
            }.onSuccess { pair ->
                val (a, s, al) = pair.first
                artist = a
                followed = a?.followed == true
                songs = s
                albums = al
                videos = pair.second
            }.onFailure { error = it.message }
            loading = false
        }
    }
    LaunchedEffect(id) { load() }

    when {
        loading -> Loading()
        error != null -> Column(Modifier.fillMaxSize()) { BackButton(onBack); ErrorPane(error!!) { load() } }
        else -> {
            val a = artist
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(4.dp)) { BackButton(onBack) }
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Cover(a?.coverUrl, Modifier.size(160.dp), 80.dp)
                            Spacer(Modifier.height(10.dp))
                            Text(a?.displayName ?: "未知歌手", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("${songs.size} 首歌曲 · ${albums.size} 张专辑", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(onClick = { container.player.playSongs(songs) }) {
                                    Icon(Icons.Filled.PlayArrow, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("播放全部")
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        if (container.api.followArtist(id, !followed)) {
                                            followed = !followed
                                        } else Toast.makeText(context, "操作失败，请检查登录状态", Toast.LENGTH_SHORT).show()
                                    }
                                }) {
                                    Icon(if (followed) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (followed) "已收藏" else "收藏歌手")
                                }
                            }
                        }
                    }
                    item {
                        TabRow(selectedTabIndex = tab) {
                            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("歌曲") })
                            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("专辑") })
                            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("视频") })
                        }
                    }
                    if (tab == 0) {
                        itemsIndexed(songs) { index, song ->
                            val isPlaying = snapshot.song?.id == song.id && snapshot.song?.source == song.source
                            SongRow(song, index, isPlaying) { container.player.playSongs(songs, index) }
                        }
                    } else if (tab == 1) {
                        item {
                            LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
                                items(albums) { album -> PlaylistCard(
                                    Playlist(album.id, album.name, album.coverUrl, playCount = 0),
                                    150
                                ) { onOpenAlbum(album.id) }
                                }
                            }
                        }
                        if (albums.isEmpty()) item { Text("暂无专辑", Modifier.padding(24.dp)) }
                    } else {
                        items(videos) { mv ->
                            Row(Modifier.fillMaxWidth().clickable { onOpenMv(mv.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(mv.coverUrl, Modifier.width(110.dp).height(62.dp), 8.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(mv.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (videos.isEmpty()) item { Text("暂无视频", Modifier.padding(24.dp)) }
                    }
                }
            }
        }
    }
}