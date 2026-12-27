package com.chad.pianokit

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class SamplePianoTest {
    @Test fun liveVolumeRampsToSilenceWithoutRestartingNotes() {
        val piano = SamplePiano({ _, _ -> ShortArray(48000) { 10000 } })
        val pcm = ShortArray(480)
        val mix = FloatArray(pcm.size)
        piano.preview(69)
        piano.render(pcm, mix)
        val loud = pcm.last().toInt()
        piano.render(pcm, mix, 0)
        assertTrue(loud > 0 && pcm.first().toInt() in 1..loud)
        assertEquals(0, pcm.last().toInt())
        piano.render(pcm, mix, 50)
        assertEquals(loud / 2.0, pcm.last().toDouble(), 1.0)
    }
    @Test fun picksNearestRecordedRootAndTransposesInEqualTemperament() {
        assertEquals(listOf(21, 21, 24, 24, 24, 27, 108, 108), listOf(0, 22, 23, 24, 25, 26, 107, 127).map(::pianoRoot))
        assertEquals(1.0, pianoStep(69, 69), 0.0)
        assertEquals(2.0, pianoStep(81, 69), 0.00001)
        assertEquals(pianoStep(70, 69) * pianoStep(68, 69), 1.0, 0.00001)
    }

    @Test fun stealingAReleasedVoiceCrossfadesAndDoesNotRestartExistingNotes() {
        val loaded = mutableListOf<Pair<Int, Int>>()
        val piano = SamplePiano({ root, layer ->
            loaded.add(root to layer)
            ShortArray(48_000) { if (root == 69) 16_000 else -16_000 }
        }, polyphony = 2)
        val a = SongNote(69, 0.0, .5, 70, 0)
        val c = SongNote(72, 0.0, .1, 80, 1)
        val dSharp = SongNote(75, .1, .5, 85, 1)
        val pcm = ShortArray(480)
        val mix = FloatArray(pcm.size)
        piano.setNotes(listOf(a, c))
        piano.render(pcm, mix)
        val before = pcm.last().toInt()
        piano.setNotes(listOf(a, dSharp))
        piano.render(pcm, mix)
        assertTrue(abs(pcm.first() - before) <= 1)
        assertEquals(listOf(69 to 5, 72 to 10, 75 to 10), loaded)
        piano.setNotes(listOf(a, dSharp))
        assertEquals(3, loaded.size)
    }

    @Test fun noteOffFadesToSilenceAndAHeldSampleDoesNotRetriggerAfterItEnds() {
        var attacks = 0
        val piano = SamplePiano({ _, _ -> attacks++; ShortArray(24_000) { 16_000 } })
        val note = SongNote(69, 0.0, 1.0, 80, 0)
        val pcm = ShortArray(480)
        val mix = FloatArray(pcm.size)
        piano.setNotes(listOf(note))
        piano.render(pcm, mix)
        val active = pcm.last().toInt()
        piano.setNotes(emptyList())
        piano.render(pcm, mix)
        assertEquals(active, pcm.first().toInt())
        assertTrue(pcm.last() < active)
        repeat(25) { piano.render(pcm, mix) }
        assertTrue(pcm.all { it.toInt() == 0 })
        piano.setNotes(listOf(note))
        repeat(55) { piano.render(pcm, mix) }
        piano.setNotes(listOf(note))
        assertEquals(2, attacks)
    }
}
