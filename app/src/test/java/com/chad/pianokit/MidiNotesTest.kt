package com.chad.pianokit

import org.junit.Assert.assertEquals
import org.junit.Test

class MidiNotesTest {
    private val changes = mutableListOf<Pair<Set<Int>, Boolean>>()
    private val parser = MidiNotes { notes, press -> changes.add(notes to press) }

    private fun send(vararg bytes: Int) = parser.receive(bytes.map(Int::toByte).toByteArray())

    @Test fun runningStatusSurvivesPacketsAndRealtimeBytes() {
        send(0x90, 60, 0xF8)
        send(80, 64, 0xFE, 90, 67, 50, 64, 0)
        send(0x80, 60, 100, 67, 33)
        assertEquals(
            listOf(setOf(60), setOf(60, 64), setOf(60, 64, 67), setOf(60, 67), setOf(67), emptySet()),
            changes.map { it.first },
        )
        assertEquals(listOf(true, true, true, false, false, false), changes.map { it.second })
    }

    @Test fun ignoresOtherChannelMessagesAndClearsRunningStatusOnSystemMessages() {
        send(0x90, 60, 1, 0xC0, 12, 42, 0xD0, 15, 30, 0xE0, 10, 10)
        send(0x90, 64, 1, 0xF2, 5, 4, 61, 1, 0xF0, 67, 1)
        send(0xF8, 0xF7, 68, 1, 0x90, 67, 1)
        assertEquals(listOf(setOf(60), setOf(60, 64), setOf(60, 64, 67)), changes.map { it.first })
    }

    @Test fun tracksTheSameNoteIndependentlyOnDifferentChannels() {
        send(0x90, 60, 1, 0x91, 60, 1, 0x80, 60, 0, 0xB1, 123, 0)
        assertEquals(listOf(setOf(60), setOf(60), setOf(60), emptySet()), changes.map { it.first })
    }

    @Test fun practiceActivityCountsRepeatedPressesAndIgnoresNonNoteMessages() {
        val activity = mutableListOf<Pair<Int, Boolean>>()
        val notes = MidiNotes(onNote = { note, pressed -> activity.add(note to pressed) }) { _, _ -> }
        notes.receive(listOf(0x90, 60, 50, 60, 52, 60, 0, 60, 0, 64, 50, 0xB0, 123, 0, 0xF8)
            .map(Int::toByte).toByteArray())
        assertEquals(listOf(60 to true, 60 to true, 60 to false, 64 to true), activity)
    }

    @Test fun holdLatchesThroughReleaseAndReplacesOnNextPress() {
        val voicing = MidiVoicing()
        voicing.update(setOf(60, 64, 67), press = true)
        voicing.update(setOf(64), press = false)
        assertEquals(setOf(64), voicing.selection(hold = false))
        assertEquals(setOf(60, 64, 67), voicing.selection(hold = true))
        voicing.update(setOf(64, 69), press = true)
        assertEquals(setOf(64, 69), voicing.selection(hold = true))
        voicing.update(emptySet(), press = false)
        voicing.clearLatch()
        assertEquals(emptySet<Int>(), voicing.selection(hold = true))
    }

    @Test fun expandsKeyboardWithoutLosingTheActualBass() {
        val notes = setOf(28, 48, 67, 84)
        val range = chordKeyboardRange(notes)
        assertEquals(true, notes.all { it in range })
        assertEquals("C/E", identifyChords(notes).single().symbol)
        assertEquals(96..120, chordKeyboardRange(setOf(100, 108, 115)))
        assertEquals(108..127, chordKeyboardRange(setOf(127)))
        assertEquals(48..72, chordKeyboardRange(emptySet()))
    }
}
