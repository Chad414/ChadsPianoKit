package com.chad.pianokit

import org.junit.Assert.*
import org.junit.Test

class SongAudioTest {
    private val notes = listOf(SongNote(60, 0.0, 1.0, 87, 0))

    @Test fun usbPlaybackCutsLocalNotesBeforeSendingAndDisablingRestoresThem() {
        val calls = mutableListOf<String>()
        val local: (List<SongNote>, Boolean) -> Unit = { notes, cut -> calls.add("local:${notes.size}:$cut") }
        assertTrue(routeSongAudio(notes, false, local, null))
        assertTrue(routeSongAudio(notes, true, local) { calls.add("midi"); true })
        assertTrue(routeSongAudio(notes, true, local, null))
        assertEquals(listOf("local:1:false", "local:0:true", "midi", "local:1:true"), calls)
    }

    @Test fun failedMidiSendFallsBackToLocalEvenOnTheCurrentNote() {
        val local = mutableListOf<List<SongNote>>()
        assertFalse(routeSongAudio(notes, false, { sounding, _ -> local.add(sounding) }) { false })
        assertEquals(listOf(emptyList(), notes), local)
    }
}
