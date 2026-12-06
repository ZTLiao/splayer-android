package com.splayer.android.playback

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 轻量 FFT：对 16bit PCM 加 Hann 窗后做 radix-2 Cooley-Tukey，
 * 聚合为固定频段能量，供律动可视化消费。纯 JVM 可测，无 Android 依赖。
 */
class SpectrumAnalyzer(private val fftSize: Int = 1024, private val bandCount: Int = 48) {
    private val real = FloatArray(fftSize)
    private val imag = FloatArray(fftSize)
    private val window = FloatArray(fftSize)
    private val magnitudes = FloatArray(bandCount)
    private val binMagnitudes = FloatArray(fftSize / 2)
    private val reverse = IntArray(fftSize)

    /** 原始 FFT 频点幅度（0..Nyquist），供调性 / BPM 等高级分析复用。 */
    val bins: FloatArray get() = binMagnitudes

    init {
        require(fftSize and (fftSize - 1) == 0) { "fftSize 必须是 2 的幂" }
        for (i in 0 until fftSize) {
            window[i] = (0.5 * (1 - cos(2 * PI * i / (fftSize - 1)))).toFloat()
        }
        val bits = Integer.numberOfTrailingZeros(fftSize)
        for (i in 0 until fftSize) {
            var v = i
            var r = 0
            for (b in 0 until bits) {
                r = (r shl 1) or (v and 1)
                v = v shr 1
            }
            reverse[i] = r
        }
    }

    /** samples: 交错的 16bit PCM，sampleRate 用于频段映射。返回 0..1 的频段能量。 */
    fun analyze(samples: ShortArray, sampleRate: Int): FloatArray {
        val n = minOf(fftSize, samples.size)
        if (n == 0) return magnitudes
        for (i in 0 until fftSize) {
            val s = if (i < n) samples[i].toFloat() / 32768f else 0f
            real[reverse[i]] = s * window[i]
            imag[reverse[i]] = 0f
        }
        fft(real, imag)

        val nyquist = sampleRate / 2f
        val binHz = sampleRate / fftSize.toFloat()
        for (k in binMagnitudes.indices) {
            binMagnitudes[k] = sqrt(real[k] * real[k] + imag[k] * imag[k]) / (fftSize / 2f)
        }
        // 60Hz ~ 12kHz 的对数分频，覆盖人耳敏感区
        val minHz = 60f
        val maxHz = minOf(12000f, nyquist * 0.95f)
        for (b in 0 until bandCount) {
            val lo = minHz * Math.pow((maxHz / minHz).toDouble(), b.toDouble() / bandCount).toFloat()
            val hi = minHz * Math.pow((maxHz / minHz).toDouble(), (b + 1).toDouble() / bandCount).toFloat()
            val start = maxOf(1, (lo / binHz).toInt())
            val end = minOf(fftSize / 2 - 1, maxOf(start, (hi / binHz).toInt()))
            var peak = 0f
            for (k in start..end) {
                val mag = sqrt(real[k] * real[k] + imag[k] * imag[k])
                if (mag > peak) peak = mag
            }
            val db = 20f * log10(peak.coerceAtLeast(1e-6f))
            magnitudes[b] = ((db + 70f) / 70f).coerceIn(0f, 1f)
        }
        return magnitudes
    }

    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val stepRe = cos(ang).toFloat()
            val stepIm = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var curRe = 1f
                var curIm = 0f
                val half = len / 2
                for (j in 0 until half) {
                    val a = i + j
                    val b = a + half
                    val tr = re[b] * curRe - im[b] * curIm
                    val ti = re[b] * curIm + im[b] * curRe
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                    val nextRe = curRe * stepRe - curIm * stepIm
                    curIm = curRe * stepIm + curIm * stepRe
                    curRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
