package com.splayer.android.dsp

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * 电平表：峰值（带保持衰减）与 RMS，供专业播放页的电平表显示。
 * 逐块 feed，无额外缓冲，不改变帧数。
 */
class LevelMeter {
    var peak: Float = 0f
        private set
    var rms: Float = 0f
        private set

    private var hold = 0
    private var meanSquare = 0.0

    fun feed(samples: FloatArray) {
        if (samples.isEmpty()) return
        var sum = 0.0
        var blockPeak = 0f
        for (s in samples) {
            val v = abs(s)
            if (v > blockPeak) blockPeak = v
            sum += s.toDouble() * s
        }
        meanSquare = meanSquare * 0.8 + (sum / samples.size) * 0.2
        rms = sqrt(max(0.0, meanSquare)).toFloat()
        if (blockPeak >= peak) {
            peak = blockPeak
            hold = 0
        } else {
            hold++
            if (hold > 28) peak = max(blockPeak, peak * 0.94f)
        }
    }

    fun reset() {
        peak = 0f
        rms = 0f
        hold = 0
        meanSquare = 0.0
    }

    companion object {
        /** 0..1 映射到 -60dB ~ 0dB 的可视刻度。 */
        fun toScale(value: Float): Float {
            if (value <= 0f) return 0f
            val db = 20 * kotlin.math.log10(value.toDouble())
            return ((db + 60.0) / 60.0).toFloat().coerceIn(0f, 1f)
        }
    }
}

/**
 * 软限幅器：阈值以下完全透明，阈值以上用 tanh 平滑压到 1.0，
 * 避免削波产生的硬失真。逐采样，帧数不变。
 */
class SoftLimiter {
    var enabled: Boolean = true
    var threshold: Float = 0.89f

    fun process(buffer: FloatArray) {
        if (!enabled) return
        val t = threshold.coerceIn(0.3f, 0.99f)
        val span = 1f - t
        for (i in buffer.indices) {
            val v = buffer[i]
            val a = abs(v)
            if (a <= t) continue
            val over = (a - t) / span
            val compressed = t + span * tanh(over.toDouble()).toFloat()
            buffer[i] = if (v < 0) -compressed else compressed
        }
    }
}

/**
 * 响度归一化：以 RMS 为反馈的慢速自动增益（近似 EBU R128 目标电平）。
 *
 * -14 LUFS 对应约 0.20 RMS，-16 LUFS 约 0.16，这里按目标 LUFS 换算；
 * attack/release 很慢（秒级），不会破坏瞬态；增益上限防止放大噪声底。
 * 逐块处理，帧数不变。
 */
class LoudnessNormalizer {
    var enabled: Boolean = false
    var targetLufs: Float = -14f
    var maxGain: Float = 2.0f

    private var gain = 1f
    private var meanSquare = 0.02

    fun reset() {
        gain = 1f
        meanSquare = 0.02
    }

    fun process(buffer: FloatArray, sampleRate: Int) {
        if (!enabled || buffer.isEmpty()) return
        var sum = 0.0
        for (s in buffer) sum += s.toDouble() * s
        meanSquare = meanSquare * 0.995 + (sum / buffer.size) * 0.005
        val rms = sqrt(max(1e-8, meanSquare))
        // LUFS -> 线性 RMS 的近似：10^((LUFS + 0.691) / 20)
        val targetRms = Math.pow(10.0, (targetLufs + 0.691) / 20.0).toFloat()
        val desired = (targetRms / max(1e-5, rms).toFloat()).coerceIn(0.5f, maxGain)
        // 按块时长做平滑，约 1.2 秒时间常数，避免喘息效应
        val blockSeconds = buffer.size.toFloat() / max(1, sampleRate)
        val alpha = (1.0 - kotlin.math.exp(-blockSeconds / 1.2)).toFloat().coerceIn(0f, 1f)
        gain += (desired - gain) * alpha
        gain = min(maxGain, max(0.5f, gain))
        for (i in buffer.indices) buffer[i] = (buffer[i] * gain).coerceIn(-1f, 1f)
    }

    val currentGainDb: Float get() = Equalizer.gainToDb(gain)
}
