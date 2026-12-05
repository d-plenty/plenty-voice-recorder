package org.plentysoftware.recorder

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.fossify.commons.extensions.setNavigationBarAppearance
import org.fossify.commons.extensions.setStatusBarAppearance
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.plentysoftware.theme.PlentyTheme
import org.plentysoftware.ui.PlentyChoice
import org.plentysoftware.ui.PlentyDialogs
import org.plentysoftware.ui.PlentyTopBar
import org.plentysoftware.ui.PlentyUi
import org.plentysoftware.ui.choose
import java.io.File
import java.util.UUID

/**
 * Trim (keep only the part picked) or Cut (take the part picked out) a recording. The part is picked with the two
 * handles on the waveform, and can be played first. The result is saved as a new recording, or replaces this one
 * (which then goes to the recycle bin for 30 days, so nothing's lost by mistake). The transcript and markers move
 * with the sound.
 */
class TrimActivity : RecBaseActivity() {
    private val store by lazy { RecStore.get(this) }
    private lateinit var r: RecStore.Recording
    private lateinit var top: PlentyTopBar
    private lateinit var timeline: TimelineView
    private lateinit var range: TextView
    private lateinit var modeRow: LinearLayout
    private lateinit var result: TextView
    private var cut = false
    private var file: File? = null
    private var busy = false
    private val playerChanged = { runOnUiThread { drawPosition() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        r = intent.getStringExtra(EXTRA_ID)?.let { store.get(it) } ?: run { finish(); return }
        cut = savedInstanceState?.getBoolean("cut") ?: false
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(RecUi.page(this@TrimActivity)) }
        top = PlentyTopBar(this)
        top.setTitle(getString(R.string.rec_trim_cut))
        top.setSubtitle(r.name)
        top.showBack { finish() }
        root.addView(top)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(20)) }
        modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        col.addView(modeRow)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = PlentyUi.rounded(this@TrimActivity, RecUi.card(this@TrimActivity), 24)
            setPadding(dp(14), dp(16), dp(14), dp(14))
        }
        timeline = TimelineView(this, RecUi.accent(this), PlentyTheme.mix(RecUi.card(this), RecUi.ink(this), 0.22f), PlentyTheme.readableAccent(0xFFFFB020.toInt(), RecUi.card(this), true))
        timeline.lengthMs = r.seconds * 1000L
        val start = savedInstanceState?.getLong("from") ?: 0L
        val end = savedInstanceState?.getLong("to") ?: timeline.lengthMs
        timeline.selection = start..end
        timeline.markers = r.markers
        timeline.onSelection = { drawRange() }
        timeline.onSeek = { ms -> Player.open(this, r, ms, false) { p -> toast(p) } }
        box.addView(timeline, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(120)))
        range = PlentyUi.text(this, "", 0.95f, RecUi.ink(this), bold = true).apply { gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(2)) }
        box.addView(range)
        result = PlentyUi.text(this, "", 0.85f, RecUi.muted(this)).apply { gravity = Gravity.CENTER }
        box.addView(result)
        val nudges = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val lp = { LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4); marginEnd = dp(4) } }
        nudges.addView(RecUi.button(this, getString(R.string.rec_trim_start_here)) { setEdge(true) }, lp())
        nudges.addView(RecUi.button(this, getString(R.string.rec_trim_play), R.drawable.rec_ic_play) { playPart() }, lp())
        nudges.addView(RecUi.button(this, getString(R.string.rec_trim_end_here)) { setEdge(false) }, lp())
        box.addView(android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(nudges) },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12); gravity = Gravity.CENTER_HORIZONTAL })
        col.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        col.addView(PlentyUi.text(this, getString(R.string.rec_trim_hint), 0.85f, RecUi.muted(this)).apply { setPadding(dp(8), dp(12), dp(8), dp(4)) })
        col.addView(RecUi.button(this, getString(R.string.rec_trim_save), R.drawable.rec_ic_tick, main = true) { save() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
        root.addView(ScrollView(this).apply { addView(col) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(col) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            v.setPadding(dp(16) + bars.left, dp(14), dp(16) + bars.right, dp(20) + bars.bottom)
            insets
        }
        setContentView(root)
        drawMode()
        drawRange()
        Player.onChange(playerChanged)
        // the sound on this phone (fetched first if need be), and its waveform
        RecActions.withFile(this, r) { f ->
            val p = AudioFiles.peaks(this, r, f)
            runOnUiThread {
                file = f
                if (p != null) timeline.peaks = p
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("cut", cut)
        timeline.selection?.let { outState.putLong("from", it.first); outState.putLong("to", it.last) }
    }

    override fun onDestroy() {
        Player.removeListener(playerChanged)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        top.colour()
        window.setStatusBarAppearance(PlentyTheme.shownBarColor(this))
        window.setNavigationBarAppearance(RecUi.page(this))
    }

    private fun dp(v: Int) = PlentyUi.dp(this, v)

    private fun drawMode() {
        modeRow.removeAllViews()
        val lp = { LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4); marginEnd = dp(4) } }
        modeRow.addView(RecUi.pill(this, getString(R.string.rec_trim), !cut) { cut = false; drawMode(); drawRange() }, lp())
        modeRow.addView(RecUi.pill(this, getString(R.string.rec_cut), cut) { cut = true; drawMode(); drawRange() }, lp())
        timeline.selectionIsCut = cut
    }

    private fun drawRange() {
        val s = timeline.selection ?: return
        range.text = getString(R.string.rec_trim_range, Transcript.clock(s.first, true), Transcript.clock(s.last, true))
        val left = if (cut) timeline.lengthMs - (s.last - s.first) else s.last - s.first
        result.text = getString(if (cut) R.string.rec_cut_result else R.string.rec_trim_result, Transcript.clock(left, false))
    }

    private fun drawPosition() {
        if (Player.currentId == r.id) timeline.positionMs = Player.position.toLong()
        val s = timeline.selection
        // playing the part picked stops at its end
        if (s != null && playingPart && Player.playing && Player.position >= s.last) {
            Player.pause()
            playingPart = false
        }
    }

    private var playingPart = false

    private fun playPart() {
        val s = timeline.selection ?: return
        playingPart = true
        Player.open(this, r, s.first, true) { p -> toast(p) }
    }

    /** Moves the start (or end) of the part picked to where the player is. */
    private fun setEdge(start: Boolean) {
        val s = timeline.selection ?: return
        val at = if (Player.currentId == r.id) Player.position.toLong() else timeline.positionMs
        timeline.selection = if (start) at.coerceAtMost(s.last - 500).coerceAtLeast(0)..s.last else s.first..at.coerceAtLeast(s.first + 500).coerceAtMost(timeline.lengthMs)
        drawRange()
    }

    private fun save() {
        if (busy) return
        val s = timeline.selection ?: return
        val f = file ?: run { toast(R.string.rec_fetching); return }
        val left = if (cut) timeline.lengthMs - (s.last - s.first) else s.last - s.first
        if (left < 1000) {
            toast(R.string.rec_trim_too_short)
            return
        }
        PlentyDialogs.choose(this, getString(R.string.rec_trim_save), null, listOf(
            PlentyChoice(getString(R.string.rec_trim_as_copy), getString(R.string.rec_trim_as_copy_info)) { make(f, s, replace = false) },
            PlentyChoice(getString(R.string.rec_trim_replace), getString(R.string.rec_trim_replace_info)) { make(f, s, replace = true) },
        ))
    }

    private fun make(src: File, s: LongRange, replace: Boolean) {
        busy = true
        Player.stop()
        toast(R.string.rec_trim_working)
        val spec = RecSpec(
            format = r.kind ?: RecFormat.M4A,
            quality = if (r.bitrate in 1..96_000) "standard" else "high",
        )
        ensureBackgroundThread {
            val newId = UUID.randomUUID().toString()
            val dest = File(store.dir, RecStore.fileName(newId, spec.format.ext))
            val ok = AudioFiles.edit(this, src, dest, spec, s.first, s.last, keep = !cut) { }
            runOnUiThread {
                busy = false
                if (!ok) {
                    toast(R.string.rec_trim_failed)
                    return@runOnUiThread
                }
                val seconds = RecStore.durationOf(dest) ?: 0
                val made = RecStore.Recording(
                    id = newId,
                    name = if (replace) r.name else getString(if (cut) R.string.rec_cut_name else R.string.rec_trim_name, r.name).take(RecStore.MAX_NAME),
                    file = dest.name, ext = spec.format.ext, seconds = seconds,
                    made = if (!cut) r.made + s.first else r.made, size = dest.length(),
                    starred = r.starred, note = r.note,
                    transcript = Transcript.edited(r.transcript, s.first, s.last, keep = !cut),
                    markers = Transcript.editedMarkers(r.markers, s.first, s.last, keep = !cut),
                    format = spec.format.id, rate = AudioFiles.info(dest, spec.format.ext)?.rate ?: r.rate,
                    channels = AudioFiles.info(dest, spec.format.ext)?.channels ?: r.channels,
                    bitrate = if (spec.format == RecFormat.WAV || spec.format == RecFormat.FLAC) 0 else r.bitrate,
                    author = r.author, device = r.device, place = r.place,
                    share = r.share, local = r.local,
                )
                store.put(made)
                // the original goes to the recycle bin (30 days), so a mistake can be put right
                if (replace) store.delete(r.id)
                org.plentysoftware.connect.ConnectSync.soon(this)
                toast(if (replace) R.string.rec_trim_replaced else R.string.rec_trim_saved)
                DetailsActivity.open(this, newId)
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_ID = "id"

        fun open(a: Activity, r: RecStore.Recording) = a.startActivity(Intent(a, TrimActivity::class.java).putExtra(EXTRA_ID, r.id))
    }
}
