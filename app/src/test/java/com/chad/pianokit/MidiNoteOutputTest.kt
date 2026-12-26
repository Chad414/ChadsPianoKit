package com.chad.pianokit

import org.junit.Assert.assertEquals
import org.junit.Test

class MidiNoteOutputTest {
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
