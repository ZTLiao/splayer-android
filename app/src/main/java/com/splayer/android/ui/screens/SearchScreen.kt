package com.splayer.android.ui.screens

import com.splayer.android.util.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.splayer.android.data.model.Album
import com.splayer.android.data.model.Artist
import com.splayer.android.data.model.Mv
import com.splayer.android.data.model.Playlist
import com.splayer.android.data.model.Radio
import com.splayer.android.data.model.SearchResult
import com.splayer.android.data.model.SearchSuggestion
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.PlaylistCard
import com.splayer.android.ui.components.SectionTitle
import com.splayer.android.ui.components.SongRow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SearchTab(val label: String, val type: Int) {
    ALL("综合", 1), SONGS("歌曲", 1), ALBUMS("专辑", 10), ARTISTS("歌手", 100), PLAYLISTS("歌单", 1000), MVS("MV", 1004), VIDEOS("视频", 1014), RADIOS("电台", 1009)
}

@Composable
fun SearchScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenMv: (Long) -> Unit,
    onOpenRadio: (Long) -> Unit
) {
    val settings by container.settings.settings.collectAsState()
    var query by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf(SearchTab.ALL) }
    var platform by remember { mutableStateOf("netease") }
    var result by remember { mutableStateOf<SearchResult?>(null) }
    var suggestions by remember { mutableStateOf<SearchSuggestion?>(null) }
    var hot by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var submitted by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        runCatching { container.api.hotSearch() }.onSuccess { hot = it }
    }

    LaunchedEffect(query) {
        if (query.isBlank()) {
            suggestions = null
            return@LaunchedEffect
        }
        delay(320)
        runCatching { container.api.searchSuggest(query) }.onSuccess { suggestions = it }
    }

    fun submit(text: String = query) {
        val q = text.trim()
        if (q.isEmpty()) return
        query = q
        submitted = q
        settingsAddRecent(container, q)
        suggestions = null
        doSearch(scope, container, platform, q, activeTab) { r, e, l ->
            result = r; error = e; loading = l
        }
    }

    fun changeTab(tab: SearchTab) {
        activeTab = tab
        val q = submitted ?: return
        doSearch(scope, container, platform, q, tab) { r, e, l -> result = r; error = e; loading = l }
    }

    fun changePlatform(value: String) {
        if (platform == value) return
        platform = value
        activeTab = SearchTab.ALL
        result = null
        error = null
        val q = submitted ?: return
        doSearch(scope, container, value, q, SearchTab.ALL) { r, e, l ->
            result = r; error = e; loading = l
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("搜索歌曲、歌手、专辑、歌单") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = ""; submitted = null; result = null }) {
                        Icon(Icons.Filled.Close, "清空")
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                // 键盘回车直接搜索，无需再点顶部「搜索」按钮。
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() })
            )
            com.splayer.android.ui.theme.TextButton(onClick = { submit() }) { Text("搜索") }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("netease" to "网易云", "qqmusic" to "QQ音乐", "kugou" to "酷狗").forEach { (value, label) ->
                FilterChip(
                    selected = platform == value,
                    onClick = { changePlatform(value) },
                    label = { Text(label) }
                )
            }
        }

        val visibleTabs = SearchTab.entries.filter {
            platform == "netease" || it.type in setOf(1, 10, 100, 1000)
        }
        ScrollableTabRow(selectedTabIndex = visibleTabs.indexOf(activeTab).coerceAtLeast(0), edgePadding = 0.dp) {
            visibleTabs.forEach { tab ->
                Tab(selected = activeTab == tab, onClick = { changeTab(tab) }, text = { Text(tab.label) })
            }
        }

        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!) { submit() }
            submitted == null -> {
                LazyColumn(contentPadding = PaddingValues(16.dp)) {
                    if (settings.recentSearches.isNotEmpty()) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.History, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("最近搜索", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
                                items(settings.recentSearches) { term ->
                                    AssistChip(onClick = { submit(term) }, label = { Text(term) })
                                }
                            }
                        }
                    }
                    if (hot.isNotEmpty()) {
                        item { Text("热门搜索", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                        items(hot.take(20)) { term ->
                            Text(
                                term,
                                modifier = Modifier.fillMaxWidth().clickable { submit(term) }.padding(vertical = 10.dp),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                    if (suggestions != null) {
                        val s = suggestions!!
                        if (s.songs.isNotEmpty() || s.artists.isNotEmpty() || s.albums.isNotEmpty()) {
                            item { Text("搜索建议", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                            items(s.songs.take(5)) { song ->
                                SongRow(song) { submit(song.name) }
                            }
                            items(s.artists.take(3)) { artist ->
                                Text("歌手 · ${artist.name}", Modifier.fillMaxWidth().clickable { onOpenArtist(artist.id) }.padding(16.dp))
                            }
                            items(s.albums.take(3)) { album ->
                                Text("专辑 · ${album.name}", Modifier.fillMaxWidth().clickable { onOpenAlbum(album.id) }.padding(16.dp))
                            }
                        }
                    }
                    if (hot.isEmpty() && settings.recentSearches.isEmpty()) {
                        item { EmptyPane("输入关键词开始搜索吧") }
                    }
                }
            }
            else -> SearchResults(
                result = result, tab = activeTab,
                onOpenPlaylist = onOpenPlaylist, onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist, onOpenMv = onOpenMv, onOpenRadio = onOpenRadio,
                onPlay = { list, index -> container.player.playSongs(list, index) }
            )
        }
    }
}

@Composable
private fun SearchResults(
    result: SearchResult?,
    tab: SearchTab,
    onOpenPlaylist: (Long) -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenMv: (Long) -> Unit,
    onOpenRadio: (Long) -> Unit,
    onPlay: (List<Song>, Int) -> Unit
) {
    val r = result
    if (r == null) {
        EmptyPane("没有找到相关内容")
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
        when (tab) {
            SearchTab.SONGS, SearchTab.ALL -> {
                if (r.songs.isEmpty()) item { EmptyPane("没有找到歌曲") }
                items(r.songs) { song ->
                    SongRow(song) { onPlay(r.songs, r.songs.indexOf(song).coerceAtLeast(0)) }
                }
                if (tab == SearchTab.ALL) {
                    if (r.artists.isNotEmpty()) {
                        item { SectionTitle("相关歌手") }
                        items(r.artists.take(3)) { artist -> ArtistRow(artist) { onOpenArtist(artist.id) } }
                    }
                    if (r.albums.isNotEmpty()) {
                        item { SectionTitle("相关专辑") }
                        items(r.albums.take(4)) { album ->
                            Row(Modifier.fillMaxWidth().clickable { onOpenAlbum(album.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(album.coverUrl, Modifier.size(52.dp), 8.dp)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(album.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(album.artist.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (r.playlists.isNotEmpty()) {
                        item { SectionTitle("相关歌单") }
                        item {
                            LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) {
                                items(r.playlists.take(6)) { playlist ->
                                    PlaylistCard(playlist) { onOpenPlaylist(playlist.id) }
                                }
                            }
                        }
                    }
                }
            }
            SearchTab.ALBUMS -> {
                if (r.albums.isEmpty()) item { EmptyPane("没有找到专辑") }
                items(r.albums.chunked(2)) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        row.forEach { album -> AlbumCard(album, Modifier.weight(1f)) { onOpenAlbum(album.id) } }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            SearchTab.ARTISTS -> {
                if (r.artists.isEmpty()) item { EmptyPane("没有找到歌手") }
                items(r.artists) { artist -> ArtistRow(artist) { onOpenArtist(artist.id) } }
            }
            SearchTab.PLAYLISTS -> {
                if (r.playlists.isEmpty()) item { EmptyPane("没有找到歌单") }
                items(r.playlists.chunked(2)) { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        row.forEach { playlist -> PlaylistCard(playlist, 172) { onOpenPlaylist(playlist.id) } }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            SearchTab.MVS, SearchTab.VIDEOS -> {
                if (r.mvs.isEmpty()) item { EmptyPane("没有找到视频") }
                items(r.mvs) { mv -> MvRow(mv) { onOpenMv(mv.id) } }
            }
            SearchTab.RADIOS -> {
                if (r.radios.isEmpty()) item { EmptyPane("没有找到电台") }
                items(r.radios) { radio ->
                    Row(Modifier.fillMaxWidth().clickable { onOpenRadio(radio.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(radio.coverUrl, Modifier.size(64.dp), 10.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(radio.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(radio.creatorName.ifBlank { "${radio.programCount} 期节目" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumCard(album: Album, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick).padding(8.dp)) {
        Cover(album.coverUrl, Modifier.fillMaxWidth().height(150.dp), 12.dp)
        Spacer(Modifier.height(6.dp))
        Text(album.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(album.artist.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun ArtistRow(artist: Artist, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(artist.coverUrl, Modifier.size(52.dp), 26.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(artist.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text("${artist.musicSize} 首歌曲 · ${artist.albumSize} 张专辑", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MvRow(mv: Mv, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(mv.coverUrl, Modifier.width(100.dp).height(58.dp), 8.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(mv.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(mv.artistName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun settingsAddRecent(container: AppContainer, query: String) {
    container.settings.addRecentSearch(query)
}

private fun doSearch(
    scope: kotlinx.coroutines.CoroutineScope,
    container: AppContainer,
    platform: String,
    query: String,
    tab: SearchTab,
    callback: (SearchResult?, String?, Boolean) -> Unit
) {
    callback(null, null, true)
    scope.launch {
        runCatching {
            if (platform != "netease") {
                val platformType: (SearchTab) -> Int = { target ->
                    when (target.type) {
                        10 -> 8
                        100 -> 1
                        1000 -> 2
                        else -> 0
                    }
                }
                if (tab == SearchTab.ALL) {
                    val types = listOf(SearchTab.SONGS, SearchTab.ALBUMS, SearchTab.ARTISTS, SearchTab.PLAYLISTS)
                    val responses = types.map { target ->
                        async { container.platformApi.search(platform, query, platformType(target), 1, 20) }
                    }.awaitAll()
                    SearchResult(
                        songs = responses[0].songs,
                        albums = responses[1].albums,
                        artists = responses[2].artists,
                        playlists = responses[3].playlists
                    )
                } else {
                    container.platformApi.search(platform, query, platformType(tab), 1, 30)
                }
            } else if (tab == SearchTab.ALL) {
                val responses = listOf(1, 10, 100, 1000, 1004).map { type ->
                    async { container.api.search(query, type, 20, 0) }
                }.awaitAll()
                SearchResult(
                    songs = responses[0].songs,
                    albums = responses[1].albums,
                    artists = responses[2].artists,
                    playlists = responses[3].playlists,
                    mvs = responses[4].mvs
                )
            } else {
                // 公共 Netease API 的视频搜索接口可能为空，此时回退到 MV 搜索
                val type = if (tab == SearchTab.VIDEOS) 1004 else tab.type
                container.api.search(query, type, 30, 0)
            }
        }.onSuccess { callback(it, null, false) }
            .onFailure { callback(null, it.message ?: "搜索失败", false) }
    }
}