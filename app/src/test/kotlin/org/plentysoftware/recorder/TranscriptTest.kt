package org.plentysoftware.recorder

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptTest {
    private val lines = Transcript.append(emptyList(), listOf(
        Line(0, 2000, " Hello there."),
        Line(2000, 5500, "[BLANK_AUDIO]"),
        Line(5500, 9000, " This is   a test. "),
        Line(65_000, 3_725_123, "Long one"),
    ))

    @Test fun madeUpNotesAndBlankLinesGo() {
        assertEquals(listOf("Hello there.", "This is a test.", "Long one"), lines.map { it.text })
        assertEquals("", Transcript.clean(" (music) [Music] ... "))
        assertEquals("Okay so", Transcript.clean(" Okay (laughter) so"))
    }

    @Test fun plainAndTimedText() {
        assertEquals("Hello there.\nThis is a test.\nLong one", Transcript.text(lines))
        assertEquals("[0:00] Hello there.\n[0:05] This is a test.\n[1:05] Long one", Transcript.timedText(lines))
    }

    @Test fun subtitles() {
        val srt = Transcript.srt(lines)
        assertTrue(srt.startsWith("1\n00:00:00,000 --> 00:00:02,000\nHello there.\n"))
        assertTrue(srt.contains("3\n00:01:05,000 --> 01:02:05,123\nLong one\n"))
        val vtt = Transcript.vtt(lines)
        assertTrue(vtt.startsWith("WEBVTT\n\n00:00:00.000 --> 00:00:02.000\nHello there.\n"))
    }

    @Test fun clocks() {
        assertEquals("0:00", Transcript.clock(0, false))
        assertEquals("1:02:03", Transcript.clock(3_723_000, false))
        assertEquals("0:05.4", Transcript.clock(5_400, true))
        assertEquals("00:00:01,005", Transcript.stamp(1005, ','))
    }

    @Test fun cuttingMovesTheTranscriptAndMarkers() {
        val cut = Transcript.edited(lines, 1000, 6000, keep = false)
        assertEquals(listOf(Line(0, 1000, "Hello there."), Line(1000, 4000, "This is a test."), Line(60_000, 3_720_123, "Long one")), cut)
        assertEquals(listOf(500L, 2000L), Transcript.editedMarkers(listOf(500, 1500, 7000), 1000, 6000, keep = false))
    }

    @Test fun trimmingKeepsOnlyThePart() {
        val trim = Transcript.edited(lines, 1000, 6000, keep = true)
        assertEquals(listOf(Line(0, 1000, "Hello there."), Line(4500, 5000, "This is a test.")), trim)
        assertEquals(listOf(500L), Transcript.editedMarkers(listOf(500, 1500, 7000), 1000, 6000, keep = true))
        assertNull(Transcript.moved(7000, 1000, 6000, keep = true))
    }

    @Test fun searchFindsWhatWasSaid() {
        assertEquals("This is a test.", Transcript.find(lines, "TEST")?.text)
        assertNull(Transcript.find(lines, "missing"))
        assertNull(Transcript.find(lines, " "))
    }

    @Test fun transcriptsStayWithinTheirSize() {
        val big = (0 until 2000).map { Line(it * 1000L, it * 1000L + 900, "x".repeat(300)) }
        val kept = Transcript.append(emptyList(), big)
        assertTrue(kept.sumOf { it.text.length } <= Transcript.MAX_CHARS)
    }

    @Test fun twoPhonesChangingTheTranscriptAndTheNameKeepBoth() {
        val base = Json.parseToJsonElement("""{"name":"A","transcript":[[0,1000,"hi"]],"markers":[]}""") as JsonObject
        val ours = Json.parseToJsonElement("""{"name":"A","transcript":[[0,1000,"hello"]],"markers":[]}""") as JsonObject
        val theirs = Json.parseToJsonElement("""{"name":"B","transcript":[[0,1000,"hi"]],"markers":[500]}""") as JsonObject
        val m = RecMerge.merge(base, ours, theirs)
        assertEquals("\"B\"", m["name"].toString())
        assertEquals("""[[0,1000,"hello"]]""", m["transcript"].toString())
        assertEquals("[500]", m["markers"].toString())
    }
}
