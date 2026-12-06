package com.splayer.android.ui.screens

import androidx.compose.foundation.background
import com.splayer.android.util.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.splayer.android.ui.theme.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.splayer.android.data.model.HomeData
import com.splayer.android.data.model.Playlist
import com.splayer.android.data.model.Song
import com.splayer.android.data.api.radarPlaylists
import com.splayer.android.data.api.recommendDislike
import com.splayer.android.di.AppContainer
import com.splayer.android.util.TvUtil
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.PlaylistCard
import com.splayer.android.ui.components.SectionTitle
import com.splayer.android.ui.components.SongRow
import com.splayer.android.ui.theme.musicPress
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenPlaylist: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLocal: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // TV：进入首页就把焦点交给搜索按钮，遥控器立刻可以操作，不需要先盲按找焦点。
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (TvUtil.isTv(context)) {
            // 等 LazyColumn 的首个 item attach 后再请求焦点，太早请求会被忽略。
            kotlinx.coroutines.delay(120)
            runCatching { searchFocus.requestFocus() }
        }
    }
    val settings by container.settings.settings.collectAsState()
    val library by container.playlists.data.collectAsState()
    val snapshot by container.player.snapshot.collectAsState()
    var data by remember { mutableStateOf<HomeData?>(null) }
    var radars by remember { mutableStateOf<List<Playlist>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val hasApi = container.api.hasApi() && !settings.localOnly

    fun load() {
        if (!hasApi) return
        loading = true
        error = null
        scope.launch {
            runCatching { container.api.homeData() }
                .onSuccess { data = it; error = null }
                .onFailure { error = it.message ?: "加载失败" }
            loading = false
        }
    }

    LaunchedEffect(hasApi) { if (hasApi && data == null) load() }

    LaunchedEffect(hasApi) {
        if (!hasApi) return@LaunchedEffect
        radars = runCatching { container.api.radarPlaylists() }.getOrDefault(emptyList())
    }

    fun dislike(song: Song) {
        scope.launch {
            val ok = runCatching { container.api.recommendDislike(song.id) }.getOrDefault(false)
            if (ok) {
                data = data?.copy(recommendSongs = data?.recommendSongs.orEmpty().filterNot { it.id == song.id })
            }
        }
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("发现音乐", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        com.splayer.android.ui.theme.SoundBadge(
                            color = MaterialTheme.colorScheme.primary,
                            active = snapshot.isPlaying
                        )
                    }
                    Text("每一次聆听，都是新的相遇", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                com.splayer.android.ui.theme.MusicIconButton(
                    onClick = onOpenSearch,
                    icon = Icons.Filled.Search,
                    contentDescription = "搜索",
                    modifier = Modifier.focusRequester(searchFocus)
                )
                com.splayer.android.ui.components.CrashLogEntry()
                com.splayer.android.ui.theme.MusicIconButton(
                    onClick = onOpenSettings,
                    icon = Icons.Filled.Settings,
                    contentDescription = "设置"
                )
            }
        }

        if (!hasApi) {
            item {
                Card(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(20.dp)) {
                        Text(if (settings.localOnly) "沉浸在本地音乐里" else "连接在线曲库", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (settings.localOnly) "当前是纯本地模式，你的音乐都在这里。想听在线曲库时，随时到设置里打开网络。"
                            else "登录、评论、云盘等在线能力需要一个音乐服务。配置好地址后，整座曲库就向你敞开了。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onOpenSettings) { Text(if (settings.localOnly) "设置" else "去配置") }
                            TextButton(onClick = onOpenLocal) { Text("打开本地音乐") }
                        }
                    }
                }
            }
        }

        if (loading && data == null) item { Loading() }
        error?.let { message ->
            if (hasApi) item { ErrorPane(message) { load() } }
        }

        val continueListening = library.history.map { it.song }
            .distinctBy { "${it.source}:${it.id}" }.take(5)
        if (continueListening.isNotEmpty()) {
            item { SectionTitle("继续收听", "接着上次播放", action = "播放全部") { container.player.playSongs(continueListening) } }
            itemsIndexed(continueListening) { index, song ->
                SongRow(song, index) { container.player.playSongs(continueListening, index) }
            }
        }

        val home = data
        if (home != null) {
            if (home.banners.isNotEmpty()) {
                item { com.splayer.android.ui.theme.WaveDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(home.banners) { banner ->
                            Box(
                                Modifier.width(300.dp).height(130.dp).clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .musicPress(onClick = {
                                        if (banner.targetType == 1000 && banner.targetId > 0) onOpenPlaylist(banner.targetId)
                                    })
                            ) {
                                AsyncImage(
                                    model = banner.imageUrl, contentDescription = banner.title,
                                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(130.dp)
                                )
                                Box(
                                    Modifier.align(Alignment.BottomStart).fillMaxWidth().height(64.dp)
                                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
                                )
                                Text(
                                    banner.title,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                                    color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            if (home.recommendSongs.isNotEmpty()) {
                item {
                    SectionTitle(
                        "每日推荐",
                        "根据你的口味生成",
                        action = "播放全部"
                    ) {
                        container.player.playSongs(home.recommendSongs)
                    }
                }
                itemsIndexed(home.recommendSongs.take(5)) { index, song ->
                    var menu by remember(song.id) { mutableStateOf(false) }
                    SongRow(song, index, trailing = {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "更多") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("不感兴趣") },
                                    onClick = { menu = false; dislike(song) }
                                )
                            }
                        }
                    }) { container.player.playSongs(home.recommendSongs, index) }
                }
            }

            if (radars.isNotEmpty()) {
                item { SectionTitle("雷达歌单", "为你持续探索新歌") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                        items(radars) { playlist ->
                            PlaylistCard(playlist, 140) { onOpenPlaylist(playlist.id) }
                        }
                    }
                }
            }

            if (home.recommendPlaylists.isNotEmpty()) {
                item { SectionTitle("推荐歌单", "精选好歌，为你而选") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                        items(home.recommendPlaylists) { playlist ->
                            PlaylistCard(playlist) { onOpenPlaylist(playlist.id) }
                        }
                    }
                }
            }

            if (home.topPlaylists.isNotEmpty()) {
                item { SectionTitle("热门歌单", "大家都在听") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                        items(home.topPlaylists) { playlist ->
                            PlaylistCard(playlist) { onOpenPlaylist(playlist.id) }
                        }
                    }
                }
            }

            if (home.newSongs.isNotEmpty()) {
                item { SectionTitle("新歌速递", "新鲜出炉") }
                itemsIndexed(home.newSongs.take(6)) { index, song ->
                    SongRow(song, index) { container.player.playSongs(home.newSongs, index) }
                }
            }

            if (home.toplistPlaylistsSafe().isNotEmpty()) {
                item { SectionTitle("排行榜", "实时热门") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                        items(home.toplistPlaylistsSafe()) { playlist ->
                            PlaylistCard(playlist, 140) { onOpenPlaylist(playlist.id) }
                        }
                    }
                }
            }

            if (home.recommendSongs.isEmpty() && home.recommendPlaylists.isEmpty() && home.newSongs.isEmpty()) {
                item { EmptyPane("暂无内容，请检查 API 服务是否正常") }
            }
        }

        if (hasApi) {
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = { load() }) {
                        Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("刷新内容")
                    }
                }
            }
        }
    }
}

private fun HomeData.toplistPlaylistsSafe(): List<Playlist> = toplists.filter { it.id > 0 }

@Composable
fun HomeEmptyHint(onOpenLocal: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.Headphones, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text("还没有音乐", style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = onOpenLocal) { Text("去本地音乐看看") }
    }
}