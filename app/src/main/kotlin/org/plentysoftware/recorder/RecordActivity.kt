package org.plentysoftware.recorder

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.fossify.commons.extensions.setNavigationBarAppearance
import org.fossify.commons.extensions.setStatusBarAppearance
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.PERMISSION_POST_NOTIFICATIONS
import org.fossify.commons.helpers.PERMISSION_RECORD_AUDIO
import org.plentysoftware.settings.PlentySettingsScreen
import org.plentysoftware.theme.PlentyTheme
import org.plentysoftware.ui.PlentyDialogs
import org.plentysoftware.ui.PlentyTopBar
import org.plentysoftware.ui.PlentyUi

/**
 * The recording screen. Before it starts: what this recording will be made as (format, sample rate, mono or stereo,
 * microphone, quality, transcription), each changeable just for this one, and a big Record button. While it records:
 * the time, the sound as you speak, what's been said so far, Mark, and Discard, Pause and Save.
 */
class RecordActivity : RecBaseActivity() {
    private val prefs by lazy { RecPrefs(this) }
    private lateinit var root: LinearLayout
    private lateinit var top: PlentyTopBar
    private val changed = { runOnUiThread { update() } }
    private val transcriberChanged = { runOnUiThread { updateTranscript() } }

    /** This recording's choices (the defaults from Settings to start with). */
    private var spec = RecSpec()
    private var mic = Mics.AUTO
    private var transcribe = false

    // the recording view
    private var status: TextView? = null
    private var dot: View? = null
    private var time: TextView? = null
    private var wave: WaveView? = null
    private var pauseButton: ImageView? = null
    private var markButton: TextView? = null
    private var transcriptBox: LinearLayout? = null
    private var transcriptText: TextView? = null
    private var transcriptScroll: ScrollView? = null
    private var transcribePill: LinearLayout? = null
    private var specChip: TextView? = null
    private var shown = "" // "ready" or "recording"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        spec = savedInstanceState?.getString("spec")?.let { decode(it) } ?: prefs.spec
        mic = savedInstanceState?.getString("mic") ?: prefs.mic
        transcribe = savedInstanceState?.getBoolean("transcribe") ?: (prefs.transcription && prefs.transcribeOnStart)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(RecUi.page(this@RecordActivity)) }
        top = PlentyTopBar(this)
        top.setTitle(getString(R.string.rec_new_recording))
        top.showBack { onBackPressedCompat().let { if (!it) finish() } }
        root.addView(top)
        setContentView(root)
        Recorder.onChange(changed)
        Transcriber.onChange(transcriberChanged)
        if (prefs.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val startNow = intent.getBooleanExtra(EXTRA_START, false) || prefs.startStraightAway
        if (Recorder.state == Recorder.State.IDLE) {
            if (savedInstanceState == null) Recorder.name = RecStore.get(this).nextName(getString(R.string.rec_recording_word))
            if (startNow && savedInstanceState == null) begin() else if (!prefs.askedTranscription && savedInstanceState == null) askTranscription()
        }
        update()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("spec", encode(spec))
        outState.putString("mic", mic)
        outState.putBoolean("transcribe", transcribe)
    }

    private fun encode(s: RecSpec) = "${s.format.id}|${s.rate}|${s.channels}|${s.quality}"
    private fun decode(t: String): RecSpec? = t.split("|").takeIf { it.size == 4 }?.let {
        RecSpec(RecFormat.of(it[0]), it[1].toIntOrNull() ?: RecFormat.DEFAULT_RATE, it[2].toIntOrNull() ?: 1, it[3])
    }

    override fun onDestroy() {
        Recorder.removeListener(changed)
        Transcriber.removeListener(transcriberChanged)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        top.colour()
        window.setStatusBarAppearance(PlentyTheme.shownBarColor(this))
        window.setNavigationBarAppearance(RecUi.page(this))
        // back from Settings: the defaults may have changed, and a model may be there now
        if (Recorder.state == Recorder.State.IDLE && shown == "ready") {
            if (prefs.transcription && !transcribeTouched) transcribe = prefs.transcribeOnStart
            shown = ""
        }
        update()
    }

    private fun dp(v: Int) = PlentyUi.dp(this, v)
    private val ink get() = RecUi.ink(this)
    private val muted get() = RecUi.muted(this)
    private val card get() = RecUi.card(this)
    private val accent get() = RecUi.accent(this)
    private val soft get() = RecUi.soft(this)

    // ---------------------------------------------------------------- starting

    private fun begin() {
        handlePermission(PERMISSION_RECORD_AUDIO) { granted ->
            if (!granted) {
                toast(R.string.rec_needs_mic)
                return@handlePermission
            }
            handlePermission(PERMISSION_POST_NOTIFICATIONS) {
                Recorder.start(this, spec, transcribe && prefs.transcription, mic)
                // location was switched on but not allowed (or allowed only once): asked again for next time
                if (prefs.location) askLocation()
            }
        }
    }

    private fun askLocation() {
        val fine = Manifest.permission.ACCESS_FINE_LOCATION
        val coarse = Manifest.permission.ACCESS_COARSE_LOCATION
        if (androidx.core.content.ContextCompat.checkSelfPermission(this, coarse) == android.content.pm.PackageManager.PERMISSION_GRANTED) return
        androidx.core.app.ActivityCompat.requestPermissions(this, arrayOf(fine, coarse), 41)
    }

    /** The first time: would you like recordings transcribed? */
    private fun askTranscription() {
        PlentyDialogs.show(this, getString(R.string.rec_ask_transcribe_title), getString(R.string.rec_ask_transcribe_body),
            getString(R.string.rec_ask_transcribe_yes), {
                prefs.askedTranscription = true
                prefs.transcription = true
                transcribe = prefs.transcribeOnStart
                shown = ""
                update()
                if (Models.current(this) == null) PlentySettingsScreen.open(this, RecSettingsActivity::class.java, RecSettingsActivity.TRANSCRIPTION)
            }, getString(R.string.rec_ask_transcribe_no), {
                prefs.askedTranscription = true
                prefs.transcription = false
                transcribe = false
                shown = ""
                update()
            })
    }

    private var transcribeTouched = false

    // ---------------------------------------------------------------- the screen

    private fun update() {
        val st = Recorder.state
        if (st != Recorder.State.IDLE) wasGoing = true
        if (st == Recorder.State.IDLE && !isFinishing) {
            val p = Recorder.problem
            if (p == Recorder.Problem.NO_ROOM || p == Recorder.Problem.MIC_BUSY || p == Recorder.Problem.NO_MP3 || p == Recorder.Problem.FAILED && !wasGoing) {
                Recorder.problem = null
                toast(when (p) {
                    Recorder.Problem.NO_ROOM -> R.string.rec_no_room
                    Recorder.Problem.NO_MP3 -> R.string.rec_native_missing
                    Recorder.Problem.FAILED -> R.string.rec_cant_start
                    else -> R.string.rec_mic_busy
                }, android.widget.Toast.LENGTH_LONG)
            }
            if (wasGoing) {
                // saved from the notification, or stopped by itself (it said why in a notification)
                finish()
                return
            }
            if (shown != "ready") showReady()
            return
        }
        if (shown != "recording") showRecording()
        status?.text = getString(when {
            st == Recorder.State.RECORDING -> R.string.rec_recording
            st == Recorder.State.PAUSED && Recorder.pausedFor == Recorder.Why.CALL -> R.string.rec_paused_call
            st == Recorder.State.PAUSED && Recorder.pausedFor == Recorder.Why.MIC_TAKEN -> R.string.rec_paused_mic
            else -> R.string.rec_paused
        })
        dot?.visibility = if (st == Recorder.State.RECORDING) View.VISIBLE else View.INVISIBLE
        val ms = Recorder.elapsed()
        time?.text = Transcript.clock(ms, true)
        time?.contentDescription = RecStore.duration((ms / 1000).toInt())
        pauseButton?.setImageResource(if (st == Recorder.State.RECORDING) R.drawable.rec_ic_pause else R.drawable.rec_ic_mic)
        pauseButton?.contentDescription = getString(if (st == Recorder.State.RECORDING) R.string.rec_pause else R.string.rec_carry_on)
        wave?.levels = synchronized(Recorder.levels) { Recorder.levels.toList() }
        val marks = synchronized(Recorder.markers) { Recorder.markers.size }
        markButton?.text = if (marks == 0) getString(R.string.rec_mark) else getString(R.string.rec_mark_n, marks)
        specChip?.text = listOfNotNull(Recorder.spec.describe(getString(R.string.rec_mono), getString(R.string.rec_stereo)), Recorder.micName).joinToString(" · ")
        updateTranscriptToggle()
    }

    private var wasGoing = false

    /** Before recording: the choices for this recording, and Record. */
    private fun showReady() {
        shown = "ready"
        clearBody()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(16)) }

        col.addView(PlentyUi.text(this, getString(R.string.rec_name), 0.85f, muted).apply { setPadding(dp(4), dp(4), 0, dp(6)) })
        col.addView(nameField(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))

        col.addView(RecUi.heading(this, getString(R.string.rec_this_recording)))
        val opts = RecUi.cardBox(this)
        opts.addView(RecUi.row(this, R.drawable.rec_ic_file, getString(R.string.rec_format), spec.format.label + " · " + formatLine(spec.format)) {
            RecUi.pick(this, getString(R.string.rec_format), RecFormat.entries.map { it to "${it.label}: ${formatLine(it)}" }, spec.format) {
                spec = spec.copy(format = it)
                showReady()
            }
        })
        if (spec.format.hasQuality) opts.addView(RecUi.row(this, R.drawable.rec_ic_quality, getString(R.string.rec_quality),
            getString(if (spec.quality == "high") R.string.rec_quality_high else R.string.rec_quality_standard) + " · " + "${spec.bitrate() / 1000} kbps") {
            RecUi.pick(this, getString(R.string.rec_quality), listOf("high" to getString(R.string.rec_quality_high), "standard" to getString(R.string.rec_quality_standard)), spec.quality) {
                spec = spec.copy(quality = it)
                showReady()
            }
        })
        if (spec.format.hasRate) {
            opts.addView(RecUi.row(this, R.drawable.rec_ic_wave, getString(R.string.rec_rate), RecSpec.khz(spec.rate)) {
                RecUi.pick(this, getString(R.string.rec_rate), RecFormat.RATES.map { it to rateLabel(it) }, spec.rate) {
                    spec = spec.copy(rate = it)
                    showReady()
                }
            })
            opts.addView(RecUi.row(this, R.drawable.rec_ic_channels, getString(R.string.rec_channels), getString(if (spec.channels == 2) R.string.rec_stereo else R.string.rec_mono)) {
                RecUi.pick(this, getString(R.string.rec_channels), listOf(1 to getString(R.string.rec_mono_long), 2 to getString(R.string.rec_stereo_long)), spec.channels) {
                    spec = spec.copy(channels = it)
                    showReady()
                }
            })
        } else {
            opts.addView(RecUi.row(this, R.drawable.rec_ic_wave, getString(R.string.rec_rate), getString(R.string.rec_3gp_fixed), null))
        }
        val mics = Mics.choices(this)
        if (mics.none { it.first == mic }) mic = Mics.AUTO
        opts.addView(RecUi.row(this, R.drawable.rec_ic_mic, getString(R.string.rec_microphone), mics.firstOrNull { it.first == mic }?.second) {
            RecUi.pick(this, getString(R.string.rec_microphone), Mics.choices(this), mic) {
                mic = it
                showReady()
            }
        })
        col.addView(opts)
        if (mic == "bluetooth" && spec.format.hasRate) col.addView(note(getString(R.string.rec_bluetooth_note)))

        // transcription
        if (prefs.transcription) {
            col.addView(RecUi.heading(this, getString(R.string.rec_transcription)))
            val t = RecUi.cardBox(this)
            val ready = Transcriber.ready(this)
            if (ready) {
                t.addView(RecUi.row(this, R.drawable.rec_ic_transcript, getString(R.string.rec_transcribe_this),
                    getString(if (transcribe) R.string.rec_transcribe_this_on else R.string.rec_transcribe_this_off, Models.current(this)?.name ?: "")) {
                    transcribe = !transcribe
                    transcribeTouched = true
                    showReady()
                }.also { (it as LinearLayout).addView(switchDot(transcribe)) })
            } else {
                t.addView(RecUi.row(this, R.drawable.rec_ic_download, getString(R.string.rec_transcribe_needs_model), getString(R.string.rec_transcribe_needs_model_info)) {
                    PlentySettingsScreen.open(this, RecSettingsActivity::class.java, RecSettingsActivity.TRANSCRIPTION)
                })
            }
            col.addView(t)
        }

        col.addView(RecUi.button(this, getString(R.string.rec_change_defaults), R.drawable.rec_ic_settings) {
            PlentySettingsScreen.open(this, RecSettingsActivity::class.java, RecSettingsActivity.RECORDING)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16); gravity = Gravity.CENTER_HORIZONTAL })

        addScroll(col)
        // the Record button stays at the bottom
        val foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        foot.addView(round(R.drawable.rec_ic_mic, getString(R.string.rec_record), accent, PlentyTheme.onColor(accent), 84) { begin() })
        foot.addView(PlentyUi.text(this, getString(R.string.rec_tap_to_start), 0.85f, muted).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
        addFoot(foot)
    }

    private fun formatLine(f: RecFormat) = getString(when (f) {
        RecFormat.M4A -> R.string.rec_format_m4a
        RecFormat.WAV -> R.string.rec_format_wav
        RecFormat.FLAC -> R.string.rec_format_flac
        RecFormat.MP3 -> R.string.rec_format_mp3
        RecFormat.THREE_GP -> R.string.rec_format_3gp
    })

    private fun rateLabel(r: Int) = RecSpec.khz(r) + when (r) {
        8_000 -> " · " + getString(R.string.rec_rate_8)
        16_000 -> " · " + getString(R.string.rec_rate_16)
        44_100 -> " · " + getString(R.string.rec_rate_44)
        48_000 -> " · " + getString(R.string.rec_rate_48)
        else -> ""
    }

    private fun switchDot(on: Boolean) = TextView(this).apply {
        text = getString(if (on) R.string.rec_on else R.string.rec_off)
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        val bg = if (on) accent else soft
        setTextColor(if (on) PlentyTheme.onColor(bg) else PlentyTheme.readableAccent(accent, bg, true))
        background = PlentyUi.rounded(this@RecordActivity, bg, 14)
        setPadding(dp(12), dp(5), dp(12), dp(5))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun note(text: String) = PlentyUi.text(this, text, 0.82f, muted).apply { setPadding(dp(8), dp(8), dp(8), 0) }

    private fun nameField() = EditText(this).apply {
        setText(Recorder.name ?: RecStore.get(this@RecordActivity).nextName(getString(R.string.rec_recording_word)))
        setSingleLine()
        filters = arrayOf(android.text.InputFilter.LengthFilter(RecStore.MAX_NAME))
        contentDescription = getString(R.string.rec_name)
        addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { Recorder.name = s?.toString() }
        })
        setTextColor(ink)
        background = PlentyUi.rounded(this@RecordActivity, card, 16)
        setPadding(dp(16), 0, dp(16), 0)
    }

    /** While recording. */
    private fun showRecording() {
        shown = "recording"
        clearBody()
        val short = resources.configuration.screenHeightDp < 500
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(14), dp(20), dp(8)) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = PlentyUi.rounded(this@RecordActivity, card, 28)
            setPadding(dp(20), dp(18), dp(20), dp(18))
        }
        val statusRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        dot = View(this).apply { background = PlentyUi.rounded(this@RecordActivity, accent, 5) }
        statusRow.addView(dot, LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(8) })
        status = PlentyUi.text(this, "", 0.9f, PlentyTheme.readableAccent(accent, card, true), bold = true)
        statusRow.addView(status)
        box.addView(statusRow)
        time = TextView(this).apply {
            textSize = if (short) 40f else 54f
            setTextColor(ink)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setPadding(0, dp(10), 0, dp(10))
        }
        box.addView(time)
        wave = WaveView(this, accent, PlentyTheme.mix(card, ink, 0.18f)).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        box.addView(wave, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(if (short) 50 else 80)))
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        specChip = PlentyUi.text(this, "", 0.8f, PlentyTheme.readableAccent(accent, soft, true), bold = true).apply {
            background = PlentyUi.rounded(this@RecordActivity, soft, 12)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }
        chips.addView(specChip)
        box.addView(chips, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        // Mark this moment
        markButton = RecUi.pill(this, getString(R.string.rec_mark), false) {
            Recorder.mark()?.let { at -> toast(getString(R.string.rec_marked_at, Transcript.clock(at, false))) }
        }.apply { setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.rec_ic_flag, 0, 0, 0); compoundDrawablePadding = dp(6); compoundDrawableTintList = ColorStateList.valueOf(currentTextColor) }
        box.addView(markButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        col.addView(box)

        // what's been said
        if (prefs.transcription) {
            val t = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = PlentyUi.rounded(this@RecordActivity, card, 22)
                setPadding(dp(16), dp(12), dp(16), dp(14))
            }
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            head.addView(PlentyUi.text(this, getString(R.string.rec_transcript), 0.95f, bold = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            transcribePill = LinearLayout(this)
            head.addView(transcribePill)
            t.addView(head)
            transcriptText = PlentyUi.text(this, "", 0.95f).apply { setPadding(0, dp(8), 0, 0); setTextIsSelectable(true) }
            transcriptScroll = ScrollView(this).apply { addView(transcriptText) }
            t.addView(transcriptScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(if (short) 80 else 140)))
            transcriptBox = t
            col.addView(t, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14) })
        } else {
            transcriptBox = null
            transcriptText = null
            transcribePill = null
        }

        col.addView(PlentyUi.text(this, getString(R.string.rec_name), 0.85f, muted).apply { setPadding(dp(4), dp(16), 0, dp(6)) })
        col.addView(nameField(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))
        addScroll(col)

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        buttons.addView(round(R.drawable.rec_ic_bin, getString(R.string.rec_discard), card, muted, 60) { discard() })
        pauseButton = round(R.drawable.rec_ic_pause, getString(R.string.rec_pause), accent, PlentyTheme.onColor(accent), 88) {
            if (Recorder.state == Recorder.State.RECORDING) Recorder.pause(this) else if (Recorder.state == Recorder.State.PAUSED) Recorder.resume(this)
        }
        buttons.addView(pauseButton, LinearLayout.LayoutParams(dp(88), dp(88)).apply { marginStart = dp(28); marginEnd = dp(28) })
        val saveBg = PlentyTheme.shownBarColor(this)
        buttons.addView(round(R.drawable.rec_ic_tick, getString(R.string.rec_save), saveBg, PlentyTheme.onColor(saveBg), 60) { save() })
        val foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        foot.addView(buttons)
        if (!short) foot.addView(PlentyUi.text(this, getString(R.string.rec_screen_off), 0.8f, muted).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(14), dp(8), 0) })
        addFoot(foot)
        updateTranscript()
    }

    private fun clearBody() {
        while (root.childCount > 1) root.removeViewAt(1)
        status = null; dot = null; time = null; wave = null; pauseButton = null; markButton = null; specChip = null
        transcriptBox = null; transcriptText = null; transcriptScroll = null; transcribePill = null
    }

    private fun addScroll(col: LinearLayout) {
        root.addView(ScrollView(this).apply {
            isFillViewport = true
            addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(col) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            v.setPadding(dp(16) + bars.left, v.paddingTop, dp(16) + bars.right, v.paddingBottom)
            insets
        }
    }

    /** Buttons at the bottom, above the navigation bar, a tablet's taskbar and the keyboard. */
    private fun addFoot(foot: LinearLayout) {
        val short = resources.configuration.screenHeightDp < 500
        root.addView(foot, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(foot) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars() or androidx.core.view.WindowInsetsCompat.Type.ime())
            v.setPadding(dp(20) + bars.left, if (short) dp(8) else dp(12), dp(20) + bars.right, (if (short) dp(10) else dp(22)) + bars.bottom)
            insets
        }
        androidx.core.view.ViewCompat.requestApplyInsets(root)
    }

    private fun updateTranscriptToggle() {
        val holder = transcribePill ?: return
        val on = Recorder.transcribing
        val key = "$on|${Transcriber.ready(this)}"
        if (holder.tag == key) return
        holder.tag = key
        holder.removeAllViews()
        if (!Transcriber.ready(this)) {
            holder.addView(RecUi.pill(this, getString(R.string.rec_transcribe_needs_model_short), false) {
                PlentySettingsScreen.open(this, RecSettingsActivity::class.java, RecSettingsActivity.TRANSCRIPTION)
            })
            return
        }
        holder.addView(RecUi.pill(this, getString(if (on) R.string.rec_transcribing_short else R.string.rec_transcribe_paused), on) {
            Recorder.setTranscribing(this, !Recorder.transcribing)
            RecordService.refresh(this)
        })
    }

    private fun updateTranscript() {
        val tv = transcriptText ?: return
        val id = Recorder.id
        val lines = id?.let { Transcriber.live(it) } ?: emptyList()
        val waiting = id?.let { Transcriber.pending(this, it) } ?: 0
        val text = when {
            lines.isNotEmpty() -> Transcript.text(lines) + if (waiting > 0) " …" else ""
            Transcriber.problem != null -> Transcriber.problem!!
            !Recorder.transcribing -> getString(R.string.rec_transcript_off_hint)
            waiting > 0 -> getString(R.string.rec_transcript_working)
            else -> getString(R.string.rec_transcript_hint)
        }
        if (tv.text.toString() != text) {
            tv.text = text
            tv.setTextColor(if (lines.isEmpty()) muted else ink)
            transcriptScroll?.post { transcriptScroll?.fullScroll(View.FOCUS_DOWN) }
        }
        updateTranscriptToggle()
    }

    private fun round(icon: Int, description: String, bg: Int, fg: Int, size: Int, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(fg)
        scaleType = ImageView.ScaleType.CENTER
        background = RecUi.ripple(this@RecordActivity, bg, size / 2)
        contentDescription = description
        elevation = dp(2).toFloat()
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun save() {
        if (Recorder.state == Recorder.State.IDLE) { finish(); return }
        wasGoing = false
        val r = Recorder.save(this)
        toast(if (r == null) R.string.rec_too_short else R.string.rec_saved)
        if (r != null && intent.getBooleanExtra(EXTRA_FROM_LIST, false).not()) {
            // opened from the home screen or quick settings: show what was saved
            startActivity(Intent(this, DetailsActivity::class.java).putExtra(DetailsActivity.EXTRA_ID, r.id))
        }
        finish()
    }

    private fun discard() {
        if (Recorder.state == Recorder.State.IDLE) { finish(); return }
        PlentyDialogs.show(this, getString(R.string.rec_discard_title), getString(R.string.rec_discard_sure), getString(R.string.rec_discard), {
            wasGoing = false
            Recorder.discard(this)
            finish()
        }, getString(R.string.rec_keep_recording))
    }

    override fun onBackPressedCompat(): Boolean {
        if (Recorder.state != Recorder.State.IDLE) {
            // carries on recording; the notification brings you back
            toast(R.string.rec_still_recording)
        }
        return false
    }

    companion object {
        /** Start recording straight away (the home screen shortcut, quick settings). */
        const val EXTRA_START = "start"
        /** Opened from the recordings list (Save goes back there). */
        const val EXTRA_FROM_LIST = "from_list"

        fun open(c: Context, start: Boolean = false) = c.startActivity(Intent(c, RecordActivity::class.java)
            .putExtra(EXTRA_START, start).putExtra(EXTRA_FROM_LIST, true))
    }
}

/** The sound as you speak: the last few seconds as bars. */
@SuppressLint("ViewConstructor")
class WaveView(context: Context, private val on: Int, private val off: Int) : View(context) {
    var levels: List<Float> = emptyList()
        set(v) {
            field = v
            invalidate()
        }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    override fun onDraw(canvas: Canvas) {
        val bar = PlentyUi.dp(context, 4).toFloat()
        val gap = PlentyUi.dp(context, 3).toFloat()
        val count = (width / (bar + gap)).toInt()
        val shown = levels.takeLast(count)
        p.strokeWidth = bar
        val mid = height / 2f
        for (i in 0 until count) {
            val x = width - (count - i) * (bar + gap) + bar / 2
            val idx = i - (count - shown.size)
            val level = if (idx >= 0) shown[idx] else 0f
            val h = maxOf(bar, level * height * 0.95f)
            p.color = if (idx >= 0) on else off
            canvas.drawLine(x, mid - h / 2, x, mid + h / 2, p)
        }
    }
}
