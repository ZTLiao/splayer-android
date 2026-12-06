package com.splayer.android

import com.splayer.android.playback.SpectrumAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class SpectrumAnalyzerTest {

    @Test
    fun rejectsNonPowerOfTwoSize() {
        var threw = false
        try {
            SpectrumAnalyzer(fftSize = 1000)
        } catch (e: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun silenceProducesLowEnergy() {
        val analyzer = SpectrumAnalyzer()
        val result = analyzer.analyze(ShortArray(1024), 44100)
        assertEquals(48, result.size)
        assertTrue(result.all { it < 0.5f })
    }

    @Test
    fun sineWaveProducesEnergyInExpectedBand() {
        val analyzer = SpectrumAnalyzer(fftSize = 1024, bandCount = 32)
        val sampleRate = 44100
        val frequency = 1000f
        val samples = ShortArray(1024) { i ->
            (sin(2 * Math.PI * frequency * i / sampleRate) * 20000).toInt().toShort()
        }
        val result = analyzer.analyze(samples, sampleRate)
        // 1kHz 应落在中低频段，能量明显高于静默
        val peak = result.maxOrNull() ?: 0f
        assertTrue("peak=$peak", peak > 0.4f)
    }

    @Test
    fun outputIsStableAcrossCalls() {
        val analyzer = SpectrumAnalyzer()
        val samples = ShortArray(1024) { (it % 128).toShort() }
        val first = analyzer.analyze(samples, 44100).copyOf()
        val second = analyzer.analyze(samples, 44100)
        assertEquals(first.size, second.size)
        for (i in first.indices) assertEquals(first[i], second[i], 0.0001f)
    }
}
