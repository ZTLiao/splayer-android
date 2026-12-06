package com.splayer.android

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.splayer.android.dsp.AudioFeatures
import com.splayer.android.dsp.Biquad
import com.splayer.android.dsp.Equalizer
import com.splayer.android.dsp.ProAudioProcessor
import com.splayer.android.dsp.SoftLimiter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class ProAudioTest {

    @Test
    fun biquadBypassIsTransparent() {
        val filter = Biquad()
        filter.setBypass()
        val samples = FloatArray(64) { it / 64f }
        filter.process(samples)
        for (i in samples.indices) assertEquals(i / 64f, samples[i], 1e-6f)
    }

    @Test
    fun peakingFilterBoostsTargetFrequency() {
        fun rmsAt(freq: Double): Float {
            val f = Biquad().apply { setPeaking(48000.0, 1000.0, 1.0, 12.0) }
            val block = FloatArray(4096) { (sin(2 * PI * freq * it / 48000.0) * 0.2).toFloat() }
            f.process(block) // 整块一次
            var sum = 0.0
            for (i in 1024 until block.size) sum += block[i] * block[i]
            return kotlin.math.sqrt(sum / (block.size - 1024)).toFloat()
        }
        assertTrue("1kHz 应被 +12dB 提升", rmsAt(1000.0) > rmsAt(200.0) * 2)
    }

    @Test
    fun equalizerPreservesLengthAndDoesNotExplode() {
        val eq = Equalizer()
        eq.configure(44100, floatArrayOf(6f, -6f, 3f, 0f, 0f, 0f, 0f, 2f, -2f, 4f), true)
        val block = FloatArray(2048) { (sin(2 * PI * 440 * it / 44100.0) * 0.5).toFloat() }
        eq.process(block)
        assertEquals(2048, block.size)
        assertTrue(block.all { it.isFinite() && kotlin.math.abs(it) < 4f })
    }

    @Test
    fun softLimiterNeverExceedsUnity() {
        val limiter = SoftLimiter()
        val block = FloatArray(256) { if (it % 2 == 0) 1.5f else -1.5f }
        limiter.process(block)
        assertTrue(block.all { kotlin.math.abs(it) <= 1.0001f })
    }

    @Test
    fun pitchRatioSupportsFineSemitones() {
        assertEquals(1f, AudioFeatures.pitchRatio(0f), 1e-6f)
        assertEquals(2f, AudioFeatures.pitchRatio(12f), 1e-4f)
        assertTrue(AudioFeatures.pitchRatio(0.1f) > 1f)
        assertTrue(AudioFeatures.pitchRatio(0.1f) < 1.01f)
    }

    @Test
    fun processorPreservesFrameCountFor16Bit() {
        val config = ProAudioProcessor.Config(
            eqEnabled = true,
            eqGains = floatArrayOf(3f, -2f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 2f),
            normalizeEnabled = true,
            limiterEnabled = true
        )
        val processor = ProAudioProcessor { config }
        val channels = 2
        processor.configure(AudioProcessor.AudioFormat(44100, channels, C.ENCODING_PCM_16BIT))
        assertTrue(processor.isActive())

        repeat(5) { round ->
            val frames = 240 + round
            val bytes = frames * channels * 2
            val input = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
            for (i in 0 until frames * channels) {
                input.putShort((((i * 37) % 20000) - 10000).toShort())
            }
            input.flip()
            processor.queueInput(input)
            assertEquals("输入应被完全消费", bytes, input.position())
            val output = processor.getOutput()
            assertEquals("输出字节数必须与输入一致", bytes, output.remaining())
            output.clear()
        }
    }

    @Test
    fun processorPassesThroughUnsupportedEncoding() {
        val processor = ProAudioProcessor { ProAudioProcessor.Config() }
        val format = AudioProcessor.AudioFormat(48000, 2, C.ENCODING_INVALID)
        assertEquals(AudioProcessor.AudioFormat.NOT_SET, processor.configure(format))
        assertTrue(!processor.isActive())
        val input = ByteBuffer.allocateDirect(12)
        processor.queueInput(input)
        assertEquals(12, input.position())
    }
}
