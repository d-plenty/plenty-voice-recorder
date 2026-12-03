package org.plentysoftware.recorder

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Two phones changed the same recording (one renamed it, the other added a note): each detail takes the side that
 * changed it since the server last had it ([base]), so neither change is lost. If both changed the same detail,
 * this phone's goes (it's the one being saved now).
 */
object RecMerge {
    fun merge(base: JsonObject?, ours: JsonObject, theirs: JsonObject): JsonObject {
        val keys = LinkedHashSet<String>().apply { addAll(theirs.keys); addAll(ours.keys) }
        val out = LinkedHashMap<String, JsonElement>()
        for (k in keys) {
            val o = ours[k]
            val t = theirs[k]
            val b = base?.get(k)
            out[k] = when {
                o == null -> t ?: continue
                t == null -> o
                base == null -> o // nothing to compare with: this phone's, as before
                o != b -> o // changed here
                else -> t // not changed here: theirs (changed or not)
            }
        }
        return JsonObject(out)
    }
}
