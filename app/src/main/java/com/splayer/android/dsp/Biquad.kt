package com.splayer.android.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * RBJ Audio EQ Cookbook 实现的双二阶滤波器（Transposed Direct Form II）。
 *
 * 纯 Kotlin，无 Android 依赖，可在 JVM 单测中验证。
 * 所有系数按 a0 归一化，process 逐采样进出，**不改变采样帧数**，
 * 这是接入 Media3 AudioProcessor 链不产生 underrun 的前提。
 */
class Biquad {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1 = 0.0
    private var z2 = 0.0

    val isConfigured: Boolean get() = b0 != 1.0 || b1 != 0.0 || b2 != 0.0 || a1 != 0.0 || a2 != 0.0

    fun reset() {
        z1 = 0.0
        z2 = 0.0
    }

    fun process(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    fun process(buffer: FloatArray) {
        for (i in buffer.indices) buffer[i] = process(buffer[i].toDouble()).toFloat()
    }

    private fun setCoefficients(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
        this.b0 = b0 / a0
        this.b1 = b1 / a0
        this.b2 = b2 / a0
        this.a1 = a1 / a0
        this.a2 = a2 / a0
        reset()
    }

    /** 峰值滤波：centerFreq Hz，Q，gainDb 正负均可。 */
    fun setPeaking(sampleRate: Double, centerFreq: Double, q: Double, gainDb: Double) {
        val w0 = 2.0 * PI * centerFreq / sampleRate
        val alpha = sin(w0) / (2.0 * q)
        val a = 10.0.pow(gainDb / 40.0)
        setCoefficients(
            1.0 + alpha * a, -2.0 * cos(w0), 1.0 - alpha * a,
            1.0 + alpha / a, -2.0 * cos(w0), 1.0 - alpha / a
        )
    }

    fun setLowShelf(sampleRate: Double, freq: Double, gainDb: Double, slope: Double = 1.0) {
        val w0 = 2.0 * PI * freq / sampleRate
        val a = 10.0.pow(gainDb / 40.0)
        val alpha = sin(w0) / 2.0 * kotlin.math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtA = 2.0 * kotlin.math.sqrt(a) * alpha
        setCoefficients(
            a * ((a + 1.0) - (a - 1.0) * cos(w0) + twoSqrtA),
            2.0 * a * ((a - 1.0) - (a + 1.0) * cos(w0)),
            a * ((a + 1.0) - (a - 1.0) * cos(w0) - twoSqrtA),
            (a + 1.0) + (a - 1.0) * cos(w0) + twoSqrtA,
            -2.0 * ((a - 1.0) + (a + 1.0) * cos(w0)),
            (a + 1.0) + (a - 1.0) * cos(w0) - twoSqrtA
        )
    }

    fun setHighShelf(sampleRate: Double, freq: Double, gainDb: Double, slope: Double = 1.0) {
        val w0 = 2.0 * PI * freq / sampleRate
        val a = 10.0.pow(gainDb / 40.0)
        val alpha = sin(w0) / 2.0 * kotlin.math.sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val twoSqrtA = 2.0 * kotlin.math.sqrt(a) * alpha
        setCoefficients(
            a * ((a + 1.0) + (a - 1.0) * cos(w0) + twoSqrtA),
            -2.0 * a * ((a - 1.0) + (a + 1.0) * cos(w0)),
            a * ((a + 1.0) + (a - 1.0) * cos(w0) - twoSqrtA),
            (a + 1.0) - (a - 1.0) * cos(w0) + twoSqrtA,
            2.0 * ((a - 1.0) - (a + 1.0) * cos(w0)),
            (a + 1.0) - (a - 1.0) * cos(w0) - twoSqrtA
        )
    }

    fun setLowPass(sampleRate: Double, freq: Double, q: Double = 1.0 / kotlin.math.sqrt(2.0)) {
        val w0 = 2.0 * PI * freq / sampleRate
        val alpha = sin(w0) / (2.0 * q)
        setCoefficients(
            (1.0 - cos(w0)) / 2.0, 1.0 - cos(w0), (1.0 - cos(w0)) / 2.0,
            1.0 + alpha, -2.0 * cos(w0), 1.0 - alpha
        )
    }

    fun setHighPass(sampleRate: Double, freq: Double, q: Double = 1.0 / kotlin.math.sqrt(2.0)) {
        val w0 = 2.0 * PI * freq / sampleRate
        val alpha = sin(w0) / (2.0 * q)
        setCoefficients(
            (1.0 + cos(w0)) / 2.0, -(1.0 + cos(w0)), (1.0 + cos(w0)) / 2.0,
            1.0 + alpha, -2.0 * cos(w0), 1.0 - alpha
        )
    }

    /** 直通：0dB 峰值，避免 disabled 时还需要从链中摘除滤波器。 */
    fun setBypass() {
        setCoefficients(1.0, 0.0, 0.0, 1.0, 0.0, 0.0)
    }

    companion object {
        /** 10 段标准中心频率（Hz），覆盖 31Hz ~ 16kHz。 */
        val BAND_FREQUENCIES = doubleArrayOf(31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0)
    }
}
