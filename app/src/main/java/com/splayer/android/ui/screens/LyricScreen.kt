package com.splayer.android.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import com.splayer.android.util.clickable
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.splayer.android.data.model.LyricLine
import com.splayer.android.lyric.ChineseConvert
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.EmptyPane
import com.splayer.android.ui.components.formatDuration

@Composable
fun LyricScreen(container: AppContainer, onBack: () -> Unit, onOpenPoster: () -> Unit) {
    val doc by container.lyrics.doc.collectAsState()
    val currentIndex by container.lyrics.currentIndex.collectAsState()
    val snapshot by container.player.snapshot.collectAsState()
    val settings by container.settings.settings.collectAsState()
    val offset by container.lyrics.offsetMs.collectAsState()
    val listState = rememberLazyListState()
    val song = snapshot.song
    var fontScale = settings.lyricFontScale
    val showTranslation = settings.lyricTranslation
    val wordByWord = settings.lyricWordByWord
    val displayDoc = remember(doc, settings.lyricTraditional) {
        if (!settings.lyricTraditional) doc else doc.copy(
            lines = doc.lines.map { line ->
                line.copy(
                    text = ChineseConvert.toTraditional(line.text),
                    translation = line.translation?.let(ChineseConvert::toTraditional),
                    words = line.words.map { word -> word.copy(text = ChineseConvert.toTraditional(word.text)) }
                )
            }
        )
    }

    val viewportHeightPx by remember {
        derivedStateOf {
            listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
        }
    }
    // 当前行定位到视口约 38% 处（居中偏上），随播放进度逐行平滑滚动。
    // scrollOffset 正值=item 更靠上，故传负值把当前行下移到视口中部。
    LaunchedEffect(currentIndex, settings.lyricAutoScroll, displayDoc.lines.size, viewportHeightPx) {
        if (currentIndex < 0 || !settings.lyricAutoScroll || viewportHeightPx <= 0) return@LaunchedEffect
        val targetY = (viewportHeightPx * 0.38f).toInt()
        runCatching { listState.animateScrollToItem(currentIndex, scrollOffset = -targetY) }
    }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    MaterialTheme.colorScheme.background,
                    MaterialTheme.colorScheme.background
                )
            )
        )
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Column(Modifier.weight(1f)) {
                    Text(song?.name ?: "歌词", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(song?.artistText ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                IconButton(onClick = onOpenPoster) {
                    Icon(Icons.Filled.Share, "歌词海报")
                }
                IconButton(onClick = {
                    container.settings.update { it.copy(lyricTranslation = !it.lyricTranslation) }
                }) {
                    Icon(Icons.Filled.Translate, "翻译", tint = if (showTranslation) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = {
                    fontScale = (fontScale - 0.1f).coerceAtLeast(0.7f)
                    container.settings.update { it.copy(lyricFontScale = fontScale) }
                }) { Icon(Icons.Filled.Remove, "缩小字体") }
                IconButton(onClick = {
                    fontScale = (fontScale + 0.1f).coerceAtMost(1.8f)
                    container.settings.update { it.copy(lyricFontScale = fontScale) }
                }) { Icon(Icons.Filled.Add, "放大字体") }
            }

            if (displayDoc.lines.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyPane("暂无歌词")
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    // 顶部不留 padding：当前行位置完全由 scrollOffset 控制（视口 38%）。
                    // 底部留白确保末行也能滚到视口中部。
                    contentPadding = PaddingValues(top = 0.dp, bottom = 280.dp)
                ) {
                    itemsIndexed(displayDoc.lines) { index, line ->
                        val active = index == currentIndex
                        LyricLineItem(
                            line = line,
                            active = active,
                            position = snapshot.position + offset,
                            fontScale = fontScale,
                            showTranslation = showTranslation,
                            wordByWord = wordByWord,
                            onClick = { container.lyrics.seekToLine(line) }
                        )
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("歌词偏移 ${if (offset >= 0) "+" else ""}${"%.1f".format(offset / 1000f)}s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { container.lyrics.adjustOffset(-500) }) { Icon(Icons.Filled.Remove, "提前 0.5 秒") }
                IconButton(onClick = { container.lyrics.adjustOffset(500) }) { Icon(Icons.Filled.Add, "延后 0.5 秒") }
            }
        }
    }
}

@Composable
private fun LyricLineItem(
    line: LyricLine,
    active: Boolean,
    position: Long,
    fontScale: Float,
    showTranslation: Boolean,
    wordByWord: Boolean,
    onClick: () -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    val baseSize = (if (active) 21f else 17f) * fontScale
    val highlightColor = MaterialTheme.colorScheme.primary
    // 歌词文字必须跟随背景明度：浅色主题下背景接近白，用深色字；深色主题用白色字。
    // 之前写死 Color.White，导致浅色主题歌词几乎不可见。
    val backgroundLum = MaterialTheme.colorScheme.background.luminance()
    val isLightBg = backgroundLum > 0.5f
    val ink = if (isLightBg) Color(0xFF1A1620) else Color.White
    val baseColor = if (active) ink else ink.copy(alpha = if (isLightBg) 0.42f else 0.55f)
    // 浅色底上封面派生的 primary 可能很亮，跟随进度的高亮会看不清；改用铜管色保证可读。
    val effectiveHighlight = if (isLightBg && highlightColor.luminance() > 0.5f) {
        MaterialTheme.colorScheme.tertiary
    } else highlightColor
    val measureStyle = TextStyle(
        fontSize = baseSize.sp,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
    )
    val layout = remember(line.text, baseSize) {
        textMeasurer.measure(AnnotatedString(line.text), measureStyle)
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val itemHeight = with(density) { layout.size.height.toDp() } + 8.dp
    val progress = if (active) lineProgress(line, position, wordByWord) else 0f
    val translation = line.translation

    Box(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp)) {
        // 当前行聚光背板：浅浅一层主题色，像灯光打在正在唱的这一行上，
        // 让「哪一行是焦点」在浅色/深色主题下都一眼可辨。
        if (active) {
            Box(
                Modifier.fillMaxWidth().matchParentSize()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                    .background(effectiveHighlight.copy(alpha = if (isLightBg) 0.07f else 0.12f))
            )
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.fillMaxWidth().height(itemHeight)) {
                val x = (size.width - layout.size.width) / 2f
                val y = (size.height - layout.size.height) / 2f
                drawText(layout, topLeft = Offset(x, y), color = baseColor)
                if (progress > 0f) {
                    clipRect(right = x + layout.size.width * progress) {
                        drawText(layout, topLeft = Offset(x, y), color = effectiveHighlight)
                    }
                }
            }
            if (showTranslation && !translation.isNullOrBlank()) {
                Text(
                    translation,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = (13f * fontScale).sp,
                    color = if (active) ink.copy(alpha = 0.85f) else ink.copy(alpha = 0.38f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun lineProgress(line: LyricLine, pos: Long, wordByWord: Boolean): Float {
    if (wordByWord && line.words.isNotEmpty()) {
        var completed = 0f
        for (word in line.words) {
            val start = line.time + word.start
            if (pos >= start + word.duration) {
                completed += 1f
                continue
            }
            if (pos >= start) {
                completed += (pos - start).toFloat() / word.duration.coerceAtLeast(1)
            }
            break
        }
        return (completed / line.words.size).coerceIn(0f, 1f)
    }
    val duration = line.endTime - line.time
    if (duration <= 0) return 1f
    return ((pos - line.time).toFloat() / duration).coerceIn(0f, 1f)
}