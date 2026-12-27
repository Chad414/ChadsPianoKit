package com.chad.pianokit

import org.junit.Assert.assertEquals
import org.junit.Test

class MidiNoteOutputTest {
    @Test fun boostRaisesVelocityAndClampsAtMidiMaximum() {
        val output = MidiNoteOutput()
        val notes = listOf(SongNote(60, 0.0, 1.0, 50, 0), SongNote(64, 0.0, 1.0, 87, 1))
        val messages = mutableListOf<Pair<Int, Int>>()
        output.update(notes, volume = 200) { key, velocity -> messages.add(key to velocity) }
        assertEquals(listOf(60 to 100, 64 to 127), messages)
    }

    @Test fun volumeScalesNoteOnsWithoutChangingNoteOffsOrRetriggeringHeldNotes() {
        val output = MidiNoteOutput()
        val notes = listOf(SongNote(60, 0.0, 1.0, 127, 0), SongNote(64, 0.0, 1.0, 1, 1))
        val messages = mutableListOf<Pair<Int, Int>>()
        val send: (Int, Int) -> Unit = { key, velocity -> messages.add(key to velocity) }
        output.update(notes, volume = 50, send = send)
        assertEquals(listOf(60 to 64, 64 to 1), messages)
        messages.clear()
        output.update(notes, volume = 10, send = send)
        assertEquals(emptyList<Pair<Int, Int>>(), messages)
        output.update(emptyList(), volume = 10, send = send)
        assertEquals(listOf(60 to 0, 64 to 0), messages)
        messages.clear()
        output.update(notes, volume = 10, send = send)
        assertEquals(listOf(60 to 13, 64 to 1), messages)
    }

    @Test fun cutSendsAllNoteOffsBeforeRestartingEvenAnIdenticalSustainedNote() {
        val output = MidiNoteOutput()
        val bass = SongNote(48, 0.0, 2.0, 75, 1, 1)
        val treble = SongNote(60, 0.0, 2.0, 80, 0)
        val next = SongNote(55, 1.0, 2.0, 90, 0)
        val messages = mutableListOf<Pair<Int, Int>>()
        val send: (Int, Int) -> Unit = { key, velocity -> messages.add(key to velocity) }
        output.update(listOf(treble, bass), send = send)
        assertEquals(listOf(60 to 80, 176 to 75), messages)
        messages.clear()
        output.update(listOf(treble, bass), send = send)
        assertEquals(emptyList<Pair<Int, Int>>(), messages)
        output.update(listOf(next, bass), cut = true, send = send)
        assertEquals(listOf(60 to 0, 176 to 0, 55 to 90, 176 to 75), messages)
        messages.clear()
        output.update(emptyList(), send = send)
        assertEquals(listOf(55 to 0, 176 to 0), messages)
    }
}
