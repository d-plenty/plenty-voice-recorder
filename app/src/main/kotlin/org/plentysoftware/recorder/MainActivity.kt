package org.plentysoftware.recorder

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import org.plentysoftware.theme.PlentyTheme
import org.plentysoftware.ui.PlentyDialogs
import org.plentysoftware.ui.PlentyTopBar
import org.plentysoftware.ui.PlentyUi
import org.plentysoftware.ui.showPlenty
import org.fossify.commons.activities.BaseSimpleActivity
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.setNavigationBarAppearance
import org.fossify.commons.extensions.setStatusBarAppearance
import org.fossify.commons.extensions.toast

abstract class RecBaseActivity : BaseSimpleActivity() {
    override fun getAppIconIDs() = arrayListOf(R.mipmap.ic_launcher)
    override fun getAppLauncherName() = getString(R.string.app_launcher_name)
    override fun getRepositoryName() = null
}

/**
 * Your recordings: search, All or Starred, each with a play button and whether it's saved to your server; the player
 * and the record button along the bottom.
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
            setPadding(dp(16), dp(2), dp(16), dp(16))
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
        org.plentysoftware.welcome.PlentyWelcome.maybeShow(this)
    }

    override fun onDestroy() {
        store.removeListener(changed)
        Player.removeListener(playerChanged)
        Recorder.removeListener(playerChanged)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        top.colour()
        window.setStatusBarAppearance(PlentyTheme.shownBarColor(this))
        window.setNavigationBarAppearance(PlentyUi.cardColor(this))
        list.setBackgroundColor(page)
        draw()
        RecSync.maybeSync(this)
        org.plentysoftware.connect.ConnectSync.schedule(this)
    }

    private val page get() = getProperBackgroundColor()
    private val ink get() = getProperTextColor()
    private val muted get() = PlentyTheme.mix(ink, page, 0.4f)
    private val card get() = PlentyUi.cardColor(this)
    private val accent get() = PlentyTheme.buttonColor(this)
    private val textAccent get() = PlentyTheme.textAccent(this)
    private val soft get() = PlentyTheme.mix(card, accent, if (PlentyTheme.isDark(this)) 0.28f else 0.2f)
    private fun dp(v: Int) = PlentyUi.dp(this, v)

    private fun ripple(color: Int, radius: Int) = RippleDrawable(
        ColorStateList.valueOf(PlentyTheme.mix(color, if (PlentyTheme.luminance(color) > 0.5) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), 0.16f)),
        PlentyUi.rounded(this, color, radius, stroke = if (PlentyTheme.isSimple(this) || PlentyTheme.highContrast(this)) muted else 0), null,
    )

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
        val shownItems = ArrayList<() -> View>()
        // All or Starred
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("all" to getString(R.string.rec_all), "starred" to getString(R.string.rec_starred)).forEach { (id, name) ->
            val on = prefs.filter == id
            chips.addView(TextView(this).apply {
                text = name
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                val bg = if (on) accent else card
                setTextColor(if (on) PlentyTheme.onColor(bg) else PlentyTheme.readableAccent(accent, bg, true))
                background = ripple(bg, 20)
                minHeight = dp(40)
                setPadding(dp(16), 0, dp(16), 0)
                isClickable = true
                setOnClickListener { prefs.filter = id; draw() }
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
        }
        shownItems.add { chips.detached() }
        val all = store.all()
        val shown = all.filter { (prefs.filter != "starred" || it.starred) && (query.isBlank() || it.name.contains(query, true) || it.note.contains(query, true)) }
        if (shown.isEmpty()) {
            val emptyView = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                // less room above it on a short screen (a phone turned sideways), so it isn't under the player
                setPadding(dp(24), dp(if (resources.configuration.screenHeightDp < 500) 12 else 64), dp(24), dp(24))
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(R.drawable.rec_ic_mic)
                    imageTintList = ColorStateList.valueOf(textAccent)
                    background = PlentyUi.rounded(this@MainActivity, soft, 24)
                    scaleType = ImageView.ScaleType.CENTER
                }, LinearLayout.LayoutParams(dp(72), dp(72)))
                addView(PlentyUi.text(this@MainActivity, getString(if (all.isEmpty()) R.string.rec_none else R.string.rec_none_match), 1.15f, bold = true).apply { gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(6)) })
                if (all.isEmpty()) addView(PlentyUi.text(this@MainActivity, getString(R.string.rec_none_hint), 0.9f, muted).apply { gravity = Gravity.CENTER })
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

    /** A view made once for the list, taken off the row it was on before (the list reuses rows). */
    private fun View.detached(): View = also { (it.parent as? ViewGroup)?.removeView(it) }

    private fun row(r: RecStore.Recording): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ripple(card, 22)
            setPadding(dp(12), dp(12), dp(14), dp(12))
            isClickable = true
            setOnClickListener { play(r) }
            setOnLongClickListener { menu(r); true }
        }
        val current = Player.currentId == r.id
        box.addView(ImageView(this).apply {
            setImageResource(if (current && Player.playing) R.drawable.rec_ic_pause else R.drawable.rec_ic_play)
            imageTintList = ColorStateList.valueOf(PlentyTheme.readableAccent(accent, soft, true))
            background = PlentyUi.rounded(this@MainActivity, soft, 22)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = getString(if (current && Player.playing) R.string.rec_pause_named else R.string.rec_play_named, r.name)
            isClickable = true
            setOnClickListener { play(r) }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        val words = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
        words.addView(PlentyUi.text(this, r.name, 1f, bold = true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        val whenText = DateUtils.getRelativeTimeSpanString(r.made, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
        words.addView(PlentyUi.text(this, listOfNotNull(whenText, RecStore.duration(r.seconds), whose(r)).joinToString(" · "), 0.82f, muted))
        // said in words, not only by the cloud's colour: a long recording that can't go to the server
        if (tooBig(r)) words.addView(PlentyUi.text(this, getString(R.string.rec_too_big_short), 0.78f, muted))
        box.addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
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

    /** Joined, yours, and over what the server takes in one go: it stays on this phone only. */
    private fun tooBig(r: RecStore.Recording) = org.plentysoftware.connect.Connect.client(this).isJoined && r.owner.isEmpty() && !r.local &&
        r.hash.isEmpty() && r.size > RecSync.MAX_UPLOAD

    private fun play(r: RecStore.Recording) {
        Player.toggle(this, r) { problem -> toast(problem) }
    }

    private fun menu(r: RecStore.Recording) {
        val mine = r.owner.isEmpty()
        val edit = mine || org.plentysoftware.share.Sharing.canEdit(r.share, r.owner, org.plentysoftware.connect.Connect.client(this).personId)
        val options = listOfNotNull(
            if (edit) getString(R.string.rec_rename) to { rename(r) } else null,
            if (edit) getString(if (r.starred) R.string.rec_unstar else R.string.rec_star) to { store.put(r.copy(starred = !r.starred)) } else null,
            if (edit) getString(R.string.rec_add_note) to { note(r) } else null,
            getString(R.string.rec_share) to { share(r) },
            getString(R.string.rec_send_nearby) to { sendNearby(r) },
            if (mine) getString(R.string.rec_where_kept) to { where(r) } else null,
            if (!mine) null else getString(R.string.rec_delete) to {
                PlentyDialogs.show(this, getString(R.string.rec_delete_title, r.name), getString(R.string.rec_delete_bin), getString(R.string.rec_delete), {
                    if (Player.currentId == r.id) Player.stop()
                    store.delete(r.id)
                    org.plentysoftware.connect.ConnectSync.soon(this)
                }, getString(android.R.string.cancel))
                Unit
            },
        )
        AlertDialog.Builder(this).setTitle(r.name).setItems(options.map { it.first }.toTypedArray()) { _, i -> options[i].second() }.showPlenty(this)
    }

    /** Where a recording of yours is kept, and who it's shared with (each can edit or only view). */
    private fun where(r: RecStore.Recording) {
        val place = when {
            r.local -> org.plentysoftware.share.ShareSheet.Place.DEVICE
            org.plentysoftware.share.Sharing.isShared(r.share) -> org.plentysoftware.share.ShareSheet.Place.FAMILY
            else -> org.plentysoftware.share.ShareSheet.Place.ACCOUNT
        }
        org.plentysoftware.share.ShareSheet.show(this, r.name, r.share, place) { share, p ->
            store.setPlace(r.id, share, p == org.plentysoftware.share.ShareSheet.Place.DEVICE)
            org.plentysoftware.connect.ConnectSync.soon(this)
        }
    }

    /** Under a recording: whose it is (shared with you), or that you've shared it, or that it's on this phone only. */
    private fun whose(r: RecStore.Recording): String? = when {
        r.owner.isNotEmpty() -> getString(R.string.rec_theirs, if (r.owner == "household") getString(R.string.rec_household)
            else org.plentysoftware.connect.Connect.client(this).people.toMap()[r.owner] ?: getString(R.string.rec_someone))
        r.local -> getString(R.string.rec_phone_only)
        org.plentysoftware.share.Sharing.isShared(r.share) -> getString(R.string.rec_shared)
        else -> null
    }

    private fun ask(title: String, start: String, hint: String, multi: Boolean = false, done: (String) -> Unit) {
        val field = EditText(this).apply {
            setText(start)
            if (!multi) setSingleLine() else minLines = 3
            this.hint = hint
            setTextColor(ink)
            setHintTextColor(muted)
        }
        val box = FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(field) }
        AlertDialog.Builder(this).setTitle(title).setView(box)
            .setPositiveButton(R.string.rec_save) { _, _ -> done(field.text.toString().trim()) }
            .setNegativeButton(android.R.string.cancel, null).showPlenty(this)
    }

    private fun rename(r: RecStore.Recording) = ask(getString(R.string.rec_rename), r.name, getString(R.string.rec_name)) {
        if (it.isNotEmpty()) store.put(r.copy(name = it.take(80)))
    }

    private fun note(r: RecStore.Recording) = ask(getString(R.string.rec_add_note), r.note, getString(R.string.rec_note_hint), multi = true) {
        store.put(r.copy(note = it.take(2000)))
    }

    /** Sends a copy to another app (messages, email, Bluetooth, Quick Share). Fetched from your server first if need be. */
    private fun share(r: RecStore.Recording) {
        withFile(r) { f ->
            // a copy named after the recording, so the other app sees a sensible name
            val shareDir = java.io.File(cacheDir, "share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
            val safe = r.name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60).ifBlank { "Recording" }
            val copy = java.io.File(shareDir, "$safe.${RecStore.safeExt(r.ext)}")
            f.copyTo(copy, overwrite = true)
            runOnUiThread {
                val uri = FileProvider.getUriForFile(this, "$packageName.provider", copy)
                val send = Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(Intent.createChooser(send, getString(R.string.rec_share)))
            }
        }
    }

    /**
     * Sends a copy straight to a phone nearby on the same Wi-Fi: this phone shows a QR code, and the other phone
     * scans it in Plenty Voice Recorder (Settings, Move your data, Scan another phone's code). Encrypted, and
     * nothing goes through any server. It arrives there as a new recording of theirs.
     */
    private fun sendNearby(r: RecStore.Recording) {
        withFile(r) { f ->
            if (f.length() > RecData.NEARBY_LIMIT) {
                runOnUiThread { toast(R.string.rec_nearby_too_big, android.widget.Toast.LENGTH_LONG) }
                return@withFile
            }
            val bytes = RecData.packOne(this, r)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                val sender = org.plentysoftware.share.PlentyLan.send(packageName, RecData.appName, bytes) {
                    runOnUiThread { toast(org.fossify.commons.R.string.plenty_move_nearby_done) }
                }
                if (sender == null) {
                    toast(org.fossify.commons.R.string.plenty_move_no_wifi, android.widget.Toast.LENGTH_LONG)
                    return@runOnUiThread
                }
                val size = (260 * resources.displayMetrics.density).toInt()
                val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), 0, dp(20), 0) }
                box.addView(ImageView(this).apply {
                    setImageBitmap(org.plentysoftware.share.SendOnce.qr(sender.offer.link(), size))
                    adjustViewBounds = true
                    contentDescription = getString(org.fossify.commons.R.string.plenty_move_nearby_qr)
                })
                box.addView(PlentyUi.text(this, getString(R.string.rec_nearby_hint), 0.9f, ink).apply { setPadding(0, dp(10), 0, 0) })
                AlertDialog.Builder(this).setTitle(getString(R.string.rec_send_nearby_title, r.name)).setView(ScrollView(this).apply { addView(box) })
                    .setPositiveButton(org.fossify.commons.R.string.plenty_done, null)
                    .setOnDismissListener { sender.stop() }
                    .showPlenty(this)
            }
        }
    }

    /** The recording's audio here (fetched from your server first if need be), then [then] away from the main thread. */
    private fun withFile(r: RecStore.Recording, then: (java.io.File) -> Unit) {
        org.fossify.commons.helpers.ensureBackgroundThread {
            var f = store.fileOf(r)
            if (f == null && r.hash.isNotEmpty()) {
                runOnUiThread { toast(R.string.rec_fetching) }
                f = try {
                    if (RecSync.fetchAudio(this, r)) store.get(r.id)?.let { store.fileOf(it) } else null
                } catch (_: Exception) {
                    null
                }
            }
            if (f == null) {
                runOnUiThread { toast(R.string.rec_cant_fetch) }
                return@ensureBackgroundThread
            }
            try {
                then(f)
            } catch (e: Exception) {
                runOnUiThread { toast(e.message ?: getString(R.string.rec_cant_fetch)) }
            }
        }
    }

    // ---------------------------------------------------------------- the player and the record button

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
        bottom.background = PlentyUi.rounded(this, card, 28, bottom = false)
        bottom.elevation = dp(8).toFloat()
        bottom.setPadding(dp(18), dp(14), dp(18), dp(14))
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(bottom) { v, insets ->
            val b = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom
            v.setPadding(dp(18), dp(14), dp(18), dp(14) + b)
            insets
        }
        // drawn again on every change: ask for the navigation bar's height again, or the player slips under it
        androidx.core.view.ViewCompat.requestApplyInsets(bottom)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val current = Player.currentId?.let { store.get(it) }
        if (current != null) {
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            info.addView(PlentyUi.text(this, current.name, 0.95f, bold = true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            if (Player.loading) {
                info.addView(PlentyUi.text(this, getString(R.string.rec_fetching), 0.8f, muted))
            } else {
                val seek = SeekBar(this).apply {
                    max = Player.length.coerceAtLeast(1)
                    progress = Player.position
                    progressTintList = ColorStateList.valueOf(accent)
                    thumbTintList = ColorStateList.valueOf(accent)
                    progressBackgroundTintList = ColorStateList.valueOf(soft)
                    contentDescription = getString(R.string.rec_position)
                    setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) Player.seekTo(p) }
                        override fun onStartTrackingTouch(s: SeekBar?) { dragging = true }
                        override fun onStopTrackingTouch(s: SeekBar?) { dragging = false }
                    })
                }
                info.addView(seek, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                seekView = seek
                timeView = PlentyUi.text(this, getString(R.string.rec_of, RecStore.duration(Player.position / 1000), RecStore.duration(Player.length / 1000)), 0.78f, muted)
                info.addView(timeView)
            }
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(small(R.drawable.rec_ic_back10, getString(R.string.rec_back_10)) { Player.seekBy(-10_000) })
            row.addView(small(if (Player.playing) R.drawable.rec_ic_pause else R.drawable.rec_ic_play, getString(if (Player.playing) R.string.rec_pause else R.string.rec_play)) { play(current) })
            row.addView(TextView(this).apply {
                text = speedText(prefs.speed)
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(textAccent)
                gravity = Gravity.CENTER
                minWidth = dp(44)
                minHeight = dp(44)
                contentDescription = getString(R.string.rec_speed, speedText(prefs.speed))
                isClickable = true
                setOnClickListener {
                    val speeds = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)
                    Player.setSpeed(this@MainActivity, speeds[(speeds.indexOf(prefs.speed) + 1) % speeds.size])
                }
            })
        } else {
            row.addView(PlentyUi.text(this, getString(if (Recorder.state != Recorder.State.IDLE) R.string.rec_recording_now else R.string.rec_tap_to_record), 0.9f, muted), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        // the record button
        row.addView(ImageView(this).apply {
            setImageResource(R.drawable.rec_ic_mic)
            imageTintList = ColorStateList.valueOf(PlentyTheme.onColor(accent))
            background = ripple(accent, 32)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = getString(R.string.rec_record)
            elevation = dp(3).toFloat()
            isClickable = true
            setOnClickListener {
                if (Player.playing) Player.stop()
                startActivity(Intent(this@MainActivity, RecordActivity::class.java))
            }
        }, LinearLayout.LayoutParams(dp(64), dp(64)).apply { marginStart = dp(12) })
        bottom.addView(row)
    }

    private fun small(icon: Int, description: String, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(ink)
        scaleType = ImageView.ScaleType.CENTER
        contentDescription = description
        background = ripple(card, 22)
        layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        isClickable = true
        setOnClickListener { onClick() }
    }

    private fun speedText(s: Float) = (if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString()) + "×"
}
