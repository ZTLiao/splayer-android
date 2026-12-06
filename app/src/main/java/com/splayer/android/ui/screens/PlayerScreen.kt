package com.splayer.android.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import com.splayer.android.util.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import com.splayer.android.ui.theme.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import com.splayer.android.data.model.Quality
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Cover
import com.splayer.android.ui.components.FeeBadge
import com.splayer.android.ui.components.OscilloscopeWave
import com.splayer.android.ui.components.PlayerVisualStyle
import com.splayer.android.ui.components.ProConsole
import com.splayer.android.ui.components.ProInfoStrip
import com.splayer.android.ui.components.PulseBackdrop
import com.splayer.android.ui.components.SongRow
import com.splayer.android.ui.components.VinylResonance
import com.splayer.android.ui.components.WaveformSeekBar
import com.splayer.android.ui.components.formatDuration
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenLyric: () -> Unit,
    onOpenComments: (Long) -> Unit,
    onOpenMv: (Long) -> Unit,
    onOpenWiki: () -> Unit,
    onOpenProAudio: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by container.player.snapshot.collectAsState()
    val queue by container.player.queue.collectAsState()
    val shuffle by container.player.shuffle.collectAsState()
    val repeatMode by container.player.repeatMode.collectAsState()
    val pitchValue by container.player.pitch.collectAsState()
    val settings by container.settings.settings.collectAsState()
    val view = LocalView.current

    DisposableEffect(settings.immersiveMode, view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, view) }
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, !settings.immersiveMode)
            if (settings.immersiveMode) {
                controller?.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, true)
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    val lyrics by container.lyrics.doc.collectAsState()
    val currentIndex by container.lyrics.currentIndex.collectAsState()
    val playlists by container.playlists.data.collectAsState()
    var showQueue by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showQuality by remember { mutableStateOf(false) }
    var showSimilar by remember { mutableStateOf(false) }
    var similar by remember { mutableStateOf<List<Song>>(emptyList()) }
    var showSleep by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showPitch by remember { mutableStateOf(false) }
    var showVisualStyle by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var sliderPos by remember { mutableFloatStateOf(0f) }
    val song = snapshot.song
    val isFav = song != null && playlists.favoriteSongs.any { it.id == song.id && it.source == song.source }
    val visualStyle = PlayerVisualStyle.of(settings.playerVisualStyle)
    val showSpectrum = settings.showSpectrum

    var lastError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(snapshot.error) {
        val err = snapshot.error
        if (err != null && err != lastError) {
            lastError = err
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
        }
    }

    if (song == null) {
        Column(Modifier.fillMaxSize().padding(24.dp)) { BackButton(onBack); Text("暂无正在播放的歌曲") }
        return
    }

    val transition = rememberInfiniteTransition(label = "cover")
    val angle by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(20000, easing = LinearEasing)), label = "angle"
    )
    val accent = MaterialTheme.colorScheme.primary

    Box(Modifier.fillMaxSize()) {
        PulseBackdrop(color = accent, enabled = showSpectrum, modifier = Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("正在播放", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(song.album.name.ifBlank { "SPlayer" }, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { showMore = true }) { Icon(Icons.Filled.MoreVert, "更多") }
            }

            Spacer(Modifier.weight(0.45f))

            // 主视觉：按样式切换
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                when (visualStyle) {
                    PlayerVisualStyle.VINYL -> {
                        VinylResonance(
                            cover = song.cover,
                            rotation = angle,
                            playing = snapshot.isPlaying,
                            color = accent,
                            showSpectrum = showSpectrum,
                            modifier = Modifier.fillMaxWidth(0.78f)
                        )
                    }
                    PlayerVisualStyle.WAVE -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Cover(song.cover, Modifier.size(150.dp), 500.dp)
                            Spacer(Modifier.height(12.dp))
                            OscilloscopeWave(
                                color = accent,
                                playing = snapshot.isPlaying,
                                showSpectrum = showSpectrum,
                                position = snapshot.position,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                    PlayerVisualStyle.CONSOLE -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Cover(song.cover, Modifier.size(120.dp), 500.dp)
                            Spacer(Modifier.height(16.dp))
                            ProConsole(color = accent, showSpectrum = showSpectrum)
                        }
                    }
                    PlayerVisualStyle.FUSION -> {
                        VinylResonance(
                            cover = song.cover,
                            rotation = angle,
                            playing = snapshot.isPlaying,
                            color = accent,
                            showSpectrum = showSpectrum,
                            modifier = Modifier.fillMaxWidth(0.74f)
                        )
                    }
                }
            }

            Spacer(Modifier.weight(0.3f))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(song.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (song.fee != 0) {
                            Spacer(Modifier.width(6.dp))
                            FeeBadge(song.fee)
                        }
                    }
                    Text(song.artistText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = {
                    scope.launch {
                        val liked = container.account.toggleLike(song)
                        Toast.makeText(context, if (liked) "已收藏" else "已取消收藏", Toast.LENGTH_SHORT).show()
                    }
                }) { Icon(if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "收藏", tint = if (isFav) accent else MaterialTheme.colorScheme.onSurfaceVariant) }
            }

            if (visualStyle == PlayerVisualStyle.FUSION || visualStyle == PlayerVisualStyle.CONSOLE) {
                Spacer(Modifier.height(4.dp))
                ProInfoStrip(color = accent)
            }

            val sub = buildString {
                song.translatedName?.takeIf { it.isNotBlank() && it != song.name }?.let { append("$it · ") }
                append(song.alias.joinToString(" / "))
            }.trim(' ', '·')
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)

            Spacer(Modifier.height(8.dp))
            // 歌词预览：小节线 + 当前句强调 + 下一句弱预览，轻触展开全屏
            val lines = lyrics.lines
            if (lines.isEmpty()) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .clickable(onClick = onOpenLyric)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.GraphicEq, "全屏歌词", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("暂无歌词 · 轻触展开", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ChevronRight, "展开", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .clickable(onClick = onOpenLyric)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 小节线：播放时按低频能量呼吸
                    val breath = 0.55f + 0.45f * kotlin.math.abs(kotlin.math.sin(Math.toRadians(angle.toDouble()))).toFloat()
                    Box(
                        Modifier.width(3.dp).height(34.dp).clip(RoundedCornerShape(2.dp))
                            .background(accent.copy(alpha = if (snapshot.isPlaying && showSpectrum) breath else 0.6f))
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        val idx = currentIndex.coerceAtLeast(0)
                        lines.getOrNull(idx)?.let { line ->
                            Text(line.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            line.translation?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        lines.getOrNull(idx + 1)?.let {
                            Text(it.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Icon(Icons.Filled.ChevronRight, "展开全屏歌词", tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                }
            }

            val duration = if (snapshot.duration > 0) snapshot.duration else song.duration
            if (visualStyle == PlayerVisualStyle.WAVE) {
                WaveformSeekBar(
                    position = snapshot.position,
                    duration = duration,
                    seed = song.id,
                    color = accent,
                    onSeek = { container.player.seekTo(it) }
                )
            } else {
                val position = if (dragging) sliderPos.toLong() else snapshot.position
                Slider(
                    value = position.toFloat().coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
                    onValueChange = { dragging = true; sliderPos = it },
                    onValueChangeFinished = {
                        container.player.seekTo(sliderPos.toLong())
                        dragging = false
                    },
                    valueRange = 0f..duration.toFloat().coerceAtLeast(1f)
                )
            }
            Row(Modifier.fillMaxWidth()) {
                Text(
                    formatDuration(if (dragging) sliderPos.toLong() else snapshot.position),
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(Modifier.weight(1f))
                Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall)
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { container.player.toggleShuffle() }) {
                    Icon(Icons.Filled.Shuffle, "随机", tint = if (shuffle) accent else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { container.player.previous() }) { Icon(Icons.Filled.SkipPrevious, "上一首", modifier = Modifier.size(34.dp)) }
                IconButton(onClick = { container.player.toggle() }, modifier = Modifier.size(64.dp)) {
                    Icon(
                        if (snapshot.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (snapshot.isPlaying) "暂停" else "播放",
                        modifier = Modifier.size(52.dp)
                    )
                }
                IconButton(onClick = { container.player.next() }) { Icon(Icons.Filled.SkipNext, "下一首", modifier = Modifier.size(34.dp)) }
                IconButton(onClick = { container.player.cycleRepeatMode() }) {
                    Icon(
                        if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        "循环",
                        tint = if (repeatMode != Player.REPEAT_MODE_OFF) accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = { onOpenComments(song.id) }) { Icon(Icons.AutoMirrored.Filled.Comment, "评论") }
                if (song.mvId > 0) {
                    IconButton(onClick = { onOpenMv(song.mvId) }) { Icon(Icons.Filled.Videocam, "MV") }
                }
                IconButton(onClick = { showQueue = true }) { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, "播放队列") }
                IconButton(onClick = {
                    container.downloads.download(song)
                    Toast.makeText(context, "已开始下载", Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Filled.Download, "下载") }
                IconButton(onClick = {
                    scope.launch {
                        val line = container.lyrics.currentLine.value?.text
                        if (!com.splayer.android.share.NowPlayingShare.share(context, song, line)) {
                            Toast.makeText(context, "分享失败", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Icon(Icons.Filled.Share, "分享正在播放") }
                IconButton(onClick = { showMore = true }) { Icon(Icons.Filled.MoreVert, "更多") }
            }
        }
    }

    if (showQueue) {
        ModalBottomSheet(onDismissRequest = { showQueue = false }) {
            Text(
                "播放队列（长按拖动排序）",
                Modifier.padding(16.dp),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            val density = LocalDensity.current
            val rowHeightPx = with(density) { 72.dp.toPx() }
            var draggedIndex by remember { mutableStateOf<Int?>(null) }
            var dragAccum by remember { mutableFloatStateOf(0f) }
            LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
                itemsIndexed(queue) { index, item ->
                    val isCurrent = snapshot.song?.id == item.id && snapshot.song?.source == item.source
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(
                                if (draggedIndex == index) MaterialTheme.colorScheme.surfaceVariant
                                else Color.Transparent
                            )
                            .pointerInput(index) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { draggedIndex = index; dragAccum = 0f },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragAccum += amount.y
                                        val from = draggedIndex ?: return@detectDragGesturesAfterLongPress
                                        val steps = (dragAccum / rowHeightPx).toInt()
                                        if (steps != 0) {
                                            val target = (from + steps).coerceIn(0, queue.lastIndex)
                                            if (target != from) {
                                                container.player.moveQueueItem(from, target)
                                                draggedIndex = target
                                                dragAccum -= steps * rowHeightPx
                                            }
                                        }
                                    },
                                    onDragEnd = { draggedIndex = null; dragAccum = 0f },
                                    onDragCancel = { draggedIndex = null; dragAccum = 0f }
                                )
                            }
                    ) {
                        SongRow(item, index, isCurrent, trailing = {
                            Icon(
                                Icons.Filled.DragHandle,
                                "拖动排序",
                                Modifier.size(20.dp)
                            )
                        }, onClick = {
                            if (draggedIndex == null) {
                                container.player.seekToIndex(index)
                                showQueue = false
                            }
                        })
                    }
                }
            }
        }
    }

    if (showMore) {
        ModalBottomSheet(onDismissRequest = { showMore = false }) {
            LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                item { Text("播放设置", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
                item {
                    MoreItem("视觉样式：${visualStyle.label} · ${visualStyle.hint}") {
                        showMore = false; showVisualStyle = true
                    }
                }
                item { MoreItem("音质：${Quality.from(container.settings.settings.value.quality.apiValue).labelZh}") { showMore = false; showQuality = true } }
                item { MoreItem("倍速播放") { showMore = false; showSpeed = true } }
                item {
                    MoreItem("声调变化：${if (pitchValue == 0f) "原调" else "${if (pitchValue > 0f) "+" else ""}${String.format("%.1f", pitchValue)} 半音"}") {
                        showMore = false; showPitch = true
                    }
                }
                item { MoreItem("专业音频：EQ / 响度 / 电平表") { showMore = false; onOpenProAudio() } }
                item { MoreItem("定时停止") { showMore = false; showSleep = true } }
                item { MoreItem("AB 循环：${abLabel(container)}") { container.player.setAbA() } }
                item { MoreItem("再次点击设置 B 点") { container.player.setAbB() } }
                item { MoreItem("清除 AB 循环") { container.player.clearAb() } }
                item { MoreItem("歌曲百科") { onOpenWiki(); showMore = false } }
                item { MoreItem("相似歌曲") {
                    showMore = false
                    scope.launch {
                        similar = runCatching { container.api.simiSongs(song.id) }.getOrDefault(emptyList())
                        showSimilar = true
                    }
                } }
                item { MoreItem("重试当前歌曲") { container.player.retry(); showMore = false } }
                item { MoreItem(if (container.settings.settings.value.fade) "关闭淡入淡出" else "开启淡入淡出") {
                    container.settings.update { it.copy(fade = !it.fade) }
                    showMore = false
                } }
                item { MoreItem("下载当前歌曲") { container.downloads.download(song); showMore = false } }
            }
        }
    }

    if (showVisualStyle) {
        AlertDialog(
            onDismissRequest = { showVisualStyle = false },
            title = { Text("播放页视觉样式") },
            text = {
                Column {
                    Text(
                        "律动由真实音频驱动，无需录音权限；选择最贴合你聆听习惯的界面。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    PlayerVisualStyle.entries.forEach { item ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (item == visualStyle) accent.copy(alpha = 0.14f) else Color.Transparent
                                )
                                .clickable {
                                    container.settings.update { s -> s.copy(playerVisualStyle = item.ordinal) }
                                    showVisualStyle = false
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.GraphicEq,
                                null,
                                tint = if (item == visualStyle) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.label, style = MaterialTheme.typography.bodyLarge)
                                Text(item.hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (item == visualStyle) {
                                Text("当前", style = MaterialTheme.typography.labelSmall, color = accent)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showVisualStyle = false }) { Text("关闭") } }
        )
    }

    if (showSimilar) {
        AlertDialog(
            onDismissRequest = { showSimilar = false },
            title = { Text("相似歌曲") },
            text = {
                LazyColumn(Modifier.height(400.dp)) {
                    itemsIndexed(similar) { index, item ->
                        SongRow(item, index) {
                            container.player.playSongs(similar, index)
                            showSimilar = false
                        }
                    }
                    if (similar.isEmpty()) item { Text("暂无相似歌曲", Modifier.padding(16.dp)) }
                }
            },
            confirmButton = { TextButton(onClick = { showSimilar = false }) { Text("关闭") } }
        )
    }

    if (showQuality) {
        AlertDialog(
            onDismissRequest = { showQuality = false },
            title = { Text("选择音质") },
            text = {
                Column {
                    Quality.entries.forEach { q ->
                        Text(q.labelZh, Modifier.fillMaxWidth().clickable {
                            container.player.switchQuality(q)
                            showQuality = false
                        }.padding(12.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQuality = false }) { Text("关闭") } }
        )
    }

    if (showSpeed) {
        AlertDialog(
            onDismissRequest = { showSpeed = false },
            title = { Text("播放速度") },
            text = {
                Column {
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { v ->
                        Text("${v}x", Modifier.fillMaxWidth().clickable {
                            container.player.setSpeed(v)
                            showSpeed = false
                        }.padding(12.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSpeed = false }) { Text("关闭") } }
        )
    }

    if (showPitch) {
        AlertDialog(
            onDismissRequest = { showPitch = false },
            title = { Text("声调变化（变调）") },
            text = {
                Column {
                    Text(
                        "基于 ExoPlayer 原生 Sonic 实时变调，0 为原调；支持 0.1 半音（10 音分）精度。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Text(
                        "精细变调：${String.format("%.1f", pitchValue)} 半音",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Slider(
                        value = pitchValue,
                        onValueChange = { container.player.setPitchFine(it) },
                        valueRange = -12f..12f,
                        steps = 239
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(-12, -5, 0, 5, 12).forEach { v ->
                            TextButton(
                                onClick = { container.player.setPitch(v) },
                                modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp)
                            ) {
                                Text(if (v == 0) "原调" else "${if (v > 0) "+" else ""}$v", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPitch = false }) { Text("关闭") } }
        )
    }

    if (showSleep) {
        AlertDialog(
            onDismissRequest = { showSleep = false },
            title = { Text("定时停止") },
            text = {
                Column {
                    listOf(15, 30, 60, 90).forEach { min ->
                        Text("$min 分钟后", Modifier.fillMaxWidth().clickable {
                            container.player.setSleepTimer(min)
                            showSleep = false
                        }.padding(12.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { container.player.cancelSleepTimer(); showSleep = false }) { Text("取消定时") } }
        )
    }
}

@Composable
private fun MoreItem(text: String, onClick: () -> Unit) {
    Text(
        text,
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        style = MaterialTheme.typography.bodyLarge
    )
}

private fun abLabel(container: AppContainer): String {
    val a = container.player.abA.value
    val b = container.player.abB.value
    if (a == null) return "设置 A 点"
    return "A ${formatDuration(a)}" + if (b != null) " / B ${formatDuration(b)}" else ""
}
