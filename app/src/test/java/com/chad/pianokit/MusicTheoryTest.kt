package com.chad.pianokit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicTheoryTest {
    @Test fun majorScalesHighlightAndSpellCorrectly() {
        assertEquals(listOf(0, 2, 4, 5, 7, 9, 11), pianoScale(0, ScaleType.Major).notes.keys.toList())
        val f = pianoScale(5, ScaleType.Major)
        assertEquals(listOf("F", "G", "A", "B♭", "C", "D", "E"), f.notes.values.toList())
        assertEquals("1 flat", f.signature.description)
        assertEquals("E♯", pianoScale(6, ScaleType.Major).notes[5])
    }

    @Test fun modalAndChromaticAlterationsPreserveParentSignature() {
        val dDorian = pianoScale(2, ScaleType.Dorian)
        assertEquals("C", dDorian.signature.majorName)
        assertEquals("No sharps or flats", dDorian.signature.description)
        val aHarmonic = pianoScale(9, ScaleType.HarmonicMinor)
        assertEquals("G♯", aHarmonic.notes[8])
        assertEquals(0, aHarmonic.signature.fifths)
        assertEquals("A♭", signature(-4).majorName)
        assertEquals("G♭", pianoScale(0, ScaleType.Blues).notes[6])
    }

    @Test fun buildsCMajorTriadsInScaleOrder() {
        val triads = scaleTriads(pianoScale(0, ScaleType.Major))
        assertEquals(listOf("I", "ii", "iii", "IV", "V", "vi", "vii°"), triads.map { it.numeral })
        assertEquals(
            listOf("C Major", "D Minor", "E Minor", "F Major", "G Major", "A Minor", "B Diminished"),
            triads.map { it.name },
        )
        assertEquals(
            listOf("CEG", "DFA", "EGB", "FAC", "GBD", "ACE", "BDF"),
            triads.map { it.notes.values.joinToString("") },
        )
    }

    @Test fun harmonicMinorBuildsAugmentedAndMajorTriads() {
        val triads = scaleTriads(pianoScale(9, ScaleType.HarmonicMinor))
        assertEquals("A Minor", triads.first().name)
        assertEquals(ScaleTriad("III+", "C Augmented", mapOf(0 to "C", 4 to "E", 8 to "G♯")), triads[2])
        assertEquals(ScaleTriad("V", "E Major", mapOf(4 to "E", 8 to "G♯", 11 to "B")), triads[4])
    }

    @Test fun flatKeyTriadsPreserveSpelling() {
        val triads = scaleTriads(pianoScale(10, ScaleType.Major))
        assertEquals(ScaleTriad("I", "B♭ Major", mapOf(10 to "B♭", 2 to "D", 5 to "F")), triads.first())
        assertEquals(ScaleTriad("IV", "E♭ Major", mapOf(3 to "E♭", 7 to "G", 10 to "B♭")), triads[3])
        assertEquals(listOf("A", "C", "E♭"), triads.last().notes.values.toList())
    }

    @Test fun doesNotBuildDiatonicTriadsForPentatonicOrBluesScales() {
        for (type in listOf(ScaleType.MajorPentatonic, ScaleType.MinorPentatonic, ScaleType.Blues)) {
            assertTrue(scaleTriads(pianoScale(0, type)).isEmpty())
        }
    }

    @Test fun identifiesInversionsAndOctaveDoublings() {
        assertEquals(
            listOf(ChordMatch("C Major", "C/E", "1st inversion (E in bass)")),
            identifyChords(listOf(64, 67, 72, 76)),
        )
        assertTrue("Cm7♭5/E♭" in identifyChords(listOf(63, 66, 70, 72)).map { it.symbol })
        assertTrue("C9" in identifyChords(listOf(60, 64, 67, 70, 74)).map { it.symbol })
        assertTrue(identifyChords(listOf(60, 61)).isEmpty())
    }

    @Test fun includesBothNamesForAmbiguousChords() {
        assertEquals(
            listOf(
                ChordMatch("C Major 6th", "C6", "Root position"),
                ChordMatch("A Minor 7th", "Am7/C", "1st inversion (C in bass)"),
            ),
            identifyChords(listOf(60, 64, 67, 69)),
        )
        assertEquals(listOf("Csus2", "Gsus4/C"), identifyChords(listOf(60, 62, 67)).map { it.symbol })
    }

    @Test fun ninthChordCountsInversionsInChordToneOrder() {
        val voicings = listOf(
            Triple(listOf(48, 52, 55, 59, 62), "Cmaj9", "Root position"),
            Triple(listOf(52, 55, 59, 60, 62), "Cmaj9/E", "1st inversion (E in bass)"),
            Triple(listOf(55, 59, 60, 62, 64), "Cmaj9/G", "2nd inversion (G in bass)"),
            Triple(listOf(59, 60, 62, 64, 67), "Cmaj9/B", "3rd inversion (B in bass)"),
            Triple(listOf(50, 52, 55, 59, 60), "Cmaj9/D", "4th inversion (D in bass)"),
        )
        for ((notes, symbol, position) in voicings) {
            assertTrue(ChordMatch("C Major 9th", symbol, position) in identifyChords(notes))
        }
    }
}
