package com.chad.pianokit

import org.junit.Assert.assertEquals
import org.junit.Test

class PianoPreferencesTest {
    @Test fun changesUnkeyedNoteAndChordNamesWithoutChangingDefaults() {
        assertEquals("E♭", pitchName(63, NoteSpelling.Mixed))
        assertEquals("D♯", pitchName(63, NoteSpelling.Sharps))
        assertEquals("D♭", pitchName(61, NoteSpelling.Flats))
        assertEquals("D♭ Major", identifyChords(listOf(61, 65, 68), NoteSpelling.Flats).first().name)
    }

    @Test fun selectsConnectedPreferenceOrFallsBackToAutomatic() {
        val devices = listOf("first", "second")
        assertEquals(listOf("second"), preferredDevices(devices, "second") { it })
        assertEquals(devices, preferredDevices(devices, "absent") { it })
        assertEquals(devices, preferredDevices(devices, null) { it })
    }

    @Test fun goalUsesMillisecondsAndOffHasNoThreshold() {
        assertEquals(0L, practiceGoalMillis(0))
        assertEquals(1_200_000L, practiceGoalMillis(20))
    }
}
