package com.chad.pianokit

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MidiScanCacheTest {
    @Test fun reusesFolderResultsUntilRefreshOrFolderChange() = runBlocking {
        val scans = mutableListOf<String>()
        val cache = MidiScanCache(this) { folder ->
            scans += folder
            groupMidiFiles(listOf(UserMidi(folder, "$folder.mid", scans.size.toDouble(), 1, null, "")))
        }
        cache.request("first")
        cache.request("first")
        yield()
        cache.request("first")
        yield()
        assertEquals(listOf("first"), scans)
        assertEquals(1.0, cache.state.groups.getValue(null).single().duration)
        cache.request("first", refresh = true)
        yield()
        assertEquals(2.0, cache.state.groups.getValue(null).single().duration)
        cache.request("second")
        yield()
        assertEquals(listOf("first", "first", "second"), scans)
        assertEquals("second.mid", cache.state.groups.getValue(null).single().name)
        cache.request(null)
        assertTrue(cache.state.groups.isEmpty())
        assertFalse(cache.state.loading)
    }

    @Test fun changingFolderCancelsInFlightScanAndFailuresWaitForManualRefresh() = runBlocking {
        val oldScan = CompletableDeferred<Unit>()
        val scans = mutableListOf<String>()
        val cache = MidiScanCache(this) { folder ->
            scans += folder
            if (folder == "old") oldScan.await() else error("unreadable folder")
            emptyMap()
        }
        cache.request("old")
        yield()
        assertTrue(cache.state.loading)
        cache.request("new")
        yield()
        oldScan.complete(Unit)
        cache.request("new")
        yield()
        assertTrue(cache.state.failed)
        assertFalse(cache.state.loading)
        assertEquals(listOf("old", "new"), scans)
        cache.request("new", refresh = true)
        yield()
        assertEquals(listOf("old", "new", "new"), scans)
    }
}
