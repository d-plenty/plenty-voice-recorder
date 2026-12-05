package org.plentysoftware.recorder

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperTextColor
import org.plentysoftware.theme.PlentyTheme
import org.plentysoftware.ui.PlentyUi
import org.plentysoftware.ui.showPlenty

/** Small pieces of screen the recorder's screens share, in the Plenty look. */
object RecUi {
    fun dp(c: Context, v: Int) = PlentyUi.dp(c, v)
    fun page(c: Context) = c.getProperBackgroundColor()
    fun ink(c: Context) = c.getProperTextColor()
    fun muted(c: Context) = PlentyTheme.mix(ink(c), page(c), 0.4f)
    fun card(c: Context) = PlentyUi.cardColor(c)
    fun accent(c: Context) = PlentyTheme.buttonColor(c)
    fun soft(c: Context) = PlentyTheme.mix(card(c), accent(c), if (PlentyTheme.isDark(c)) 0.28f else 0.2f)
    fun textAccent(c: Context) = PlentyTheme.textAccent(c)

    fun ripple(c: Context, color: Int, radius: Int) = RippleDrawable(
        ColorStateList.valueOf(PlentyTheme.mix(color, if (PlentyTheme.luminance(color) > 0.5) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), 0.16f)),
        PlentyUi.rounded(c, color, radius, stroke = if (PlentyTheme.isSimple(c) || PlentyTheme.highContrast(c)) muted(c) else 0), null,
    )

    /** A card of rows. */
    fun cardBox(c: Context) = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = PlentyUi.rounded(c, card(c), 22)
        setPadding(dp(c, 4), dp(c, 4), dp(c, 4), dp(c, 4))
    }

    /** A heading above a card. */
    fun heading(c: Context, text: String) = PlentyUi.text(c, text, 0.85f, textAccent(c), bold = true).apply {
        setPadding(dp(c, 8), dp(c, 18), dp(c, 8), dp(c, 8))
        ViewCompat.setAccessibilityHeading(this, true)
    }

    /** A row: an icon on a soft tile, a title, what it's set to, and (if it does something) a tap. */
    fun row(c: Context, icon: Int?, title: String, value: String?, onClick: (() -> Unit)?): View = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(c, 56)
        setPadding(dp(c, 12), dp(c, 8), dp(c, 14), dp(c, 8))
        if (icon != null) addView(ImageView(c).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(PlentyTheme.readableAccent(accent(c), soft(c), true))
            background = PlentyUi.rounded(c, soft(c), 12)
            scaleType = ImageView.ScaleType.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(c, 38), dp(c, 38)).apply { marginEnd = dp(c, 14) })
        val words = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
        words.addView(PlentyUi.text(c, title, 1f))
        if (!value.isNullOrEmpty()) words.addView(PlentyUi.text(c, value, 0.85f, muted(c)))
        addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        contentDescription = listOfNotNull(title, value).joinToString(", ")
        if (onClick != null) {
            background = ripple(c, card(c), 18)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
    }

    /** A rounded button: filled in the accent colour if [main], otherwise on the card colour. */
    fun button(c: Context, text: String, icon: Int? = null, main: Boolean = false, onClick: () -> Unit): View {
        val bg = if (main) accent(c) else soft(c)
        val fg = if (main) PlentyTheme.onColor(bg) else PlentyTheme.readableAccent(accent(c), bg, true)
        return LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(c, if (PlentyTheme.bigTouch(c)) 52 else 44)
            setPadding(dp(c, 16), dp(c, 6), dp(c, 16), dp(c, 6))
            background = ripple(c, bg, 22)
            isClickable = true
            isFocusable = true
            contentDescription = text
            ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = "android.widget.Button"
                }
            })
            if (icon != null) addView(ImageView(c).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(fg)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)).apply { marginEnd = dp(c, 8) })
            addView(PlentyUi.text(c, text, 0.92f, fg, bold = true).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
            setOnClickListener { onClick() }
        }
    }

    /** A switch-like pill: on (accent) or off. */
    fun pill(c: Context, text: String, on: Boolean, onClick: () -> Unit): TextView = PlentyUi.text(c, text, 0.9f, bold = true).apply {
        val bg = if (on) accent(c) else card(c)
        setTextColor(if (on) PlentyTheme.onColor(bg) else PlentyTheme.readableAccent(accent(c), bg, true))
        background = ripple(c, bg, 20)
        gravity = Gravity.CENTER
        minHeight = dp(c, 40)
        setPadding(dp(c, 16), 0, dp(c, 16), 0)
        isClickable = true
        isFocusable = true
        ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.Switch"
                info.isCheckable = true
                info.isChecked = on
            }
        })
        setOnClickListener { onClick() }
    }

    /** Picks one of a few, with the current one ticked. */
    fun <T> pick(a: Activity, title: String, options: List<Pair<T, String>>, current: T, done: (T) -> Unit) {
        val i = options.indexOfFirst { it.first == current }
        AlertDialog.Builder(a).setTitle(title)
            .setSingleChoiceItems(options.map { it.second }.toTypedArray(), i) { d, which ->
                d.dismiss()
                done(options[which].first)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .showPlenty(a)
    }
}

/**
 * A recording's waveform along a line: how far it's played (or where you're dragging), its markers, and for Trim
 * and Cut a part picked out with a handle at each end. Tap or drag to move; TalkBack moves by five seconds.
 */
@SuppressLint("ViewConstructor")
class TimelineView(context: Context, private val on: Int, private val off: Int, private val markColour: Int) : View(context) {
    var peaks: FloatArray = FloatArray(0)
        set(v) { field = v; invalidate() }
    var lengthMs = 0L
        set(v) { field = v; invalidate() }
    var positionMs = 0L
        set(v) { field = v; invalidate() }
    var markers: List<Long> = emptyList()
        set(v) { field = v; invalidate() }
    /** The part picked (Trim and Cut), or null. */
    var selection: LongRange? = null
        set(v) { field = v; invalidate() }
    /** The picked part is what's cut out (shaded), rather than what's kept. */
    var selectionIsCut = false
        set(v) { field = v; invalidate() }

    var onSeek: ((Long) -> Unit)? = null
    var onSelection: ((LongRange) -> Unit)? = null

    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val dp = context.resources.displayMetrics.density
    private var dragging = 0 // 0 nothing, 1 the position, 2 the start handle, 3 the end handle

    init {
        isFocusable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = "android.widget.SeekBar"
                info.contentDescription = context.getString(R.string.rec_position_of, Transcript.clock(positionMs, false), Transcript.clock(lengthMs, false))
                info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SCROLL_FORWARD)
                info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SCROLL_BACKWARD)
            }

            override fun performAccessibilityAction(host: View, action: Int, args: android.os.Bundle?): Boolean {
                val step = 5000L
                return when (action) {
                    AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD -> { onSeek?.invoke((positionMs + step).coerceAtMost(lengthMs)); true }
                    AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD -> { onSeek?.invoke((positionMs - step).coerceAtLeast(0)); true }
                    else -> super.performAccessibilityAction(host, action, args)
                }
            }
        })
    }

    private fun x(ms: Long): Float = if (lengthMs <= 0) 0f else pad() + (width - 2 * pad()) * ms.toFloat() / lengthMs
    private fun ms(x: Float): Long = if (width <= 2 * pad()) 0 else (((x - pad()) / (width - 2 * pad())).coerceIn(0f, 1f) * lengthMs).toLong()
    private fun pad() = 10 * dp

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val mid = h / 2
        val bar = 3 * dp
        val gap = 2 * dp
        val usable = width - 2 * pad()
        val count = (usable / (bar + gap)).toInt().coerceAtLeast(1)
        p.strokeWidth = bar
        val sel = selection
        for (i in 0 until count) {
            // the loudest of the peaks this bar covers
            val from = (i.toLong() * peaks.size / count).toInt()
            val to = maxOf(from + 1, ((i + 1).toLong() * peaks.size / count).toInt()).coerceAtMost(peaks.size)
            var level = 0f
            for (k in from until to) level = maxOf(level, peaks[k])
            val cx = pad() + i * (bar + gap) + bar / 2
            val t = ms(cx)
            val hh = maxOf(bar, level * (h - 16 * dp))
            // picked out: what's kept is in colour, what goes is faint
            val kept = sel != null && (t in sel) != selectionIsCut
            p.color = when {
                sel != null -> if (kept) on else off
                t <= positionMs -> on
                else -> off
            }
            p.alpha = if (sel != null && !kept) 110 else 255
            canvas.drawLine(cx, mid - hh / 2, cx, mid + hh / 2, p)
        }
        p.alpha = 255
        // markers: a small flag above the line
        p.color = markColour
        for (m in markers) {
            val mx = x(m)
            p.strokeWidth = 2 * dp
            canvas.drawLine(mx, 2 * dp, mx, h - 2 * dp, p)
            val flag = Path().apply { moveTo(mx, 2 * dp); lineTo(mx + 8 * dp, 6 * dp); lineTo(mx, 10 * dp); close() }
            p.style = Paint.Style.FILL
            canvas.drawPath(flag, p)
            p.style = Paint.Style.STROKE
        }
        p.style = Paint.Style.FILL
        if (sel != null) {
            // handles
            p.color = on
            for (edge in listOf(sel.first, sel.last)) {
                val ex = x(edge)
                canvas.drawRoundRect(RectF(ex - 3 * dp, 0f, ex + 3 * dp, h), 3 * dp, 3 * dp, p)
                canvas.drawCircle(ex, mid, 9 * dp, p)
            }
        }
        // where it's got to
        p.color = ink()
        val px = x(positionMs)
        canvas.drawRoundRect(RectF(px - 1.5f * dp, 0f, px + 1.5f * dp, h), dp, dp, p)
        p.style = Paint.Style.STROKE
    }

    private fun ink() = context.getProperTextColor()

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val t = ms(e.x)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val sel = selection
                dragging = 1
                if (sel != null) {
                    val near = 24 * dp
                    if (Math.abs(e.x - x(sel.first)) < near) dragging = 2
                    else if (Math.abs(e.x - x(sel.last)) < near) dragging = 3
                }
                move(t)
            }
            MotionEvent.ACTION_MOVE -> move(t)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                move(t)
                dragging = 0
                performClick()
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private fun move(t: Long) {
        val sel = selection
        when (dragging) {
            2 -> if (sel != null) { val s = minOf(t, sel.last - 500).coerceAtLeast(0); selection = s..sel.last; onSelection?.invoke(s..sel.last); onSeek?.invoke(s) }
            3 -> if (sel != null) { val e = maxOf(t, sel.first + 500).coerceAtMost(lengthMs); selection = sel.first..e; onSelection?.invoke(sel.first..e); onSeek?.invoke(maxOf(sel.first, e - 3000)) }
            1 -> { positionMs = t; onSeek?.invoke(t) }
        }
    }
}
