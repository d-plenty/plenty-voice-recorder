package org.plentysoftware.recorder

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class RecMergeTest {
    private fun j(s: String) = Json.parseToJsonElement(s) as JsonObject

    @Test fun eachPhonesChangeIsKept() {
        val base = j("""{"name":"Meeting","note":"","starred":false}""")
        val ours = j("""{"name":"Board meeting","note":"","starred":false}""") // renamed here
        val theirs = j("""{"name":"Meeting","note":"Minutes for Sam","starred":true}""") // note and star there
        assertEquals(j("""{"name":"Board meeting","note":"Minutes for Sam","starred":true}"""), RecMerge.merge(base, ours, theirs))
    }

    @Test fun bothChangedTheSameDetailThisPhoneWins() {
        val base = j("""{"name":"Meeting"}""")
        assertEquals(j("""{"name":"Ours"}"""), RecMerge.merge(base, j("""{"name":"Ours"}"""), j("""{"name":"Theirs"}""")))
    }

    @Test fun nothingChangedHereTakesTheirs() {
        val base = j("""{"name":"Meeting","note":"a"}""")
        assertEquals(j("""{"name":"Meeting","note":"b"}"""), RecMerge.merge(base, base, j("""{"name":"Meeting","note":"b"}""")))
    }

    @Test fun noBaseMeansThisPhonesAsBefore() {
        assertEquals(j("""{"name":"Ours","note":"x"}"""), RecMerge.merge(null, j("""{"name":"Ours"}"""), j("""{"name":"Theirs","note":"x"}""")))
    }
}
