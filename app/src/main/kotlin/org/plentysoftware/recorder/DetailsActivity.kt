package org.plentysoftware.recorder

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import org.fossify.commons.extensions.setNavigationBarAppearance
import org.fossify.commons.extensions.setStatusBarAppearance
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.plentysoftware.settings.PlentySettingsScreen
import org.plentysoftware.theme.PlentyTheme
import org.plentysoftware.ui.PlentyChoice
import org.plentysoftware.ui.PlentyDialogs
import org.plentysoftware.ui.PlentyTopBar
import org.plentysoftware.ui.PlentyUi
import org.plentysoftware.ui.choose
import org.plentysoftware.ui.showPlenty
import java.util.Date

/**
 * One recording: play it (with its waveform and markers, speed, skipping the quiet bits), its description, what was
 * said (to read, play along with, fix, copy, share or save as subtitles), and everything about how and where it
 * was made. Trim and cut, share, rename and delete are here too.
 */
class DetailsActivity : RecBaseActivity() {
    private val store by lazy { RecStore.get(this) }
    private val prefs by lazy { RecPrefs(this) }
    private lateinit var id: String
    private var r: RecStore.Recording? = null
    private lateinit var top: PlentyTopBar
    private lateinit var scroll: ScrollView
    private lateinit var body: LinearLayout
    private lateinit var playerBox: LinearLayout
    private lateinit var descriptionBox: LinearLayout
    private lateinit var transcriptBox: LinearLayout
    private lateinit var infoBox: LinearLayout
    private lateinit var timeline: TimelineView
    private lateinit var timeText: TextView
    private lateinit var playButton: ImageView
    private var lineViews = ArrayList<Pair<Line, TextView>>()
    private var info: AudioFiles.Info? = null
    private var drawnTranscript = ""
    private var drawnInfo = ""
    private var drawnDescription = ""

    private val storeChanged = { runOnUiThread { refresh() } }
    private val playerChanged = { runOnUiThread { drawPosition() } }
    private val transcriberChanged = { runOnUiThread { drawTranscript(force = false) } }

    /** Saving the transcript as a file: the kind waiting to be saved. */
    private var exportKind = "txt"
    private val saveFile = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri -> if (uri != null) writeExport(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent.getStringExtra(EXTRA_ID) ?: run { finish(); return }
        r = store.get(id) ?: run { finish(); return }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(RecUi.page(this@DetailsActivity)) }
        top = PlentyTopBar(this)
        top.showBack { finish() }
        root.addView(top)
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(28)) }
        scroll = ScrollView(this).apply { addView(body); isFillViewport = true }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(body) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            v.setPadding(dp(16) + bars.left, dp(12), dp(16) + bars.right, dp(28) + bars.bottom)
            insets
        }
        playerBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        descriptionBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        transcriptBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        infoBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(playerBox)
        body.addView(descriptionBox)
        body.addView(transcriptBox)
        body.addView(infoBox)
        setContentView(root)
        buildPlayer()
        refresh()
        loadAudio()
        store.onChange(storeChanged)
        Player.onChange(playerChanged)
        Transcriber.onChange(transcriberChanged)
    }

    override fun onDestroy() {
        store.removeListener(storeChanged)
        Player.removeListener(playerChanged)
        Transcriber.removeListener(transcriberChanged)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        top.colour()
        window.setStatusBarAppearance(PlentyTheme.shownBarColor(this))
        window.setNavigationBarAppearance(RecUi.page(this))
        drawnTranscript = ""
        refresh()
    }

    private fun dp(v: Int) = PlentyUi.dp(this, v)
    private val ink get() = RecUi.ink(this)
    private val muted get() = RecUi.muted(this)
    private val card get() = RecUi.card(this)
    private val accent get() = RecUi.accent(this)
    private val soft get() = RecUi.soft(this)
    private val mine get() = r?.owner?.isEmpty() == true
    private val canEdit get() = r?.let { it.owner.isEmpty() || org.plentysoftware.share.Sharing.canEdit(it.share, it.owner, org.plentysoftware.connect.Connect.client(this).personId) } == true

    private fun refresh() {
        val now = store.get(id)
        if (now == null) {
            finish()
            return
        }
        r = now
        top.setTitle(now.name)
        top.setSubtitle(listOfNotNull(DateFormat.getMediumDateFormat(this).format(Date(now.made)), RecStore.duration(now.seconds)).joinToString(" · "))
        drawActions()
        timeline.markers = now.markers
        drawDescription()
        drawTranscript(force = false)
        drawInfo()
    }

    private var actionsKey = ""

    private fun drawActions() {
        val rec = r ?: return
        val key = "${rec.starred}|$canEdit"
        if (key == actionsKey) return
        actionsKey = key
        top.clearActions()
        if (canEdit) top.addAction(if (rec.starred) R.drawable.rec_ic_star else R.drawable.rec_ic_star_outline, getString(if (rec.starred) R.string.rec_unstar else R.string.rec_star)) {
            store.put(rec.copy(starred = !rec.starred))
        }
        top.addAction(R.drawable.rec_ic_share, getString(R.string.rec_share)) { RecActions.share(this, rec) }
        top.addAction(R.drawable.rec_ic_more, getString(R.string.rec_more)) { more() }
        top.colour()
    }

    private fun more() {
        val rec = r ?: return
        val options = listOfNotNull(
            if (canEdit) getString(R.string.rec_rename) to { RecActions.rename(this, rec) } else null,
            if (mine) getString(R.string.rec_trim_cut) to { TrimActivity.open(this, rec) } else null,
            getString(R.string.rec_send_nearby) to { RecActions.sendNearby(this, rec) },
            if (mine) getString(R.string.rec_where_kept) to { RecActions.where(this, rec) } else null,
            if (mine) getString(R.string.rec_delete) to { RecActions.delete(this, rec) { finish() } } else null,
        )
        AlertDialog.Builder(this).setTitle(rec.name).setItems(options.map { it.first }.toTypedArray()) { _, i -> options[i].second() }.showPlenty(this)
    }

    // ---------------------------------------------------------------- the player

    private fun buildPlayer() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = PlentyUi.rounded(this@DetailsActivity, card, 24)
            setPadding(dp(14), dp(16), dp(14), dp(12))
        }
        timeline = TimelineView(this, accent, PlentyTheme.mix(card, ink, 0.22f), PlentyTheme.readableAccent(0xFFFFB020.toInt(), card, true))
        timeline.onSeek = { ms -> r?.let { Player.open(this, it, ms, Player.playing && Player.currentId == it.id) { p -> toast(p) } } }
        box.addView(timeline, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96)))
        timeText = PlentyUi.text(this, "", 0.85f, muted).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(4)) }
        box.addView(timeText)
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        controls.addView(small(R.drawable.rec_ic_back10, getString(R.string.rec_back_10)) { ensureOpen { Player.seekBy(-10_000) } })
        playButton = ImageView(this).apply {
            setImageResource(R.drawable.rec_ic_play)
            imageTintList = ColorStateList.valueOf(PlentyTheme.onColor(accent))
            background = RecUi.ripple(this@DetailsActivity, accent, 32)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = getString(R.string.rec_play)
            isClickable = true
            setOnClickListener { r?.let { Player.toggle(this@DetailsActivity, it) { p -> toast(p) } } }
        }
        controls.addView(playButton, LinearLayout.LayoutParams(dp(64), dp(64)).apply { marginStart = dp(18); marginEnd = dp(18) })
        controls.addView(small(R.drawable.rec_ic_fwd10, getString(R.string.rec_forward_10)) { ensureOpen { Player.seekBy(10_000) } })
        box.addView(controls, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        val extras = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        extrasRow = extras
        box.addView(extras, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })
        playerBox.addView(box)
        drawExtras()
        drawPosition()
    }

    private var extrasRow: LinearLayout? = null

    private fun drawExtras() {
        val row = extrasRow ?: return
        row.removeAllViews()
        val lp = { LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4); marginEnd = dp(4) } }
        row.addView(RecUi.pill(this, speedText(prefs.speed), false) {
            val speeds = listOf(1f, 1.25f, 1.5f, 1.75f, 2f, 0.75f)
            Player.setSpeed(this, speeds[(speeds.indexOf(prefs.speed).coerceAtLeast(0) + 1) % speeds.size])
            drawExtras()
        }.apply { contentDescription = getString(R.string.rec_speed, speedText(prefs.speed)) }, lp())
        row.addView(RecUi.pill(this, getString(R.string.rec_skip_silence), prefs.skipSilence) {
            Player.setSkipSilence(this, !prefs.skipSilence)
            drawExtras()
        }, lp())
        if (canEdit) row.addView(RecUi.pill(this, getString(R.string.rec_mark), false) { addMarker() }.apply {
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.rec_ic_flag, 0, 0, 0)
            compoundDrawablePadding = dp(6)
            compoundDrawableTintList = ColorStateList.valueOf(currentTextColor)
        }, lp())
    }

    private fun speedText(s: Float) = (if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString()) + "×"

    private fun ensureOpen(then: () -> Unit) {
        val rec = r ?: return
        if (Player.currentId == rec.id) then() else Player.open(this, rec, 0, false) { p -> toast(p) }.also { then() }
    }

    private fun small(icon: Int, description: String, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(ink)
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = description
        background = RecUi.ripple(this@DetailsActivity, card, 24)
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private var lastLine: Line? = null

    private fun drawPosition() {
        val rec = r ?: return
        val here = Player.currentId == rec.id
        val pos = if (here) Player.position.toLong() else 0L
        val len = if (here && Player.length > 0) Player.length.toLong() else rec.seconds * 1000L
        timeline.lengthMs = len
        timeline.positionMs = pos
        timeText.text = if (here && Player.loading) getString(R.string.rec_fetching) else getString(R.string.rec_of, Transcript.clock(pos, false), Transcript.clock(len, false))
        val playing = here && Player.playing
        playButton.setImageResource(if (playing) R.drawable.rec_ic_pause else R.drawable.rec_ic_play)
        playButton.contentDescription = getString(if (playing) R.string.rec_pause else R.string.rec_play)
        // the line being said now stands out
        val now = if (here) rec.transcript.lastOrNull { it.start <= pos } else null
        if (now != lastLine) {
            lastLine = now
            for ((l, v) in lineViews) v.setBackgroundColor(if (l == now && playing) PlentyTheme.mix(card, accent, 0.14f) else 0)
        }
    }

    private fun addMarker() {
        val rec = r ?: return
        val at = if (Player.currentId == rec.id) Player.position.toLong() else 0L
        if (rec.markers.any { Math.abs(it - at) < 500 }) return
        store.put(rec.copy(markers = (rec.markers + at).sorted()))
        toast(getString(R.string.rec_marked_at, Transcript.clock(at, false)))
    }

    /** The waveform, and the file's own details (once, away from the main thread). */
    private fun loadAudio() {
        val rec = r ?: return
        val f = store.fileOf(rec) ?: return
        ensureBackgroundThread {
            val i = AudioFiles.info(f, rec.ext)
            val p = AudioFiles.peaks(this, rec, f)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                info = i
                if (p != null) timeline.peaks = p
                drawnInfo = ""
                drawInfo()
            }
        }
    }

    // ---------------------------------------------------------------- description

    private fun drawDescription() {
        val rec = r ?: return
        val key = "${rec.note}|$canEdit"
        if (key == drawnDescription) return
        drawnDescription = key
        descriptionBox.removeAllViews()
        descriptionBox.addView(RecUi.heading(this, getString(R.string.rec_description)))
        val box = RecUi.cardBox(this)
        val text = rec.note.ifBlank { if (canEdit) getString(R.string.rec_description_add) else getString(R.string.rec_description_none) }
        box.addView(PlentyUi.text(this, text, 1f, if (rec.note.isBlank()) muted else ink).apply {
            setPadding(dp(14), dp(14), dp(14), dp(14))
            if (canEdit) {
                background = RecUi.ripple(this@DetailsActivity, card, 18)
                isClickable = true
                setOnClickListener { RecActions.describe(this@DetailsActivity, rec) }
            }
            setTextIsSelectable(!canEdit)
        })
        descriptionBox.addView(box)
    }

    // ---------------------------------------------------------------- the transcript

    private fun drawTranscript(force: Boolean) {
        val rec = r ?: return
        val busy = Transcriber.busy(this, rec.id)
        val left = Transcriber.pending(this, rec.id)
        val key = "${rec.transcript.hashCode()}|$busy|$left|${prefs.transcription}|${Transcriber.ready(this)}|${Transcriber.problem}|$canEdit"
        if (!force && key == drawnTranscript) return
        drawnTranscript = key
        transcriptBox.removeAllViews()
        lineViews.clear()
        lastLine = null
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(RecUi.heading(this, getString(R.string.rec_transcript)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(PlentyUi.iconButton(this, R.drawable.rec_ic_info, getString(R.string.rec_transcript_about_title), RecUi.textAccent(this)) {
            PlentyDialogs.show(this, getString(R.string.rec_transcript_about_title), getString(R.string.rec_transcript_about), getString(org.fossify.commons.R.string.ok), {})
        })
        transcriptBox.addView(head)
        val box = RecUi.cardBox(this)
        when {
            busy -> {
                box.addView(PlentyUi.text(this, Transcriber.problem ?: if (left > 0) resources.getQuantityString(R.plurals.rec_transcribing_left, left, left) else getString(R.string.rec_transcribing_reading), 0.95f, muted).apply { setPadding(dp(14), dp(14), dp(14), dp(6)) })
                box.addView(android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    isIndeterminate = true
                    indeterminateTintList = ColorStateList.valueOf(accent)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(14), 0, dp(14), dp(6)) })
                box.addView(RecUi.button(this, getString(R.string.rec_transcribe_stop), R.drawable.rec_ic_stop) { Transcriber.stop(this, rec.id) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(12), dp(4), dp(12), dp(12)) })
            }
            rec.transcript.isEmpty() -> {
                box.addView(PlentyUi.text(this, getString(R.string.rec_transcript_none), 0.95f, muted).apply { setPadding(dp(14), dp(14), dp(14), dp(8)) })
                if (canEdit) box.addView(transcribeButton(rec, again = false), LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(12), dp(4), dp(12), dp(12)) })
            }
        }
        // the lines (also while transcription is still adding to them)
        rec.transcript.forEach { l -> box.addView(lineRow(rec, l)) }
        if (rec.transcript.isNotEmpty() && !busy) {
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val hs = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(actions) }
            val lp = { LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) } }
            actions.addView(RecUi.button(this, getString(R.string.rec_copy), R.drawable.rec_ic_copy) { copyTranscript(rec) }, lp())
            actions.addView(RecUi.button(this, getString(R.string.rec_share_text), R.drawable.rec_ic_share) { shareTranscript(rec) }, lp())
            actions.addView(RecUi.button(this, getString(R.string.rec_save_file), R.drawable.rec_ic_download) { exportTranscript(rec) }, lp())
            if (canEdit) actions.addView(transcribeButton(rec, again = true), lp())
            box.addView(hs, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(10), dp(8), dp(10), dp(10)) })
        }
        transcriptBox.addView(box)
        drawPosition()
    }

    private fun transcribeButton(rec: RecStore.Recording, again: Boolean): View = RecUi.button(this, getString(if (again) R.string.rec_transcribe_again else R.string.rec_transcribe), R.drawable.rec_ic_transcript, main = !again) {
        when {
            !prefs.transcription || !Transcriber.ready(this) -> {
                prefs.transcription = true
                prefs.askedTranscription = true
                if (Models.current(this) == null) {
                    toast(R.string.rec_transcribe_needs_model_info)
                    PlentySettingsScreen.open(this, RecSettingsActivity::class.java, RecSettingsActivity.TRANSCRIPTION)
                    return@button
                }
                if (!Native.available(this)) { toast(R.string.rec_native_missing); return@button }
                transcribe(rec, again)
            }
            else -> transcribe(rec, again)
        }
    }

    private fun transcribe(rec: RecStore.Recording, again: Boolean) {
        val go = {
            RecActions.withFile(this, rec) { f -> runOnUiThread { Transcriber.transcribeFile(this, rec, f) } }
        }
        if (again && rec.transcript.isNotEmpty()) {
            PlentyDialogs.show(this, getString(R.string.rec_transcribe_again_title), getString(R.string.rec_transcribe_again_body), getString(R.string.rec_transcribe_again), go, getString(android.R.string.cancel))
        } else go()
    }

    private fun lineRow(rec: RecStore.Recording, l: Line): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(10), dp(6), dp(12), dp(6))
        }
        row.addView(PlentyUi.text(this, Transcript.clock(l.start, false), 0.8f, RecUi.textAccent(this), bold = true).apply {
            background = RecUi.ripple(this@DetailsActivity, soft, 10)
            setPadding(dp(8), dp(4), dp(8), dp(4))
            contentDescription = getString(R.string.rec_play_from, Transcript.clock(l.start, false))
            isClickable = true
            setOnClickListener { Player.open(this@DetailsActivity, rec, l.start, true) { p -> toast(p) } }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10); topMargin = dp(2) })
        val text = PlentyUi.text(this, l.text, 1f).apply {
            setPadding(dp(4), dp(2), dp(4), dp(2))
            if (canEdit) {
                isClickable = true
                setOnClickListener { editLine(rec, l) }
                contentDescription = getString(R.string.rec_line_edit, l.text)
            }
        }
        row.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        lineViews.add(l to text)
        return row
    }

    private fun editLine(rec: RecStore.Recording, l: Line) {
        val field = EditText(this).apply {
            setText(l.text)
            setSelection(l.text.length)
            minLines = 2
            setTextColor(ink)
        }
        val box = FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(field) }
        AlertDialog.Builder(this).setTitle(getString(R.string.rec_line_title, Transcript.clock(l.start, false)))
            .setView(box)
            .setPositiveButton(R.string.rec_save) { _, _ ->
                val t = field.text.toString().replace(Regex("\\s+"), " ").trim()
                val cur = store.get(rec.id) ?: return@setPositiveButton
                val lines = cur.transcript.map { if (it == l) it.copy(text = t) else it }.filter { it.text.isNotBlank() }
                store.put(cur.copy(transcript = lines))
            }
            .setNeutralButton(R.string.rec_line_delete) { _, _ ->
                val cur = store.get(rec.id) ?: return@setNeutralButton
                store.put(cur.copy(transcript = cur.transcript.filter { it != l }))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .showPlenty(this)
    }

    private fun copyTranscript(rec: RecStore.Recording) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(rec.name, Transcript.text(rec.transcript)))
        toast(R.string.rec_copied)
    }

    /** Shares the transcript as text: to Plenty Notes, messages, email, anything that takes text. */
    private fun shareTranscript(rec: RecStore.Recording) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, rec.name)
            .putExtra(Intent.EXTRA_TITLE, rec.name)
            .putExtra(Intent.EXTRA_TEXT, Transcript.text(rec.transcript))
        startActivity(Intent.createChooser(send, getString(R.string.rec_share_text)))
    }

    private fun exportTranscript(rec: RecStore.Recording) {
        PlentyDialogs.choose(this, getString(R.string.rec_save_file), getString(R.string.rec_save_file_info), listOf(
            PlentyChoice(getString(R.string.rec_export_txt), getString(R.string.rec_export_txt_info)) { exportKind = "txt"; saveFile.launch(fileName(rec, "txt")) },
            PlentyChoice(getString(R.string.rec_export_timed), getString(R.string.rec_export_timed_info)) { exportKind = "timed"; saveFile.launch(fileName(rec, "txt")) },
            PlentyChoice(getString(R.string.rec_export_srt), getString(R.string.rec_export_srt_info)) { exportKind = "srt"; saveFile.launch(fileName(rec, "srt")) },
            PlentyChoice(getString(R.string.rec_export_vtt), getString(R.string.rec_export_vtt_info)) { exportKind = "vtt"; saveFile.launch(fileName(rec, "vtt")) },
        ))
    }

    private fun fileName(rec: RecStore.Recording, ext: String) = rec.name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60).ifBlank { "Recording" } + ".$ext"

    private fun writeExport(uri: Uri) {
        val rec = r ?: return
        val text = when (exportKind) {
            "srt" -> Transcript.srt(rec.transcript)
            "vtt" -> Transcript.vtt(rec.transcript)
            "timed" -> Transcript.timedText(rec.transcript)
            else -> Transcript.text(rec.transcript)
        }
        try {
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) }
            toast(R.string.rec_saved)
        } catch (_: Exception) {
            toast(R.string.rec_folder_cant)
        }
    }

    // ---------------------------------------------------------------- details

    private fun drawInfo() {
        val rec = r ?: return
        val i = info
        val key = "${rec.hashCode()}|${i?.rate}|${i?.bitrate}"
        if (key == drawnInfo) return
        drawnInfo = key
        infoBox.removeAllViews()
        infoBox.addView(RecUi.heading(this, getString(R.string.rec_details)))
        val box = RecUi.cardBox(this)
        fun add(icon: Int, title: Int, value: String?, onClick: (() -> Unit)? = null) {
            if (!value.isNullOrBlank()) box.addView(RecUi.row(this, icon, getString(title), value, onClick))
        }
        val format = rec.kind ?: i?.format
        val rate = rec.rate.takeIf { it > 0 } ?: i?.rate ?: 0
        val ch = rec.channels.takeIf { it > 0 } ?: i?.channels ?: 0
        val br = rec.bitrate.takeIf { it > 0 } ?: i?.bitrate?.takeIf { format != RecFormat.WAV && format != RecFormat.FLAC } ?: 0
        add(R.drawable.rec_ic_file, R.string.rec_format, (format?.label ?: rec.ext.uppercase()) + (format?.let { " · " + formatName(it) } ?: ""))
        add(R.drawable.rec_ic_wave, R.string.rec_rate, rate.takeIf { it > 0 }?.let { RecSpec.khz(it) })
        add(R.drawable.rec_ic_channels, R.string.rec_channels, when (ch) { 1 -> getString(R.string.rec_mono); 2 -> getString(R.string.rec_stereo); 0 -> null; else -> ch.toString() })
        add(R.drawable.rec_ic_quality, R.string.rec_bitrate, br.takeIf { it > 0 }?.let { "${(it + 500) / 1000} kbps" })
        add(R.drawable.rec_ic_clock, R.string.rec_duration, RecStore.duration(rec.seconds))
        add(R.drawable.rec_ic_size, R.string.rec_size, android.text.format.Formatter.formatShortFileSize(this, rec.size))
        add(R.drawable.rec_ic_calendar, R.string.rec_created, DateFormat.getLongDateFormat(this).format(Date(rec.made)) + ", " + DateFormat.getTimeFormat(this).format(Date(rec.made)))
        val author = when {
            rec.owner.isNotEmpty() -> org.plentysoftware.connect.Connect.client(this).people.toMap()[rec.owner] ?: rec.author
            else -> rec.author.ifEmpty { getString(R.string.rec_author_you) }
        }
        add(R.drawable.rec_ic_person, R.string.rec_author, author)
        add(R.drawable.rec_ic_phone, R.string.rec_recorded_on, rec.device)
        if (rec.place.isNotEmpty()) add(R.drawable.rec_ic_place, R.string.rec_location, rec.place.replace(",", ", ")) { openMap(rec) }
        if (rec.markers.isNotEmpty()) add(R.drawable.rec_ic_flag, R.string.rec_markers, rec.markers.joinToString("  ") { Transcript.clock(it, false) }) { markers(rec) }
        add(R.drawable.rec_ic_cloud_done, R.string.rec_kept, keptText(rec))
        infoBox.addView(box)
    }

    private fun formatName(f: RecFormat) = getString(when (f) {
        RecFormat.M4A -> R.string.rec_codec_aac
        RecFormat.WAV -> R.string.rec_codec_pcm
        RecFormat.FLAC -> R.string.rec_codec_flac
        RecFormat.MP3 -> R.string.rec_codec_mp3
        RecFormat.THREE_GP -> R.string.rec_codec_amr
    })

    private fun keptText(rec: RecStore.Recording): String {
        val joined = org.plentysoftware.connect.Connect.client(this).isJoined
        val onPhone = store.fileOf(rec) != null
        return when {
            rec.owner.isNotEmpty() -> getString(R.string.rec_kept_theirs)
            rec.local -> getString(R.string.rec_phone_only)
            !joined -> getString(R.string.rec_kept_phone)
            rec.hash.isNotEmpty() && !rec.dirty && onPhone -> getString(R.string.rec_kept_both)
            rec.hash.isNotEmpty() && !rec.dirty -> getString(R.string.rec_on_server_only)
            else -> getString(R.string.rec_waiting)
        } + if (org.plentysoftware.share.Sharing.isShared(rec.share)) " · " + getString(R.string.rec_shared) else ""
    }

    private fun openMap(rec: RecStore.Recording) {
        val (lat, lon) = rec.place.split(",").let { it[0] to it[1] }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(rec.name)})")))
        } catch (_: Exception) {
            toast(R.string.rec_no_map_app)
        }
    }

    /** The markers: jump to one, or take it off. */
    private fun markers(rec: RecStore.Recording) {
        val items = rec.markers.map { getString(R.string.rec_marker_at, Transcript.clock(it, false)) }.toTypedArray()
        AlertDialog.Builder(this).setTitle(R.string.rec_markers)
            .setItems(items) { _, i -> Player.open(this, rec, rec.markers[i], true) { p -> toast(p) } }
            .apply {
                if (canEdit) setNeutralButton(R.string.rec_markers_remove) { _, _ ->
                    val names = rec.markers.map { Transcript.clock(it, false) }.toTypedArray()
                    val keep = BooleanArray(names.size) { true }
                    AlertDialog.Builder(this@DetailsActivity).setTitle(R.string.rec_markers_remove)
                        .setMultiChoiceItems(names, keep) { _, i, on -> keep[i] = on }
                        .setPositiveButton(R.string.rec_save) { _, _ ->
                            val cur = store.get(rec.id) ?: return@setPositiveButton
                            store.put(cur.copy(markers = cur.markers.filterIndexed { i, _ -> keep.getOrElse(i) { true } }))
                        }
                        .setNegativeButton(android.R.string.cancel, null)
                        .showPlenty(this@DetailsActivity)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .showPlenty(this)
    }

    companion object {
        const val EXTRA_ID = "id"

        fun open(a: android.app.Activity, id: String) = a.startActivity(Intent(a, DetailsActivity::class.java).putExtra(EXTRA_ID, id))
    }
}
