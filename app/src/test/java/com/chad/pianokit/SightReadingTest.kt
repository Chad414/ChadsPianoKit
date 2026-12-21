package com.chad.pianokit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SightReadingTest {
    @Test fun mapsStaffPositionsAndLedgerLinesInBothClefs() {
        assertEquals(-2, WrittenNote(28, ReadingClef.Treble).position)
        assertEquals(10, WrittenNote(28, ReadingClef.Bass).position)
        assertEquals(listOf(-2), WrittenNote(28, ReadingClef.Treble).ledgers)
        assertEquals(listOf(10), WrittenNote(28, ReadingClef.Bass).ledgers)
        assertEquals(listOf(10, 12, 14), WrittenNote(44, ReadingClef.Treble).ledgers)
        assertEquals(emptyList<Int>(), WrittenNote(29, ReadingClef.Treble).ledgers)
    }

    @Test fun appliesKeySignaturesUnlessExplicitlyOverriddenAndRetainsSpelling() {
        val f = WrittenNote(31, ReadingClef.Treble)
        assertEquals("F♯4", f.name(1))
        assertEquals(66, f.midi(1))
        assertEquals(65, f.copy(accidental = ReadingAccidental.Natural).midi(1))
        assertEquals("F♮4", f.copy(accidental = ReadingAccidental.Natural).name(1))
        val b = WrittenNote(27, ReadingClef.Bass)
        assertEquals("B♭3", b.name(-4))
        assertEquals(58, b.midi(-4))
        assertEquals(listOf('B', 'E', 'A', 'D'), readingSignature(-4).map { it.first })
    }

    @Test fun exactPitchAndNoteNameHaveDifferentOctaveRules() {
        val card = ReadingCard(listOf(WrittenNote(28, ReadingClef.Treble, ReadingAccidental.Sharp)))
        assertEquals(ReadingGrade.Incorrect, gradePitches(card, setOf(73)))
        assertEquals(ReadingGrade.Correct, gradePitches(card, setOf(61)))
        assertEquals(ReadingGrade.Correct, gradeName(card, namedPitch('D', ReadingAccidental.Flat)))
        assertEquals(ReadingGrade.Incorrect, gradeName(card, namedPitch('C', ReadingAccidental.Natural)))
    }

    @Test fun gradesIntervalsAndInvertedTriadsInAnyOrder() {
        val interval = ReadingCard(listOf(WrittenNote(31, ReadingClef.Treble), WrittenNote(34, ReadingClef.Treble)))
        assertEquals("Augmented 4th", interval.interval)
        val triad = ReadingCard(listOf(30, 32, 35).map { WrittenNote(it, ReadingClef.Treble) })
        assertEquals(ReadingGrade.Waiting, gradePitches(triad, setOf(72, 64)))
        assertEquals(ReadingGrade.Correct, gradePitches(triad, setOf(67, 72, 64)))
        assertEquals(ReadingGrade.Incorrect, gradePitches(triad, setOf(60, 64, 67)))
    }

    @Test fun everyLevelIsSeedableAndGeneratesAnswersWithinItsRules() {
        val first = ReadingGenerator(Random(531))
        val second = ReadingGenerator(Random(531))
        ReadingLevel.entries.forEach { level ->
            repeat(100) {
                val card = first.next(level)
                assertEquals(card, second.next(level))
                assertTrue(card.notes.all { it.ledgers.size <= 3 })
                assertTrue(card.pitches.all { it in 42..90 })
                if (level == ReadingLevel.Intervals) assertTrue(card.interval in readingIntervals)
                if (level == ReadingLevel.Triads) assertEquals(3, card.pitches.size)
            }
        }
    }

    @Test fun adaptiveSelectionFavorsPreviouslyMissedPitches() {
        val cards = listOf(28, 29).map { ReadingCard(listOf(WrittenNote(it, ReadingClef.Treble))) }
        val random = Random(41)
        val selected = List(250) { chooseAdaptive(cards, mapOf(62 to 8), random) }
        assertTrue(selected.count { it == cards[1] } > 190)
    }
}
