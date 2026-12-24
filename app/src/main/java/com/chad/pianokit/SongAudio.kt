package com.chad.pianokit

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.midi.MidiInputPort
import android.os.Process
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

internal class SongAudio : Closeable {
    private var synth: PianoSynth? = null
    private var port: MidiInputPort? = null
    private val output = arrayOfNulls<SongNote>(16 * 128)
    private val desired = arrayOfNulls<SongNote>(output.size)
    private val packet = ByteArray(3)

    fun enableOutput(midi: PianoMidi): Boolean {
        port = midi.openPlaybackPort()
        return port != null
    }

    fun disableOutput() {
        val target = port ?: return
        try {
            for (key in output.indices) if (output[key] != null) send(target, key, 0)
        } catch (_: IOException) {
        } finally {
            try { target.close() } catch (_: IOException) {}
            output.fill(null)
            port = null
        }
    }

    fun play(notes: List<SongNote>): Boolean {
        if (notes.isNotEmpty() && synth == null) synth = PianoSynth()
        synth?.play(notes)
        val target = port ?: return true
        desired.fill(null)
        for (note in notes) desired[note.channel * 128 + note.pitch] = note
        return try {
            for (key in output.indices) {
                val note = desired[key]
                val previous = output[key]
                if (note === previous) continue
                if (previous != null) send(target, key, 0)
                if (note != null) send(target, key, note.velocity)
                output[key] = note
            }
            true
        } catch (_: IOException) {
            disableOutput()
            false
        }
    }

    private fun send(port: MidiInputPort, key: Int, velocity: Int) {
        packet[0] = ((if (velocity > 0) 0x90 else 0x80) or (key / 128)).toByte()
        packet[1] = (key % 128).toByte()
        packet[2] = velocity.toByte()
        port.send(packet, 0, packet.size)
    }

    override fun close() {
        disableOutput()
        synth?.close()
        synth = null
    }
}

private class PianoSynth : Closeable {
    private val target = AtomicReference(arrayOfNulls<SongNote>(128))
    @Volatile private var running = true

    init {
        Thread(::render, "Piano roll audio").start()
    }

    fun play(notes: List<SongNote>) {
        val next = arrayOfNulls<SongNote>(128)
        for (note in notes) next[note.pitch] = note
        target.set(next)
    }

    override fun close() { running = false }

    private fun render() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val minBuffer = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(maxOf(minBuffer, 2_048)).build()
        } catch (_: IllegalArgumentException) {
            return
        } catch (_: UnsupportedOperationException) {
            return
        }
        val table = FloatArray(2_048) { i ->
            val x = 2 * PI * i / 2_048
            (sin(x) + .36 * sin(2 * x) + .18 * sin(3 * x) + .07 * sin(4 * x)).toFloat()
        }
        val samples = ShortArray(256)
        val mix = FloatArray(samples.size)
        val keys = IntArray(32) { -1 }
        val byPitch = arrayOfNulls<SongNote>(128)
        val phases = DoubleArray(keys.size)
        val envelopes = FloatArray(keys.size)
        val rates = DoubleArray(128) { 440 * 2.0.pow((it - 69) / 12.0) * table.size / RATE }
        try {
            track.play()
            while (running) {
                val desired = target.get()
                for (pitch in desired.indices) {
                    val note = desired[pitch]
                    if (note != null && note !== byPitch[pitch]) {
                        val voice = keys.indexOfFirst { it == pitch }.takeIf { it >= 0 }
                            ?: keys.indexOfFirst { it == -1 }.takeIf { it >= 0 }
                            ?: envelopes.indices.minBy { envelopes[it] }
                        keys[voice] = pitch
                        phases[voice] = 0.0
                        envelopes[voice] = note.velocity / 127f
                    }
                    byPitch[pitch] = note
                }
                mix.fill(0f)
                for (voice in keys.indices) {
                    val pitch = keys[voice]
                    if (pitch < 0) continue
                    val decay = if (desired[pitch] == null) .9987f else .999958f
                    val step = rates[pitch]
                    var phase = phases[voice]
                    var gain = envelopes[voice]
                    for (i in mix.indices) {
                        mix[i] += table[phase.toInt()] * gain
                        gain *= decay
                        phase += step
                        if (phase >= table.size) phase %= table.size
                    }
                    phases[voice] = phase
                    envelopes[voice] = gain
                    if (gain < .0008f) keys[voice] = -1
                }
                for (i in mix.indices) samples[i] = (mix[i] * 6_400f).coerceIn(-32_767f, 32_767f).toInt().toShort()
                if (track.write(samples, 0, samples.size) < 0) break
            }
        } catch (_: IllegalStateException) {
        } finally {
            track.release()
        }
    }

    private companion object { const val RATE = 48_000 }
}
