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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.splayer.android.data.api.radioCatList
import com.splayer.android.data.api.radioDetail
import com.splayer.android.data.api.radioPrograms
import com.splayer.android.data.api.radioRecommend
import com.splayer.android.data.api.radioSubscribe
import com.splayer.android.data.api.radioToplist
import com.splayer.android.data.model.Radio
import com.splayer.android.data.model.RadioProgram
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.SongRow
import com.splayer.android.ui.components.formatCount
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun RadioScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenRadio: (Long) -> Unit
) {
    var recommended by remember { mutableStateOf<List<Radio>>(emptyList()) }
    var hot by remember { mutableStateOf<List<Radio>>(emptyList()) }
    var categories by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching {
            coroutineScope {
                val rec = async { container.api.radioRecommend() }
                val hotList = async { container.api.radioToplist("hot", 20, 0) }
                val cats = async { runCatching { container.api.radioCatList() }.getOrDefault(emptyList()) }
                Triple(rec.await(), hotList.await(), cats.await())
            }
        }.onSuccess { (r, h, c) ->
            recommended = r
            hot = h
            categories = c
            error = null
        }.onFailure { error = it.message }
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Column(Modifier.weight(1f)) {
                Text("电台", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("播客、情感、音乐电台", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!) { error = null }
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                if (categories.isNotEmpty()) {
                    item { Text("分类", Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(categories) { (name, _) -> AssistChip(onClick = {}, label = { Text(name) }) }
                        }
                    }
                }
                if (recommended.isNotEmpty()) {
                    item { Text("推荐电台", Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
                            items(recommended) { radio -> RadioCard(radio) { onOpenRadio(radio.id) } }
                        }
                    }
                }
                if (hot.isNotEmpty()) {
                    item { Text("热门电台", Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                    items(hot.chunked(2)) { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                            row.forEach { radio ->
                                Column(Modifier.weight(1f).clickable { onOpenRadio(radio.id) }.padding(8.dp)) {
                                    Cover(radio.coverUrl, Modifier.fillMaxWidth().height(140.dp), 12.dp)
                                    Spacer(Modifier.height(6.dp))
                                    Text(radio.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                    Text("${formatCount(radio.subCount)} 订阅", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (recommended.isEmpty() && hot.isEmpty()) item { EmptyPane("暂无电台数据") }
            }
        }
    }
}

@Composable
private fun RadioCard(radio: Radio, onClick: () -> Unit) {
    Column(Modifier.width(160.dp).clickable(onClick = onClick).padding(6.dp)) {
        Cover(radio.coverUrl, Modifier.fillMaxWidth().height(160.dp), 14.dp)
        Spacer(Modifier.height(6.dp))
        Text(radio.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(radio.creatorName.ifBlank { "${formatCount(radio.subCount)} 订阅" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
fun RadioDetailScreen(
    container: AppContainer,
    id: Long,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var radio by remember { mutableStateOf<Radio?>(null) }
    var programs by remember { mutableStateOf<List<RadioProgram>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var subscribed by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }

    LaunchedEffect(id) {
        runCatching {
            coroutineScope {
                val detail = async { container.api.radioDetail(id) }
                val list = async { container.api.radioPrograms(id, 30, 0) }
                detail.await() to list.await()
            }
        }.onSuccess { (d, p) ->
            radio = d
            subscribed = d?.subscribed == true
            programs = p
            error = null
        }.onFailure { error = it.message }
        loading = false
    }

    when {
        loading -> Loading()
        error != null -> Column(Modifier.fillMaxSize()) { BackButton(onBack); ErrorPane(error!!) }
        radio != null -> {
            val r = radio!!
            val playable = programs.mapNotNull { it.mainSong }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item { Row(Modifier.fillMaxWidth().padding(8.dp)) { BackButton(onBack) } }
                item {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(r.coverUrl, Modifier.size(130.dp), 16.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(r.creatorName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${r.programCount} 期 · ${formatCount(r.subCount)} 订阅", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Button(onClick = { if (playable.isNotEmpty()) container.player.playSongs(playable) }) {
                                    Icon(Icons.Filled.PlayArrow, null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("播放")
                                }
                                IconButton(onClick = {
                                    scope.launch {
                                        if (container.api.radioSubscribe(id, !subscribed)) subscribed = !subscribed
                                    }
                                }) {
                                    Icon(if (subscribed) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "订阅")
                                }
                            }
                        }
                    }
                }
                r.description?.takeIf { it.isNotBlank() }?.let {
                    item { Text(it, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                item {
                    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { tab = 0 }, label = { Text("节目") })
                        AssistChip(onClick = { tab = 1 }, label = { Text("按歌曲播放") })
                    }
                }
                if (tab == 0) {
                    itemsIndexed(programs) { index, program ->
                        Row(Modifier.fillMaxWidth().clickable {
                            program.mainSong?.let { song ->
                                val queue = programs.mapNotNull { it.mainSong }
                                container.player.playSongs(queue, queue.indexOfFirst { it.id == song.id }.coerceAtLeast(0))
                            }
                        }.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            Cover(program.coverUrl, Modifier.size(56.dp), 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(program.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${program.radioName} · ${formatCount(program.listenerCount)} 收听", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                    if (programs.isEmpty()) item { EmptyPane("暂无节目") }
                } else {
                    itemsIndexed(playable) { index, song ->
                        SongRow(song, index) { container.player.playSongs(playable, index) }
                    }
                }
            }
        }
    }
}