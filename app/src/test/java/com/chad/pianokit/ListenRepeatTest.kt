package com.chad.pianokit

import org.junit.Assert.assertEquals
import org.junit.Test

class ListenRepeatTest {
    @Test fun cyclesThroughAllThreeModesForUserMidiOnly() {
        assertEquals(ListenRepeat.All, ListenRepeat.Off.next(userMidi = true))
        assertEquals(ListenRepeat.One, ListenRepeat.All.next(userMidi = true))
        assertEquals(ListenRepeat.Off, ListenRepeat.One.next(userMidi = true))
        assertEquals(ListenRepeat.Off, ListenRepeat.All.forSong(userMidi = false))
        assertEquals(ListenRepeat.One, ListenRepeat.Off.next(userMidi = false))
        assertEquals(ListenRepeat.Off, ListenRepeat.One.next(userMidi = false))
    }

    @Test fun followsMenuOrderAndWrapsWithoutRevisitingCandidates() {
        val files = listOf("A.mid", "B.mid", "C.mid")
        assertEquals(listOf("C.mid", "A.mid", "B.mid"), repeatOrder(files, "B.mid"))
        assertEquals(files, repeatOrder(files, "C.mid"))
        assertEquals(listOf("A.mid"), repeatOrder(listOf("A.mid"), "A.mid"))
        assertEquals(emptyList<String>(), repeatOrder(files, "Missing.mid"))
    }
}
