package com.chad.pianokit

internal const val DEFAULT_MIDI_OUT_VOLUME = 100
internal val MIDI_OUT_VOLUME_RANGE = 10..DEFAULT_MIDI_OUT_VOLUME

internal class MidiNoteOutput {
    private val sounding = arrayOfNulls<SongNote>(16 * 128)
    private val desired = arrayOfNulls<SongNote>(sounding.size)

    fun update(
        notes: List<SongNote>,
        cut: Boolean = false,
        volume: Int = DEFAULT_MIDI_OUT_VOLUME,
        send: (key: Int, velocity: Int) -> Unit,
    ) {
        desired.fill(null)
        for (note in notes) desired[note.channel * 128 + note.pitch] = note
        for (key in sounding.indices) {
            val previous = sounding[key] ?: continue
            if (!cut && previous === desired[key]) continue
            send(key, 0)
            sounding[key] = null
        }
        for (key in sounding.indices) {
            val note = desired[key] ?: continue
            if (sounding[key] === note) continue
            send(key, ((note.velocity * volume + 50) / 100).coerceIn(1, 127))
            sounding[key] = note
        }
    }

    fun clear() {
        sounding.fill(null)
    }
}
