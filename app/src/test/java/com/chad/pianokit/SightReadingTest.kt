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

    @Test fun grandStaffGapCentersMiddleCLedgerLineFromEitherClef() {
        val trebleBottom = readingStaffOffset(ReadingClef.Treble, 0, grand = true)
        val bassTop = readingStaffOffset(ReadingClef.Bass, 8, grand = true)
        assertEquals(8, bassTop - trebleBottom)
        ReadingClef.entries.forEach { clef ->
            val middleC = WrittenNote(28, clef)
            val ledger = readingStaffOffset(clef, middleC.ledgers.single(), grand = true)
            assertEquals((trebleBottom + bassTop) / 2, ledger)
            assertEquals(ledger, readingStaffOffset(clef, middleC.position, grand = true))
        }
    }

    @Test fun ledgerLinesCountThroughTheLastLineAtOrBeforeTheNote() {
        val treble = ReadingClef.Treble
        val bass = ReadingClef.Bass
        val trebleB3 = WrittenNote(27, treble)
        val bassD4 = WrittenNote(29, bass)
        assertEquals(listOf(-2), trebleB3.ledgers)
        assertEquals(listOf(10), bassD4.ledgers)
        assertEquals(listOf(4), trebleB3.ledgers.map { readingStaffOffset(treble, it, grand = true) })
        assertEquals(listOf(4), bassD4.ledgers.map { readingStaffOffset(bass, it, grand = true) })
        assertEquals(emptyList<Int>(), WrittenNote(27, bass).ledgers)
        assertEquals(emptyList<Int>(), WrittenNote(29, treble).ledgers)

        assertEquals(listOf(-2, -4), WrittenNote(25, treble).ledgers)
        assertEquals(listOf(-2, -4, -6), WrittenNote(23, treble).ledgers)
        assertEquals(listOf(10, 12), WrittenNote(43, treble).ledgers)
        assertEquals(listOf(10, 12, 14), WrittenNote(44, treble).ledgers)
    }

    @Test fun keySignatureAccidentalsUseConventionalPositionsInBothClefs() {
        assertEquals("Bass E♭ is in the third space", 5, readingSignaturePositions(ReadingClef.Bass, -4)[1])
        for (clef in ReadingClef.entries) {
            for (fifths in -4..4) {
                val octaves = when {
                    clef == ReadingClef.Treble && fifths > 0 -> listOf(5, 5, 5, 5)
                    clef == ReadingClef.Treble -> listOf(4, 5, 4, 5)
                    fifths > 0 -> listOf(3, 3, 3, 3)
                    else -> listOf(2, 3, 2, 3)
                }
                val signature = readingSignature(fifths)
                val positions = readingSignaturePositions(clef, fifths)
                assertEquals(signature.size, positions.size)
                signature.forEachIndexed { index, (letter, accidental) ->
                    val note = WrittenNote(clef.bottom + positions[index], clef, accidental)
                    assertEquals("$clef, $fifths fifths", "$letter${accidental.symbol}${octaves[index]}", note.name(0))
                }
            }
        }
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
