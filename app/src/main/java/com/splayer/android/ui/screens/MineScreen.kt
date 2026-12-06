package com.splayer.android.ui.screens

import android.widget.Toast
import com.splayer.android.util.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.splayer.android.ui.theme.TextButton
import androidx.compose.runtime.Composable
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
import com.splayer.android.di.AppContainer
import com.splayer.android.data.api.userLevel
import com.splayer.android.data.api.userSubcount
import com.splayer.android.data.model.UserLevel
import com.splayer.android.data.model.UserSubcount
import androidx.compose.runtime.LaunchedEffect
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.PlaylistCard
import com.splayer.android.ui.components.SectionTitle
import com.splayer.android.ui.theme.SoundBadge
import com.splayer.android.ui.theme.musicPress
import kotlinx.coroutines.launch

@Composable
fun MineScreen(
    container: AppContainer,
    onOpenLogin: () -> Unit,
    onOpenLocalPlaylist: (String) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSubsonic: () -> Unit,
    onOpenStreaming: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenFm: () -> Unit,
    onOpenLikes: () -> Unit,
    onOpenLocal: () -> Unit,
    onOpenCloud: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account by container.account.state.collectAsState()
    val library by container.playlists.data.collectAsState()
    val settings by container.settings.settings.collectAsState()
    var createDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var level by remember { mutableStateOf<UserLevel?>(null) }
    var subcount by remember { mutableStateOf<UserSubcount?>(null) }
    LaunchedEffect(account.loggedIn) {
        if (account.loggedIn) {
            level = runCatching { container.api.userLevel() }.getOrNull()
            subcount = runCatching { container.api.userSubcount() }.getOrNull()
        }
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("我的", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, "设置") }
            }
        }
        item {
            val user = account.user
            Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(user?.avatarUrl, Modifier.size(64.dp), 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                user?.nickname ?: "本地音乐库",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            if ((user?.vipType ?: 0) > 0) Icon(
                                Icons.Filled.Verified, "黑胶 VIP",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            user?.signature ?: "扫描本地歌曲 · 离线也能听",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (user != null) {
                            Text("${user.follows} 关注 · ${user.fans} 粉丝 · ${user.playlistCount} 歌单", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            level?.let {
                                Text("Lv.${it.level} · 累计听歌 ${it.nowPlayCount} 首", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            subcount?.let {
                                Text("收藏歌曲 ${it.likedSongs} · 歌单 ${it.likedPlaylists} · 专辑 ${it.subscribedAlbums} · 歌手 ${it.subscribedArtists}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                    // 未登录时不再放置醒目的「登录」按钮；
                    // 登录入口收敛到「更多」分组底部，避免普通用户误触在线登录链路。
                }
            }
        }
        if (account.loggedIn) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        scope.launch {
                            runCatching { container.api.dailySignin() }
                                .onSuccess { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_SHORT).show() }
                        }
                    }, modifier = Modifier.weight(1f)) { Text("每日签到") }
                    Button(onClick = {
                        scope.launch {
                            runCatching { container.api.yunbeiSignin() }
                                .onSuccess { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_SHORT).show() }
                        }
                    }, modifier = Modifier.weight(1f)) { Text("云贝签到") }
                    Button(onClick = { container.account.refresh() }, modifier = Modifier.weight(1f)) { Text("刷新") }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                QuickEntry(Icons.Filled.Favorite, "我喜欢", "${library.favoriteSongs.size}") { onOpenLocalPlaylist("favorites") }
                QuickEntry(Icons.Filled.History, "最近播放", "${library.history.size}") { onOpenHistory() }
                QuickEntry(Icons.Filled.Download, "下载", "${library.downloads.size}") { onOpenDownloads() }
                QuickEntry(Icons.Filled.LibraryMusic, "本地音乐", "") { onOpenLocal() }
            }
        }
        item {
            SectionTitle("本地歌单", "${library.playlists.size} 个")
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { createDialog = true }) { Text("+ 新建歌单") }
                TextButton(onClick = { onOpenLocalPlaylist("favorites") }) { Text("我喜欢的音乐") }
            }
        }
        items(library.playlists) { playlist ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpenLocalPlaylist(playlist.id) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Cover(playlist.coverUrl, Modifier.size(48.dp), 8.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(playlist.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${playlist.songs.size} 首", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (account.playlists.isNotEmpty()) {
            item { SectionTitle("我的网易云歌单", "${account.playlists.size} 个") }
            item {
                LazyRowRow(account.playlists.map { it to it.id }, onOpenPlaylist)
            }
        }
        item { SectionTitle("更多", null) }
        item { SettingRow(Icons.Filled.BarChart, "听歌统计", "播放次数、常听歌手与缓存") { onOpenStats() } }
        item { SettingRow(Icons.Filled.Celebration, "私人 FM", "根据口味持续推荐") { onOpenFm() } }
        item { SettingRow(Icons.Filled.Favorite, "我的收藏", "专辑、歌手、MV、电台") { onOpenLikes() } }
        item { SettingRow(Icons.Filled.Cloud, "云盘", "上传、播放与管理云端音乐") { onOpenCloud() } }
        item { SettingRow(Icons.Filled.Storage, "Subsonic / Navidrome 服务器", if (settings.subsonicServers.isEmpty()) "未配置" else "${settings.subsonicServers.size} 个") { onOpenSubsonic() } }
        item { SettingRow(Icons.Filled.Storage, "Jellyfin / Emby 服务器", if (settings.streamingServers.isEmpty()) "未配置" else "${settings.streamingServers.size} 个") { onOpenStreaming() } }
        item { SettingRow(Icons.Filled.Settings, "设置", "API、音质、歌词、主题") { onOpenSettings() } }
        // 账号入口刻意低调：仅列在「更多」末尾，不放在资料卡上，
        // 供需要同步在线歌单的用户（或高级用户手动导入 Cookie）自行进入。
        item {
            Row(
                Modifier.fillMaxWidth().clickable { onOpenLogin() }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (account.loggedIn) "账号 · ${account.user?.nickname ?: ""}" else "账号",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }
        }
        if (account.loggedIn) {
            item { SettingRow(Icons.AutoMirrored.Filled.Logout, "退出登录", account.user?.nickname ?: "") {
                scope.launch { container.account.logout() }
            } }
        }
    }

    if (createDialog) {
        AlertDialog(
            onDismissRequest = { createDialog = false },
            title = { Text("新建歌单") },
            text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("歌单名称") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    if (newName.isNotBlank()) container.playlists.createPlaylist(newName.trim())
                    newName = ""
                    createDialog = false
                }) { Text("创建") }
            },
            dismissButton = { TextButton(onClick = { createDialog = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun LazyRowRow(items: List<Pair<com.splayer.android.data.model.Playlist, Long>>, onOpen: (Long) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 10.dp)) {
        items(items) { (playlist, id) -> PlaylistCard(playlist) { onOpen(id) } }
    }
}

@Composable
private fun QuickEntry(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, count: String, onClick: () -> Unit) {
    // 与其他卡片保持一致的弹性按压手感，避免快捷入口"按下去没反应"。
    Column(Modifier.musicPress(onClick = onClick).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, title, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(4.dp))
        Text(title, style = MaterialTheme.typography.labelMedium)
        if (count.isNotBlank()) Text(count, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}