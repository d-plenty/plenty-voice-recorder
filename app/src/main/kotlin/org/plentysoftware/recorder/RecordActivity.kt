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
import java.io.File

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
            textSize = 54f
            setTextColor(ink)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            setPadding(0, dp(12), 0, dp(12))
        }
        box.addView(time)
        wave = WaveView(this, accent, PlentyTheme.mix(card, ink, 0.18f))
        wave.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        box.addView(wave, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(90)))
        box.addView(PlentyUi.text(this, getString(if (prefs.quality == "high") R.string.rec_quality_high_chip else R.string.rec_quality_standard_chip), 0.8f, PlentyTheme.readableAccent(accent, soft, true), bold = true).apply {
            background = PlentyUi.rounded(this@RecordActivity, soft, 12)
            setPadding(dp(12), dp(6), dp(12), dp(6))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
        col.addView(box)

        col.addView(PlentyUi.text(this, getString(R.string.rec_name), 0.85f, muted).apply { setPadding(dp(4), dp(20), 0, dp(6)) })
        name = EditText(this).apply {
            setText(RecStore.get(this@RecordActivity).nextName(getString(R.string.rec_recording_word)))
            setSingleLine()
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
        col.addView(buttons)
        col.addView(PlentyUi.text(this, getString(R.string.rec_screen_off), 0.8f, muted).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(16), dp(8), 0) })
        root.addView(col, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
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

    private fun update() {
        val st = Recorder.state
        status.text = getString(when (st) {
            Recorder.State.RECORDING -> R.string.rec_recording
            Recorder.State.PAUSED -> R.string.rec_paused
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
        val seconds = (Recorder.elapsed() / 1000).toInt()
        val f = Recorder.stop(this)
        if (f == null || !f.exists()) {
            toast(R.string.rec_too_short)
            finish()
            return
        }
        val store = RecStore.get(this)
        val len = durationOf(f) ?: seconds
        store.put(RecStore.Recording(
            name = name.text.toString().trim().ifEmpty { store.nextName(getString(R.string.rec_recording_word)) }.take(80),
            file = f.name, seconds = len, made = System.currentTimeMillis(), size = f.length(),
        ))
        org.plentysoftware.connect.ConnectSync.soon(this)
        toast(R.string.rec_saved)
        finish()
    }

    private fun durationOf(f: File): Int? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(f.absolutePath)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()?.div(1000)?.toInt()
        } catch (_: Exception) {
            null
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }

    private fun discard() {
        if (Recorder.state == Recorder.State.IDLE) { finish(); return }
        PlentyDialogs.show(this, getString(R.string.rec_discard_title), getString(R.string.rec_discard_sure), getString(R.string.rec_discard), {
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
