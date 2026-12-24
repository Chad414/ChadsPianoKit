package com.chad.pianokit

import org.junit.Assert.*
import org.junit.Test

class SongTransportTest {
    private val song = PianoSong("Test", listOf(
        SongNote(60, 0.0, .5, 80, 0),
        SongNote(64, 0.0, .5, 80, 0),
        SongNote(48, 0.0, .9, 60, 1),
        SongNote(60, 1.0, 1.5, 80, 0),
    ), mapOf(0 to "Right", 1 to "Left"), 1.5)

    @Test fun waitsForHeldChordAndLetsOtherTracksSound() {
        val transport = SongTransport(song)
        transport.configure(PlayMode.Along, setOf(0))
        transport.toggle()
        assertEquals(setOf(60, 64), transport.expected)
        assertEquals(listOf(48), transport.sounding().map { it.pitch })
        transport.advance(1.0, 1.0)
        assertEquals(0.0, transport.time, 0.0)
        transport.press(61, setOf(61))
        transport.press(60, setOf(60))
        transport.press(64, setOf(64))
        assertEquals(0, transport.correct)
        transport.press(60, setOf(60, 64))
        assertEquals(2, transport.correct)
        assertEquals(1, transport.wrong)
        transport.advance(1.2, 1.0)
        assertEquals(1.0, transport.time, 0.0)
        transport.press(60, emptySet(), touch = true)
        transport.advance(1.0, 1.0)
        assertTrue(transport.finished)
        assertEquals(75, transport.accuracy)
        assertTrue(transport.elapsed >= 3.0)
    }

    @Test fun listeningCanChangeSpeedAndSeekWithoutGating() {
        val transport = SongTransport(song)
        transport.toggle()
        transport.advance(.25, 2.0)
        assertEquals(.5, transport.time, 0.0)
        assertEquals(listOf(48), transport.sounding().map { it.pitch })
        transport.seek(.1)
        assertEquals(listOf(60, 64, 48), transport.sounding().map { it.pitch })
        transport.pause()
        assertTrue(transport.sounding().isEmpty())
        transport.restart()
        assertEquals(0.0, transport.time, 0.0)
    }

    @Test fun pressFeedbackDistinguishesWrongNotesFromExpectedAndIgnored() {
        val transport = SongTransport(song)
        transport.toggle()
        assertEquals(SongPress.Ignored, transport.press(61, setOf(61)))
        transport.configure(PlayMode.Along, setOf(0))
        transport.toggle()
        assertEquals(SongPress.Wrong, transport.press(61, setOf(61)))
        assertEquals(SongPress.Wrong, transport.press(62, emptySet(), touch = true))
        assertEquals(SongPress.Expected, transport.press(60, setOf(60)))
        assertEquals(SongPress.Expected, transport.press(64, emptySet(), touch = true))
        assertEquals(2, transport.wrong)
    }

    @Test fun switchingSpeedDuringASustainedNoteDoesNotRetriggerIt() {
        val transport = SongTransport(song)
        transport.toggle()
        transport.advance(.1, 1.0)
        val sounding = transport.sounding()
        val revision = transport.revision
        transport.advance(.2, .25)
        assertEquals(.15, transport.time, .00001)
        transport.advance(.1, 2.0)
        assertEquals(.35, transport.time, .00001)
        assertEquals(revision, transport.revision)
        val stillSounding = transport.sounding()
        assertEquals(sounding.size, stillSounding.size)
        sounding.zip(stillSounding).forEach { (before, after) -> assertSame(before, after) }
    }

    @Test fun adjacentSamePitchNotesHaveSeparatePlaybackAttacks() {
        val first = SongNote(60, 0.0, .5, 80, 0)
        val second = SongNote(60, .5, 1.0, 80, 0)
        val transport = SongTransport(PianoSong("Repeat", listOf(first, second), mapOf(0 to "Piano"), 1.0))
        transport.toggle()
        val revision = transport.revision
        assertSame(first, transport.sounding().single())
        transport.advance(.5, 1.0)
        assertTrue(transport.revision > revision)
        assertSame(second, transport.sounding().single())
    }
}
