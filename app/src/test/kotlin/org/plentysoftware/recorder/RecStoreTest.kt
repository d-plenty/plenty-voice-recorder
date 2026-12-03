package org.plentysoftware.recorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecStoreTest {
    @Test fun durations() {
        assertEquals("0:42", RecStore.duration(42))
        assertEquals("3:15", RecStore.duration(195))
        assertEquals("1:02:03", RecStore.duration(3723))
    }

    @Test fun onlySoundTypesWeKnowBecomeFileNames() {
        assertEquals("m4a", RecStore.safeExt("m4a"))
        assertEquals("mp3", RecStore.safeExt("MP3"))
        assertEquals("m4a", RecStore.safeExt("m4a/../../shared_prefs/x.xml"))
        assertEquals("m4a", RecStore.safeExt("../x"))
        assertEquals("m4a", RecStore.safeExt(""))
        assertEquals("m4a", RecStore.safeExt(null))
        assertEquals("m4a", RecStore.safeExt("exe"))
    }

    @Test fun serverFileReferencesAreChecked() {
        val good = "A".repeat(43)
        assertEquals(good, RecStore.safeHash(good))
        assertEquals("", RecStore.safeHash("../web/session"))
        assertEquals("", RecStore.safeHash("A".repeat(42)))
        assertEquals("", RecStore.safeHash("A".repeat(42) + "/"))
        assertEquals("", RecStore.safeHash(null))
    }

    @Test fun fileNamesStayInTheRecordingsFolder() {
        assertEquals("abc-123.m4a", RecStore.fileName("abc-123", "m4a"))
        assertEquals("______etc_passwd.m4a", RecStore.fileName("../../etc/passwd", "m4a"))
        assertEquals("a_b.m4a", RecStore.fileName("a.b", "nope"))
        assertEquals("recording.m4a", RecStore.fileName("", "m4a"))
        assertTrue(RecStore.safeFileName("rec-1733300000000.m4a"))
        assertTrue(RecStore.safeFileName("0b7c3f0e-1c2d-4e5f-8a9b-0c1d2e3f4a5b.m4a"))
        assertFalse(RecStore.safeFileName("../x.m4a"))
        assertFalse(RecStore.safeFileName("a/b.m4a"))
        assertFalse(RecStore.safeFileName(".hidden"))
        assertFalse(RecStore.safeFileName(""))
        assertFalse(RecStore.safeFileName(null))
    }

    @Test fun namesAreOneLineAndNotTooLong() {
        assertEquals("Meeting notes", RecStore.cleanName("  Meeting\nnotes ").replace("  ", " "))
        assertEquals(RecStore.MAX_NAME, RecStore.cleanName("x".repeat(500)).length)
        assertEquals("", RecStore.cleanName(null))
    }
}
