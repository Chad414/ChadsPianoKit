package com.chad.pianokit

internal class MidiNotes(
    private val onNote: (Int, Boolean) -> Unit = { _, _ -> },
    private val onChange: (Set<Int>, Boolean) -> Unit,
) {
    private val channels = Array(16) { mutableSetOf<Int>() }
    private var status = 0
    private var first = -1
    private var systemBytes = 0
    private var sysex = false

    fun receive(bytes: ByteArray) {
        for (raw in bytes) {
            val byte = raw.toInt() and 0xFF
            when {
                byte >= 0xF8 -> continue
                byte >= 0x80 -> {
                    first = -1
                    status = if (byte < 0xF0) byte else 0
                    sysex = byte == 0xF0
                    systemBytes = when (byte) {
                        0xF1, 0xF3 -> 1
                        0xF2 -> 2
                        else -> 0
                    }
                }
                sysex -> continue
                systemBytes > 0 -> systemBytes--
                status == 0 -> continue
                status shr 4 in 0xC..0xD -> continue
                first < 0 -> first = byte
                else -> {
                    val held = channels[status and 0xF]
                    val press = status shr 4 == 9 && byte > 0
                    val changed = when (status shr 4) {
                        8, 9 -> if (press) held.add(first) else held.remove(first)
                        0xB -> if (first == 120 || first == 123) {
                            held.isNotEmpty().also { held.clear() }
                        } else false
                        else -> false
                    }
                    val note = first
                    first = -1
                    if (changed || press) onChange(channels.flatMap { it }.toSet(), press)
                    if (press || (changed && status shr 4 in 8..9)) onNote(note, press)
                }
            }
        }
    }
}

internal class MidiVoicing {
    var held: Set<Int> = emptySet()
        private set
    private var latched: Set<Int> = emptySet()

    fun update(notes: Set<Int>, press: Boolean) {
        held = notes
        if (press) latched = notes
    }

    fun clearLatch() {
        latched = held
    }

    fun selection(hold: Boolean): Set<Int> = if (hold) latched else held
}

internal val defaultKeyboardRange = 48..72

internal fun chordKeyboardRange(notes: Set<Int>): IntRange {
    val low = notes.minOrNull() ?: return defaultKeyboardRange
    val high = notes.maxOrNull() ?: return defaultKeyboardRange
    if (low in defaultKeyboardRange && high in defaultKeyboardRange) return defaultKeyboardRange
    val octaveBelowLow = low - pitchClass(low)
    val octaveAboveHigh = high + pitchClass(-high)
    val start = if (low < defaultKeyboardRange.first) octaveBelowLow else minOf(octaveBelowLow, octaveAboveHigh - 24)
    val end = maxOf(start + 24, octaveAboveHigh)
    return start..minOf(127, end)
}
