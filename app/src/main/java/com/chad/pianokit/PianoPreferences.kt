package com.chad.pianokit

internal enum class NoteSpelling { Mixed, Sharps, Flats }

internal data class PianoPreferences(
    val tabletVolume: Int = 100,
    val rollNames: Boolean = false,
    val spelling: NoteSpelling = NoteSpelling.Mixed,
    val goalMinutes: Int = 0,
    val midiInput: String? = null,
    val midiOutput: String? = null,
)

internal fun pitchName(pitch: Int, spelling: NoteSpelling): String = when (spelling) {
    NoteSpelling.Mixed -> chromaticNames
    NoteSpelling.Sharps -> sharpNames
    NoteSpelling.Flats -> flatNames
}[pitchClass(pitch)]

private val sharpNames = listOf("C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B")
private val flatNames = listOf("C", "D♭", "D", "E♭", "E", "F", "G♭", "G", "A♭", "A", "B♭", "B")

internal data class MidiDeviceChoice(val key: String, val name: String)

internal fun <T> preferredDevices(devices: List<T>, preferred: String?, key: (T) -> String): List<T> =
    preferred?.let { id -> devices.firstOrNull { key(it) == id } }?.let(::listOf) ?: devices
