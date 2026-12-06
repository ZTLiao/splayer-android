package com.splayer.android.dsp

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import com.splayer.android.playback.ProAudioState
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 专业音频处理链：10 段 EQ -> 响度归一化 -> 软限幅。
 *
 * 关键约束（吸取 SoundTouch underrun 的教训）：
 * 1. 逐块 **等帧数** 处理，queueInput 多少帧，getOutput 就返回多少帧，绝不缓存/延迟输出；
 * 2. 不支持的编码直接旁路（返回 NOT_SET + isActive=false），不让整条音频链构建失败；
 * 3. 参数变化在块边界生效，不做重采样、不做时间伸缩。
 *
 * 变调仍由 ExoPlayer 原生 PlaybackParameters（Sonic）承担，
 * 因为它天然维护正确的输出缓冲，链路中没有第三方 JNI 风险。
 */
@UnstableApi
class ProAudioProcessor(
    private val config: () -> Config
) : AudioProcessor {

    data class Config(
        val eqEnabled: Boolean = false,
        val eqGains: FloatArray = FloatArray(10),
        val normalizeEnabled: Boolean = false,
        val targetLufs: Float = -14f,
        val limiterEnabled: Boolean = true
    ) {
        fun signature(): String =
            listOf(eqEnabled, normalizeEnabled, targetLufs, limiterEnabled)
                .joinToString("|") + "|" + eqGains.joinToString(",") { "%.1f".format(it) }
    }

    private var encoding = C.ENCODING_PCM_16BIT
    private var channels = 1
    private var sampleRate = 44100
    private var processable = false
    private var inputEnded = false
    private var lastSignature = ""

    private var output: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var floats = FloatArray(0)
    private var shorts = ShortArray(0)

    private val equalizer = Equalizer()
    private val normalizer = LoudnessNormalizer()
    private val limiter = SoftLimiter()

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        encoding = inputAudioFormat.encoding
        channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        processable = encoding == C.ENCODING_PCM_16BIT || encoding == C.ENCODING_PCM_FLOAT
        lastSignature = ""
        if (processable) {
            equalizer.reset()
            normalizer.reset()
            output = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
            output.limit(0)
        }
        return if (processable) inputAudioFormat else AudioFormat.NOT_SET
    }

    override fun isActive(): Boolean = processable

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (!processable || bytes <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val sampleSize = if (encoding == C.ENCODING_PCM_16BIT) 2 else 4
        val bytesPerFrame = sampleSize * channels
        val frames = bytes / bytesPerFrame
        if (frames <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        applyConfigIfNeeded()

        val count = frames * channels
        if (floats.size < count) floats = FloatArray(count)
        if (encoding == C.ENCODING_PCM_16BIT) {
            if (shorts.size < count) shorts = ShortArray(count)
            inputBuffer.asShortBuffer().get(shorts, 0, count)
            for (i in 0 until count) floats[i] = shorts[i] / 32768f
        } else {
            inputBuffer.asFloatBuffer().get(floats, 0, count)
        }

        equalizer.process(floats)
        normalizer.process(floats, sampleRate)
        limiter.process(floats)

        if (output.capacity() < bytes) {
            output = ByteBuffer.allocateDirect(maxOf(bytes, output.capacity() * 2)).order(ByteOrder.nativeOrder())
        }
        output.clear()
        if (encoding == C.ENCODING_PCM_16BIT) {
            for (i in 0 until count) {
                shorts[i] = (floats[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            }
            output.asShortBuffer().put(shorts, 0, count)
        } else {
            output.asFloatBuffer().put(floats, 0, count)
        }
        output.position(0)
        output.limit(bytes)
        inputBuffer.position(inputBuffer.limit())
    }

    private fun applyConfigIfNeeded() {
        val c = config()
        val signature = c.signature()
        if (signature == lastSignature) return
        lastSignature = signature
        equalizer.configure(sampleRate, c.eqGains, c.eqEnabled)
        normalizer.enabled = c.normalizeEnabled
        normalizer.targetLufs = c.targetLufs
        limiter.enabled = c.limiterEnabled
        ProAudioState.setGainDb(normalizer.currentGainDb)
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer = output

    override fun isEnded(): Boolean = inputEnded

    override fun flush() {
        inputEnded = false
        output.clear()
        output.limit(0)
        equalizer.reset()
        normalizer.reset()
    }

    override fun reset() {
        processable = false
        inputEnded = false
        lastSignature = ""
        output = AudioProcessor.EMPTY_BUFFER
        floats = FloatArray(0)
        shorts = ShortArray(0)
        equalizer.reset()
        normalizer.reset()
    }
}
