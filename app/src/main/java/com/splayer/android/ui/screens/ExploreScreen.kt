package com.splayer.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.splayer.android.data.model.Playlist
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.PlaylistCard
import com.splayer.android.ui.components.SectionTitle
import kotlinx.coroutines.launch

@Composable
fun ExploreScreen(
    container: AppContainer,
    onOpenPlaylist: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenArtists: () -> Unit,
    onOpenNewAlbums: () -> Unit,
    onOpenNewSongs: () -> Unit,
    onOpenMvs: () -> Unit,
    onOpenRadio: () -> Unit
) {
    val categories = listOf("全部", "华语", "欧美", "韩语", "日语", "民谣", "电子", "说唱", "摇滚", "轻音乐")
    var category by remember { mutableStateOf("全部") }
    var playlists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var toplists by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsState()
    val hasApi = container.api.hasApi() && !settings.localOnly

    fun load(cat: String) {
        if (!hasApi) return
        loading = true
        error = null
        scope.launch {
            runCatching { container.api.topPlaylists(cat, 30) }
                .onSuccess { playlists = it }
                .onFailure { error = it.message }
            if (toplists.isEmpty()) {
                runCatching { container.api.toplists() }.onSuccess { toplists = it }
            }
            loading = false
        }
    }

    LaunchedEffect(category, hasApi) { if (hasApi) load(category) }

    LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("音乐馆", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text("发现更多好音乐", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onOpenSearch) { Icon(Icons.Filled.Search, "搜索") }
            }
        }
        if (!hasApi) {
            item { ErrorPane(if (settings.localOnly) "本地播放器模式已开启，音乐馆暂不可用" else "尚未配置 API 地址，请前往设置连接音乐服务") }
        }
        if (hasApi) {
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("歌手" to onOpenArtists, "新碟" to onOpenNewAlbums, "新歌" to onOpenNewSongs, "MV" to onOpenMvs, "电台" to onOpenRadio)) { (label, action) ->
                        androidx.compose.material3.AssistChip(onClick = action, label = { Text(label) })
                    }
                }
            }
        }
        if (toplists.isNotEmpty()) {
            item { SectionTitle("排行榜", "官方榜单实时更新") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                    items(toplists) { playlist -> PlaylistCard(playlist, 142) { onOpenPlaylist(playlist.id) } }
                }
            }
        }
        item { SectionTitle("歌单分类", "按风格探索") }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories) { cat ->
                    AssistChip(
                        onClick = { category = cat },
                        label = { Text(cat) },
                        modifier = if (cat == category) Modifier else Modifier
                    )
                }
            }
        }
        if (loading && playlists.isEmpty()) item { Loading() }
        error?.let { item { ErrorPane(it) { load(category) } } }
        if (playlists.isNotEmpty()) {
            item { SectionTitle(category, "${playlists.size} 个歌单") }
            items(playlists.chunked(2)) { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { playlist ->
                        PlaylistCard(playlist, 172) { onOpenPlaylist(playlist.id) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}