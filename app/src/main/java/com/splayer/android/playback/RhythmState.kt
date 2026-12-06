package com.splayer.android.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 音乐律动状态：从真实 PCM / FFT 派生出低频、中频、高频能量与节拍脉冲。
 * 在播放线程（TeeAudioProcessor）约 30fps 更新，UI 侧只读取，不产生额外录音权限。
 */
data class RhythmFrame(
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val beat: Float = 0f,
    val level: Float = 0f,
    val waveform: FloatArray = FloatArray(RhythmState.WAVE_POINTS)
)

object RhythmState {
    const val WAVE_POINTS = 64
    private const val BEAT_GAP_NS = 150_000_000L // 最短 150ms 间隔，避免把一次鼓点判成多次

    private val _frame = MutableStateFlow(RhythmFrame())
    val frame: StateFlow<RhythmFrame> = _frame.asStateFlow()

    private var bassAverage = 0f
    private var beatEnvelope = 0f
    private var lastBeatAtNs = 0L

    /** 在播放线程调用；nowNs 需为 System.nanoTime()。 */
    fun update(magnitudes: FloatArray, samples: ShortArray, nowNs: Long) {
        val bass = average(magnitudes, 0, 7)
        val mid = average(magnitudes, 7, 24)
        val treble = average(magnitudes, 24, magnitudes.size)
        val level = average(magnitudes, 0, magnitudes.size)

        // 低频能量相对其滑动均值的突增即视为一次"鼓点"
        val rise = bass - bassAverage
        bassAverage = bassAverage * 0.92f + bass * 0.08f
        if (rise > 0.12f && bass > 0.30f && nowNs - lastBeatAtNs > BEAT_GAP_NS) {
            beatEnvelope = 1f
            lastBeatAtNs = nowNs
        }
        beatEnvelope *= 0.86f
        if (beatEnvelope < 0.02f) beatEnvelope = 0f

        _frame.value = RhythmFrame(
            bass = bass,
            mid = mid,
            treble = treble,
            beat = beatEnvelope,
            level = level,
            waveform = sampleWaveform(samples)
        )
    }

    /** 把 1024 点 PCM 压成 64 点峰值包络，供示波器波形绘制。 */
    private fun sampleWaveform(samples: ShortArray): FloatArray {
        val out = FloatArray(WAVE_POINTS)
        if (samples.isEmpty()) return out
        val step = max(1, samples.size / WAVE_POINTS)
        for (i in 0 until WAVE_POINTS) {
            val from = i * step
            val to = min(from + step, samples.size)
            if (from >= to) break
            var peak = 0f
            for (j in from until to) {
                val v = abs(samples[j].toInt()) / 32768f
                if (v > peak) peak = v
            }
            out[i] = peak
        }
        return out
    }

    private fun average(data: FloatArray, from: Int, to: Int): Float {
        val end = min(to, data.size)
        if (from >= end) return 0f
        var sum = 0f
        for (i in from until end) sum += data[i]
        return sum / (end - from)
    }

    fun reset() {
        bassAverage = 0f
        beatEnvelope = 0f
        lastBeatAtNs = 0L
        _frame.value = RhythmFrame()
    }
}
