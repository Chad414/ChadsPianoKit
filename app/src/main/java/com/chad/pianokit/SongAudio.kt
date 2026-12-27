package com.chad.pianokit

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.midi.MidiInputPort
import android.os.Process
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

internal class SongAudio : Closeable {
    var tabletVolume = 100
        set(value) {
            field = value
            piano?.volume = value
        }
    var samples: PianoSamples? = null
    private var piano: PianoStream? = null
    private var port: MidiInputPort? = null
    private val output = MidiNoteOutput()
    private val packet = ByteArray(3)

    fun enableOutput(midi: PianoMidi): Boolean {
        port = midi.openPlaybackPort()
        return port != null
    }

    fun disableOutput() {
        val target = port ?: return
        try {
            output.update(emptyList()) { key, velocity -> send(target, key, velocity) }
        } catch (_: IOException) {
        } finally {
            try { target.close() } catch (_: IOException) {}
            output.clear()
            port = null
        }
    }

    fun play(notes: List<SongNote>, midiNotes: List<SongNote>, cut: Boolean, midiOutVolume: Int): Boolean {
        val target = port
        return routeSongAudio(notes, cut, ::playLocally, target?.let { midiPort ->
            {
                try {
                    output.update(midiNotes, cut, midiOutVolume) { key, velocity -> send(midiPort, key, velocity) }
                    true
                } catch (_: IOException) {
                    disableOutput()
                    false
                }
            }
        })
    }

    private fun playLocally(notes: List<SongNote>, cut: Boolean) {
        if (notes.isNotEmpty()) ensurePiano()
        piano?.play(notes, cut)
    }

    fun preview(pitch: Int) {
        if (port == null) ensurePiano()?.preview(pitch)
    }

    private fun ensurePiano(): PianoStream? =
        piano ?: samples?.let { PianoStream(it, tabletVolume).also { player -> piano = player } }

    private fun send(port: MidiInputPort, key: Int, velocity: Int) {
        packet[0] = ((if (velocity > 0) 0x90 else 0x80) or (key / 128)).toByte()
        packet[1] = (key % 128).toByte()
        packet[2] = velocity.toByte()
        port.send(packet, 0, packet.size)
    }

    override fun close() {
        disableOutput()
        piano?.close()
        piano = null
    }
}

internal fun routeSongAudio(
    notes: List<SongNote>,
    cut: Boolean,
    playLocally: (List<SongNote>, Boolean) -> Unit,
    playMidi: (() -> Boolean)?,
): Boolean {
    if (playMidi != null) {
        playLocally(emptyList(), cut)
        if (playMidi()) return true
    }
    playLocally(notes, cut)
    return playMidi == null
}

private class PianoStream(samples: PianoSamples, initialVolume: Int) : Closeable {
    private data class Target(val notes: List<SongNote>, val generation: Int)

    private val mixer = SamplePiano(samples::get, initialVolume = initialVolume)
    private var generation = 0
    private val target = AtomicReference(Target(emptyList(), generation))
    private val preview = AtomicReference<Int?>(null)
    @Volatile private var running = true
    @Volatile var volume = initialVolume

    init {
        Thread(::render, "Piano roll audio").start()
    }

    fun play(notes: List<SongNote>, cut: Boolean) {
        if (cut) generation++
        target.set(Target(notes, generation))
    }

    fun preview(pitch: Int) { preview.set(pitch) }

    override fun close() { running = false }

    private fun render() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val minBuffer = AudioTrack.getMinBufferSize(PIANO_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(PIANO_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setBufferSizeInBytes(maxOf(minBuffer, 2_048)).build()
        } catch (_: IllegalArgumentException) {
            return
        } catch (_: UnsupportedOperationException) {
            return
        }
        val samples = ShortArray(256)
        val mix = FloatArray(samples.size)
        var applied: Target? = null
        try {
            track.play()
            while (running) {
                val desired = target.get()
                if (desired !== applied) {
                    mixer.setNotes(desired.notes, cut = applied?.generation != desired.generation)
                    applied = desired
                }
                preview.getAndSet(null)?.let(mixer::preview)
                mixer.render(samples, mix, volume)
                if (track.write(samples, 0, samples.size) < 0) return
            }
            mixer.setNotes(emptyList(), cut = true)
            repeat(4) {
                mixer.render(samples, mix, volume)
                if (track.write(samples, 0, samples.size) < 0) return
            }
            track.stop()
        } catch (_: IllegalStateException) {
        } finally {
            track.release()
        }
    }
}
