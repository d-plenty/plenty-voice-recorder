package org.plentysoftware.recorder

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.plentysoftware.theme.PlentyTheme
import org.plentysoftware.ui.PlentyDialogs
import org.plentysoftware.ui.PlentyTopBar
import org.plentysoftware.ui.PlentyUi
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.setNavigationBarAppearance
import org.fossify.commons.extensions.setStatusBarAppearance
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.PERMISSION_POST_NOTIFICATIONS
import org.fossify.commons.helpers.PERMISSION_RECORD_AUDIO

/** The recording screen: the time, the sound as you speak, a name, and Discard, Pause and Save. */
class RecordActivity : RecBaseActivity() {
    private val prefs by lazy { RecPrefs(this) }
    private lateinit var status: TextView
    private lateinit var dot: View
    private lateinit var time: TextView
    private lateinit var wave: WaveView
    private lateinit var name: EditText
    private lateinit var pauseButton: ImageView
    private val changed = { runOnUiThread { update() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        build()
        Recorder.onChange(changed)
        if (prefs.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Recorder.state == Recorder.State.IDLE) {
            // a new recording: a new name (but not when the screen was only turned while asking for the microphone)
            if (savedInstanceState == null) name.setText(RecStore.get(this).nextName(getString(R.string.rec_recording_word)))
            handlePermission(PERMISSION_RECORD_AUDIO) { granted ->
                if (!granted) {
                    toast(R.string.rec_needs_mic)
                    finish()
                    return@handlePermission
                }
                handlePermission(PERMISSION_POST_NOTIFICATIONS) { Recorder.start(this) }
            }
        }
    }

    override fun onDestroy() {
        Recorder.removeListener(changed)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        window.setStatusBarAppearance(PlentyTheme.shownBarColor(this))
        window.setNavigationBarAppearance(getProperBackgroundColor())
        update()
    }

    private val page get() = getProperBackgroundColor()
    private val ink get() = getProperTextColor()
    private val muted get() = PlentyTheme.mix(ink, page, 0.4f)
    private val card get() = PlentyUi.cardColor(this)
    private val accent get() = PlentyTheme.buttonColor(this)
    private val soft get() = PlentyTheme.mix(card, accent, if (PlentyTheme.isDark(this)) 0.28f else 0.2f)
    private fun dp(v: Int) = PlentyUi.dp(this, v)

    private fun ripple(color: Int, radius: Int) = RippleDrawable(
        ColorStateList.valueOf(PlentyTheme.mix(color, if (PlentyTheme.luminance(color) > 0.5) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), 0.16f)),
        PlentyUi.rounded(this, color, radius), null,
    )

    private fun build() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(page) }
        val top = PlentyTopBar(this)
        top.setTitle(getString(R.string.rec_new_recording))
        top.showBack { finish() }
        root.addView(top)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(24)) }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = PlentyUi.rounded(this@RecordActivity, card, 28)
            setPadding(dp(20), dp(22), dp(20), dp(22))
        }
        val statusRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        dot = View(this).apply { background = PlentyUi.rounded(this@RecordActivity, accent, 5) }
        statusRow.addView(dot, LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(8) })
        status = PlentyUi.text(this, "", 0.9f, PlentyTheme.readableAccent(accent, card, true), bold = true)
        statusRow.addView(status)
        box.addView(statusRow)
        time = TextView(this).apply {
            textSize = if (resources.configuration.screenHeightDp < 500) 40f else 54f
            setTextColor(ink)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setPadding(0, dp(12), 0, dp(12))
        }
        box.addView(time)
        wave = WaveView(this, accent, PlentyTheme.mix(card, ink, 0.18f))
        wave.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        box.addView(wave, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(if (resources.configuration.screenHeightDp < 500) 56 else 90)))
        box.addView(PlentyUi.text(this, getString(if (prefs.quality == "high") R.string.rec_quality_high_chip else R.string.rec_quality_standard_chip), 0.8f, PlentyTheme.readableAccent(accent, soft, true), bold = true).apply {
            background = PlentyUi.rounded(this@RecordActivity, soft, 12)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
        col.addView(box)

        col.addView(PlentyUi.text(this, getString(R.string.rec_name), 0.85f, muted).apply { setPadding(dp(4), dp(20), 0, dp(6)) })
        name = EditText(this).apply {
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
        col.addView(name, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)))

        col.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        buttons.addView(round(R.drawable.rec_ic_bin, getString(R.string.rec_discard), card, muted, 60) { discard() })
        pauseButton = round(R.drawable.rec_ic_pause, getString(R.string.rec_pause), accent, PlentyTheme.onColor(accent), 92) {
            if (Recorder.state == Recorder.State.RECORDING) Recorder.pause(this) else if (Recorder.state == Recorder.State.PAUSED) Recorder.resume(this) else Recorder.start(this)
        }
        buttons.addView(pauseButton, LinearLayout.LayoutParams(dp(92), dp(92)).apply { marginStart = dp(28); marginEnd = dp(28) })
        val saveBg = PlentyTheme.shownBarColor(this)
        buttons.addView(round(R.drawable.rec_ic_tick, getString(R.string.rec_save), saveBg, PlentyTheme.onColor(saveBg), 60) { save() })
        // the time, the sound and the name scroll if they don't fit (a phone turned sideways, the largest text);
        // Discard, Pause and Save stay on screen at the bottom, above the navigation bar or a tablet's taskbar
        root.addView(android.widget.ScrollView(this).apply {
            isFillViewport = true
            addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val foot = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        foot.addView(buttons)
        val short = resources.configuration.screenHeightDp < 500
        // on a short screen the line under the buttons gives its room to the recording
        if (!short) foot.addView(PlentyUi.text(this, getString(R.string.rec_screen_off), 0.8f, muted).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(16), dp(8), 0) })
        root.addView(foot, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(foot) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars() or androidx.core.view.WindowInsetsCompat.Type.ime())
            v.setPadding(dp(20) + bars.left, if (short) dp(8) else dp(12), dp(20) + bars.right, (if (short) dp(10) else dp(24)) + bars.bottom)
            insets
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(col) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            v.setPadding(dp(20) + bars.left, dp(18), dp(20) + bars.right, dp(8))
            insets
        }
        setContentView(root)
        top.colour()
    }

    private fun round(icon: Int, description: String, bg: Int, fg: Int, size: Int, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(fg)
        scaleType = ImageView.ScaleType.CENTER
        background = ripple(bg, size / 2)
        contentDescription = description
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        isClickable = true
        setOnClickListener { onClick() }
    }

    /** Whether this screen has seen the recording going (so it closes when it's saved from the notification). */
    private var wasGoing = false

    private fun update() {
        val st = Recorder.state
        if (st != Recorder.State.IDLE) wasGoing = true
        if (st == Recorder.State.IDLE && !isFinishing) {
            val p = Recorder.problem
            if (p == Recorder.Problem.NO_ROOM || p == Recorder.Problem.MIC_BUSY) {
                Recorder.problem = null
                toast(if (p == Recorder.Problem.NO_ROOM) R.string.rec_no_room else R.string.rec_mic_busy, android.widget.Toast.LENGTH_LONG)
                finish()
                return
            }
            if (wasGoing) {
                // saved from the notification, or stopped by itself (it said why in a notification)
                finish()
                return
            }
        }
        status.text = getString(when {
            st == Recorder.State.RECORDING -> R.string.rec_recording
            st == Recorder.State.PAUSED && Recorder.pausedFor == Recorder.Why.CALL -> R.string.rec_paused_call
            st == Recorder.State.PAUSED && Recorder.pausedFor == Recorder.Why.MIC_TAKEN -> R.string.rec_paused_mic
            st == Recorder.State.PAUSED -> R.string.rec_paused
            else -> R.string.rec_starting
        })
        dot.visibility = if (st == Recorder.State.RECORDING) View.VISIBLE else View.INVISIBLE
        val ms = Recorder.elapsed()
        time.text = "%d:%02d.%d".format(ms / 60_000, (ms / 1000) % 60, (ms / 100) % 10)
        time.contentDescription = RecStore.duration((ms / 1000).toInt())
        pauseButton.setImageResource(if (st == Recorder.State.RECORDING) R.drawable.rec_ic_pause else R.drawable.rec_ic_mic)
        pauseButton.contentDescription = getString(if (st == Recorder.State.RECORDING) R.string.rec_pause else R.string.rec_carry_on)
        wave.levels = synchronized(Recorder.levels) { Recorder.levels.toList() }
    }

    private fun save() {
        if (Recorder.state == Recorder.State.IDLE) { finish(); return }
        wasGoing = false
        val r = Recorder.save(this)
        toast(if (r == null) R.string.rec_too_short else R.string.rec_saved)
        finish()
    }

    private fun discard() {
        if (Recorder.state == Recorder.State.IDLE) { finish(); return }
        PlentyDialogs.show(this, getString(R.string.rec_discard_title), getString(R.string.rec_discard_sure), getString(R.string.rec_discard), {
            wasGoing = false
            Recorder.stop(this)?.delete()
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
