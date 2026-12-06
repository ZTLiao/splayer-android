package com.splayer.android.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.splayer.android.data.model.LastFmSession
import com.splayer.android.data.model.Quality
import com.splayer.android.data.model.SubsonicServer
import com.splayer.android.data.model.ThemeMode
import com.splayer.android.data.prefs.Settings
import com.splayer.android.di.AppContainer
import com.splayer.android.lyric.FloatingLyricService
import com.splayer.android.util.L10n
import com.splayer.android.ui.components.BackButton
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSubsonic: () -> Unit,
    onOpenStreaming: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsState()
    var apiBase by remember { mutableStateOf(settings.apiBaseUrl) }
    var realIp by remember { mutableStateOf(settings.realIp) }
    var showQuality by remember { mutableStateOf(false) }
    var showPlayerStyle by remember { mutableStateOf(false) }
    var showDownloadQuality by remember { mutableStateOf(false) }
    var showAddServer by remember { mutableStateOf(false) }
    var showAddStreaming by remember { mutableStateOf(false) }
    var skipKeywords by remember { mutableStateOf(settings.skipKeywords) }
    var lastFmKey by remember { mutableStateOf(settings.lastFm.apiKey) }
    var lastFmSecret by remember { mutableStateOf(settings.lastFm.apiSecret) }
    var lastFmToken by remember { mutableStateOf<String?>(null) }
    var listenBrainzToken by remember { mutableStateOf(settings.listenBrainzToken) }
    var remoteToken by remember { mutableStateOf(settings.remoteToken) }
    var remotePort by remember { mutableStateOf(settings.remotePort.toString()) }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) Toast.makeText(context, "通知权限已授予", Toast.LENGTH_SHORT).show()
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(L10n.text("settings", settings.language), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
        item { Section("网络与账号") }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = apiBase, onValueChange = { apiBase = it },
                    label = { Text("自定义 API 地址（可选）") },
                    placeholder = { Text("http://192.168.1.2:3000") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = realIp, onValueChange = { realIp = it },
                    label = { Text("realIP（可选，国内 IP）") },
                    singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        container.settings.update { it.copy(apiBaseUrl = apiBase.trim(), realIp = realIp.trim()) }
                        Toast.makeText(context, "已保存 API 配置", Toast.LENGTH_SHORT).show()
                        scope.launch {
                            runCatching { container.api.search("test", 1, 1, 0) }
                                .onSuccess { Toast.makeText(context, "API 连接成功", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, "连接失败：${it.message}", Toast.LENGTH_LONG).show() }
                        }
                    }) { Text("保存并测试") }
                }
                Text(
                    "默认直连网易云官方 API（对齐 SPlayer-Next），无需第三方中转。仅当你自建 NeteaseCloudMusicApi 服务时才需要填写自定义地址。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        item { Section("播放") }
        item {
            SettingSwitch("本地播放器模式", "仅使用本地音乐，不连接网络", settings.localOnly) {
                container.settings.update { it.copy(localOnly = !it.localOnly) }
            }
        }
        item { SettingPicker("音质", settings.quality.labelZh) { showQuality = true } }
        item { SettingPicker("下载音质", settings.downloadQuality.labelZh) { showDownloadQuality = true } }
        item {
            SettingSwitch("淡入淡出", "播放与暂停时音量渐变", settings.fade) {
                container.settings.update { it.copy(fade = !it.fade) }
            }
            SettingSwitch("自动混音", "切歌时交叉淡入淡出，队列末尾自动续播", settings.automix) {
                container.settings.update { it.copy(automix = !it.automix) }
            }
            SettingSwitch("跳过显式内容", "自动跳过脏标歌曲", settings.skipExplicit) {
                container.settings.update { it.copy(skipExplicit = !it.skipExplicit) }
            }
            SettingSwitch("沉浸模式", "播放页隐藏系统状态栏与导航栏", settings.immersiveMode) {
                container.settings.update { it.copy(immersiveMode = !it.immersiveMode) }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                OutlinedTextField(
                    value = skipKeywords,
                    onValueChange = { skipKeywords = it },
                    label = { Text("跳过关键词") },
                    placeholder = { Text("用逗号分隔，例如：翻唱,现场,Live") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                TextButton(onClick = {
                    container.settings.update { it.copy(skipKeywords = skipKeywords) }
                    Toast.makeText(context, "已保存跳过规则", Toast.LENGTH_SHORT).show()
                }) { Text("保存") }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text("淡入淡出时长：${settings.fadeSeconds} 秒", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = settings.fadeSeconds.toFloat(), valueRange = 0f..5f, steps = 4,
                    onValueChange = { v -> container.settings.update { it.copy(fadeSeconds = v.toInt()) } }
                )
            }
        }
        item {
            SettingSwitch("音乐律动显示", "播放页显示实时律动（基于输出音频，无需录音权限）", settings.showSpectrum) {
                val next = !settings.showSpectrum
                container.settings.update { it.copy(showSpectrum = next) }
            }
        }
        item {
            SettingPicker(
                "播放页视觉样式",
                com.splayer.android.ui.components.PlayerVisualStyle.of(settings.playerVisualStyle).label
            ) { showPlayerStyle = true }
        }
        item { Section("歌词") }
        item { SettingSwitch("歌词翻译", "显示歌词翻译", settings.lyricTranslation) { container.settings.update { it.copy(lyricTranslation = !it.lyricTranslation) } } }
        item { SettingSwitch("繁体歌词", "将歌词转换为繁体显示", settings.lyricTraditional) { container.settings.update { it.copy(lyricTraditional = !it.lyricTraditional) } } }
        item { SettingSwitch("逐字歌词", "逐字高亮显示", settings.lyricWordByWord) { container.settings.update { it.copy(lyricWordByWord = !it.lyricWordByWord) } } }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Text("歌词字体大小：${"%.1f".format(settings.lyricFontScale)}x", style = MaterialTheme.typography.bodyMedium)
                Slider(value = settings.lyricFontScale, valueRange = 0.7f..1.8f, onValueChange = { v -> container.settings.update { it.copy(lyricFontScale = v) } })
            }
        }
        item {
            SettingSwitch("桌面歌词", "悬浮于其他应用上方", settings.floatingLyric) {
                val next = !settings.floatingLyric
                container.settings.update { it.copy(floatingLyric = next) }
                if (next) {
                    if (FloatingLyricService.canDraw(context)) FloatingLyricService.start(context)
                    else runCatching {
                        context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    }
                } else FloatingLyricService.stop(context)
            }
        }
        item { SettingSwitch("锁定桌面歌词", "防止误触拖动", settings.floatingLocked) { container.settings.update { it.copy(floatingLocked = !it.floatingLocked) } } }
        item {
            SettingSwitch("状态栏歌词", "在通知栏显示当前歌词", settings.statusBarLyric) {
                container.settings.update { it.copy(statusBarLyric = !it.statusBarLyric) }
                if (Build.VERSION.SDK_INT >= 33) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        item {
            SettingSwitch("桌面歌词小组件", "添加小组件后常驻显示封面、歌词与播放控制（对应 Windows 任务栏歌词）", settings.widgetLyric) {
                container.settings.update { it.copy(widgetLyric = !it.widgetLyric) }
                com.splayer.android.widget.LyricWidgetUpdater.push(context)
            }
        }
        item { Section("外观") }
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    AssistChip(onClick = { container.settings.update { it.copy(themeMode = mode) } }, label = {
                        Text(when (mode) { ThemeMode.LIGHT -> "浅色"; ThemeMode.DARK -> "深色"; ThemeMode.AUTO -> "跟随系统" })
                    })
                }
            }
        }
        item { SettingSwitch("动态取色", "使用系统 Material You 颜色", settings.dynamicColor) { container.settings.update { it.copy(dynamicColor = !it.dynamicColor) } } }
        item { SettingSwitch("封面取色", "根据专辑封面调整主题色", settings.coverColor) { container.settings.update { it.copy(coverColor = !it.coverColor) } } }
        item { Section("Last.fm") }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(value = lastFmKey, onValueChange = { lastFmKey = it }, label = { Text("API Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = lastFmSecret, onValueChange = { lastFmSecret = it }, label = { Text("API Secret") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        container.settings.update { it.copy(lastFm = it.lastFm.copy(apiKey = lastFmKey.trim(), apiSecret = lastFmSecret.trim())) }
                        scope.launch {
                            runCatching { container.lastFm.getToken() }
                                .onSuccess {
                                    lastFmToken = it
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(container.lastFm.authUrl(it)))) }
                                }.onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                        }
                    }) { Text("授权登录") }
                    if (lastFmToken != null) {
                        Button(onClick = {
                            scope.launch {
                                runCatching { container.lastFm.completeAuth(lastFmToken!!) }
                                    .onSuccess { Toast.makeText(context, "Last.fm 已登录：${it.username}", Toast.LENGTH_SHORT).show() }
                                    .onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                            }
                        }) { Text("完成授权") }
                    }
                    if (settings.lastFm.sessionKey.isNotBlank()) {
                        TextButton(onClick = { container.lastFm.logout() }) { Text("退出") }
                    }
                }
                Text(
                    if (settings.lastFm.sessionKey.isNotBlank()) "已登录：${settings.lastFm.username}" else "用于播放记录上报（Scrobble）",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        item { Section("ListenBrainz（状态外发）") }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = listenBrainzToken,
                    onValueChange = { listenBrainzToken = it },
                    label = { Text("User Token") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation()
                )
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        container.settings.update { it.copy(listenBrainzToken = listenBrainzToken.trim()) }
                        Toast.makeText(context, "ListenBrainz 已保存", Toast.LENGTH_SHORT).show()
                    }) { Text("保存") }
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://listenbrainz.org/settings/")))
                        }
                    }) { Text("获取 Token") }
                }
                Text("与 Last.fm 同步上报正在播放与 Scrobble；对应 Discord RPC 的状态展示。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { Section("局域网遥控 / MCP") }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                SettingSwitch("启用局域网控制", "同一 Wi-Fi 下可通过 HTTP / MCP 控制播放", settings.remoteEnabled) {
                    container.settings.update { it.copy(remoteEnabled = !it.remoteEnabled) }
                    com.splayer.android.remote.RemoteControlService.sync(context)
                }
                OutlinedTextField(
                    value = remotePort,
                    onValueChange = { remotePort = it },
                    label = { Text("端口（默认 17890）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                OutlinedTextField(
                    value = remoteToken,
                    onValueChange = { remoteToken = it },
                    label = { Text("访问令牌（留空则无需鉴权）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val port = remotePort.toIntOrNull()?.coerceIn(1024, 65535) ?: 17890
                        container.settings.update { it.copy(remotePort = port, remoteToken = remoteToken.trim()) }
                        com.splayer.android.remote.RemoteControlService.sync(context)
                        Toast.makeText(context, "已应用：端口 $port", Toast.LENGTH_SHORT).show()
                    }) { Text("应用") }
                }
                Text("端点：/status、/queue、/lyric、/command、/mcp、/ 网页控制台。MCP 客户端使用 Streamable HTTP 连接 /mcp。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp))
            }
        }
        item { Section("Subsonic / Navidrome") }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                settings.subsonicServers.forEach { server ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(server.name, style = MaterialTheme.typography.bodyLarge)
                            Text(server.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { container.subsonic.removeServer(server.id) }) { Text("删除") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showAddServer = true }) { Text("添加服务器") }
                    TextButton(onClick = onOpenSubsonic) { Text("浏览音乐库") }
                }
            }
        }
        item { Section("Jellyfin / Emby") }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                settings.streamingServers.forEach { server ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${server.name} · ${server.type.uppercase()}", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${server.url}${if (server.connected) " · 已连接" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { container.streaming.connect(server.id) }
                                    .onSuccess { Toast.makeText(context, "连接成功", Toast.LENGTH_SHORT).show() }
                                    .onFailure { Toast.makeText(context, "连接失败：${it.message}", Toast.LENGTH_LONG).show() }
                            }
                        }) { Text("连接") }
                        TextButton(onClick = { container.streaming.removeServer(server.id) }) { Text("删除") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showAddStreaming = true }) { Text("添加服务器") }
                    TextButton(onClick = onOpenStreaming) { Text("浏览音乐库") }
                }
            }
        }
        item { Section("其他") }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text(L10n.text("language", settings.language), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    L10n.supported().forEach { (code, label) ->
                        AssistChip(
                            onClick = { container.settings.update { it.copy(language = code) } },
                            label = { Text(label) },
                            enabled = settings.language != code
                        )
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().clickable { container.localMusic.scan() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("重新扫描本地音乐", Modifier.weight(1f))
                Icon(Icons.Filled.ChevronRight, null)
            }
        }
        item {
            Column(Modifier.padding(16.dp)) {
                Text("SPlayer for Android", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("基于 SPlayer-Dev/SPlayer 功能设计的纯 Android 原生音乐播放器", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Kotlin · Jetpack Compose · Media3", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showQuality) {
        QualityDialog(settings.quality, onDismiss = { showQuality = false }) {
            container.settings.update { s -> s.copy(quality = it) }
            showQuality = false
        }
    }
    if (showDownloadQuality) {
        QualityDialog(settings.downloadQuality, onDismiss = { showDownloadQuality = false }) {
            container.settings.update { s -> s.copy(downloadQuality = it) }
            showDownloadQuality = false
        }
    }
    if (showPlayerStyle) {
        AlertDialog(
            onDismissRequest = { showPlayerStyle = false },
            title = { Text("播放页视觉样式") },
            text = {
                Column {
                    com.splayer.android.ui.components.PlayerVisualStyle.entries.forEach { style ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                container.settings.update { s -> s.copy(playerVisualStyle = style.ordinal) }
                                showPlayerStyle = false
                            }.padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(style.label, style = MaterialTheme.typography.bodyLarge)
                                Text(style.hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (style.ordinal == settings.playerVisualStyle) {
                                Text("当前", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPlayerStyle = false }) { Text("关闭") } }
        )
    }
    if (showAddServer) {
        AddServerDialog(container, onDismiss = { showAddServer = false })
    }
    if (showAddStreaming) {
        AddStreamingServerDialog(container, onDismiss = { showAddStreaming = false })
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange() }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingPicker(title: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(Icons.Filled.ChevronRight, null)
    }
}

@Composable
private fun QualityDialog(current: Quality, onDismiss: () -> Unit, onSelect: (Quality) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择音质") },
        text = {
            Column {
                Quality.entries.forEach { q ->
                    Text(
                        q.labelZh + if (q == current) "  ✓" else "",
                        Modifier.fillMaxWidth().clickable { onSelect(q) }.padding(12.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
fun AddServerDialog(container: AppContainer, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加 Subsonic 服务器") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("名称") }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("服务器地址") }, placeholder = { Text("https://music.example.com") }, singleLine = true)
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("用户名") }, singleLine = true)
                OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("密码") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (url.isNotBlank() && username.isNotBlank()) {
                    container.subsonic.addServer(
                        SubsonicServer(
                            id = System.currentTimeMillis().toString(),
                            name = name.ifBlank { url },
                            url = url.trim(), username = username, password = password
                        )
                    )
                    Toast.makeText(context, "已添加服务器", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }
            }) { Text("添加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}