package com.splayer.android.playback

import com.splayer.android.dsp.AudioFeatures
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 播放页专业分析数据：电平表、BPM、调性、实时增益。 */
object ProAudioState {
    data class AudioStats(
        val peak: Float = 0f,
        val rms: Float = 0f,
        val bpm: Float = 0f,
        val key: String = "",
        val gainDb: Float = 0f
    )

    private val _stats = MutableStateFlow(AudioStats())
    val stats = _stats.asStateFlow()

    private val features = AudioFeatures()
    private var lastEmit = 0L

    /** 在 TeeAudioProcessor 的播放线程调用。 */
    fun analyze(samples: ShortArray, bins: FloatArray, sampleRate: Int) {
        val now = System.currentTimeMillis()
        if (now - lastEmit < 120L) return
        lastEmit = now
        val result: AudioFeatures.Result = features.analyze(samples, bins, sampleRate, now)
        _stats.value = _stats.value.copy(
            peak = result.peak,
            rms = result.rms,
            bpm = result.bpm,
            key = result.key
        )
    }

    fun setGainDb(db: Float) {
        _stats.value = _stats.value.copy(gainDb = db)
    }

    fun reset() {
        features.reset()
        _stats.value = AudioStats()
    }
}
