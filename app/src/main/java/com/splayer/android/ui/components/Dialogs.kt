package com.splayer.android.ui.components

import com.splayer.android.util.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.splayer.android.ui.theme.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer

@Composable
fun AddToPlaylistDialog(
    container: AppContainer,
    songs: List<Song>,
    onDismiss: () -> Unit,
    onDone: (String) -> Unit
) {
    val data by container.playlists.data.collectAsState()
    var newName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加到歌单") },
        text = {
            Column(Modifier.height(360.dp).verticalScroll(rememberScrollState())) {
                data.playlists.forEach { playlist ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            container.playlists.addSongs(playlist.id, songs)
                            onDone("已添加到「${playlist.name}」")
                            onDismiss()
                        }.padding(vertical = 12.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Cover(playlist.coverUrl, Modifier.size(40.dp), 8.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(playlist.name, fontWeight = FontWeight.Medium)
                            Text("${playlist.songs.size} 首", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (creating) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("新歌单名称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = {
                        if (newName.isNotBlank()) {
                            val created = container.playlists.createPlaylist(newName.trim(), songs)
                            onDone("已创建「${created.name}」")
                            onDismiss()
                        }
                    }) { Text("创建并添加") }
                } else {
                    TextButton(onClick = { creating = true }) { Text("+ 新建歌单") }
                }
                if (data.playlists.isEmpty() && !creating) {
                    Text("还没有本地歌单", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}