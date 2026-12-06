package com.splayer.android.playback

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import kotlinx.coroutines.flow.MutableStateFlow
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong

/**
 * 播放端实时频谱：通过 Media3 TeeAudioProcessor 在解码/处理后拿到 PCM，
 * 做 FFT 分频后写入 magnitudes。不依赖 RECORD_AUDIO 权限，模拟器同样可用。
 */
@UnstableApi
object AudioSpectrum {
    private const val BAND_COUNT = 48
    val magnitudes = MutableStateFlow(FloatArray(BAND_COUNT))
    private val lastEmit = AtomicLong(0L)
    private val analyzer = SpectrumAnalyzer(fftSize = 1024, bandCount = BAND_COUNT)

    /** 供 TeeAudioProcessor 使用的 sink，在播放线程被调用。 */
    val sink = object : TeeAudioProcessor.AudioBufferSink {
        private var sampleRate = 44100
        private var channels = 2

        override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
            sampleRate = sampleRateHz
            channels = channelCount
        }

        override fun handleBuffer(buffer: ByteBuffer) {
            if (encodingIsUnsupported()) return
            val available = buffer.remaining() / 2
            if (available < 256) return
            val samples = ShortArray(minOf(analyzerWindow(), available))
            val view = buffer.asShortBuffer()
            view.get(samples)
            // 多声道取平均，避免立体声相位抵消
            val mono = if (channels > 1) {
                val out = ShortArray(samples.size / channels)
                for (i in out.indices) {
                    var sum = 0
                    for (c in 0 until channels) sum += samples[i * channels + c].toInt()
                    out[i] = (sum / channels).coerceIn(-32768, 32767).toShort()
                }
                out
            } else {
                samples
            }
            val bands = analyzer.analyze(mono, sampleRate)
            ProAudioState.analyze(mono, analyzer.bins, sampleRate)
            emit(bands, mono)
        }

        private var encoding = C.ENCODING_PCM_16BIT
        private fun encodingIsUnsupported(): Boolean {
            return encoding != C.ENCODING_PCM_16BIT
        }

        private fun analyzerWindow(): Int = 1024

        private fun emit(data: FloatArray, samples: ShortArray) {
            val now = System.nanoTime()
            if (now - lastEmit.get() < 30_000_000L) return // ~33fps 节流
            lastEmit.set(now)
            magnitudes.value = data.copyOf()
            RhythmState.update(data, samples, now)
        }
    }

    fun release() {
        magnitudes.value = FloatArray(BAND_COUNT)
        RhythmState.reset()
        ProAudioState.reset()
    }
}
