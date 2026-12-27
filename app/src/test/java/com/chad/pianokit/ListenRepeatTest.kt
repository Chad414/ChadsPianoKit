package com.chad.pianokit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ListenRepeatTest {
    @Test fun shufflePlaysEachOtherFileOnceAndStopsWithoutRepeat() {
        val group = listOf("A", "B", "C", "D")
        val queue = shuffleOrder(group, "B", null, false, Random(0))
        assertEquals(3, queue.size)
        assertEquals(setOf("A", "C", "D"), queue.toSet())
        assertEquals(queue.drop(1), shuffleOrder(group, queue.first(), queue.drop(1), false))
        assertEquals(emptyList<String>(), shuffleOrder(group, queue.last(), emptyList(), false))
    }

    @Test fun playlistRepeatReshufflesAFullCycleWithoutRepeatingAcrossTheBoundary() {
        val group = listOf("A", "B", "C", "D")
        val random = Random(1)
        var last = shuffleOrder(group, "B", null, true, random).last()
        val orders = mutableSetOf<List<String>>()
        repeat(8) {
            val current = shuffleOrder(group, last, emptyList(), true, random)
            assertEquals(group.size, current.size)
            assertEquals(group.toSet(), current.toSet())
            assertNotEquals(last, current.first())
            orders += current
            last = current.last()
        }
        assertTrue(orders.size > 1)
    }

    @Test fun aSingleFileOnlyRepeatsWithPlaylistRepeat() {
        val group = listOf("A")
        assertEquals(emptyList<String>(), shuffleOrder(group, "A", null, false))
        assertEquals(group, shuffleOrder(group, "A", null, true))
        assertEquals(group, shuffleOrder(group, "A", emptyList(), true))
    }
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
