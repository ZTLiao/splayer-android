package com.splayer.android.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.SongRow
import kotlinx.coroutines.launch

@Composable
fun FmScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    fun load(play: Boolean) {
        loading = true
        error = null
        scope.launch {
            runCatching { container.api.personalFm() }
                .onSuccess {
                    songs = it
                    if (play && it.isNotEmpty()) container.player.playSongs(it)
                }
                .onFailure { error = it.message }
            loading = false
        }
    }
    LaunchedEffect(Unit) { load(false) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Column(Modifier.weight(1f)) {
                Text("私人 FM", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("根据你的喜好持续推荐", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { load(true) }) { Icon(Icons.Filled.Refresh, "换一批") }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Button(onClick = { if (songs.isNotEmpty()) container.player.playSongs(songs) }) { Text("播放全部") }
            Spacer(Modifier.weight(1f))
            Button(onClick = { load(true) }) { Text("换一批") }
        }
        when {
            loading -> Loading()
            error != null -> ErrorPane(error!!) { load(false) }
            songs.isEmpty() -> EmptyPane("当前 API 不支持私人 FM 或暂无推荐")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(songs) { index, song ->
                    SongRow(song, index) { container.player.playSongs(songs, index) }
                }
            }
        }
    }
}