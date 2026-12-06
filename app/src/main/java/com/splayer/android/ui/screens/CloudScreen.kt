package com.splayer.android.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.splayer.android.util.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.splayer.android.ui.theme.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.splayer.android.data.model.CloudSong
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.ErrorPane
import com.splayer.android.ui.components.Loading
import com.splayer.android.ui.components.SongRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun CloudScreen(container: AppContainer, onLogin: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account by container.account.state.collectAsState()
    val currentSettings by container.settings.settings.collectAsState()
    var songs by remember { mutableStateOf<List<CloudSong>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var matchTarget by remember { mutableStateOf<CloudSong?>(null) }
    var matchResults by remember { mutableStateOf<List<Song>>(emptyList()) }

    fun load() {
        if (!account.loggedIn || currentSettings.localOnly) return
        loading = true
        scope.launch {
            runCatching { container.api.cloudSongs() }
                .onSuccess { songs = it; error = null }
                .onFailure { error = it.message }
            loading = false
        }
    }
    LaunchedEffect(account.loggedIn, currentSettings.localOnly) { if (account.loggedIn && !currentSettings.localOnly) load() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = runCatching {
                        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) c.getString(0) else null
                        }
                    }.getOrNull()
                    val ext = displayName?.substringAfterLast('.', "mp3")?.takeIf { it.length in 2..5 } ?: "mp3"
                    val name = "upload_${System.currentTimeMillis()}.$ext"
                    val file = File(context.cacheDir, name)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("无法读取文件")
                    container.api.uploadCloudSong(file)
                    file.delete()
                }
            }
            uploading = false
            result.onSuccess {
                Toast.makeText(context, "上传成功", Toast.LENGTH_SHORT).show()
                load()
            }.onFailure { Toast.makeText(context, it.message ?: "上传失败", Toast.LENGTH_LONG).show() }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("音乐云盘", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("${songs.size} 首云端歌曲", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (uploading) CircularProgressIndicator(Modifier.size(24.dp))
            else IconButton(onClick = { picker.launch(arrayOf("audio/*")) }) { Icon(Icons.Filled.CloudUpload, "上传") }
            IconButton(onClick = { load() }) { Icon(Icons.Filled.Refresh, "刷新") }
        }
        if (currentSettings.localOnly) {
            EmptyPane("本地播放器模式已开启，云盘暂不可用")
        } else if (!account.loggedIn) {
            Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("登录后可上传、播放和管理云盘歌曲", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onLogin) { Text("去登录") }
            }
        } else when {
            loading && songs.isEmpty() -> Loading()
            error != null -> ErrorPane(error!!) { load() }
            songs.isEmpty() -> EmptyPane("云盘还是空的，点击右上角上传歌曲")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(songs) { index, item ->
                    var expanded by remember(item.song.id) { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth()) {
                        Box(Modifier.weight(1f)) {
                            SongRow(item.song, index, onClick = {
                                container.player.playSongs(songs.map { it.song }, index)
                            })
                        }
                        Box {
                            IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.MoreVert, "更多") }
                            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                DropdownMenuItem(text = { Text("纠正匹配") }, onClick = {
                                    expanded = false
                                    matchTarget = item
                                    scope.launch {
                                        runCatching { container.api.search(item.song.name, 1, 10, 0) }
                                            .onSuccess { matchResults = it.songs }
                                    }
                                })
                                DropdownMenuItem(text = { Text("删除云盘歌曲") }, onClick = {
                                    expanded = false
                                    scope.launch {
                                        if (container.api.deleteCloudSong(item.song.id)) load()
                                    }
                                })
                            }
                        }
                    }
                }
            }
        }
    }

    matchTarget?.let { target ->
        val uid = account.user?.id ?: 0
        AlertDialog(
            onDismissRequest = { matchTarget = null },
            title = { Text("纠正云盘匹配") },
            text = {
                LazyColumn(Modifier.height(360.dp)) {
                    items(matchResults) { song ->
                        Text(
                            "${song.name} · ${song.artistText}",
                            Modifier.fillMaxWidth().clickable {
                                scope.launch {
                                    val ok = container.api.matchCloudSong(target.song.id, uid, song.id)
                                    if (ok) {
                                        Toast.makeText(context, "已提交匹配", Toast.LENGTH_SHORT).show()
                                        matchTarget = null
                                        load()
                                    } else Toast.makeText(context, "匹配失败", Toast.LENGTH_SHORT).show()
                                }
                            }.padding(12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (matchResults.isEmpty()) item { Text("没有找到匹配歌曲", Modifier.padding(12.dp)) }
                }
            },
            confirmButton = { TextButton(onClick = { matchTarget = null }) { Text("关闭") } }
        )
    }
}