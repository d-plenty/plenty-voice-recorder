package org.plentysoftware.recorder

/**
 * What was said in a recording: lines of text, each with when it starts and ends (milliseconds into the
 * recording). Lines can be edited or deleted; their times stay so the transcript can still be played along with,
 * or saved as subtitles.
 */
data class Line(val start: Long, val end: Long, val text: String)

object Transcript {
    /** The most a transcript keeps (about ten hours of talking): anything past it isn't added. */
    const val MAX_CHARS = 400_000

    /** All of it as one piece of text, a paragraph a line. */
    fun text(lines: List<Line>): String = lines.joinToString("\n") { it.text.trim() }.trim()

    /** Plain text with each line's time first: "[0:12] So the plan is…" */
    fun timedText(lines: List<Line>): String = lines.joinToString("\n") { "[${clock(it.start, false)}] ${it.text.trim()}" }

    /** SubRip subtitles (.srt). */
    fun srt(lines: List<Line>): String = lines.filter { it.text.isNotBlank() }.mapIndexed { i, l ->
        "${i + 1}\n${stamp(l.start, ',')} --> ${stamp(maxOf(l.end, l.start + 500), ',')}\n${l.text.trim()}\n"
    }.joinToString("\n")

    /** WebVTT subtitles (.vtt). */
    fun vtt(lines: List<Line>): String = "WEBVTT\n\n" + lines.filter { it.text.isNotBlank() }.joinToString("\n") { l ->
        "${stamp(l.start, '.')} --> ${stamp(maxOf(l.end, l.start + 500), '.')}\n${l.text.trim()}\n"
    }

    /** 00:01:02,345 */
    fun stamp(ms: Long, sep: Char): String {
        val t = maxOf(0, ms)
        return "%02d:%02d:%02d%c%03d".format(t / 3_600_000, (t / 60_000) % 60, (t / 1000) % 60, sep, t % 1000)
    }

    /** 1:02 or 1:02:03 (with tenths if [tenths]). */
    fun clock(ms: Long, tenths: Boolean): String {
        val t = maxOf(0, ms)
        val h = t / 3_600_000
        val m = (t / 60_000) % 60
        val s = (t / 1000) % 60
        val base = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
        return if (tenths) "$base.${(t / 100) % 10}" else base
    }

    /**
     * Tidies what transcription gives back: no "[BLANK_AUDIO]" or "(music)" style notes, no repeated spaces,
     * no lines that are only punctuation.
     */
    fun clean(text: String): String {
        val t = text
            .replace(Regex("\\[[^\\]]{0,40}]"), " ")
            .replace(Regex("\\((?i:music|silence|blank[_ ]audio|inaudible|no speech|applause|laughter|noise)\\)"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (t.none { it.isLetterOrDigit() }) "" else t
    }

    /** Adds new lines after the ones there (each piece of a recording is transcribed in turn), within the maximum. */
    fun append(lines: List<Line>, more: List<Line>): List<Line> {
        var total = lines.sumOf { it.text.length }
        val out = ArrayList(lines)
        for (l in more) {
            val t = clean(l.text)
            if (t.isEmpty()) continue
            if (total + t.length > MAX_CHARS) break
            out.add(l.copy(text = t))
            total += t.length
        }
        return out.sortedBy { it.start }
    }

    /** Whether any line has [query] in it, and the first line that does. */
    fun find(lines: List<Line>, query: String): Line? = if (query.isBlank()) null else lines.firstOrNull { it.text.contains(query, true) }

    // ---------------------------------------------------------------- trimming and cutting

    /**
     * After cutting [from]..[to] (ms) out of a recording: where a moment ends up, or null if it was in the part cut
     * out. [keep] the other way round: only [from]..[to] is kept (Trim).
     */
    fun moved(t: Long, from: Long, to: Long, keep: Boolean): Long? = if (keep) {
        if (t < from || t > to) null else t - from
    } else {
        when {
            t < from -> t
            t >= to -> t - (to - from)
            else -> null
        }
    }

    /** The transcript after a trim or cut: lines in the part removed go, lines across its edge are shortened. */
    fun edited(lines: List<Line>, from: Long, to: Long, keep: Boolean): List<Line> = lines.mapNotNull { l ->
        if (keep) {
            if (l.end <= from || l.start >= to) null
            else Line(maxOf(l.start, from) - from, minOf(l.end, to) - from, l.text)
        } else {
            when {
                l.end <= from -> l
                l.start >= to -> l.copy(start = l.start - (to - from), end = l.end - (to - from))
                l.start >= from && l.end <= to -> null
                // across an edge: kept, its time squeezed to what's left
                else -> {
                    val s = moved(l.start, from, to, false) ?: from
                    val e = moved(l.end, from, to, false) ?: from
                    Line(s, maxOf(s, e), l.text)
                }
            }
        }
    }

    /** Markers after a trim or cut (ones in the part removed go). */
    fun editedMarkers(marks: List<Long>, from: Long, to: Long, keep: Boolean): List<Long> =
        marks.mapNotNull { moved(it, from, to, keep) }.distinct().sorted()
}
