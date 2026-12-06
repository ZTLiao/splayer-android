package com.splayer.android.ui.theme

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import com.splayer.android.playback.RhythmState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sin

/**
 * 全局音乐设计系统。
 *
 * 设计原则（音乐人视角）：
 * 1. 封面是主角 —— 主题色由当前封面派生，铜管暖色作为第二强调平衡冷暖
 * 2. 节奏贯穿全局 —— 低频能量驱动柔和光晕与"正在播放"指示，幅度克制
 * 3. 节拍化间距 —— 4/8/16/32dp 对应 1/2/4/8 拍，避免随意数字
 * 4. 暗场优先 —— 深色背景让封面发光，浅色作为日间通透版
 */
object MusicBeat {
    val SIXTEENTH = 4.dp    // 1/16 拍
    val EIGHTH = 8.dp       // 1/8 拍
    val QUARTER = 16.dp     // 1 拍
    val HALF = 32.dp        // 2 拍
    val BAR = 64.dp         // 4 拍一个小节
}

/** 全局"正在播放"状态，让任意列表都能标出当前曲目而不必逐页传参。 */
object MusicMood {
    data class NowPlaying(val key: String = "", val playing: Boolean = false) {
        fun matches(source: String?, id: Long): Boolean =
            key.isNotBlank() && key == "$source:$id"
    }

    private val _nowPlaying = MutableStateFlow(NowPlaying())
    val nowPlaying: StateFlow<NowPlaying> = _nowPlaying.asStateFlow()

    fun update(key: String?, playing: Boolean) {
        val next = if (key.isNullOrBlank()) NowPlaying() else NowPlaying(key, playing)
        if (next != _nowPlaying.value) _nowPlaying.value = next
    }

    fun reset() {
        _nowPlaying.value = NowPlaying()
    }
}

/**
 * 全局氛围层：封面派生主色 + 铜管暖色的两团柔和光晕，低频轻微起伏。
 * 放在 Scaffold 最底层，使所有页面共享同一音乐情绪；幅度克制（约 3%）。
 */
@Composable
fun MusicAmbience(enabled: Boolean = true, modifier: Modifier = Modifier) {
    val frame by RhythmState.frame.collectAsState()
    val primary = MaterialTheme.colorScheme.primary
    val copper = MaterialTheme.colorScheme.tertiary
    val grooveColor = MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        if (!enabled) return@Canvas
        val w = size.width
        val h = size.height
        val bass = if (enabled) frame.bass.coerceIn(0f, 1f) else 0f
        val beat = if (enabled) frame.beat.coerceIn(0f, 1f) else 0f

        val topCenter = Offset(w * 0.14f, -h * 0.05f)
        val topRadius = maxOf(w, h) * (0.72f + bass * 0.03f)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(primary.copy(alpha = 0.10f + bass * 0.035f), Color.Transparent),
                topCenter, topRadius
            ),
            radius = topRadius,
            center = topCenter
        )

        val bottomCenter = Offset(w * 0.92f, h * 0.96f)
        val bottomRadius = maxOf(w, h) * (0.55f + beat * 0.025f)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(copper.copy(alpha = 0.07f + beat * 0.03f), Color.Transparent),
                bottomCenter, bottomRadius
            ),
            radius = bottomRadius,
            center = bottomCenter
        )

        // 隐约的黑胶沟槽：右上方几圈同心圆，给页面材质感而不喧宾夺主
        val gcx = w * 1.02f
        val gcy = -h * 0.06f
        for (i in 1..9) {
            drawCircle(
                color = grooveColor.copy(alpha = 0.018f),
                radius = maxOf(w, h) * (0.16f + i * 0.06f),
                center = Offset(gcx, gcy),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
            )
        }
    }
}

/**
 * 正在播放的微型均衡器：三根短柱错相起伏，用于列表行 mini 指示。
 * 静止时保持一根微亮，避免"死掉"的感觉。
 */
@Composable
fun PlayingBars(color: Color, modifier: Modifier = Modifier) {
    val frame by RhythmState.frame.collectAsState()
    val transition = rememberInfiniteTransition(label = "playing-bars")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = 6.28f,
        animationSpec = infiniteRepeatable(tween(900)), label = "phase"
    )
    Canvas(modifier) {
        val barW = size.width / 5f
        val beat = frame.beat.coerceIn(0f, 1f)
        for (i in 0..2) {
            val wobble = abs(sin(phase + i * 1.9f))
            val h = size.height * (0.34f + wobble * 0.46f + beat * 0.2f).coerceIn(0.2f, 1f)
            drawRoundRect(
                color = color,
                topLeft = Offset(i * barW * 1.4f, size.height - h),
                size = androidx.compose.ui.geometry.Size(barW * 0.72f, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW * 0.36f)
            )
        }
    }
}
