package org.plentysoftware.recorder

import org.junit.Assert.assertEquals
import org.junit.Test

class RecStoreTest {
    @Test fun durations() {
        assertEquals("0:42", RecStore.duration(42))
        assertEquals("3:15", RecStore.duration(195))
        assertEquals("1:02:03", RecStore.duration(3723))
    }
}
