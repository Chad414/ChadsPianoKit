package com.chad.pianokit

internal val chromaticNames = listOf("C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B")
private val naturalPitches = listOf(0, 2, 4, 5, 7, 9, 11)
private const val letters = "CDEFGAB"
internal fun pitchClass(note: Int) = Math.floorMod(note, 12)
internal fun octave(note: Int) = Math.floorDiv(note, 12) - 1

internal enum class ScaleType(
    val label: String,
    val parentDegree: Int,
    val parentInterval: Int,
    val degrees: List<Int>,
    val intervals: List<Int>,
) {
    Major("Major · Ionian", 0, 0, (0..6).toList(), listOf(0, 2, 4, 5, 7, 9, 11)),
    Minor("Natural minor · Aeolian", 5, 9, (0..6).toList(), listOf(0, 2, 3, 5, 7, 8, 10)),
    HarmonicMinor("Harmonic minor", 5, 9, (0..6).toList(), listOf(0, 2, 3, 5, 7, 8, 11)),
    MelodicMinor("Melodic minor (ascending)", 5, 9, (0..6).toList(), listOf(0, 2, 3, 5, 7, 9, 11)),
    MajorPentatonic("Major pentatonic", 0, 0, listOf(0, 1, 2, 4, 5), listOf(0, 2, 4, 7, 9)),
    MinorPentatonic("Minor pentatonic", 5, 9, listOf(0, 2, 3, 4, 6), listOf(0, 3, 5, 7, 10)),
    Blues("Minor blues", 5, 9, listOf(0, 2, 3, 4, 4, 6), listOf(0, 3, 5, 6, 7, 10)),
    Dorian("Dorian", 1, 2, (0..6).toList(), listOf(0, 2, 3, 5, 7, 9, 10)),
    Phrygian("Phrygian", 2, 4, (0..6).toList(), listOf(0, 1, 3, 5, 7, 8, 10)),
    Lydian("Lydian", 3, 5, (0..6).toList(), listOf(0, 2, 4, 6, 7, 9, 11)),
    Mixolydian("Mixolydian", 4, 7, (0..6).toList(), listOf(0, 2, 4, 5, 7, 9, 10)),
    Locrian("Locrian", 6, 11, (0..6).toList(), listOf(0, 1, 3, 5, 6, 8, 10)),
}

internal data class KeySignature(val fifths: Int, val majorName: String, val minorName: String) {
    val description: String get() = when (fifths) {
        0 -> "No sharps or flats"
        1 -> "1 sharp"
        -1 -> "1 flat"
        in 2..7 -> "$fifths sharps"
        else -> "${-fifths} flats"
    }

    val accidentals: String get() = when {
        fifths > 0 -> "FCGDAEB".take(fifths).map { "$it♯" }.joinToString("  ")
        fifths < 0 -> "BEADGCF".take(-fifths).map { "$it♭" }.joinToString("  ")
        else -> ""
    }
}

private fun spell(pitch: Int, letter: Int): String {
    val index = Math.floorMod(letter, 7)
    val accidental = pitchClass(pitch - naturalPitches[index] + 6) - 6
    return letters[index].toString() + when {
        accidental > 0 -> "♯".repeat(accidental)
        else -> "♭".repeat(-accidental)
    }
}

internal fun signature(fifths: Int): KeySignature {
    val majorPitch = pitchClass(fifths * 7)
    val majorLetter = Math.floorMod(fifths * 4, 7)
    return KeySignature(fifths, spell(majorPitch, majorLetter), spell(majorPitch + 9, majorLetter + 5))
}

internal data class PianoScale(val notes: Map<Int, String>, val signature: KeySignature)

internal fun pianoScale(root: Int, type: ScaleType): PianoScale {
    val parentPitch = pitchClass(root - type.parentInterval)
    val fifths = (-7..7).filter { pitchClass(it * 7) == parentPitch }
        .minWith(compareBy<Int> { kotlin.math.abs(it) }.thenByDescending {
            signature(it).majorName.first() == chromaticNames[parentPitch].first()
        })
    val rootLetter = fifths * 4 + type.parentDegree
    val notes = type.intervals.zip(type.degrees).associate { (interval, degree) ->
        val pitch = pitchClass(root + interval)
        pitch to spell(pitch, rootLetter + degree)
    }
    return PianoScale(notes, signature(fifths))
}

private data class ChordPattern(val suffix: String, val intervals: Set<Int>)
private fun pattern(suffix: String, vararg intervals: Int) = ChordPattern(suffix, setOf(0, *intervals.toTypedArray()))
private val chordPatterns = listOf(
    pattern("", 4, 7), pattern("m", 3, 7), pattern("dim", 3, 6), pattern("aug", 4, 8),
    pattern("sus2", 2, 7), pattern("sus4", 5, 7),
    pattern("6", 4, 7, 9), pattern("m6", 3, 7, 9),
    pattern("7", 4, 7, 10), pattern("maj7", 4, 7, 11), pattern("m7", 3, 7, 10),
    pattern("m(maj7)", 3, 7, 11), pattern("dim7", 3, 6, 9), pattern("m7♭5", 3, 6, 10),
    pattern("7sus4", 5, 7, 10), pattern("7♯5", 4, 8, 10),
    pattern("add9", 2, 4, 7), pattern("m(add9)", 2, 3, 7),
    pattern("9", 2, 4, 7, 10), pattern("maj9", 2, 4, 7, 11), pattern("m9", 2, 3, 7, 10),
    pattern("6/9", 2, 4, 7, 9),
)

internal fun identifyChords(midiNotes: Collection<Int>): List<String> {
    val bass = pitchClass(midiNotes.minOrNull() ?: return emptyList())
    val pitches = midiNotes.map(::pitchClass).toSet()
    return pitches.sortedWith(compareByDescending<Int> { it == bass }.thenBy { it }).flatMap { root ->
        val intervals = pitches.map { pitchClass(it - root) }.toSet()
        chordPatterns.filter { it.intervals == intervals }.map { pattern ->
            val rootName = chromaticNames[root]
            val bassScale = pianoScale(root, if (3 in intervals) ScaleType.Minor else ScaleType.Major)
            val bassName = bassScale.notes[bass] ?: chromaticNames[bass]
            rootName + pattern.suffix + if (bass == root) "" else "/$bassName"
        }
    }
}
