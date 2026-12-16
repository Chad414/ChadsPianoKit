package com.chad.pianokit

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PitchTest {
    private val sampleRate = 48000
    private val frameSize = 8192
    private val detector = YinDetector(sampleRate, frameSize)

    @Test fun detectsLowNotesAndHarmonicTones() {
        for (hz in listOf(27.5, 110.0, 261.63, 442.0, 1046.5, 4186.01)) {
            val samples = ShortArray(frameSize) { index ->
                val phase = 2 * PI * hz * index / sampleRate
                (6000 * sin(phase) + 2500 * sin(phase * 2)).toInt().toShort()
            }
            assertEquals(hz, detector.frequency(samples) ?: 0.0, hz * 0.002)
        }
    }

    @Test fun rejectsSilenceAndUnpitchedNoise() {
        assertNull(detector.frequency(ShortArray(frameSize)))
        val random = Random(42)
        assertNull(detector.frequency(ShortArray(frameSize) { random.nextInt(-8000, 8000).toShort() }))
    }

    @Test fun convertsFrequencyWithReferenceAndCents() {
        assertEquals("A4", tunedNote(442.0, 442.0).name)
        assertEquals(0.0, tunedNote(442.0, 442.0).cents, 0.001)
        assertEquals(7.85, tunedNote(442.0, 440.0).cents, 0.01)
        assertEquals("C4", tunedNote(261.63, 440.0).name)
    }
}
