package com.chad.pianokit

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test fun detectsAQuietNoisyHarmonicTone() {
        val random = Random(71)
        val samples = ShortArray(frameSize) { index ->
            val phase = 2 * PI * 196.0 * index / sampleRate
            (650 * sin(phase) + 260 * sin(2 * phase) + random.nextInt(-200, 201)).toInt().toShort()
        }
        assertEquals(196.0, detector.frequency(samples) ?: 0.0, 0.5)
    }

    @Test fun smoothsJitterAndRejectsAnIsolatedOctaveJump() {
        val stabilizer = PitchStabilizer()
        repeat(5) { stabilizer.update(440.0, 440.0) }
        val deviations = listOf(-8.0, 9.0, -7.0, 1200.0, 5.0, -6.0, 8.0)
        val readings = deviations.map { stabilizer.update(atCents(it), 440.0)!! }
        assertTrue(readings.all { it.note.name == "A4" && abs(it.note.cents) < 5 })
        val sustained = List(5) { stabilizer.update(880.0, 440.0)!!.note.name }
        assertEquals("A4", sustained.first())
        assertEquals("A5", sustained.last())
    }

    @Test fun holdsNoteAcrossTheBoundaryButFollowsSustainedChanges() {
        val stabilizer = PitchStabilizer()
        repeat(5) { stabilizer.update(atCents(47.0), 440.0) }
        for (deviation in listOf(51.0, 48.0, 53.0, 47.0, 52.0, 54.0, 49.0)) {
            assertEquals("A4", stabilizer.update(atCents(deviation), 440.0)?.note?.name)
        }
        repeat(10) { stabilizer.update(atCents(72.0), 440.0) }
        assertEquals("B♭4", stabilizer.update(atCents(72.0), 440.0)?.note?.name)
    }

    @Test fun fadesThroughBriefSilenceAndResetsAfterSustainedSilence() {
        val stabilizer = PitchStabilizer()
        repeat(3) { stabilizer.update(440.0, 440.0) }
        assertEquals(false, stabilizer.update(null, 440.0)?.fading)
        assertEquals(true, stabilizer.update(null, 440.0)?.fading)
        assertEquals(false, stabilizer.update(440.0, 440.0)?.fading)
        repeat(4) { assertNotNull(stabilizer.update(null, 440.0)) }
        assertNull(stabilizer.update(null, 440.0))
        assertNull(stabilizer.update(220.0, 440.0))
        assertNull(stabilizer.update(220.0, 440.0))
        assertEquals("A3", stabilizer.update(220.0, 440.0)?.note?.name)
    }

    @Test fun recalibratesWithoutDiscardingTheSmoothedFrequency() {
        val stabilizer = PitchStabilizer()
        repeat(3) { stabilizer.update(442.0, 440.0) }
        val reading = stabilizer.update(442.0, 442.0)!!
        assertEquals(442.0, reading.frequency, 0.001)
        assertEquals(0.0, reading.note.cents, 0.001)
    }

    private fun atCents(cents: Double) = 440.0 * 2.0.pow(cents / 1200)
}
