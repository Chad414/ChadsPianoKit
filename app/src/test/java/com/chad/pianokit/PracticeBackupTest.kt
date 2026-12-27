package com.chad.pianokit

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate

class PracticeBackupTest {
    private val backup = PracticeBackup(
        PracticeHistory(
            mapOf(LocalDate.parse("2026-12-22") to PracticeDay(95_000, 128)),
            PracticeSession(Instant.parse("2026-12-22T14:51:00Z"), 95_000),
        ),
        ScaleSelection(3, ScaleType.Major),
        ReadingHistory(ReadingLevel.GrandStaff, mapOf(ReadingLevel.GrandStaff to ReadingBest(9, 6, 4)), mapOf(60 to 3)),
        midiOutVolume = 65,
    )

    @Test fun backupRoundTripsAllPersistentUserData() {
        assertEquals(backup, PracticeBackup.decode(backup.encode()))
        val empty = backup.copy(history = PracticeHistory(emptyMap(), null))
        assertEquals(empty, PracticeBackup.decode(empty.encode()))
        val boosted = backup.copy(midiOutVolume = 200)
        assertEquals(boosted, PracticeBackup.decode(boosted.encode()))
        val configured = backup.copy(options = PianoPreferences(35, true, NoteSpelling.Flats, 25, "input", "output"))
        assertEquals(configured, PracticeBackup.decode(configured.encode()))
        val defaults = backup.copy(options = PianoPreferences())
        assertEquals(defaults, PracticeBackup.decode(defaults.encode()))
    }

    @Test fun olderBackupsWithoutMidiOutVolumeStillDecode() {
        val legacy = org.json.JSONObject(backup.encode()).apply { remove("midiOutVolume") }
        assertEquals(backup.copy(midiOutVolume = null), PracticeBackup.decode(legacy.toString()))
    }

    @Test fun malformedOrUnrecognizedFilesAreRejected() {
        assertThrows(JSONException::class.java) { PracticeBackup.decode("{") }
        assertThrows(JSONException::class.java) { PracticeBackup.decode("""{"format":"chads-piano-kit","version":1}""") }
        assertThrows(IllegalArgumentException::class.java) { PracticeBackup.decode(backup.encode() + " {}") }
        assertInvalid("chads-piano-kit", "not-a-backup")
        assertInvalid("\"version\":1", "\"version\":2")
    }

    @Test fun invalidDataIsRejectedInsteadOfCoerced() {
        assertInvalid("\"root\":3", "\"root\":12")
        assertInvalid("\"root\":3", "\"root\":\"3\"")
        assertInvalid("95000,128", "-1,128")
        assertInvalid("9,6,4", "9,6,7")
        assertInvalid("\"60\":3", "\"60\":13")
        assertInvalid("\"midiOutVolume\":65", "\"midiOutVolume\":9")
        assertInvalid("\"midiOutVolume\":65", "\"midiOutVolume\":201")
        assertThrows(DateTimeException::class.java) {
            PracticeBackup.decode(backup.encode().replace("2026-12-22\":[", "2026-02-31\":["))
        }
    }

    private fun assertInvalid(before: String, after: String) {
        assertThrows(IllegalArgumentException::class.java) {
            PracticeBackup.decode(backup.encode().replace(before, after))
        }
    }
}
