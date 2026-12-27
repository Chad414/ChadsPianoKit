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

internal data class ScaleTriad(val numeral: String, val name: String, val notes: Map<Int, String>) {
    val root: Int get() = notes.keys.first()
}

private enum class TriadQuality(val label: String, val third: Int, val fifth: Int) {
    Major("Major", 4, 7),
    Minor("Minor", 3, 7),
    Diminished("Diminished", 3, 6),
    Augmented("Augmented", 4, 8),
}

private val romanDegrees = listOf("I", "II", "III", "IV", "V", "VI", "VII")

internal fun scaleTriads(scale: PianoScale): List<ScaleTriad> {
    val degrees = scale.notes.entries.toList()
    if (degrees.size != romanDegrees.size) return emptyList()
    return degrees.mapIndexed { index, root ->
        val third = degrees[(index + 2) % degrees.size]
        val fifth = degrees[(index + 4) % degrees.size]
        val thirdInterval = pitchClass(third.key - root.key)
        val fifthInterval = pitchClass(fifth.key - root.key)
        val quality = TriadQuality.entries.first { it.third == thirdInterval && it.fifth == fifthInterval }
        val degree = romanDegrees[index]
        val numeral = when (quality) {
            TriadQuality.Major -> degree
            TriadQuality.Minor -> degree.lowercase()
            TriadQuality.Diminished -> degree.lowercase() + "°"
            TriadQuality.Augmented -> "$degree+"
        }
        ScaleTriad(numeral, "${root.value} ${quality.label}", mapOf(root.toPair(), third.toPair(), fifth.toPair()))
    }
}

internal data class ChordMatch(val name: String, val symbol: String, val position: String)

private class ChordPattern(val suffix: String, val quality: String, vararg intervals: Int) {
    val tones = listOf(0) + intervals.map(::pitchClass)
    val pitchClasses = tones.toSet()
}

private val chordPatterns = listOf(
    ChordPattern("", "Major", 4, 7),
    ChordPattern("m", "Minor", 3, 7),
    ChordPattern("dim", "Diminished", 3, 6),
    ChordPattern("aug", "Augmented", 4, 8),
    ChordPattern("sus2", "Suspended 2nd", 2, 7),
    ChordPattern("sus4", "Suspended 4th", 5, 7),
    ChordPattern("6", "Major 6th", 4, 7, 9),
    ChordPattern("m6", "Minor 6th", 3, 7, 9),
    ChordPattern("7", "Dominant 7th", 4, 7, 10),
    ChordPattern("maj7", "Major 7th", 4, 7, 11),
    ChordPattern("m7", "Minor 7th", 3, 7, 10),
    ChordPattern("m(maj7)", "Minor Major 7th", 3, 7, 11),
    ChordPattern("dim7", "Diminished 7th", 3, 6, 9),
    ChordPattern("m7♭5", "Half-Diminished 7th", 3, 6, 10),
    ChordPattern("7sus4", "Dominant 7th Suspended 4th", 5, 7, 10),
    ChordPattern("7♯5", "Dominant 7th Sharp 5th", 4, 8, 10),
    ChordPattern("add9", "Major Add 9th", 4, 7, 14),
    ChordPattern("m(add9)", "Minor Add 9th", 3, 7, 14),
    ChordPattern("9", "Dominant 9th", 4, 7, 10, 14),
    ChordPattern("maj9", "Major 9th", 4, 7, 11, 14),
    ChordPattern("m9", "Minor 9th", 3, 7, 10, 14),
    ChordPattern("6/9", "Major 6th Add 9th", 4, 7, 9, 14),
)

private val inversionOrdinals = listOf("1st", "2nd", "3rd", "4th")

internal fun identifyChords(midiNotes: Collection<Int>, spelling: NoteSpelling = NoteSpelling.Mixed): List<ChordMatch> {
    val bass = pitchClass(midiNotes.minOrNull() ?: return emptyList())
    val pitches = midiNotes.map(::pitchClass).toSet()
    return pitches.sortedWith(compareByDescending<Int> { it == bass }.thenBy { it }).flatMap { root ->
        val intervals = pitches.map { pitchClass(it - root) }.toSet()
        chordPatterns.filter { it.pitchClasses == intervals }.map { pattern ->
            val rootName = pitchName(root, spelling)
            val bassScale = pianoScale(root, if (3 in intervals) ScaleType.Minor else ScaleType.Major)
            val bassName = if (spelling == NoteSpelling.Mixed) bassScale.notes[bass] ?: chromaticNames[bass] else pitchName(bass, spelling)
            val inversion = pattern.tones.indexOf(pitchClass(bass - root))
            val symbol = rootName + pattern.suffix + if (inversion == 0) "" else "/$bassName"
            val position = if (inversion == 0) "Root position"
                else "${inversionOrdinals[inversion - 1]} inversion ($bassName in bass)"
            ChordMatch("$rootName ${pattern.quality}", symbol, position)
        }
    }
}
