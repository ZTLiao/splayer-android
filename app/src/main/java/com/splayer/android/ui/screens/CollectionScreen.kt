package com.splayer.android.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.splayer.android.ui.theme.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.splayer.android.data.model.DownloadState
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.SongRow
import com.splayer.android.ui.components.formatDuration

@Composable
fun CollectionScreen(
    container: AppContainer,
    title: String,
    songs: List<Song>,
    onBack: () -> Unit
) {
    val snapshot by container.player.snapshot.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(" · ${songs.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(songs) { index, song ->
                val isPlaying = snapshot.song?.id == song.id && snapshot.song?.source == song.source
                SongRow(song, index, isPlaying) {
                    container.player.playSongs(songs, index)
                }
            }
            if (songs.isEmpty()) item { EmptyPane("这里还没有内容") }
        }
    }
}

@Composable
fun DownloadsScreen(container: AppContainer, onBack: () -> Unit) {
    val tasks by container.downloads.tasks.collectAsState()
    val library by container.playlists.data.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("下载管理", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            TextButton(onClick = { container.downloads.clearFinished() }) { Text("清除已完成") }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(tasks) { _, task ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(task.song.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        Text(
                            when (task.state) {
                                DownloadState.QUEUED -> "排队中"
                                DownloadState.DOWNLOADING -> "${task.progress}%"
                                DownloadState.DONE -> "已完成"
                                DownloadState.FAILED -> task.error ?: "失败"
                                DownloadState.CANCELLED -> "已取消"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (task.state == DownloadState.DOWNLOADING) {
                            LinearProgressIndicator(progress = { task.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                        }
                    }
                    if (task.state == DownloadState.DOWNLOADING || task.state == DownloadState.QUEUED) {
                        TextButton(onClick = { container.downloads.cancel(task.id) }) { Text("取消") }
                    }
                }
            }
            if (library.downloads.isNotEmpty()) {
                item { Text("已下载歌曲", Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                itemsIndexed(library.downloads) { index, song ->
                    SongRow(song, index) { container.player.playSongs(library.downloads, index) }
                }
            }
            if (tasks.isEmpty() && library.downloads.isEmpty()) item { EmptyPane("还没有下载任务") }
        }
    }
}