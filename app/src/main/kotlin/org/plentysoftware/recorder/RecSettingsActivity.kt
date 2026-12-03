package org.plentysoftware.recorder

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import org.plentysoftware.settings.ConnectPage
import org.plentysoftware.settings.PlentySettingsScreen
import org.plentysoftware.settings.SettingsPage
import org.plentysoftware.settings.SettingsRow
import org.plentysoftware.settings.SettingsSection
import org.plentysoftware.settings.SharedPages
import org.fossify.commons.extensions.toast

/** Plenty Voice Recorder's settings: recording first, then the pages every Plenty app has. */
class RecSettingsActivity : RecBaseActivity() {
    private lateinit var screen: PlentySettingsScreen
    private val prefs by lazy { RecPrefs(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = PlentySettingsScreen(this, ::page) { row -> if (SharedPages.changesLook(row, this)) recreate() }
        screen.onCreate()
    }

    override fun onResume() {
        super.onResume()
        screen.onResume()
    }

    private fun s(id: Int) = getString(id)

    private fun page(id: String): SettingsPage? = when (id) {
        PlentySettingsScreen.MAIN -> main()
        RECORDING -> recording()
        ABOUT -> about()
        ConnectPage.ID -> ConnectPage.page(
            activity = this,
            kinds = listOf(RecSync.RECORDINGS to s(R.string.rec_sync_kind)),
            syncNow = {
                toast(org.fossify.commons.R.string.plenty_connect_syncing)
                RecSync.maybeSync(this, force = true) { problem ->
                    runOnUiThread {
                        toast(problem ?: s(org.fossify.commons.R.string.plenty_connect_sync_done))
                        if (!isDestroyed) screen.draw()
                    }
                }
            },
            redraw = { screen.draw() },
        )
        else -> SharedPages.shared(this, id) { screen.draw() }
    }

    private fun main(): SettingsPage {
        SharedPages.issuesUrl = "$REPO/issues"
        return SharedPages.main(
            context = this,
            icon = R.drawable.rec_ic_mic,
            description = s(R.string.rec_settings_desc),
            appSections = listOf(
                SettingsSection(
                    s(R.string.rec_section), listOf(
                        SettingsRow.Page(s(R.string.rec_recording_page), R.drawable.rec_ic_mic, RECORDING, summary = {
                            s(if (prefs.quality == "high") R.string.rec_quality_high else R.string.rec_quality_standard)
                        }),
                    )
                ),
            ),
            helpUrl = "$REPO#readme",
            aboutPage = ABOUT,
        )
    }

    private fun recording() = SettingsPage(
        RECORDING, s(R.string.rec_recording_page), R.drawable.rec_ic_mic, s(R.string.rec_recording_desc), listOf(
            SettingsSection(
                null, listOf(
                    SettingsRow.Choice(
                        s(R.string.rec_quality), s(R.string.rec_quality_info),
                        options = { listOf("high" to s(R.string.rec_quality_high), "standard" to s(R.string.rec_quality_standard)) },
                        get = { prefs.quality }, set = { prefs.quality = it },
                    ),
                    SettingsRow.Toggle(s(R.string.rec_screen_on), s(R.string.rec_screen_on_info), get = { prefs.keepScreenOn }, set = { prefs.keepScreenOn = it }),
                )
            ),
            SettingsSection(
                s(R.string.rec_storage), listOf(
                    SettingsRow.Action(s(R.string.rec_space_used), value = {
                        val bytes = RecStore.get(this).dir.listFiles()?.sumOf { it.length() } ?: 0L
                        android.text.format.Formatter.formatShortFileSize(this, bytes)
                    }) {},
                    SettingsRow.Note(s(R.string.rec_storage_note)),
                )
            ),
        )
    )

    private fun about() = SettingsPage(
        ABOUT, s(R.string.rec_about), org.fossify.commons.R.drawable.plenty_ic_about, s(R.string.rec_about_desc), listOf(
            SettingsSection(
                null, listOf(
                    SettingsRow.Action(s(R.string.rec_version), value = { BuildConfig.VERSION_NAME }) {},
                    SettingsRow.Action(s(R.string.rec_licence), value = { "GPL-3.0" }) { open(it, "$REPO/blob/main/LICENSE") },
                    SettingsRow.Action(s(R.string.rec_source), value = { REPO.removePrefix("https://") }) { open(it, REPO) },
                )
            ),
            SettingsSection(null, listOf(SettingsRow.Note(s(R.string.rec_privacy)))),
        )
    )

    private fun open(activity: Activity, url: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
        }
    }

    companion object {
        const val RECORDING = "recording"
        const val ABOUT = "about"
        private const val REPO = "https://github.com/plentysoftware/plenty-voice-recorder"
    }
}
