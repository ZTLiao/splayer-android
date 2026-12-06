package com.splayer.android.dsp

import kotlin.math.max
import kotlin.math.min

/**
 * 10 段参量均衡器。每段对应 Biquad.BAND_FREQUENCIES 的中心频率，
 * 增益范围 -12dB ~ +12dB，首尾两段用 shelf，中间用 peaking。
 *
 * 逐采样处理，输入输出帧数严格一致。
 */
class Equalizer {
    private val bands = Array(10) { Biquad() }
    private var gains = FloatArray(10)
    private var sampleRate = 44100.0
    private var enabled = true

    val bandFrequencies: DoubleArray get() = Biquad.BAND_FREQUENCIES
    val isEnabled: Boolean get() = enabled

    fun configure(sampleRateHz: Int, gainsDb: FloatArray, enabled: Boolean) {
        this.sampleRate = max(8000.0, sampleRateHz.toDouble())
        this.enabled = enabled
        setGains(gainsDb)
    }

    fun setGains(gainsDb: FloatArray) {
        for (i in 0 until 10) {
            val g = (gainsDb.getOrNull(i) ?: 0f).coerceIn(-12f, 12f)
            gains[i] = g
            when (i) {
                0 -> bands[i].setLowShelf(sampleRate, Biquad.BAND_FREQUENCIES[i], g.toDouble())
                9 -> bands[i].setHighShelf(sampleRate, Biquad.BAND_FREQUENCIES[i], g.toDouble())
                else -> bands[i].setPeaking(sampleRate, Biquad.BAND_FREQUENCIES[i], 1.0, g.toDouble())
            }
        }
    }

    fun setEnabled(value: Boolean) {
        if (enabled == value) return
        enabled = value
        setGains(gains)
    }

    fun reset() = bands.forEach { it.reset() }

    fun process(buffer: FloatArray) {
        if (!enabled || gains.all { it == 0f }) return
        for (band in bands) band.process(buffer)
    }

    fun process(sample: Double): Double {
        if (!enabled || gains.all { it == 0f }) return sample
        var v = sample
        for (band in bands) v = band.process(v)
        return v
    }

    companion object {
        const val BAND_COUNT = 10
        val BAND_FREQUENCIES: DoubleArray get() = Biquad.BAND_FREQUENCIES

        /** 预设以 10 段 dB 表示，索引与 BAND_FREQUENCIES 一一对应。 */
        val PRESETS: Map<String, FloatArray> = linkedMapOf(
            "原声" to floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            "流行" to floatArrayOf(-1f, 0f, 1f, 3f, 2f, 0f, -1f, -1f, 0f, 1f),
            "摇滚" to floatArrayOf(4f, 3f, 1f, -1f, -2f, 1f, 3f, 4f, 4f, 3f),
            "古典" to floatArrayOf(3f, 2f, 1f, 0f, -1f, -1f, 0f, 2f, 3f, 2f),
            "爵士" to floatArrayOf(2f, 1f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 2f),
            "电子" to floatArrayOf(5f, 4f, 2f, 0f, -1f, 1f, 3f, 4f, 4f, 3f),
            "人声" to floatArrayOf(-3f, -2f, -1f, 1f, 4f, 5f, 4f, 2f, 0f, -1f),
            "重低音" to floatArrayOf(7f, 6f, 4f, 2f, 0f, -1f, -2f, -2f, -1f, 0f),
            "轻声" to floatArrayOf(-2f, -1f, 0f, 1f, 2f, 2f, 1f, 0f, -1f, -2f)
        )

        fun preset(name: String): FloatArray =
            PRESETS[name]?.copyOf() ?: PRESETS.getValue("原声").copyOf()

        fun encode(gains: FloatArray): String = gains.joinToString(",") { String.format("%.1f", it) }

        fun decode(raw: String?): FloatArray {
            if (raw.isNullOrBlank()) return preset("原声")
            val parts = raw.split(",")
            if (parts.size != BAND_COUNT) return preset("原声")
            return FloatArray(BAND_COUNT) { i ->
                (parts[i].trim().toFloatOrNull() ?: 0f).coerceIn(-12f, 12f)
            }
        }

        /** 找出与给定曲线最接近的预设名，用于 UI 显示。 */
        fun matchPreset(gains: FloatArray): String {
            var best = "自定义"
            var bestDistance = 0.8f
            for ((name, values) in PRESETS) {
                var distance = 0f
                for (i in 0 until BAND_COUNT) distance += kotlin.math.abs(values[i] - gains[i])
                distance /= BAND_COUNT
                if (distance < bestDistance) {
                    bestDistance = distance
                    best = name
                }
            }
            return best
        }

        /** 线性增益，用于响度目标换算；限制在 [min(max)]. */
        fun dbToGain(db: Float): Float = Math.pow(10.0, db / 20.0).toFloat().coerceIn(0f, 8f)

        fun gainToDb(gain: Float): Float = (20 * Math.log10(max(1e-5f, gain).toDouble())).toFloat().coerceIn(-60f, 18f)

        fun clampGain(value: Float): Float = min(8f, max(0f, value))
    }
}
