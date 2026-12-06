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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.splayer.android.data.api.userAlbums
import com.splayer.android.data.api.userArtists
import com.splayer.android.data.api.userMvs
import com.splayer.android.data.api.userRadios
import com.splayer.android.data.model.Album
import com.splayer.android.data.model.Artist
import com.splayer.android.data.model.Mv
import com.splayer.android.data.model.Radio
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import kotlinx.coroutines.launch

@Composable
fun LikesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenArtist: (Long) -> Unit,
    onOpenMv: (Long) -> Unit,
    onOpenRadio: (Long) -> Unit
) {
    val account by container.account.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var albums by remember { mutableStateOf<List<Album>>(emptyList()) }
    var artists by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var mvs by remember { mutableStateOf<List<Mv>>(emptyList()) }
    var radios by remember { mutableStateOf<List<Radio>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun load(index: Int) {
        if (!account.loggedIn) return
        loading = true
        error = null
        scope.launch {
            runCatching {
                when (index) {
                    0 -> albums = container.api.userAlbums()
                    1 -> artists = container.api.userArtists()
                    2 -> mvs = container.api.userMvs()
                    else -> radios = container.api.userRadios()
                }
            }.onFailure { error = it.message }
            loading = false
        }
    }
    LaunchedEffect(tab, account.loggedIn) { if (account.loggedIn) load(tab) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("我的收藏", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (!account.loggedIn) {
            Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("登录后查看收藏的专辑、歌手、MV 与电台", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onLogin) { Text("去登录") }
            }
            return@Column
        }
        TabRow(selectedTabIndex = tab) {
            listOf("专辑", "歌手", "MV", "电台").forEachIndexed { index, label ->
                Tab(selected = tab == index, onClick = { tab = index }, text = { Text(label) })
            }
        }
        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!) { load(tab) }
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 20.dp)) {
                when (tab) {
                    0 -> {
                        if (albums.isEmpty()) item { EmptyPane("还没有收藏专辑") }
                        items(albums.chunked(2)) { row ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                                row.forEach { album ->
                                    Column(Modifier.weight(1f).clickable { onOpenAlbum(album.id) }.padding(8.dp)) {
                                        Cover(album.coverUrl, Modifier.fillMaxWidth().height(150.dp), 12.dp)
                                        Text(album.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                        Text(album.artist.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    1 -> {
                        if (artists.isEmpty()) item { EmptyPane("还没有收藏歌手") }
                        items(artists) { artist ->
                            Row(Modifier.fillMaxWidth().clickable { onOpenArtist(artist.id) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(artist.coverUrl, Modifier.size(56.dp), 28.dp)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(artist.displayName, style = MaterialTheme.typography.bodyLarge)
                                    Text("${artist.musicSize} 首歌曲", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    2 -> {
                        if (mvs.isEmpty()) item { EmptyPane("还没有收藏 MV") }
                        items(mvs) { mv ->
                            Row(Modifier.fillMaxWidth().clickable { onOpenMv(mv.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(mv.coverUrl, Modifier.width(110.dp).height(62.dp), 8.dp)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(mv.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(mv.artistName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    else -> {
                        if (radios.isEmpty()) item { EmptyPane("还没有收藏电台") }
                        items(radios) { radio ->
                            Row(Modifier.fillMaxWidth().clickable { onOpenRadio(radio.id) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Cover(radio.coverUrl, Modifier.size(64.dp), 10.dp)
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(radio.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(radio.creatorName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}