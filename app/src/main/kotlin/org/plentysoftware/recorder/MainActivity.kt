package org.plentysoftware.recorder

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import org.plentysoftware.theme.PlentyTheme
import org.plentysoftware.ui.PlentyTopBar
import org.plentysoftware.ui.PlentyUi
import org.plentysoftware.ui.showPlenty
import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.commons.extensions.setNavigationBarAppearance
import org.fossify.commons.extensions.setStatusBarAppearance
import org.fossify.commons.extensions.toast

abstract class RecBaseActivity : BaseSimpleActivity() {
    override fun getAppIconIDs() = arrayListOf(R.mipmap.ic_launcher)
    override fun getAppLauncherName() = getString(R.string.app_launcher_name)
    override fun getRepositoryName() = null
}

/**
 * Your recordings: search (names, descriptions and what was said), All or Starred in the top bar, each with a play
 * button and whether it's saved to your server. Tap one for its details and transcript. The player and the record
 * button are in the bottom bar.
 */
class MainActivity : RecBaseActivity() {
    private val store by lazy { RecStore.get(this) }
    private val prefs by lazy { RecPrefs(this) }
    private lateinit var top: PlentyTopBar
    private lateinit var list: androidx.recyclerview.widget.RecyclerView
    /** What the list shows, top to bottom: each built only when it's on screen (thousands of recordings stay quick). */
    private var items: List<() -> View> = emptyList()
    private lateinit var bottom: LinearLayout
    private var query = ""
    private val changed = { runOnUiThread { draw() } }
    private var lastPlaying: String? = null
    private val playerChanged = {
        runOnUiThread {
            val now = "${Player.currentId}|${Player.playing}"
            if (now != lastPlaying) { lastPlaying = now; draw() } else drawPlayer()
        }
    }
    private var lastBusy = ""
    private val transcriberChanged = {
        runOnUiThread {
            val now = Transcriber.working ?: ""
            if (now != lastBusy) { lastBusy = now; draw() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        top = PlentyTopBar(this)
        top.setTitle(getString(R.string.rec_recordings))
        top.addAction(org.fossify.commons.R.drawable.ic_settings_cog_vector, getString(R.string.rec_settings)) {
            startActivity(Intent(this, RecSettingsActivity::class.java))
        }
        top.enableSearch(getString(R.string.rec_search)) {
            query = it
            draw()
        }
        root.addView(top)
        list = androidx.recyclerview.widget.RecyclerView(this).apply {
            layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this@MainActivity)
            setPadding(dp(16), dp(4), dp(16), dp(16))
            clipToPadding = false
            itemAnimator = null
            adapter = Rows()
        }
        root.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        bottom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(bottom)
        setContentView(root)
        store.onChange(changed)
        Player.onChange(playerChanged)
        Recorder.onChange(playerChanged)
        Transcriber.onChange(transcriberChanged)
        org.plentysoftware.welcome.PlentyWelcome.maybeShow(this)
    }

    override fun onDestroy() {
        store.removeListener(changed)
        Player.removeListener(playerChanged)
        Recorder.removeListener(playerChanged)
        Transcriber.removeListener(transcriberChanged)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        top.colour()
        window.setStatusBarAppearance(PlentyTheme.shownBarColor(this))
        window.setNavigationBarAppearance(PlentyTheme.shownBarColor(this))
        list.setBackgroundColor(page)
        lastKey = ""
        draw()
        RecSync.maybeSync(this)
        org.plentysoftware.connect.ConnectSync.schedule(this)
    }

    private val page get() = RecUi.page(this)
    private val ink get() = RecUi.ink(this)
    private val muted get() = RecUi.muted(this)
    private val card get() = RecUi.card(this)
    private val accent get() = RecUi.accent(this)
    private val textAccent get() = RecUi.textAccent(this)
    private val soft get() = RecUi.soft(this)
    private fun dp(v: Int) = PlentyUi.dp(this, v)

    private class Holder(val box: android.widget.FrameLayout) : androidx.recyclerview.widget.RecyclerView.ViewHolder(box)

    private inner class Rows : androidx.recyclerview.widget.RecyclerView.Adapter<Holder>() {
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(android.widget.FrameLayout(this@MainActivity).apply {
            layoutParams = androidx.recyclerview.widget.RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setPadding(0, dp(10), 0, 0)
        })
        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.box.removeAllViews()
            holder.box.addView(items[position](), android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun draw() {
        // All or Starred, in the top bar
        top.setChips(listOf("all" to getString(R.string.rec_all), "starred" to getString(R.string.rec_starred)), prefs.filter) {
            prefs.filter = it
            draw()
        }
        val shownItems = ArrayList<() -> View>()
        val all = store.all()
        val shown = all.filter { (prefs.filter != "starred" || it.starred) && matches(it) }
        if (shown.isEmpty()) {
            val emptyView = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                // less room above it on a short screen (a phone turned sideways), so it isn't under the player
                setPadding(dp(24), dp(if (resources.configuration.screenHeightDp < 500) 12 else 64), dp(24), dp(24))
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(if (prefs.filter == "starred" && all.isNotEmpty() && query.isBlank()) R.drawable.rec_ic_star_outline else R.drawable.rec_ic_mic)
                    imageTintList = ColorStateList.valueOf(textAccent)
                    background = PlentyUi.rounded(this@MainActivity, soft, 24)
                    scaleType = ImageView.ScaleType.CENTER
                }, LinearLayout.LayoutParams(dp(72), dp(72)))
                val title = when {
                    all.isEmpty() -> R.string.rec_none
                    prefs.filter == "starred" && query.isBlank() -> R.string.rec_none_starred
                    else -> R.string.rec_none_match
                }
                addView(PlentyUi.text(this@MainActivity, getString(title), 1.15f, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(6)) })
                val hint = when {
                    all.isEmpty() -> R.string.rec_none_hint
                    prefs.filter == "starred" && query.isBlank() -> R.string.rec_none_starred_hint
                    else -> 0
                }
                if (hint != 0) addView(PlentyUi.text(this@MainActivity, getString(hint), 0.9f, muted).apply { gravity = Gravity.CENTER })
            }
            shownItems.add { emptyView.detached() }
        }
        shown.forEach { r -> shownItems.add { row(r) } }
        val joined = org.plentysoftware.connect.Connect.client(this).isJoined
        if (all.isNotEmpty()) {
            val saved = all.count { it.hash.isNotEmpty() && !it.dirty }
            val count = resources.getQuantityString(R.plurals.rec_count, all.size, all.size)
            val footer = PlentyUi.text(this, if (joined) getString(R.string.rec_count_saved, count, saved) else count, 0.78f, muted).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            }
            shownItems.add { footer.detached() }
        }
        items = shownItems
        @Suppress("NotifyDataSetChanged")
        list.adapter?.notifyDataSetChanged()
        lastKey = ""
        drawPlayer()
        org.plentysoftware.bin.PlentyBin.tellIfPending(this)
    }

    /** The search matches its name, description or what was said. */
    private fun matches(r: RecStore.Recording) = query.isBlank() || r.name.contains(query, true) || r.note.contains(query, true) ||
        Transcript.find(r.transcript, query) != null

    /** A view made once for the list, taken off the row it was on before (the list reuses rows). */
    private fun View.detached(): View = also { (it.parent as? ViewGroup)?.removeView(it) }

    private fun row(r: RecStore.Recording): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = RecUi.ripple(this@MainActivity, card, 22)
            setPadding(dp(12), dp(12), dp(14), dp(12))
            isClickable = true
            setOnClickListener { DetailsActivity.open(this@MainActivity, r.id) }
            setOnLongClickListener { menu(r); true }
        }
        val current = Player.currentId == r.id
        box.addView(ImageView(this).apply {
            setImageResource(if (current && Player.playing) R.drawable.rec_ic_pause else R.drawable.rec_ic_play)
            imageTintList = ColorStateList.valueOf(PlentyTheme.readableAccent(accent, soft, true))
            background = RecUi.ripple(this@MainActivity, soft, 22)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = getString(if (current && Player.playing) R.string.rec_pause_named else R.string.rec_play_named, r.name)
            isClickable = true
            setOnClickListener { play(r) }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        val words = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
        words.addView(PlentyUi.text(this, r.name, 1f, bold = true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        val whenText = DateUtils.getRelativeTimeSpanString(r.made, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
        val busy = Transcriber.busy(this, r.id)
        words.addView(PlentyUi.text(this, listOfNotNull(whenText, RecStore.duration(r.seconds), r.kind?.label, whose(r)).joinToString(" · "), 0.82f, muted))
        // what it's about: the description, or the line that matches the search, or that it's being transcribed
        val hit = if (query.isNotBlank() && !r.name.contains(query, true) && !r.note.contains(query, true)) Transcript.find(r.transcript, query) else null
        val line = when {
            hit != null -> "“${hit.text}”"
            busy -> getString(R.string.rec_transcribing_short) + "…"
            r.note.isNotBlank() -> r.note.lineSequence().first()
            else -> null
        }
        if (line != null) words.addView(PlentyUi.text(this, line, 0.82f, if (hit != null || busy) textAccent else muted).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
        // said in words, not only by the cloud's colour: a long recording that can't go to the server
        if (tooBig(r)) words.addView(PlentyUi.text(this, getString(R.string.rec_too_big_short), 0.78f, muted))
        box.addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (r.transcript.isNotEmpty()) box.addView(ImageView(this).apply {
            setImageResource(R.drawable.rec_ic_transcript)
            imageTintList = ColorStateList.valueOf(muted)
            contentDescription = getString(R.string.rec_has_transcript)
        }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) })
        if (r.starred) box.addView(ImageView(this).apply {
            setImageResource(R.drawable.rec_ic_star)
            imageTintList = ColorStateList.valueOf(textAccent)
            contentDescription = getString(R.string.rec_starred)
        }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(8) })
        if (org.plentysoftware.connect.Connect.client(this).isJoined) {
            val onServer = r.hash.isNotEmpty() && !r.dirty
            box.addView(ImageView(this).apply {
                setImageResource(if (onServer) R.drawable.rec_ic_cloud_done else R.drawable.rec_ic_cloud_wait)
                imageTintList = ColorStateList.valueOf(if (onServer) textAccent else muted)
                contentDescription = getString(when {
                    onServer && store.fileOf(r) == null -> R.string.rec_on_server_only
                    onServer -> R.string.rec_on_server
                    r.size > RecSync.MAX_UPLOAD -> R.string.rec_too_big
                    else -> R.string.rec_waiting
                })
            }, LinearLayout.LayoutParams(dp(20), dp(20)))
        }
        return box
    }

    /** Joined, yours, and over what the server takes: it stays on this phone only. */
    private fun tooBig(r: RecStore.Recording) = org.plentysoftware.connect.Connect.client(this).isJoined && r.owner.isEmpty() && !r.local &&
        r.hash.isEmpty() && r.size > RecSync.MAX_UPLOAD

    private fun play(r: RecStore.Recording) {
        Player.toggle(this, r) { problem -> toast(problem) }
    }

    private fun menu(r: RecStore.Recording) {
        val mine = r.owner.isEmpty()
        val edit = mine || org.plentysoftware.share.Sharing.canEdit(r.share, r.owner, org.plentysoftware.connect.Connect.client(this).personId)
        val options = listOfNotNull(
            getString(R.string.rec_open_details) to { DetailsActivity.open(this, r.id) },
            if (edit) getString(R.string.rec_rename) to { RecActions.rename(this, r) } else null,
            if (edit) getString(if (r.starred) R.string.rec_unstar else R.string.rec_star) to { store.put(r.copy(starred = !r.starred)) } else null,
            if (edit) getString(R.string.rec_description) to { RecActions.describe(this, r) } else null,
            getString(R.string.rec_share) to { RecActions.share(this, r) },
            getString(R.string.rec_send_nearby) to { RecActions.sendNearby(this, r) },
            if (mine) getString(R.string.rec_trim_cut) to { TrimActivity.open(this, r) } else null,
            if (mine) getString(R.string.rec_where_kept) to { RecActions.where(this, r) } else null,
            if (mine) getString(R.string.rec_delete) to { RecActions.delete(this, r) } else null,
        )
        AlertDialog.Builder(this).setTitle(r.name).setItems(options.map { it.first }.toTypedArray()) { _, i -> options[i].second() }.showPlenty(this)
    }

    /** Under a recording: whose it is (shared with you), or that you've shared it, or that it's on this phone only. */
    private fun whose(r: RecStore.Recording): String? = when {
        r.owner.isNotEmpty() -> getString(R.string.rec_theirs, if (r.owner == "household") getString(R.string.rec_household)
            else org.plentysoftware.connect.Connect.client(this).people.toMap()[r.owner] ?: getString(R.string.rec_someone))
        r.local -> getString(R.string.rec_phone_only)
        org.plentysoftware.share.Sharing.isShared(r.share) -> getString(R.string.rec_shared)
        else -> null
    }

    // ---------------------------------------------------------------- the bottom bar: the player and the record button

    private var seekView: SeekBar? = null
    private var timeView: TextView? = null
    private var lastKey = ""
    private var dragging = false

    private fun drawPlayer() {
        val key = "${Player.currentId}|${Player.playing}|${Player.loading}|${Recorder.state}|${prefs.speed}"
        if (key == lastKey && Player.currentId != null) {
            // just the position: the bar isn't rebuilt (so it can be dragged)
            if (!dragging) seekView?.apply { max = Player.length.coerceAtLeast(1); progress = Player.position }
            timeView?.text = getString(R.string.rec_of, RecStore.duration(Player.position / 1000), RecStore.duration(Player.length / 1000))
            return
        }
        lastKey = key
        seekView = null
        timeView = null
        bottom.removeAllViews()
        // the bar colour, like the top bar, with curved top corners
        val bar = PlentyTheme.shownBarColor(this)
        val on = PlentyTheme.onColor(bar)
        val onSoft = PlentyTheme.mix(on, bar, 0.3f)
        bottom.background = PlentyUi.rounded(this, bar, 28, top = true, bottom = false)
        bottom.elevation = if (PlentyTheme.isSimple(this)) 0f else dp(8).toFloat()
        bottom.setPadding(dp(18), dp(14), dp(18), dp(14))
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(bottom) { v, insets ->
            val b = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            v.setPadding(dp(18) + b.left, dp(14), dp(18) + b.right, dp(14) + b.bottom)
            insets
        }
        // drawn again on every change: ask for the navigation bar's height again, or the player slips under it
        androidx.core.view.ViewCompat.requestApplyInsets(bottom)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val current = Player.currentId?.let { store.get(it) }
        if (current != null) {
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                setOnClickListener { DetailsActivity.open(this@MainActivity, current.id) }
            }
            info.addView(PlentyUi.text(this, current.name, 0.95f, on, bold = true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            if (Player.loading) {
                info.addView(PlentyUi.text(this, getString(R.string.rec_fetching), 0.8f, onSoft))
            } else {
                val seek = SeekBar(this).apply {
                    max = Player.length.coerceAtLeast(1)
                    progress = Player.position
                    progressTintList = ColorStateList.valueOf(on)
                    thumbTintList = ColorStateList.valueOf(on)
                    progressBackgroundTintList = ColorStateList.valueOf(onSoft)
                    contentDescription = getString(R.string.rec_position)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) Player.seekTo(p) }
                        override fun onStartTrackingTouch(s: SeekBar?) { dragging = true }
                        override fun onStopTrackingTouch(s: SeekBar?) { dragging = false }
                    })
                }
                info.addView(seek, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                seekView = seek
                timeView = PlentyUi.text(this, getString(R.string.rec_of, RecStore.duration(Player.position / 1000), RecStore.duration(Player.length / 1000)), 0.78f, onSoft)
                info.addView(timeView)
            }
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(small(R.drawable.rec_ic_back10, getString(R.string.rec_back_10), on, bar) { Player.seekBy(-10_000) })
            row.addView(small(if (Player.playing) R.drawable.rec_ic_pause else R.drawable.rec_ic_play, getString(if (Player.playing) R.string.rec_pause else R.string.rec_play), on, bar) { play(current) })
            row.addView(TextView(this).apply {
                text = speedText(prefs.speed)
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(on)
                gravity = Gravity.CENTER
                minWidth = dp(44)
                minHeight = dp(44)
                contentDescription = getString(R.string.rec_speed, speedText(prefs.speed))
                isClickable = true
                setOnClickListener {
                    val speeds = listOf(1f, 1.25f, 1.5f, 1.75f, 2f, 0.75f)
                    Player.setSpeed(this@MainActivity, speeds[(speeds.indexOf(prefs.speed).coerceAtLeast(0) + 1) % speeds.size])
                }
            })
        } else {
            row.addView(PlentyUi.text(this, getString(if (Recorder.state != Recorder.State.IDLE) R.string.rec_recording_now else R.string.rec_tap_to_record), 0.9f, on),
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        // the record button: white (or black, on a light bar) so it stands out on the bar
        row.addView(ImageView(this).apply {
            setImageResource(R.drawable.rec_ic_mic)
            imageTintList = ColorStateList.valueOf(if (Recorder.state != Recorder.State.IDLE) PlentyTheme.readableAccent(accent, on, true) else bar)
            background = RecUi.ripple(this@MainActivity, on, 32)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = getString(if (Recorder.state != Recorder.State.IDLE) R.string.rec_recording_now_short else R.string.rec_record)
            elevation = dp(3).toFloat()
            isClickable = true
            setOnClickListener {
                if (Player.playing) Player.pause()
                RecordActivity.open(this@MainActivity)
            }
        }, LinearLayout.LayoutParams(dp(64), dp(64)).apply { marginStart = dp(12) })
        bottom.addView(row)
    }

    private fun small(icon: Int, description: String, tint: Int, bg: Int, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(tint)
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = description
        background = RecUi.ripple(this@MainActivity, bg, 22)
        layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun speedText(s: Float) = (if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString()) + "×"
}
