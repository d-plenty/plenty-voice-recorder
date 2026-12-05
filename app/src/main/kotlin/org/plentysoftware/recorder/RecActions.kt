package org.plentysoftware.recorder

import android.app.Activity
import android.content.Intent
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.FileProvider
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.toast
import org.plentysoftware.ui.PlentyDialogs
import org.plentysoftware.ui.PlentyUi
import org.plentysoftware.ui.showPlenty
import java.io.File

/** What can be done with a recording, from the list or its details. */
object RecActions {
    private fun dp(a: Activity, v: Int) = PlentyUi.dp(a, v)

    private fun ask(a: Activity, title: String, start: String, hint: String, multi: Boolean, max: Int, done: (String) -> Unit) {
        val field = EditText(a).apply {
            setText(start)
            setSelection(start.length)
            if (!multi) setSingleLine() else minLines = 3
            this.hint = hint
            filters = arrayOf(android.text.InputFilter.LengthFilter(max))
            setTextColor(a.getProperTextColor())
            setHintTextColor(RecUi.muted(a))
        }
        val box = FrameLayout(a).apply { setPadding(dp(a, 20), dp(a, 8), dp(a, 20), 0); addView(field) }
        AlertDialog.Builder(a).setTitle(title).setView(box)
            .setPositiveButton(R.string.rec_save) { _, _ -> done(field.text.toString().trim()) }
            .setNegativeButton(android.R.string.cancel, null).showPlenty(a)
    }

    fun rename(a: Activity, r: RecStore.Recording) = ask(a, a.getString(R.string.rec_rename), r.name, a.getString(R.string.rec_name), false, RecStore.MAX_NAME) {
        val store = RecStore.get(a)
        if (it.isNotEmpty()) store.get(r.id)?.let { cur -> store.put(cur.copy(name = RecStore.cleanName(it))) }
    }

    fun describe(a: Activity, r: RecStore.Recording) = ask(a, a.getString(R.string.rec_description), r.note, a.getString(R.string.rec_note_hint), true, RecStore.MAX_NOTE) {
        val store = RecStore.get(a)
        store.get(r.id)?.let { cur -> store.put(cur.copy(note = it.take(RecStore.MAX_NOTE))) }
    }

    fun delete(a: Activity, r: RecStore.Recording, then: () -> Unit = {}) {
        PlentyDialogs.show(a, a.getString(R.string.rec_delete_title, r.name), a.getString(R.string.rec_delete_bin), a.getString(R.string.rec_delete), {
            if (Player.currentId == r.id) Player.stop()
            Transcriber.stop(a, r.id)
            RecStore.get(a).delete(r.id)
            org.plentysoftware.connect.ConnectSync.soon(a)
            then()
        }, a.getString(android.R.string.cancel))
    }

    /** Where a recording of yours is kept, and who it's shared with (each can edit or only view). */
    fun where(a: Activity, r: RecStore.Recording) {
        val place = when {
            r.local -> org.plentysoftware.share.ShareSheet.Place.DEVICE
            org.plentysoftware.share.Sharing.isShared(r.share) -> org.plentysoftware.share.ShareSheet.Place.FAMILY
            else -> org.plentysoftware.share.ShareSheet.Place.ACCOUNT
        }
        org.plentysoftware.share.ShareSheet.show(a, r.name, r.share, place) { share, p ->
            RecStore.get(a).setPlace(r.id, share, p == org.plentysoftware.share.ShareSheet.Place.DEVICE)
            org.plentysoftware.connect.ConnectSync.soon(a)
        }
    }

    /** Sends a copy to another app (messages, email, Bluetooth, Quick Share). Fetched from your server first if need be. */
    fun share(a: Activity, r: RecStore.Recording) {
        withFile(a, r) { f ->
            // a copy named after the recording, so the other app sees a sensible name
            val shareDir = File(a.cacheDir, "share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
            val safe = r.name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60).ifBlank { "Recording" }
            val copy = File(shareDir, "$safe.${RecStore.safeExt(r.ext)}")
            f.copyTo(copy, overwrite = true)
            a.runOnUiThread {
                val uri = FileProvider.getUriForFile(a, "${a.packageName}.provider", copy)
                val send = Intent(Intent.ACTION_SEND).setType((r.kind ?: RecFormat.M4A).mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                a.startActivity(Intent.createChooser(send, a.getString(R.string.rec_share)))
            }
        }
    }

    /**
     * Sends a copy straight to a phone nearby on the same Wi-Fi: this phone shows a QR code, and the other phone
     * scans it in Plenty Voice Recorder (Settings, Your data, Scan another phone's code). Encrypted, and nothing goes
     * through any server. It arrives there as a new recording of theirs, with its transcript and markers.
     */
    fun sendNearby(a: Activity, r: RecStore.Recording) {
        withFile(a, r) { f ->
            if (f.length() > RecData.NEARBY_LIMIT) {
                a.runOnUiThread { a.toast(R.string.rec_nearby_too_big, android.widget.Toast.LENGTH_LONG) }
                return@withFile
            }
            val bytes = RecData.packOne(a, r)
            a.runOnUiThread {
                if (a.isDestroyed) return@runOnUiThread
                val sender = org.plentysoftware.share.PlentyLan.send(a.packageName, RecData.appName, bytes) {
                    a.runOnUiThread { a.toast(org.fossify.commons.R.string.plenty_move_nearby_done) }
                }
                if (sender == null) {
                    a.toast(org.fossify.commons.R.string.plenty_move_no_wifi, android.widget.Toast.LENGTH_LONG)
                    return@runOnUiThread
                }
                val size = (260 * a.resources.displayMetrics.density).toInt()
                val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(a, 20), 0, dp(a, 20), 0) }
                box.addView(ImageView(a).apply {
                    setImageBitmap(org.plentysoftware.share.SendOnce.qr(sender.offer.link(), size))
                    adjustViewBounds = true
                    contentDescription = a.getString(org.fossify.commons.R.string.plenty_move_nearby_qr)
                })
                box.addView(PlentyUi.text(a, a.getString(R.string.rec_nearby_hint), 0.9f).apply { setPadding(0, dp(a, 10), 0, 0) })
                AlertDialog.Builder(a).setTitle(a.getString(R.string.rec_send_nearby_title, r.name)).setView(ScrollView(a).apply { addView(box) })
                    .setPositiveButton(org.fossify.commons.R.string.plenty_done, null)
                    .setOnDismissListener { sender.stop() }
                    .showPlenty(a)
            }
        }
    }

    /** The recording's audio here (fetched from your server first if need be), then [then] away from the main thread. */
    fun withFile(a: Activity, r: RecStore.Recording, then: (File) -> Unit) {
        val store = RecStore.get(a)
        org.fossify.commons.helpers.ensureBackgroundThread {
            var f = store.fileOf(r)
            if (f == null && r.hash.isNotEmpty()) {
                a.runOnUiThread { a.toast(R.string.rec_fetching) }
                f = try {
                    if (RecSync.fetchAudio(a, r)) store.get(r.id)?.let { store.fileOf(it) } else null
                } catch (_: Exception) {
                    null
                }
            }
            if (f == null) {
                a.runOnUiThread { a.toast(R.string.rec_cant_fetch) }
                return@ensureBackgroundThread
            }
            try {
                then(f)
            } catch (e: Exception) {
                a.runOnUiThread { a.toast(e.message ?: a.getString(R.string.rec_cant_fetch)) }
            }
        }
    }
}
