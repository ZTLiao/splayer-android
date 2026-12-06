package com.splayer.android.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.splayer.android.data.api.artistTypeList
import com.splayer.android.data.api.mvAll
import com.splayer.android.data.api.newAlbums
import com.splayer.android.data.api.newSongs
import com.splayer.android.data.api.songWikiSummary
import com.splayer.android.data.model.Album
import com.splayer.android.data.model.Artist
import com.splayer.android.data.model.Mv
import com.splayer.android.data.model.Song
import com.splayer.android.data.model.WikiData
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.SongRow
import kotlinx.coroutines.launch

@Composable
fun ArtistListScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenArtist: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf(-1) }
    var area by remember { mutableStateOf(-1) }
    var artists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(type, area) {
        loading = true
        error = null
        runCatching { container.api.artistTypeList(type, area, "-1", 0, 80) }
            .onSuccess { artists = it }
            .onFailure { error = it.message }
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("歌手", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        ChipRows(
            first = listOf("全部" to -1, "男歌手" to 1, "女歌手" to 2, "乐队" to 3),
            selected = type,
            onSelect = { type = it }
        )
        ChipRows(
            first = listOf("全部地区" to -1, "华语" to 7, "欧美" to 96, "日本" to 8, "韩国" to 16, "其他" to 0),
            selected = area,
            onSelect = { area = it }
        )
        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!) { type = type }
            artists.isEmpty() -> EmptyPane("没有找到歌手")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
                items(artists.chunked(3)) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        row.forEach { artist ->
                            Column(
                                Modifier.weight(1f).clickable { onOpenArtist(artist.id) }.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Cover(artist.coverUrl, Modifier.size(96.dp), 48.dp)
                                Spacer(Modifier.height(6.dp))
                                Text(artist.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${artist.musicSize} 首", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
fun NewAlbumsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenAlbum: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val cats = listOf("ALL" to "全部", "ZH" to "华语", "EA" to "欧美", "KR" to "韩国", "JP" to "日本")
    var cat by remember { mutableStateOf("ALL") }
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cat) {
        loading = true
        error = null
        runCatching { container.api.newAlbums(cat, 40, 0) }
            .onSuccess { albums = it }
            .onFailure { error = it.message }
        loading = false
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("新碟上架", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(cats) { (key, label) ->
                AssistChip(onClick = { cat = key }, label = { Text(label) })
            }
        }
        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!) { cat = cat }
            albums.isEmpty() -> EmptyPane("暂无新碟")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
                items(albums.chunked(2)) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        row.forEach { album ->
                            Column(Modifier.weight(1f).clickable { onOpenAlbum(album.id) }.padding(8.dp)) {
                                Cover(album.coverUrl, Modifier.fillMaxWidth().height(160.dp), 12.dp)
                                Spacer(Modifier.height(6.dp))
                                Text(album.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(album.artist.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun NewSongsScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val types = listOf(0 to "全部", 7 to "华语", 96 to "欧美", 16 to "韩国", 8 to "日本")
    var type by remember { mutableStateOf(0) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(type) {
        loading = true
        runCatching { container.api.newSongs(type) }
            .onSuccess { songs = it; error = null }
            .onFailure { error = it.message }
        loading = false
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("新歌速递", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Filled.PlayArrow, null, Modifier.clickable { container.player.playSongs(songs) })
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(types) { (key, label) -> AssistChip(onClick = { type = key }, label = { Text(label) }) }
        }
        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!) { type = type }
            songs.isEmpty() -> EmptyPane("暂无新歌")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
                itemsIndexed(songs) { index, song ->
                    SongRow(song, index) { container.player.playSongs(songs, index) }
                }
            }
        }
    }
}

@Composable
fun MvListScreen(container: AppContainer, onBack: () -> Unit, onOpenMv: (Long) -> Unit) {
    val areas = listOf("全部", "内地", "港台", "欧美", "日本", "韩国")
    val orders = listOf("上升最快", "最热", "最新")
    var area by remember { mutableStateOf("全部") }
    var order by remember { mutableStateOf("上升最快") }
    var mvs by remember { mutableStateOf<List<Mv>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(area, order) {
        loading = true
        runCatching { container.api.mvAll(area, "全部", order, 40, 0) }
            .onSuccess { mvs = it; error = null }
            .onFailure { error = it.message }
        loading = false
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("MV", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(areas) { a -> AssistChip(onClick = { area = a }, label = { Text(a) }) }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(orders) { o -> AssistChip(onClick = { order = o }, label = { Text(o) }) }
        }
        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!) { order = order }
            mvs.isEmpty() -> EmptyPane("暂无 MV")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
                items(mvs) { mv ->
                    Row(Modifier.fillMaxWidth().clickable { onOpenMv(mv.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(mv.coverUrl, Modifier.width(120.dp).height(68.dp), 8.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(mv.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(mv.artistName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WikiScreen(container: AppContainer, onBack: () -> Unit) {
    val snapshot by container.player.snapshot.collectAsState()
    val song = snapshot.song
    var wiki by remember { mutableStateOf<WikiData?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(song?.id) {
        val id = song?.id ?: return@LaunchedEffect
        loading = true
        runCatching { container.api.songWikiSummary(id) }
            .onSuccess { wiki = it; error = null }
            .onFailure { error = it.message }
        loading = false
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("歌曲百科", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (song != null) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(song.cover, Modifier.size(80.dp), 12.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(song.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(song.artistText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(song.album.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!)
            wiki == null || wiki!!.blocks.isEmpty() -> EmptyPane("暂无百科信息（部分歌曲需要登录）")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(wiki!!.blocks) { block ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(block.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (block.items.isNotEmpty()) {
                            Text(block.items.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipRows(first: List<Pair<String, Int>>, selected: Int, onSelect: (Int) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(first) { (label, value) ->
            AssistChip(onClick = { onSelect(value) }, label = { Text(label) })
        }
    }
}