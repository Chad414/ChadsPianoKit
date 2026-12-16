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

    @Test fun identifiesInversionsAndOctaveDoublings() {
        assertEquals(listOf("C/E"), identifyChords(listOf(64, 67, 72, 76)))
        assertTrue("Cm7♭5/E♭" in identifyChords(listOf(63, 66, 70, 72)))
        assertTrue("C9" in identifyChords(listOf(60, 64, 67, 70, 74)))
        assertTrue(identifyChords(listOf(60, 61)).isEmpty())
    }

    @Test fun includesBothNamesForAmbiguousChords() {
        assertEquals(listOf("C6", "Am7/C"), identifyChords(listOf(60, 64, 67, 69)))
        assertEquals(listOf("Csus2", "Gsus4/C"), identifyChords(listOf(60, 62, 67)))
    }
}
