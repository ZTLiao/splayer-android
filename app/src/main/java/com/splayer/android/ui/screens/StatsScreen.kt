package com.splayer.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.splayer.android.ui.theme.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.SectionTitle
import com.splayer.android.ui.components.SongRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** SPlayer-Next Stats 页的 Android 等价实现：听歌统计 + API 缓存统计。 */
@Composable
fun StatsScreen(container: AppContainer, onBack: () -> Unit) {
    val library by container.playlists.data.collectAsState()
    val history = library.history
    val cache = container.apiCache.stats()

    val songCounts = history.groupingBy { it.song }.eachCount().toList()
        .sortedByDescending { it.second }.take(10)
    val artistCounts = history.flatMap { it.song.artists.map { artist -> artist.name } }
        .filter { it.isNotBlank() }.groupingBy { it }.eachCount().toList()
        .sortedByDescending { it.second }.take(8)

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text("听歌统计", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
        item {
            Card(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(20.dp)) {
                Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    StatValue("播放记录", history.size.toString())
                    StatValue("不同歌曲", songCounts.size.toString())
                    StatValue("喜欢音乐", library.favoriteSongs.size.toString())
                }
            }
        }
        item { SectionTitle("最近 7 天", "按播放记录统计") }
        item {
            val days = (6 downTo 0).map { offset ->
                val day = System.currentTimeMillis() - offset * 86_400_000L
                val label = SimpleDateFormat("MM/dd", Locale.getDefault()).format(Date(day))
                val count = history.count { it.playedAt >= day - 86_400_000L && it.playedAt <= day }
                label to count
            }
            val max = days.maxOf { it.second }.coerceAtLeast(1)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                days.forEach { (label, count) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(count.toString(), style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier.width(24.dp).height((12 + 80 * count / max).dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (artistCounts.isNotEmpty()) {
            item { SectionTitle("常听歌手") }
            items(artistCounts) { (name, count) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text("$count 次", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (songCounts.isNotEmpty()) {
            item { SectionTitle("常听歌曲") }
            items(songCounts) { (song, count) ->
                SongRow(song, trailing = {
                    Text("$count 次", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }) { container.player.playSong(song) }
            }
        } else {
            item { EmptyPane("还没有听歌记录") }
        }
        item { SectionTitle("API 缓存", "对齐 SPlayer-Next 的缓存可视化") }
        item {
            Card(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Text("缓存条目：${cache.count}（过期 ${cache.expiredCount}）")
                    Text("占用空间：${formatBytes(cache.sizeBytes)}")
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { container.apiCache.clear() }) { Text("清空缓存") }
                }
            }
        }
    }
}

@Composable
private fun StatValue(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1024f / 1024f)
    bytes >= 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024f)
    else -> "$bytes B"
}
