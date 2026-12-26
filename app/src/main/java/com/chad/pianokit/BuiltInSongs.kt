package com.chad.pianokit

internal enum class Difficulty { Easy, Medium, Hard }
internal data class BuiltInSong(val song: PianoSong, val difficulty: Difficulty)

internal val builtInSongs by lazy {
    listOf(
        arrangement("Twinkle, Twinkle, Little Star", Difficulty.Easy, 88,
            "60 60 67 67 69 69 67:2 65 65 64 64 62 62 60:2 67 67 65 65 64 64 62:2 67 67 65 65 64 64 62:2 60 60 67 67 69 69 67:2 65 65 64 64 62 62 60:2"),
        arrangement("Ode to Joy", Difficulty.Easy, 100,
            "64 64 65 67 67 65 64 62 60 60 62 64 64:1.5 62:.5 62:2 64 64 65 67 67 65 64 62 60 60 62 64 62:1.5 60:.5 60:2"),
        arrangement("Jingle Bells", Difficulty.Easy, 104,
            "64 64 64:2 64 64 64:2 64 67 60:1.5 62:.5 64:2 65 65 65:1.5 65:.5 65 64 64 64:.5 64:.5 64 62 62 64 62:2 67:2 64 64 64:2 64 64 64:2 64 67 60:1.5 62:.5 64:2 65 65 65:1.5 65:.5 65 64 64 64:.5 64:.5 67 67 65 62 60:4"),
        arrangement("Mary Had a Little Lamb", Difficulty.Easy, 90,
            "64 62 60 62 64 64 64:2 62 62 62:2 64 67 67:2 64 62 60 62 64 64 64 64 62 62 64 62 60:4"),
        arrangement("Happy Birthday", Difficulty.Medium, 102,
            "67:.75 67:.25 69 67 72 71:2 67:.75 67:.25 69 67 74 72:2 67:.75 67:.25 79 76 72 71 69:2 77:.75 77:.25 76 72 74 72:2",
            "- 48+55:3 55+59:3 48+55:3 48+55:3 53+60:3 48+55:3 55+59:2 48+55:3"),
        arrangement("Frère Jacques", Difficulty.Medium, 92,
            "60 62 64 60 60 62 64 60 64 65 67:2 64 65 67:2 67:.5 69:.5 67:.5 65:.5 64 60 67:.5 69:.5 67:.5 65:.5 64 60 60 55 60:2 60 55 60:2",
            "48 55 52 55 48 55 52 55 48 55 52 55 48 55 52 55 53 57 48 55 53 57 48 55 48 55 48:2 48 55 48:2"),
        arrangement("Au clair de la lune", Difficulty.Medium, 85,
            "60 60 60 62 64:2 62:2 60 64 62 62 60:4 60 60 60 62 64:2 62:2 60 64 62 62 60:4 62 62 62 62 57:2 57:2 62 60 59 57 55:4 60 60 60 62 64:2 62:2 60 64 62 62 60:4",
            "48+55:4 48+55:2 55+59:2 48+55:2 55+59:2 48+55:4 48+55:4 48+55:2 55+59:2 48+55:2 55+59:2 48+55:4 55+62:4 45+52:4 55+62:4 55+59:4 48+55:4 48+55:2 55+59:2 48+55:2 55+59:2 48+55:4"),
        arrangement("Greensleeves", Difficulty.Medium, 126,
            "69 72:2 74 76:1.5 77:.5 76 74:2 71 67:1.5 69:.5 71 72:2 69 69:1.5 68:.5 69 71:2 68 64:2 69 72:2 74 76:1.5 77:.5 76 74:2 71 67:1.5 69:.5 71 72:1.5 71:.5 69 68:1.5 66:.5 68 69:3",
            "- 45+52:3 45+52:3 43+50:3 43+50:3 45+52:3 45+52:3 40+52:3 40+52:3 45+52:3 45+52:3 43+50:3 43+50:3 45+52:3 40+52:3 45+52:3"),
        arrangement("Canon in D — theme", Difficulty.Hard, 88,
            "78:2 76:2 74:2 73:2 71:2 69:2 71:2 73:2 74:2 73:2 71:2 69:2 67:2 66:2 67:2 64:2 74 78 76 73 74 71 73 69 71 67 69 66 67 71 73 76 74:4",
            "50:.5 57:.5 62:.5 66:.5 45:.5 52:.5 57:.5 61:.5 47:.5 54:.5 59:.5 62:.5 42:.5 49:.5 54:.5 57:.5 43:.5 50:.5 55:.5 59:.5 50:.5 57:.5 62:.5 66:.5 43:.5 50:.5 55:.5 59:.5 45:.5 52:.5 57:.5 61:.5".let { "$it $it $it 50+57+62:4" }),
        arrangement("Bach: Prelude in C — opening", Difficulty.Hard, 69,
            listOf("55 60 64 55 60 64", "57 62 65 57 62 65", "55 62 65 55 62 65", "55 60 64 55 60 64",
                "57 64 69 57 64 69", "54 57 62 54 57 62", "55 62 67 55 62 67", "55 60 64 55 60 64")
                .joinToString(" ") { pattern ->
                    val half = "-:.5 " + pattern.split(" ").joinToString(" ") { "$it:.25" }
                    "$half $half"
                },
            "48+52:4 48+50:4 47+50:4 48+52:4 48+52:4 48+50:4 47+50:4 48+52:4"),
        arrangement("Für Elise — opening", Difficulty.Hard, 72,
            "76:.25 75:.25 76:.25 75:.25 76:.25 71:.25 74:.25 72:.25 69:.75 60:.25 64:.25 69:.25 71:.75 64:.25 68:.25 71:.25 72:.75 64:.25 76:.25 75:.25 76:.25 75:.25 76:.25 71:.25 74:.25 72:.25 69:.75 60:.25 64:.25 69:.25 71:.75 64:.25 72:.25 71:.25 69:1.5",
            "-:2 45:.25 52:.25 57:1 40:.25 52:.25 56:1 45:.25 52:.25 57:1 -:1.5 45:.25 52:.25 57:1 40:.25 52:.25 56:1 45+52+57:1.5"),
        arrangement("Moonlight Sonata — opening", Difficulty.Hard, 55,
            listOf("56 61 64", "56 61 64", "57 61 64", "57 62 66", "56 60 66", "56 61 64")
                .joinToString(" ") { chord ->
                    val triplet = chord.split(" ").joinToString(" ") { "$it:${1.0 / 3}" }
                    List(4) { triplet }.joinToString(" ")
                },
            "37+49:4 35+47:4 33+45:4 30+42:4 32+44:4 37+49:4"),
    )
}

private fun arrangement(title: String, difficulty: Difficulty, bpm: Int, right: String, left: String = ""): BuiltInSong {
    val secondsPerBeat = 60.0 / bpm
    val notes = ArrayList<SongNote>()
    val tracks = linkedMapOf<Int, String>()
    listOf(right, left).forEachIndexed { track, part ->
        if (part.isBlank()) return@forEachIndexed
        tracks[track] = (if (track == 0) PianoHand.Right else PianoHand.Left).label
        var beat = 0.0
        part.trim().split(' ').forEach { token ->
            val pitches = token.substringBefore(':')
            val length = token.substringAfter(':', "1").toDouble()
            if (pitches != "-") pitches.split('+').forEach { pitch ->
                notes.add(SongNote(pitch.toInt(), beat * secondsPerBeat,
                    (beat + length * .94) * secondsPerBeat, if (track == 0) 87 else 67, track, track))
            }
            beat += length
        }
    }
    return BuiltInSong(PianoSong(title, notes.sortedBy { it.start }, tracks, notes.maxOf { it.end }), difficulty)
}
