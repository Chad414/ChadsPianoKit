package com.chad.pianokit

import kotlin.math.abs
import kotlin.math.pow

internal const val PIANO_RATE = 48_000
internal val pianoRoots = 21..108 step 3
internal val pianoLayers = listOf(5, 10)

internal fun pianoRoot(pitch: Int): Int = 21 + (pitch.coerceIn(21, 108) - 20) / 3 * 3
internal fun pianoStep(pitch: Int, root: Int): Double = 2.0.pow((pitch - root) / 12.0)

internal class SamplePiano(private val sample: (root: Int, layer: Int) -> ShortArray, polyphony: Int = 32, initialVolume: Int = 100) {
    private class Voice {
        var note: SongNote? = null
        var pcm = ShortArray(0)
        var phase = 0.0
        var step = 0.0
        var gain = 0f
        var age = 0
        var remaining = Int.MAX_VALUE
        var release = 0
        var releaseLength = 0
        var last = 0f
        var bridge = 0f
        var bridgeLeft = 0
    }

    private val voices = Array(polyphony) { Voice() }
    private var previous = java.util.IdentityHashMap<SongNote, Unit>(polyphony)
    private var present = java.util.IdentityHashMap<SongNote, Unit>(polyphony)
    private var masterGain = initialVolume / 100f

    fun setNotes(notes: List<SongNote>, cut: Boolean = false) {
        val selected = if (notes.size <= voices.size) notes else notes.sortedByDescending { it.velocity }.take(voices.size)
        present.clear()
        selected.forEach { present[it] = Unit }
        for (voice in voices) {
            if (voice.pcm.isEmpty()) continue
            if (cut) release(voice, CUT)
            else if (voice.note != null && voice.note !in present) release(voice, RELEASE)
        }
        for (note in selected) {
            if (cut || note !in previous) start(note)
        }
        val swap = previous
        previous = present
        present = swap
    }

    fun preview(pitch: Int) {
        start(SongNote(pitch, 0.0, 0.0, 78, 0), PIANO_RATE / 5)
    }

    private fun release(voice: Voice, frames: Int) {
        if (voice.release == 0 || frames < voice.release) {
            if (voice.release > 0) voice.gain *= voice.release / voice.releaseLength.toFloat()
            voice.release = frames
            voice.releaseLength = frames
        }
    }

    private fun start(note: SongNote, remaining: Int = Int.MAX_VALUE) {
        val voice = voices.firstOrNull { it.pcm.isEmpty() }
            ?: voices.minBy { if (it.release > 0) abs(it.last) else 1f + abs(it.last) }
        voice.bridge = voice.last
        voice.bridgeLeft = ATTACK
        val root = pianoRoot(note.pitch)
        voice.note = note.takeIf { remaining == Int.MAX_VALUE }
        voice.pcm = sample(root, if (note.velocity < 72) 5 else 10)
        voice.phase = 0.0
        voice.step = pianoStep(note.pitch, root)
        voice.gain = .88f * (note.velocity / 127f).pow(.7f)
        voice.age = 0
        voice.remaining = remaining
        voice.release = 0
        voice.releaseLength = 0
    }

    fun render(output: ShortArray, mix: FloatArray, volume: Int = 100) {
        mix.fill(0f)
        for (voice in voices) {
            val pcm = voice.pcm
            if (pcm.isEmpty() && voice.bridgeLeft == 0) continue
            for (i in mix.indices) {
                if (voice.bridgeLeft > 0) mix[i] += voice.bridge * (voice.bridgeLeft-- / ATTACK.toFloat())
                val index = voice.phase.toInt()
                if (index + 1 >= pcm.size) {
                    voice.pcm = EMPTY
                    voice.last = 0f
                    if (voice.bridgeLeft == 0) break
                    continue
                }
                val sample = pcm[index] + (pcm[index + 1] - pcm[index]) * (voice.phase - index).toFloat()
                val attack = (voice.age++ / ATTACK.toFloat()).coerceAtMost(1f)
                val release = if (voice.release > 0) voice.release / voice.releaseLength.toFloat() else 1f
                val value = sample * (voice.gain / 32768f) * attack * release
                voice.last = value
                mix[i] += value
                voice.phase += voice.step
                if (voice.release > 0 && --voice.release == 0) {
                    voice.pcm = EMPTY
                    voice.note = null
                    voice.last = 0f
                    break
                }
                if (voice.remaining != Int.MAX_VALUE && --voice.remaining == 0) release(voice, RELEASE)
            }
        }
        val target = volume / 100f
        for (i in output.indices) {
            masterGain += (target - masterGain).coerceIn(-.004f, .004f)
            val value = mix[i]
            val excess = (abs(value) - .8f).coerceAtLeast(0f)
            val limited = if (excess == 0f) value else (.8f + excess / (1f + 5f * excess)) * if (value < 0) -1 else 1
            output[i] = (limited * masterGain * 32767f).toInt().toShort()
        }
    }

    private companion object {
        val EMPTY = ShortArray(0)
        const val ATTACK = PIANO_RATE / 200
        const val CUT = PIANO_RATE / 50
        const val RELEASE = PIANO_RATE / 4
    }
}
