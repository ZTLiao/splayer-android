package com.splayer.android.dsp

import kotlin.math.log2
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 从播放端 PCM / FFT 数据中提取专业 DJ 常用元数据：
 * - BPM：低频能量起伏的起始点检测 + 自相关直方图
 * - 调性：12 音级色度图（chroma），结合大/小三度判断 major/minor
 * - 峰值 / RMS：来自同一块 PCM，无需额外采样
 *
 * 纯 Kotlin，可单测；不修改输入缓冲区。
 */
class AudioFeatures(
    private val fftSize: Int = 1024,
    private val historySize: Int = 96
) {
    data class Result(
        val bpm: Float = 0f,
        val key: String = "",
        val peak: Float = 0f,
        val rms: Float = 0f
    )

    private val energyHistory = FloatArray(historySize)
    private var energyIndex = 0
    private var energyFilled = 0
    private val chroma = FloatArray(12)
    private var lastOnsetFrame = -100
    private var lastOnsetAtMs = 0L
    private var frameCount = 0
    private val intervals = IntArray(48)
    private var intervalCount = 0
    private var intervalIndex = 0

    private val meter = LevelMeter()

    /** 每帧调用一次（约 30fps），samples 为单声道 PCM。 */
    fun analyze(samples: ShortArray, bins: FloatArray, sampleRate: Int, nowMs: Long): Result {
        meter.feed(shortToFloat(samples))
        updateChroma(bins, sampleRate)
        val energy = lowBandEnergy(bins, sampleRate)
        updateBpm(energy, frameCount, nowMs)
        frameCount++
        return Result(
            bpm = estimateBpm(),
            key = dominantKey(),
            peak = meter.peak,
            rms = meter.rms
        )
    }

    fun reset() {
        energyHistory.fill(0f)
        energyIndex = 0
        energyFilled = 0
        chroma.fill(0f)
        lastOnsetFrame = -100
        lastOnsetAtMs = 0L
        frameCount = 0
        intervals.fill(0)
        intervalCount = 0
        intervalIndex = 0
        meter.reset()
    }

    private fun shortToFloat(samples: ShortArray): FloatArray {
        val out = FloatArray(samples.size)
        for (i in samples.indices) out[i] = samples[i] / 32768f
        return out
    }

    private fun lowBandEnergy(bins: FloatArray, sampleRate: Int): Float {
        val binHz = sampleRate / (2f * bins.size)
        val maxBin = minOf(bins.size - 1, maxOf(2, (180f / binHz).toInt()))
        var sum = 0f
        for (i in 2..maxBin) sum += bins[i] * bins[i]
        return sqrt(sum)
    }

    private fun updateBpm(energy: Float, frame: Int, nowMs: Long) {
        if (energyFilled < 24) {
            energyHistory[energyIndex] = energy
            energyIndex = (energyIndex + 1) % historySize
            energyFilled++
            return
        }
        var sum = 0f
        for (v in energyHistory) sum += v
        val average = sum / historySize
        val localMax = energy.coerceAtLeast(average * 1.35f)
        val isOnset = energy > average * 1.32f && energy >= localMax * 0.92f &&
            frame - lastOnsetFrame >= 5 && (nowMs - lastOnsetAtMs) >= 180L
        energyHistory[energyIndex] = energy
        energyIndex = (energyIndex + 1) % historySize
        if (!isOnset) return
        val delta = nowMs - lastOnsetAtMs
        lastOnsetFrame = frame
        lastOnsetAtMs = nowMs
        if (delta < 250L || delta > 1500L) return
        val bpm = 60_000f / delta
        if (bpm < 60f || bpm > 190f) return
        intervals[intervalIndex] = bpm.roundToInt()
        intervalIndex = (intervalIndex + 1) % intervals.size
        intervalCount = minOf(intervalCount + 1, intervals.size)
    }

    /** 直方图众数，并折叠倍速/半速到 80~170 区间。 */
    private fun estimateBpm(): Float {
        if (intervalCount < 4) return 0f
        val votes = HashMap<Int, Int>()
        for (i in 0 until intervalCount) {
            var v = intervals[i]
            while (v < 80) v *= 2
            while (v > 170) v = (v / 2f).roundToInt()
            votes[v] = (votes[v] ?: 0) + 1
        }
        val (bpm, count) = votes.maxByOrNull { it.value } ?: return 0f
        return if (count >= 3) bpm.toFloat() else 0f
    }

    private fun updateChroma(bins: FloatArray, sampleRate: Int) {
        val binHz = sampleRate / (2f * bins.size)
        for (k in 2 until bins.size) {
            val freq = k * binHz
            if (freq < 55f || freq > 4200f) continue
            // 以 A4=440Hz 为基准的半音数，四舍五入到最近的音级
            val semitone = 12.0 * log2(freq / 440.0)
            val pitch = ((semitone.roundToInt() % 12) + 12) % 12
            val weight = bins[k] * bins[k]
            chroma[pitch] += weight * 0.02f
        }
        // 缓慢遗忘旧能量，保持 6~10 秒窗口
        for (i in 0 until 12) chroma[i] *= 0.995f
    }

    private fun dominantKey(): String {
        var root = 0
        var maxEnergy = 0f
        for (i in 0 until 12) {
            if (chroma[i] > maxEnergy) {
                maxEnergy = chroma[i]
                root = i
            }
        }
        if (maxEnergy < 1e-7f) return ""
        // 比较根音上方大三度与小三度，判定大小调
        val majorThird = chroma[(root + 4) % 12]
        val minorThird = chroma[(root + 3) % 12]
        val quality = if (majorThird >= minorThird) "" else "m"
        return KEY_NAMES[root] + quality
    }

    companion object {
        private val KEY_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

        /** 音分 -> 半音（0.1 半音精度由 UI 提供）。 */
        fun centsToSemitones(cents: Int): Float = cents / 100f

        /** 音高倍率：支持小数半音，0 为原调。 */
        fun pitchRatio(semitones: Float): Float =
            if (semitones == 0f) 1f else Math.pow(2.0, semitones / 12.0).toFloat()
    }
}
