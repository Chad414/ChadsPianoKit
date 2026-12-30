package com.chad.pianokit

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class MidiSongTest {
    private fun track(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private fun midi(vararg tracks: ByteArray, division: Int = 96): ByteArray {
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { stream ->
            stream.writeBytes("MThd")
            stream.writeInt(6)
            stream.writeShort(if (tracks.size == 1) 0 else 1)
            stream.writeShort(tracks.size)
            stream.writeShort(division)
            for (data in tracks) {
                stream.writeBytes("MTrk")
                stream.writeInt(data.size)
                stream.write(data)
            }
        }
        return output.toByteArray()
    }

    @Test fun formatZeroRunsStatusIgnoresDrumsAndSkipsSysEx() {
        val song = StandardMidi.parse(midi(track(
            0, 0xf0, 2, 1, 0xf7,
            0, 0x90, 60, 80, 0, 64, 65, 96, 60, 0, 0, 64, 0,
            0, 0x99, 38, 90, 96, 38, 0, 0, 0xff, 0x2f, 0,
        )), "Test")
        assertEquals(listOf(60, 64), song.notes.map { it.pitch })
        assertEquals(listOf(80, 65), song.notes.map { it.velocity })
        assertEquals(0.5, song.duration, 0.00001)
        assertEquals(1, song.tracks.size)
    }

    @Test fun formatOneUsesTempoTrackForNotesSpanningTempoChanges() {
        val song = StandardMidi.parse(midi(
            track(0, 0xff, 0x51, 3, 0x07, 0xa1, 0x20, 96, 0xff, 0x51, 3, 0x0f, 0x42, 0x40, 0, 0xff, 0x2f, 0),
            track(0, 0xff, 3, 2, 82, 72, 0, 0x91, 67, 60, 0x81, 64, 0x81, 67, 0, 0, 0xff, 0x2f, 0),
        ), "Test")
        assertEquals("RH", song.tracks[1])
        assertEquals(SongNote(67, 0.0, 1.5, 60, 1, 1), song.notes.single())
    }

    @Test fun invalidInputAndSmpteFailClearly() {
        val data = track(0, 0x90, 60, 80, 96, 60, 0, 0, 0xff, 0x2f, 0)
        val file = midi(data)
        assertThrows(IllegalArgumentException::class.java) { StandardMidi.parse(file.copyOf(file.size - 1), "Truncated") }
        assertThrows(IllegalArgumentException::class.java) { StandardMidi.parse(midi(data, division = 0xe728), "SMPTE") }
    }

    @Test fun twoPlayableTracksAreAssignedByAveragePitchRegardlessOfTrackOrder() {
        val tempoOnly = track(0, 0xff, 0x2f, 0)
        val lower = track(0, 0x90, 42, 80, 0, 80, 80, 96, 42, 0, 0, 80, 0, 0, 0xff, 0x2f, 0)
        val higher = track(0, 0x90, 62, 80, 0, 64, 80, 96, 62, 0, 0, 64, 0, 0, 0xff, 0x2f, 0)
        val bassFirst = StandardMidi.parse(midi(tempoOnly, lower, higher), "Bass first")
        assertEquals(mapOf(1 to "Left hand", 2 to "Right hand"), bassFirst.tracks)
        assertEquals(mapOf(PianoHand.Left to 1, PianoHand.Right to 2), bassFirst.handTracks)
        val trebleFirst = StandardMidi.parse(midi(tempoOnly, higher, lower), "Treble first")
        assertEquals(mapOf(1 to "Right hand", 2 to "Left hand"), trebleFirst.tracks)
        assertEquals(mapOf(PianoHand.Left to 2, PianoHand.Right to 1), trebleFirst.handTracks)
    }

    @Test fun threePlayableTracksKeepMidiNamesAndFallbackLabels() {
        val unnamed = track(0, 0x90, 60, 80, 96, 60, 0, 0, 0xff, 0x2f, 0)
        val named = track(0, 0xff, 3, 4, 66, 97, 115, 115, *unnamed.map { it.toInt() }.toIntArray())
        val song = StandardMidi.parse(midi(unnamed, named, unnamed), "Ensemble")
        assertEquals(mapOf(0 to "Track 1", 1 to "Bass", 2 to "Track 3"), song.tracks)
        assertTrue(song.handTracks.isEmpty())
    }

    @Test fun sustainUsesChannelEventsAcrossTracksWithoutExtendingVisualNotes() {
        val song = StandardMidi.parse(midi(
            track(0, 0xb0, 64, 127, 96, 64, 127, 96, 64, 0, 0, 0xff, 0x2f, 0),
            track(0, 0x90, 60, 80, 0, 0x91, 62, 80, 96, 62, 0, 0, 0x80, 60, 0, 0, 0xff, 0x2f, 0),
        ), "Pedal")
        val sustained = song.notes.first { it.channel == 0 }
        assertEquals(.5, sustained.end, 0.0)
        assertEquals(1.0, sustained.soundingEnd, 0.0)
        assertEquals(.5, song.notes.first { it.channel == 1 }.soundingEnd, 0.0)
        assertEquals(1.0, song.duration, 0.0)
        val transport = SongTransport(song)
        transport.toggle()
        transport.advance(.75, 1.0)
        assertEquals(listOf(sustained), transport.sounding())
        transport.advance(.25, 1.0)
        assertTrue(transport.sounding().isEmpty())
    }

    @Test fun builtInArrangementsCoverThreeLevelsWithPlayableTracks() {
        assertEquals(12, builtInSongs.size)
        assertEquals(listOf(4, 4, 4), Difficulty.entries.map { level -> builtInSongs.count { it.difficulty == level } })
        for ((song, difficulty) in builtInSongs) {
            assertTrue(song.duration > 0)
            assertTrue(song.notes.all { it.pitch in 21..108 && it.start >= 0 && it.end > it.start && it.velocity in 1..127 })
            assertTrue(song.notes.zipWithNext().all { (a, b) -> a.start <= b.start })
            assertEquals(song.notes.maxOf { it.end }, song.duration, 0.0)
            if (difficulty != Difficulty.Easy) assertEquals(listOf("Right hand", "Left hand"), song.tracks.values.toList())
        }
    }

    @Test fun importedPedalExtendsLearnAccompanimentOnlyUntilItsWrittenRelease() {
        val song = StandardMidi.parse(midi(
            track(0, 0xb0, 64, 127, 0, 0x90, 48, 80, 96, 48, 0, 96, 0xb0, 64, 0, 0, 0xff, 0x2f, 0),
            track(48, 0x91, 60, 80, 96, 60, 0, 0, 0xff, 0x2f, 0),
        ), "Pedal")
        val transport = SongTransport(song)
        transport.configure(PlayMode.Along, setOf(1))
        transport.advance(.25, 1.0)
        transport.advance(.25, 1.0)
        assertEquals(.25, transport.time, 0.0)
        assertEquals(listOf(48), transport.sounding().map { it.pitch })
        transport.advance(.5, 1.0)
        assertEquals(setOf(60), transport.expected)
        assertTrue(transport.sounding().isEmpty())
        transport.press(60)
        assertTrue(transport.sounding().isEmpty())
    }
}
