package com.chad.pianokit

import org.junit.Assert.assertEquals
import org.junit.Test

class MidiLibraryTest {
    private val alpha = MidiFolder("a", "alpha")
    private val beta = MidiFolder("b", "Beta")
    private val rootA = file("apple.mid", null)
    private val rootB = file("Banana.mid", null)
    private val alphaA = file("a.mid", alpha)
    private val alphaZ = file("Z.mid", alpha, "Nested/")
    private val betaA = file("a.mid", beta)
    private val groups = groupMidiFiles(listOf(betaA, rootB, alphaZ, alphaA, rootA))

    @Test fun groupsRootFirstThenSortsFoldersAndFilesIgnoringCase() {
        assertEquals(listOf(null, alpha, beta), groups.keys.toList())
        assertEquals(listOf(rootA, rootB), groups[null])
        assertEquals(listOf(alphaA, alphaZ), groups[alpha])
        assertEquals(listOf(betaA), groups[beta])
    }

    @Test fun repeatWrapsWithinRootOrCurrentFolderOnly() {
        assertEquals(listOf(rootA, rootB), groupRepeatOrder(groups, rootB))
        assertEquals(listOf(alphaZ, alphaA), groupRepeatOrder(groups, alphaA))
        assertEquals(listOf(alphaA, alphaZ), groupRepeatOrder(groups, alphaZ))
        assertEquals(listOf(betaA), groupRepeatOrder(groups, betaA))
    }

    private fun file(name: String, folder: MidiFolder?, subpath: String = "") =
        UserMidi("${folder?.id.orEmpty()}/$subpath$name", name, 1.0, 1, folder, subpath)
}
