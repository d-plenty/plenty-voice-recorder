package org.plentysoftware.recorder

import android.app.Activity
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import org.fossify.commons.extensions.toast

/** One tap to record: a Record button on the home screen, and a Record tile in quick settings. */
object Shortcuts {
    /** Puts a Record button on the home screen (the launcher asks first). */
    fun pinRecord(a: Activity) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(a)) {
            a.toast(R.string.rec_shortcut_home_unsupported, android.widget.Toast.LENGTH_LONG)
            return
        }
        val info = ShortcutInfoCompat.Builder(a, "record-pinned")
            .setShortLabel(a.getString(R.string.rec_record))
            .setLongLabel(a.getString(R.string.rec_shortcut_long))
            .setIcon(IconCompat.createWithResource(a, R.mipmap.ic_shortcut_record))
            .setIntent(Intent(a, RecordShortcutActivity::class.java).setAction(Intent.ACTION_VIEW))
            .build()
        ShortcutManagerCompat.requestPinShortcut(a, info, null)
    }

    /** Offers the Record tile for quick settings (Android 13 and later ask; older ones are told how). */
    fun addTile(a: Activity) {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                a.getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(a, RecordTile::class.java), a.getString(R.string.rec_record),
                    Icon.createWithResource(a, R.drawable.rec_ic_mic), a.mainExecutor,
                ) { }
                return
            } catch (_: Exception) {
            }
        }
        org.plentysoftware.ui.PlentyDialogs.show(a, a.getString(R.string.rec_shortcut_tile), a.getString(R.string.rec_shortcut_tile_how), a.getString(org.fossify.commons.R.string.ok), {})
    }
}

/** What the home screen Record button and the app icon's Record shortcut open: recording, straight away. */
class RecordShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, RecordActivity::class.java).putExtra(RecordActivity.EXTRA_START, Recorder.state == Recorder.State.IDLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}

/** The Record tile in quick settings: shows whether it's recording, and opens the recording screen. */
class RecordTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = if (Recorder.state == Recorder.State.IDLE) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            label = getString(if (Recorder.state == Recorder.State.IDLE) R.string.rec_record else R.string.rec_recording)
            updateTile()
        }
    }

    @Suppress("DEPRECATION")
    override fun onClick() {
        super.onClick()
        val i = Intent(this, RecordActivity::class.java).putExtra(RecordActivity.EXTRA_START, Recorder.state == Recorder.State.IDLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // the microphone can only be started from the app's own screen: the tile opens it (and closes quick settings)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 7, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            startActivityAndCollapse(i)
        }
    }

    companion object {
        fun refresh(c: Context) {
            try {
                requestListeningState(c, ComponentName(c, RecordTile::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
