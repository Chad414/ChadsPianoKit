package com.chad.pianokit

import kotlin.random.Random

internal enum class ReadingClef(val bottom: Int) { Treble(30), Bass(18) }
internal enum class ReadingAccidental(val shift: Int, val symbol: String) {
    Flat(-1, "♭"), Natural(0, "♮"), Sharp(1, "♯")
}

private const val letters = "CDEFGAB"
private val naturalSemitones = listOf(0, 2, 4, 5, 7, 9, 11)
private const val sharps = "FCGDAEB"
private const val flats = "BEADGCF"

internal fun readingSignature(fifths: Int): List<Pair<Char, ReadingAccidental>> =
    if (fifths >= 0) sharps.take(fifths).map { it to ReadingAccidental.Sharp }
    else flats.take(-fifths).map { it to ReadingAccidental.Flat }

internal fun readingSignaturePositions(clef: ReadingClef, fifths: Int): List<Int> = when {
    clef == ReadingClef.Treble && fifths > 0 -> listOf(8, 5, 9, 6)
    clef == ReadingClef.Treble -> listOf(4, 7, 3, 6)
    fifths > 0 -> listOf(6, 3, 7, 4)
    else -> listOf(2, 5, 1, 4)
}.take(kotlin.math.abs(fifths))

internal fun readingStaffOffset(clef: ReadingClef, position: Int, grand: Boolean): Int {
    if (!grand) return -position
    val offset = ReadingClef.Treble.bottom - clef.bottom - position
    // Stretch the four staff steps between the staves without changing either staff.
    return offset + offset.coerceIn(0, 4)
}

internal data class WrittenNote(
    val degree: Int,
    val clef: ReadingClef,
    val accidental: ReadingAccidental? = null,
) {
    val letter: Char get() = letters[degree % 7]
    val position: Int get() = degree - clef.bottom
    val ledgers: List<Int> get() = when {
        position <= -2 -> (-2 downTo position step 2).toList()
        position >= 10 -> (10..position step 2).toList()
        else -> emptyList()
    }

    private fun alteration(fifths: Int) = accidental ?: readingSignature(fifths).firstOrNull { it.first == letter }?.second
    fun midi(fifths: Int) = (degree / 7 + 1) * 12 + naturalSemitones[degree % 7] + (alteration(fifths)?.shift ?: 0)
    fun name(fifths: Int) = "$letter${alteration(fifths)?.symbol.orEmpty()}${degree / 7}"
}

internal enum class ReadingLevel(val title: String, val description: String, val hint: String) {
    TrebleStart("1 · Treble basics", "Middle C to G above it.", "Middle C sits on a short ledger line below the treble staff. Count upward: D in the space below, E on the bottom line, F in the space, then G."),
    BassStart("2 · Bass basics", "F below middle C up to middle C.", "Start at F on the fourth bass line (between the clef’s dots). Count up through G, A and B to middle C on its own ledger line."),
    TrebleStaff("3 · Treble staff", "Every line and space, E4–F5.", "Treble lines from bottom to top: Every Good Boy Does Fine. Spaces spell FACE."),
    BassStaff("4 · Bass staff", "Every line and space, G2–A3.", "Bass lines from bottom to top: Good Boys Do Fine Always. Spaces: All Cows Eat Grass."),
    GrandStaff("5 · Grand staff", "Switch between both clefs, C3–C5.", "Identify which staff the note is on first. Middle C can be written one ledger line below treble or one above bass."),
    Ledgers("6 · Ledger lines", "Read up to three extra lines.", "Extend the staff one line and one space at a time. A short ledger line counts just like a line in the staff."),
    Accidentals("7 · Accidentals", "Read sharps, flats, and naturals.", "A sharp raises a note one semitone; a flat lowers it. A natural cancels a sharp or flat, including one from the key signature."),
    Signatures("8 · Key signatures", "Read keys with up to four sharps or flats.", "The symbols beside a clef affect every octave of those letters. Sharps are added F C G D and flats B E A D."),
    Intervals("9 · Intervals", "Read two notes, from seconds to octaves.", "Count letters including both endpoints for the interval number, then count semitones for its quality. Or play both pitches in either order."),
    Triads("10 · Triads", "Play three-note chords and inversions.", "Read each note and apply the key signature. In an inversion, a chord tone other than the root is in the bass. Play all three pitches in any order."),
    Adaptive("Mixed / adaptive", "Revisit pitches you miss most often.", "Switch between clefs and note types. Notes you miss get more practice; count from a line or space you already know."),
}

internal data class ReadingCard(val notes: List<WrittenNote>, val fifths: Int = 0, val grand: Boolean = false) {
    val pitches: Set<Int> get() = notes.mapTo(linkedSetOf()) { it.midi(fifths) }
    val answer: String get() = notes.joinToString(" · ") { it.name(fifths) }
    val interval: String? get() {
        if (notes.size != 2) return null
        val (low, high) = notes.sortedBy { it.degree }
        val steps = high.degree - low.degree
        val semitones = high.midi(fifths) - low.midi(fifths)
        val base = naturalSemitones[steps % 7] + 12 * (steps / 7)
        val perfect = steps in setOf(0, 3, 4, 7)
        val quality = when (semitones - base) {
            0 -> if (perfect) "Perfect" else "Major"
            -1 -> if (perfect) "Diminished" else "Minor"
            -2 -> "Diminished"
            else -> "Augmented"
        }
        return "$quality ${listOf("unison", "2nd", "3rd", "4th", "5th", "6th", "7th", "octave")[steps]}"
    }
}

internal val readingIntervals = listOf(
    "Minor 2nd", "Major 2nd", "Minor 3rd", "Major 3rd", "Perfect 4th", "Augmented 4th",
    "Diminished 5th", "Perfect 5th", "Minor 6th", "Major 6th", "Minor 7th", "Major 7th", "Perfect octave",
)

internal enum class ReadingGrade { Waiting, Correct, Incorrect }

internal fun gradePitches(card: ReadingCard, played: Set<Int>): ReadingGrade = when {
    !card.pitches.containsAll(played) -> ReadingGrade.Incorrect
    played == card.pitches -> ReadingGrade.Correct
    else -> ReadingGrade.Waiting
}

internal fun gradeName(card: ReadingCard, pitch: Int): ReadingGrade =
    if (card.notes.size == 1 && pitchClass(card.pitches.single()) == pitchClass(pitch)) ReadingGrade.Correct else ReadingGrade.Incorrect

internal fun namedPitch(letter: Char, accidental: ReadingAccidental) =
    naturalSemitones[letters.indexOf(letter)] + accidental.shift

internal fun chooseAdaptive(cards: List<ReadingCard>, misses: Map<Int, Int>, random: Random): ReadingCard {
    val weights = cards.map { 1 + (misses[it.pitches.single()] ?: 0).coerceIn(0, 12) }
    var roll = random.nextInt(weights.sum())
    return cards.firstIndexed { index ->
        roll -= weights[index]
        roll < 0
    }
}

private inline fun <T> List<T>.firstIndexed(predicate: (Int) -> Boolean): T =
    this[indices.first(predicate)]

internal class ReadingGenerator(private val random: Random = Random.Default) {
    private fun single(degree: Int, clef: ReadingClef, fifths: Int = 0, grand: Boolean = false, accidental: ReadingAccidental? = null) =
        ReadingCard(listOf(WrittenNote(degree, clef, accidental)), fifths, grand)

    private fun grandClef(degree: Int): ReadingClef = when {
        degree < 28 -> ReadingClef.Bass
        degree > 28 -> ReadingClef.Treble
        else -> ReadingClef.entries.random(random)
    }

    private val signatures = (-4..4).filter { it != 0 }
    private val ledgerNotes = ReadingClef.entries.flatMap { clef ->
        (19..44).map { WrittenNote(it, clef) }.filter { it.ledgers.size in 1..3 }
    }

    fun next(level: ReadingLevel, misses: Map<Int, Int> = emptyMap()): ReadingCard = when (level) {
        ReadingLevel.TrebleStart -> single(random.nextInt(28, 33), ReadingClef.Treble)
        ReadingLevel.BassStart -> single(random.nextInt(24, 29), ReadingClef.Bass)
        ReadingLevel.TrebleStaff -> single(random.nextInt(30, 39), ReadingClef.Treble)
        ReadingLevel.BassStaff -> single(random.nextInt(18, 27), ReadingClef.Bass)
        ReadingLevel.GrandStaff -> random.nextInt(21, 36).let { single(it, grandClef(it), grand = true) }
        ReadingLevel.Ledgers -> ReadingCard(listOf(ledgerNotes.random(random)))
        ReadingLevel.Accidentals -> {
            val accidental = ReadingAccidental.entries.random(random)
            val fifths = if (accidental == ReadingAccidental.Natural) signatures.random(random) else 0
            val degree = (20..39).filter { accidental != ReadingAccidental.Natural || readingSignature(fifths).any { a -> a.first == letters[it % 7] } }.random(random)
            single(degree, grandClef(degree), fifths, true, accidental)
        }
        ReadingLevel.Signatures -> {
            val fifths = signatures.random(random)
            val degree = random.nextInt(20, 40)
            single(degree, grandClef(degree), fifths, grand = true)
        }
        ReadingLevel.Intervals -> {
            val clef = ReadingClef.entries.random(random)
            val degree = clef.bottom + random.nextInt(if (clef == ReadingClef.Bass) 0 else -2, 5)
            val fifths = random.nextInt(-4, 5)
            ReadingCard(listOf(WrittenNote(degree, clef), WrittenNote(degree + random.nextInt(1, 8), clef)), fifths)
        }
        ReadingLevel.Triads -> {
            val clef = ReadingClef.entries.random(random)
            val root = clef.bottom + random.nextInt(if (clef == ReadingClef.Bass) 0 else -4, 3)
            val inversion = random.nextInt(3)
            val degrees = List(3) { root + it * 2 + if (it < inversion) 7 else 0 }.sorted()
            ReadingCard(degrees.map { WrittenNote(it, clef) }, random.nextInt(-4, 5))
        }
        ReadingLevel.Adaptive -> {
            val candidates = ReadingLevel.entries.take(8).flatMap { base -> List(7) { next(base) } }
                .distinctBy { it.pitches.single() to it.notes.single().clef }
            chooseAdaptive(candidates, misses, random)
        }
    }
}
