package com.splayer.android.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.splayer.android.util.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.splayer.android.data.model.Playlist
import com.splayer.android.data.model.Song
import com.splayer.android.playback.RhythmState
import com.splayer.android.ui.theme.MusicBeat
import com.splayer.android.ui.theme.MusicMood
import com.splayer.android.ui.theme.PlayingBars
import com.splayer.android.ui.theme.musicPress
import com.splayer.android.util.TvUtil

/**
 * 封面：统一圆角 + 细描边，像唱片封套的边缘。
 * 圆角 >= 100dp 时视为圆形（歌手头像），不额外加描边以免破坏圆形。
 */
@Composable
fun Cover(url: String?, modifier: Modifier = Modifier, corner: androidx.compose.ui.unit.Dp = 10.dp) {
    val shape = RoundedCornerShape(corner)
    var failed by androidx.compose.runtime.remember(url) { androidx.compose.runtime.mutableStateOf(false) }
    val sleeve = corner < 100.dp
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(
                if (sleeve) Modifier.border(
                    width = 0.7.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                    shape = shape
                ) else Modifier
            )
    ) {
        if (url.isNullOrBlank() || failed) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary
                        )
                    )
                ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.MusicNote, null,
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(32.dp)
                )
            }
        } else {
            AnimatedContent(
                targetState = url,
                transitionSpec = {
                    fadeIn(animationSpec = tween(260)) togetherWith fadeOut(animationSpec = tween(260))
                },
                label = "cover-transition"
            ) { target ->
                AsyncImage(
                    model = target,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { failed = true },
                    modifier = Modifier.fillMaxSize()
                )
                // 封套光泽：左上高光 + 右下暗角，让平面图片有实体质感
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.14f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.10f)
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(1000f, 1000f)
                        )
                    )
                )
            }
        }
    }
}

/**
 * VIP / EP 徽标：对齐 SPlayer-Next 的 fee 语义
 * （fee=1 → VIP 会员曲，fee=4 → EP 数字专辑曲）。
 * 视觉上做成唱片封套侧边的小烫金标——铜管色细描边、极小字号，
 * 让"需要会员"一眼可辨，但不破坏列表的呼吸感。
 */
@Composable
fun FeeBadge(fee: Int, modifier: Modifier = Modifier) {
    val label = when (fee) {
        1 -> "VIP"
        4 -> "EP"
        else -> return
    }
    val copper = MaterialTheme.colorScheme.tertiary
    Box(
        modifier
            .border(1.dp, copper.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
            .background(copper.copy(alpha = 0.10f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            fontWeight = FontWeight.Bold,
            color = copper,
            maxLines = 1
        )
    }
}

@Composable
fun SongRow(
    song: Song,
    index: Int = -1,
    isPlaying: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val nowPlaying by MusicMood.nowPlaying.collectAsState()
    val current = nowPlaying.matches(song.source, song.id)
    val active = current || isPlaying
    val accent = MaterialTheme.colorScheme.primary
    val copper = MaterialTheme.colorScheme.tertiary

    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (current) Brush.horizontalGradient(
                    listOf(
                        accent.copy(alpha = 0.11f),
                        accent.copy(alpha = 0.03f),
                        Color.Transparent
                    )
                ) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
            )
            .musicPress(onClick = onClick)
            .padding(horizontal = MusicBeat.QUARTER, vertical = MusicBeat.EIGHTH),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (index >= 0) {
            if (current && nowPlaying.playing) {
                PlayingBars(color = accent, modifier = Modifier.size(24.dp, 18.dp))
                Spacer(Modifier.width(MusicBeat.SIXTEENTH))
            } else {
                Text(
                    "${index + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(26.dp)
                )
            }
        }
        Cover(song.cover, Modifier.size(48.dp), 10.dp)
        Spacer(Modifier.width(MusicBeat.EIGHTH + 4.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    song.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) accent else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (song.fee != 0) {
                    Spacer(Modifier.width(5.dp))
                    FeeBadge(song.fee)
                }
            }
            Text(
                buildString {
                    song.translatedName?.takeIf { it.isNotBlank() && it != song.name }?.let { append("$it · ") }
                    append("${song.artistText} · ${song.album.name}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (song.duration > 0) {
            Text(
                formatDuration(song.duration),
                style = MaterialTheme.typography.labelSmall,
                color = if (active) copper else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun PlaylistCard(playlist: Playlist, width: Int = 148, onClick: () -> Unit) {
    // TV 观看距离更远，卡片按 1.35 倍放大；手机端保持原尺寸。
    val context = LocalContext.current
    val cardWidth = remember(width, context) { TvUtil.cardSize(width, context) }
    Column(
        Modifier
            .width(cardWidth.dp)
            .musicPress(onClick = onClick)
            .padding(MusicBeat.SIXTEENTH)
    ) {
        Box {
            Cover(playlist.coverUrl, Modifier.fillMaxWidth().aspectRatio(1f), 14.dp)
            if (playlist.playCount > 0) {
                Row(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.52f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Headphones,
                        null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        formatCount(playlist.playCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }
        Spacer(Modifier.height(MusicBeat.EIGHTH))
        Text(
            playlist.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        Text(
            playlist.creatorName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = MusicBeat.QUARTER, vertical = MusicBeat.EIGHTH + 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 铜管色"提示标记"，像乐谱上的小节线
        Box(
            Modifier
                .width(3.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.tertiary)
        )
        Spacer(Modifier.width(MusicBeat.EIGHTH + 4.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (action != null && onAction != null) {
            Row(
                Modifier
                    .musicPress(onClick = onAction)
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    action,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    Box(modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // 三根错相律动的柱子，像唱针落下前的电平表
            val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "loading-beat")
            val phase by transition.animateFloat(
                initialValue = 0f, targetValue = 6.28f,
                animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                    androidx.compose.animation.core.tween(1000)
                ), label = "loading-phase"
            )
            Canvas(Modifier.size(48.dp, 32.dp)) {
                for (i in 0 until 3) {
                    val h = size.height * (0.3f + 0.6f * kotlin.math.abs(kotlin.math.sin(phase + i * 1.9f)))
                    val bw = size.width / 5f
                    drawRoundRect(
                        color = accent.copy(alpha = 0.45f + i * 0.18f),
                        topLeft = Offset(i * bw * 1.5f, (size.height - h) / 2f),
                        size = Size(bw, h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(bw / 2f)
                    )
                }
            }
            Spacer(Modifier.height(MusicBeat.EIGHTH))
            Text("正在播放列表…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ErrorPane(message: String, onRetry: (() -> Unit)? = null) {
    val err = MaterialTheme.colorScheme.error
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(56.dp)) {
                drawCircle(color = err.copy(alpha = 0.08f), radius = size.minDimension / 2f)
                drawCircle(
                    color = err.copy(alpha = 0.35f),
                    radius = size.minDimension / 2f - 2.dp.toPx(),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                )
            }
            Text("!", color = err, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(MusicBeat.EIGHTH))
        Text(
            message,
            color = err,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (onRetry != null) {
            Spacer(Modifier.height(MusicBeat.EIGHTH + 4.dp))
            androidx.compose.material3.Button(
                onClick = onRetry,
                modifier = Modifier.musicPress(onClick = onRetry)
            ) { Text("再试一次") }
        }
    }
}

@Composable
fun EmptyPane(text: String) {
    com.splayer.android.ui.theme.MusicEmptyState(
        icon = Icons.Filled.MusicNote,
        title = text,
        description = "换个地方逛逛，也许有惊喜在等你"
    )
}

/** 迷你播放条：顶部一条律动能量线取代单调进度条，播放时封面带铜管色呼吸圈。 */
@Composable
fun MiniPlayer(
    song: Song?,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit
) {
    if (song == null) return
    val frame by RhythmState.frame.collectAsState()
    val accent = MaterialTheme.colorScheme.primary
    val copper = MaterialTheme.colorScheme.tertiary
    val progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
            // 律动能量线：确定性波形，播放部分高亮，像一条微型音轨
            Canvas(Modifier.fillMaxWidth().height(3.dp)) {
                val bars = 44
                val gap = size.width / bars * 0.25f
                val bw = (size.width - gap * (bars - 1)) / bars
                val wave = frame.waveform
                val live = isPlaying && wave.any { it > 0.01f }
                for (i in 0 until bars) {
                    val v = if (live) wave[i * wave.size / bars].coerceIn(0f, 1f) else 0.22f
                    val h = size.height * (0.4f + v * 0.6f).coerceIn(0.4f, 1f)
                    drawRect(
                        color = if (i.toFloat() / bars <= progress) accent else copper.copy(alpha = 0.35f),
                        topLeft = Offset(i * (bw + gap), (size.height - h) / 2f),
                        size = Size(bw, h)
                    )
                }
            }
            Row(
                Modifier.padding(horizontal = MusicBeat.EIGHTH + 4.dp, vertical = MusicBeat.EIGHTH),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Cover(song.cover, Modifier.size(44.dp), 10.dp)
                    if (isPlaying) {
                        Canvas(Modifier.size(44.dp)) {
                            drawCircle(
                                color = copper.copy(alpha = 0.55f + frame.beat * 0.35f),
                                radius = size.minDimension / 2f - 1.dp.toPx(),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
                            )
                        }
                    }
                }
                Spacer(Modifier.width(MusicBeat.EIGHTH + 2.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        song.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        song.translatedName?.takeIf { it.isNotBlank() && it != song.name } ?: song.artistText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (isPlaying) {
                    PlayingBars(color = accent, modifier = Modifier.size(20.dp, 16.dp))
                    Spacer(Modifier.width(MusicBeat.SIXTEENTH))
                }
                com.splayer.android.ui.theme.MusicIconButton(
                    onClick = onToggle,
                    icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "暂停" else "播放",
                    tint = accent
                )
                com.splayer.android.ui.theme.MusicIconButton(
                    onClick = onNext,
                    icon = Icons.Filled.SkipNext,
                    contentDescription = "下一首"
                )
            }
        }
    }
}

@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    // TV：返回键必须可用遥控器聚焦，否则用户在子页面无法返回。
    com.splayer.android.ui.theme.MusicIconButton(
        onClick = onClick,
        icon = Icons.AutoMirrored.Filled.ArrowBack,
        contentDescription = "返回",
        modifier = modifier
    )
}

fun formatDuration(ms: Long): String {
    if (ms <= 0) return "--:--"
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%d:%02d".format(min, sec)
}

fun formatCount(count: Long): String = when {
    count >= 100_000_000 -> "%.1f亿".format(count / 100_000_000.0)
    count >= 10_000 -> "%.1f万".format(count / 10_000.0)
    else -> count.toString()
}
