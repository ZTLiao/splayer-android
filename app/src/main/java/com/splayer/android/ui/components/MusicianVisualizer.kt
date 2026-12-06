package com.splayer.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.splayer.android.playback.AudioSpectrum
import com.splayer.android.playback.ProAudioState
import com.splayer.android.playback.RhythmState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin

/** 播放页视觉样式：0 融合 / 1 声波 / 2 黑胶 / 3 仪表盘 */
enum class PlayerVisualStyle(val label: String, val hint: String) {
    FUSION("融合律动", "唱针 + 光环 + 仪表"),
    WAVE("声波示波", "波形即进度"),
    VINYL("黑胶共振", "沟槽与唱针"),
    CONSOLE("录音棚", "电平与调性");

    companion object {
        fun of(value: Int): PlayerVisualStyle = entries.getOrNull(value) ?: FUSION
    }
}

/** 背景呼吸层：低频与鼓点驱动两团柔和光晕，幅度克制，像呼吸而非蹦迪。 */
@Composable
fun PulseBackdrop(color: Color, enabled: Boolean, modifier: Modifier = Modifier) {
    val frame by RhythmState.frame.collectAsState()
    Canvas(modifier.fillMaxSize()) {
        if (!enabled) return@Canvas
        val bass = frame.bass.coerceIn(0f, 1f)
        val beat = frame.beat.coerceIn(0f, 1f)
        val w = size.width
        val h = size.height
        val topCenter = Offset(w * 0.28f, h * 0.08f)
        val bottomCenter = Offset(w * 0.82f, h * 0.52f)
        val topRadius = maxOf(w, h) * (0.42f + bass * 0.10f + beat * 0.03f)
        val bottomRadius = maxOf(w, h) * (0.34f + beat * 0.07f)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(color.copy(alpha = 0.30f + bass * 0.14f), color.copy(alpha = 0f)),
                topCenter, topRadius
            ),
            radius = topRadius,
            center = topCenter
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(color.copy(alpha = 0.17f + beat * 0.12f), color.copy(alpha = 0f)),
                bottomCenter, bottomRadius
            ),
            radius = bottomRadius,
            center = bottomCenter
        )
    }
}

/** 黑胶共振主视觉：低频光环 + 旋转沟槽 + 径向频谱 + 唱针。 */
@Composable
fun VinylResonance(
    cover: String?,
    rotation: Float,
    playing: Boolean,
    color: Color,
    showSpectrum: Boolean,
    modifier: Modifier = Modifier
) {
    val frame by RhythmState.frame.collectAsState()
    val magnitudes by AudioSpectrum.magnitudes.collectAsState()
    val beat = if (showSpectrum) frame.beat.coerceIn(0f, 1f) else 0f
    val bass = if (showSpectrum) frame.bass.coerceIn(0f, 1f) else 0f

    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = minOf(cx, cy)

            // 低频光环：半径与透明度随低频能量轻微起伏
            val haloR = r * (0.96f + bass * 0.09f + beat * 0.025f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(color.copy(alpha = 0.30f + bass * 0.22f), color.copy(alpha = 0f)),
                    Offset(cx, cy), haloR
                ),
                radius = haloR,
                center = Offset(cx, cy)
            )

            // 唱片盘面
            drawCircle(Color(0xFF0B0B10), radius = r * 0.86f, center = Offset(cx, cy))
            drawCircle(
                color.copy(alpha = 0.22f),
                radius = r * 0.86f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx())
            )
            // 沟槽纹理
            for (g in 1..9) {
                val gr = r * (0.63f + g * 0.024f)
                drawCircle(
                    Color.White.copy(alpha = 0.045f + (g % 2) * 0.02f),
                    radius = gr,
                    center = Offset(cx, cy),
                    style = Stroke(width = 0.8.dp.toPx())
                )
            }

            // 径向频谱：绕盘一圈的短刻线，随真实频谱跳动
            if (showSpectrum) {
                val count = 48
                for (i in 0 until count) {
                    val angle = (i.toFloat() / count) * 2f * PI - PI / 2f
                    val value = bandValue(magnitudes, i, count, playing, beat).coerceIn(0.05f, 1f)
                    val inner = r * 0.885f
                    val outer = inner + value * r * 0.10f
                    drawLine(
                        color = color.copy(alpha = 0.35f + value * 0.55f),
                        start = Offset(cx + (cos(angle) * inner).toFloat(), cy + (sin(angle) * inner).toFloat()),
                        end = Offset(cx + (cos(angle) * outer).toFloat(), cy + (sin(angle) * outer).toFloat()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // 唱针：支点 -> 弯折 -> 针尖，暂停时略微抬起
            val pivot = Offset(cx + r * 0.72f, cy - r * 0.72f)
            val elbow = Offset(cx + r * 0.50f, cy - r * 0.44f)
            val land = if (playing) 0.255f - beat * 0.012f else 0.33f
            val needle = Offset(cx + r * land, cy - r * land)
            val arm = Color(0xFFD8D4E4)
            drawLine(color = arm.copy(alpha = 0.85f), start = pivot, end = elbow, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            drawLine(color = arm.copy(alpha = 0.92f), start = elbow, end = needle, strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(arm, radius = 5.dp.toPx(), center = pivot)
            drawCircle(Color(0xFF2A2733), radius = 2.dp.toPx(), center = pivot)
            drawCircle(color, radius = 3.dp.toPx(), center = needle)
        }

        // 中心封面（圆形裁切），随播放旋转
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Cover(
                cover,
                Modifier.fillMaxSize(0.60f).rotate(if (playing) rotation else 0f),
                500.dp
            )
        }
    }
}

/** 示波器波形：真实 PCM 包络驱动，鼓点时整体轻微放大。 */
@Composable
fun OscilloscopeWave(
    color: Color,
    playing: Boolean,
    showSpectrum: Boolean,
    position: Long,
    modifier: Modifier = Modifier
) {
    val frame by RhythmState.frame.collectAsState()
    val magnitudes by AudioSpectrum.magnitudes.collectAsState()
    Canvas(modifier.fillMaxWidth().height(120.dp)) {
        val count = 64
        val mid = size.height / 2f
        val step = size.width / (count - 1)
        val beat = if (showSpectrum) frame.beat.coerceIn(0f, 1f) else 0f
        val amp = size.height * (0.38f + beat * 0.06f)
        val wave = frame.waveform
        val live = wave.any { it > 0.01f } && showSpectrum

        fun half(up: Boolean): Path = Path().apply {
            for (i in 0 until count) {
                val v = if (live) {
                    wave[i * wave.size / count].coerceIn(0f, 1f)
                } else {
                    if (!playing) 0.10f
                    else {
                        val phase = position / 210.0 + i * 0.30
                        (0.16f + 0.62f * abs(sin(phase)) * (1f - i.toFloat() / count * 0.35f)).toFloat()
                    }
                }
                val y = mid + (if (up) -1f else 1f) * v * amp
                if (i == 0) moveTo(0f, y) else lineTo(i * step, y)
            }
        }

        drawLine(Color.White.copy(alpha = 0.10f), Offset(0f, mid), Offset(size.width, mid), strokeWidth = 1f)
        val upper = half(true)
        val lower = half(false)
        drawPath(upper, color.copy(alpha = 0.92f), style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
        drawPath(lower, color.copy(alpha = 0.55f), style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))

        if (showSpectrum) {
            val bars = 32
            val bw = size.width / bars
            for (i in 0 until bars) {
                val v = bandValue(magnitudes, i, bars, playing, beat).coerceIn(0.05f, 1f)
                val h = v * size.height * 0.16f
                drawRect(
                    color.copy(alpha = 0.20f + v * 0.30f),
                    topLeft = Offset(i * bw + bw * 0.25f, mid - h / 2f),
                    size = Size(bw * 0.5f, h)
                )
            }
        }
    }
}

/** 仪表盘风格的大尺寸专业面板。 */
@Composable
fun ProConsole(
    color: Color,
    showSpectrum: Boolean,
    modifier: Modifier = Modifier
) {
    val stats by ProAudioState.stats.collectAsState()
    val frame by RhythmState.frame.collectAsState()
    val magnitudes by AudioSpectrum.magnitudes.collectAsState()
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Metric("BPM", if (stats.bpm > 0) stats.bpm.roundToInt().toString() else "--", color, Modifier.weight(1f))
            Metric("KEY", stats.key.ifBlank { "--" }, color, Modifier.weight(1f))
            Metric("PEAK", dbLabel(stats.peak), color, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Canvas(Modifier.fillMaxWidth().height(72.dp)) {
            val bars = 24
            val gap = size.width / bars * 0.28f
            val bw = (size.width - gap * (bars - 1)) / bars
            for (i in 0 until bars) {
                val v = if (showSpectrum) bandValue(magnitudes, i, bars, true, frame.beat).coerceIn(0.04f, 1f) else 0.12f
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.35f)),
                        startY = size.height, endY = size.height - v * size.height
                    ),
                    topLeft = Offset(i * (bw + gap), size.height - v * size.height),
                    size = Size(bw, v * size.height)
                )
            }
        }
    }
}

/** 常驻专业信息带：BPM / 调性 / 电平 / 增益，安静地待在歌名旁边。 */
@Composable
fun ProInfoStrip(color: Color, modifier: Modifier = Modifier) {
    val stats by ProAudioState.stats.collectAsState()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "BPM ${if (stats.bpm > 0) stats.bpm.roundToInt().toString() else "--"}",
            style = MaterialTheme.typography.labelSmall,
            color = color.copy(alpha = 0.92f)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            stats.key.ifBlank { "KEY --" },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Text(
            dbLabel(stats.peak),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        LevelMeter(stats.rms)
    }
}

@Composable
private fun LevelMeter(rms: Float) {
    val db = if (rms > 0.0001f) (20f * log10(rms.toDouble())).toFloat() else -60f
    val level = ((db + 48f) / 48f).coerceIn(0f, 1f)
    Canvas(Modifier.size(56.dp, 8.dp)) {
        drawRoundRect(Color.White.copy(alpha = 0.12f), size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
        if (level > 0f) {
            drawRoundRect(
                Color(0xFF3DDC84).copy(alpha = 0.85f),
                size = Size(size.width * level, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
            )
        }
    }
}

@Composable
private fun Metric(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

/** 波形进度条：每首歌有确定性波形，播放部分高亮，可点击/拖动跳转。 */
@Composable
fun WaveformSeekBar(
    position: Long,
    duration: Long,
    seed: Long,
    color: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val frame by RhythmState.frame.collectAsState()
    val unplayedColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val fraction = when {
        dragging -> dragFraction
        duration > 0 -> (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .pointerInput(duration) {
                detectTapGestures { offset ->
                    if (duration > 0) onSeek(((offset.x / size.width).coerceIn(0f, 1f) * duration).toLong())
                }
            }
            .pointerInput(duration) {
                detectDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragging = false
                        if (duration > 0) onSeek((dragFraction * duration).toLong())
                    },
                    onDragCancel = { dragging = false }
                )
            }
    ) {
        val bars = 72
        val gap = size.width / bars * 0.30f
        val bw = (size.width - gap * (bars - 1)) / bars
        val wave = frame.waveform
        val live = wave.any { it > 0.01f }
        for (i in 0 until bars) {
            val base = deterministicBar(i, bars, seed)
            val liveValue = if (live) wave[i * wave.size / bars].coerceIn(0f, 1f) else 0f
            val h = (base * 0.82f + liveValue * 0.32f).coerceIn(0.08f, 1f) * size.height * 0.9f
            val played = i.toFloat() / bars <= fraction
            drawRoundRect(
                color = if (played) {
                    color.copy(alpha = 0.95f)
                } else {
                    unplayedColor
                },
                topLeft = Offset(i * (bw + gap), size.height - h),
                size = Size(bw, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(minOf(bw, h) / 2f)
            )
        }
    }
}

private fun deterministicBar(index: Int, count: Int, seed: Long): Float {
    val a = ((index * 2_654_435_761L + seed) ushr 16 and 0xFF) / 255f
    val b = ((index * 40_503L + seed * 7L) ushr 8 and 0xFF) / 255f
    val envelope = 0.40f + 0.60f * sin(index.toFloat() / count * PI).toFloat()
    return ((0.18f + 0.82f * (a * 0.6f + b * 0.4f)) * envelope).coerceIn(0.08f, 1f)
}

private fun bandValue(
    magnitudes: FloatArray,
    index: Int,
    count: Int,
    playing: Boolean,
    beat: Float
): Float {
    val useActual = magnitudes.any { it > 0.01f }
    if (useActual) return magnitudes[index * magnitudes.size / count]
    if (!playing) return 0.12f
    val phase = index * 0.31 + beat * 2f
    return (0.20f + 0.48f * abs(sin(phase))).toFloat()
}

private fun dbLabel(peak: Float): String {
    if (peak <= 0.0001f) return "-∞ dB"
    val db = (20f * log10(peak.toDouble())).roundToInt()
    return "$db dB"
}
