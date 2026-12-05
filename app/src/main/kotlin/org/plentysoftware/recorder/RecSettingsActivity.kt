package org.plentysoftware.recorder

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import org.fossify.commons.extensions.toast
import org.plentysoftware.settings.ConnectPage
import org.plentysoftware.settings.PlentySettingsScreen
import org.plentysoftware.settings.SettingsPage
import org.plentysoftware.settings.SettingsRow
import org.plentysoftware.settings.SettingsSection
import org.plentysoftware.settings.SharedPages
import org.plentysoftware.ui.PlentyChoice
import org.plentysoftware.ui.PlentyDialogs
import org.plentysoftware.ui.choose

/** Plenty Voice Recorder's settings: recording and transcription first, then the pages every Plenty app has. */
class RecSettingsActivity : RecBaseActivity() {
    private lateinit var screen: PlentySettingsScreen
    private val prefs by lazy { RecPrefs(this) }
    private val modelsChanged = { runOnUiThread { if (!isDestroyed) screen.draw() } }

    /** Picking a folder to save recordings to, or to add them from. */
    private var folderSave = true
    private val pickFolder = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) withFolder(uri, folderSave)
    }
    private val pickModel = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importModel(uri)
    }
    private val askLocation = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { got ->
        if (got.values.none { it }) {
            prefs.location = false
            toast(R.string.rec_location_denied, android.widget.Toast.LENGTH_LONG)
        }
        screen.draw()
    }

    private fun withFolder(uri: Uri, save: Boolean) {
        toast(if (save) R.string.rec_folder_saving else R.string.rec_folder_adding)
        org.fossify.commons.helpers.ensureBackgroundThread {
            val message = try {
                val r = if (save) RecFolder.save(this, uri) else RecFolder.add(this, uri)
                val n = resources.getQuantityString(R.plurals.rec_recordings, r.done, r.done)
                when {
                    save && r.missing > 0 -> getString(R.string.rec_folder_saved_some, n, r.missing)
                    save -> getString(R.string.rec_folder_saved, n)
                    else -> getString(R.string.rec_imported, n)
                }
            } catch (e: Exception) {
                e.message ?: getString(R.string.rec_folder_cant)
            }
            runOnUiThread {
                toast(message, android.widget.Toast.LENGTH_LONG)
                if (!isDestroyed) screen.draw()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = PlentySettingsScreen(this, ::page) { row -> if (SharedPages.changesLook(row, this)) recreate() }
        screen.onCreate()
        Models.onChange(modelsChanged)
        Transcriber.onChange(modelsChanged)
    }

    override fun onDestroy() {
        Models.removeListener(modelsChanged)
        Transcriber.removeListener(modelsChanged)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        screen.onResume()
    }

    private fun s(id: Int) = getString(id)
    private fun s(id: Int, vararg a: Any) = getString(id, *a)

    private fun page(id: String): SettingsPage? = when (id) {
        PlentySettingsScreen.MAIN -> main()
        RECORDING -> recording()
        TRANSCRIPTION -> transcription()
        DATA -> data()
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

    private fun specLine() = prefs.spec.let { sp ->
        if (sp.format.hasRate) sp.describe(s(R.string.rec_mono), s(R.string.rec_stereo)) else "${sp.format.label} · ${s(R.string.rec_3gp_fixed)}"
    }

    private fun transcriptionLine(): String = when {
        !prefs.transcription -> s(R.string.rec_off)
        Models.current(this) == null -> s(R.string.rec_transcribe_needs_model)
        else -> s(R.string.rec_transcription_on_with, Models.current(this)!!.name)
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
                        SettingsRow.Page(s(R.string.rec_recording_page), R.drawable.rec_ic_mic, RECORDING, summary = { specLine() }),
                        SettingsRow.Page(s(R.string.rec_transcription), R.drawable.rec_ic_transcript, TRANSCRIPTION, summary = { transcriptionLine() }),
                    )
                ),
            ),
            // this app's own Your data page: Move your data, then saving to and adding from a folder
            dataPage = DATA,
            helpUrl = "$REPO#readme",
            aboutPage = ABOUT,
        )
    }

    // ---------------------------------------------------------------- recording

    private fun recording(): SettingsPage {
        val f = { prefs.format }
        return SettingsPage(
            RECORDING, s(R.string.rec_recording_page), R.drawable.rec_ic_mic, s(R.string.rec_recording_desc), listOf(
                SettingsSection(
                    s(R.string.rec_defaults), listOf(
                        SettingsRow.Choice(
                            s(R.string.rec_format), s(R.string.rec_format_info),
                            options = { RecFormat.entries.map { it to "${it.label}: ${formatLine(it)}" } },
                            get = { prefs.format }, set = { prefs.format = it },
                        ),
                        SettingsRow.Choice(
                            s(R.string.rec_quality), s(R.string.rec_quality_info),
                            options = { listOf("high" to s(R.string.rec_quality_high), "standard" to s(R.string.rec_quality_standard)) },
                            get = { prefs.quality }, set = { prefs.quality = it },
                            visible = { f().hasQuality },
                        ),
                        SettingsRow.Choice(
                            s(R.string.rec_rate), s(R.string.rec_rate_info),
                            options = { RecFormat.RATES.map { it to rateLabel(it) } },
                            get = { prefs.rate }, set = { prefs.rate = it },
                            visible = { f().hasRate },
                        ),
                        SettingsRow.Choice(
                            s(R.string.rec_channels), s(R.string.rec_channels_info),
                            options = { listOf(1 to s(R.string.rec_mono_long), 2 to s(R.string.rec_stereo_long)) },
                            get = { prefs.channels }, set = { prefs.channels = it },
                            visible = { f().hasRate },
                        ),
                        SettingsRow.Note(s(R.string.rec_defaults_note)),
                    )
                ),
                SettingsSection(
                    s(R.string.rec_microphone), listOf(
                        SettingsRow.Choice(
                            s(R.string.rec_microphone), s(R.string.rec_microphone_info),
                            options = { Mics.choices(this).let { c -> if (c.none { it.first == prefs.mic }) c + (prefs.mic to Mics.labelFor(this, prefs.mic)) else c } },
                            get = { prefs.mic }, set = { prefs.mic = it },
                        ),
                        SettingsRow.Toggle(s(R.string.rec_noise), s(R.string.rec_noise_info), get = { prefs.noiseReduction }, set = { prefs.noiseReduction = it },
                            visible = { android.media.audiofx.NoiseSuppressor.isAvailable() }),
                        SettingsRow.Toggle(s(R.string.rec_agc), s(R.string.rec_agc_info), get = { prefs.autoVolume }, set = { prefs.autoVolume = it },
                            visible = { android.media.audiofx.AutomaticGainControl.isAvailable() }),
                    )
                ),
                SettingsSection(
                    s(R.string.rec_while_recording), listOf(
                        SettingsRow.Toggle(s(R.string.rec_screen_on), s(R.string.rec_screen_on_info), get = { prefs.keepScreenOn }, set = { prefs.keepScreenOn = it }),
                        SettingsRow.Toggle(s(R.string.rec_start_now), s(R.string.rec_start_now_info), get = { prefs.startStraightAway }, set = { prefs.startStraightAway = it }),
                        SettingsRow.Toggle(s(R.string.rec_location_setting), s(R.string.rec_location_info), get = { prefs.location }, set = { on ->
                            prefs.location = on
                            if (on && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                                askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            }
                        }),
                    )
                ),
                SettingsSection(
                    s(R.string.rec_shortcuts), listOf(
                        SettingsRow.Action(s(R.string.rec_shortcut_home), s(R.string.rec_shortcut_home_info), icon = R.drawable.rec_ic_home) { a -> Shortcuts.pinRecord(a) },
                        SettingsRow.Action(s(R.string.rec_shortcut_tile), s(R.string.rec_shortcut_tile_info), icon = R.drawable.rec_ic_tile) { a -> Shortcuts.addTile(a) },
                    )
                ),
                SettingsSection(
                    s(R.string.rec_playing), listOf(
                        SettingsRow.Toggle(s(R.string.rec_skip_silence), s(R.string.rec_skip_silence_info), get = { prefs.skipSilence }, set = { Player.setSkipSilence(this, it) }),
                    )
                ),
                SettingsSection(
                    s(R.string.rec_storage), listOf(
                        SettingsRow.Action(s(R.string.rec_space_used), value = {
                            val store = RecStore.get(this)
                            val bytes = listOf(store.dir, store.binDir).sumOf { d -> d.listFiles()?.sumOf { it.length() } ?: 0L }
                            android.text.format.Formatter.formatShortFileSize(this, bytes)
                        }) {},
                        SettingsRow.Note(s(R.string.rec_storage_note)),
                    )
                ),
            )
        )
    }

    private fun formatLine(f: RecFormat) = s(when (f) {
        RecFormat.M4A -> R.string.rec_format_m4a
        RecFormat.WAV -> R.string.rec_format_wav
        RecFormat.FLAC -> R.string.rec_format_flac
        RecFormat.MP3 -> R.string.rec_format_mp3
        RecFormat.THREE_GP -> R.string.rec_format_3gp
    })

    private fun rateLabel(r: Int) = RecSpec.khz(r) + when (r) {
        8_000 -> " · " + s(R.string.rec_rate_8)
        16_000 -> " · " + s(R.string.rec_rate_16)
        44_100 -> " · " + s(R.string.rec_rate_44)
        48_000 -> " · " + s(R.string.rec_rate_48)
        else -> ""
    }

    // ---------------------------------------------------------------- transcription

    private fun transcription(): SettingsPage {
        val on = { prefs.transcription }
        val modelRows = ArrayList<SettingsRow>()
        Models.KNOWN.forEach { k -> modelRows.add(modelRow(k)) }
        Models.installed(this).filter { it.known == null }.forEach { m ->
            modelRows.add(SettingsRow.Action(m.name, s(R.string.rec_model_imported_about), value = { modelState(m.id, true) }, icon = R.drawable.rec_ic_file) { a ->
                modelMenu(a, m)
            })
        }
        modelRows.add(SettingsRow.Action(s(R.string.rec_model_import), s(R.string.rec_model_import_info), icon = R.drawable.rec_ic_import) {
            pickModel.launch(arrayOf("application/octet-stream", "*/*"))
        })
        modelRows.add(SettingsRow.Action(s(R.string.rec_model_futo), s(R.string.rec_model_futo_info), icon = R.drawable.rec_ic_link) { a -> open(a, Models.FUTO_PAGE) })
        return SettingsPage(
            TRANSCRIPTION, s(R.string.rec_transcription), R.drawable.rec_ic_transcript, s(R.string.rec_transcription_desc), listOf(
                SettingsSection(
                    null, listOf(
                        SettingsRow.Toggle(s(R.string.rec_transcription_setting), s(R.string.rec_transcription_info), get = { prefs.transcription }, set = {
                            prefs.transcription = it
                            prefs.askedTranscription = true
                        }),
                        SettingsRow.Toggle(s(R.string.rec_transcribe_on_start), s(R.string.rec_transcribe_on_start_info), get = { prefs.transcribeOnStart }, set = { prefs.transcribeOnStart = it }, visible = on),
                        SettingsRow.Note(Transcriber.problem ?: if (!Native.available(this)) s(R.string.rec_native_missing) else s(R.string.rec_transcription_private)),
                    )
                ),
                SettingsSection(s(R.string.rec_models), modelRows + SettingsRow.Note(s(R.string.rec_models_note))),
            )
        )
    }

    private fun modelState(id: String, installed: Boolean): String = when {
        Models.downloading == id -> s(R.string.rec_model_downloading, (Models.progress * 100).toInt())
        installed && Models.current(this)?.id == id -> s(R.string.rec_model_in_use)
        installed -> s(R.string.rec_model_on_phone)
        else -> ""
    }

    private fun modelRow(k: Models.Known): SettingsRow {
        val title = if (k.id == Models.RECOMMENDED) s(R.string.rec_model_recommended, k.name) else k.name
        return SettingsRow.Action(title, s(k.about), value = {
            val installed = Models.isInstalled(this, k)
            modelState(k.id, installed).ifEmpty { s(R.string.rec_model_download_size, Models.size(this, k.bytes)) }
        }, icon = R.drawable.rec_ic_download) { a ->
            when {
                Models.downloading == k.id -> PlentyDialogs.show(a, k.name, s(R.string.rec_model_stop_q), s(R.string.rec_model_stop), { Models.cancelDownload() }, s(android.R.string.cancel))
                Models.isInstalled(this, k) -> Models.installed(this).firstOrNull { it.id == k.id }?.let { modelMenu(a, it) }
                else -> download(a, k)
            }
        }
    }

    private fun download(a: Activity, k: Models.Known) {
        PlentyDialogs.show(a, s(R.string.rec_model_download_title, k.name), s(R.string.rec_model_download_body, Models.size(this, k.bytes)), s(R.string.rec_model_download), {
            prefs.transcription = true
            prefs.askedTranscription = true
            toast(s(R.string.rec_model_downloading, 0))
            org.fossify.commons.helpers.ensureBackgroundThread {
                val problem = Models.download(this, k)
                runOnUiThread {
                    toast(problem ?: s(R.string.rec_model_ready, k.name), android.widget.Toast.LENGTH_LONG)
                    if (!isDestroyed) screen.draw()
                }
                // anything waiting for a model is transcribed now
                if (problem == null && Transcriber.pendingAll(this) > 0) runOnUiThread { Transcriber.start(this) }
            }
        }, s(android.R.string.cancel))
    }

    private fun modelMenu(a: Activity, m: Models.Model) {
        val inUse = Models.current(this)?.id == m.id
        PlentyDialogs.choose(a, m.name, m.known?.let { s(it.about) } ?: s(R.string.rec_model_imported_about), listOfNotNull(
            if (!inUse) PlentyChoice(s(R.string.rec_model_use)) { Models.use(this, m.id); screen.draw() } else null,
            PlentyChoice(s(R.string.rec_model_delete), s(R.string.rec_model_delete_info, Models.size(this, m.file.length())), danger = true) {
                Models.delete(this, m)
                screen.draw()
            },
        ))
    }

    private fun importModel(uri: Uri) {
        val name = try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (_: Exception) {
            null
        }
        toast(R.string.rec_model_importing)
        org.fossify.commons.helpers.ensureBackgroundThread {
            val problem = Models.import(this, uri, name)
            runOnUiThread {
                if (problem == null) {
                    prefs.transcription = true
                    prefs.askedTranscription = true
                }
                toast(problem ?: s(R.string.rec_model_imported), android.widget.Toast.LENGTH_LONG)
                if (!isDestroyed) screen.draw()
                if (problem == null && Transcriber.pendingAll(this) > 0) Transcriber.start(this)
            }
        }
    }

    // ---------------------------------------------------------------- your data

    /** Move your data (the same in every app), then this app's own: recordings as sound files in a folder. */
    private fun data() = SharedPages.yourData(this, listOf(
        SettingsSection(
            s(R.string.rec_folder_section), listOf(
                SettingsRow.Action(s(R.string.rec_folder_save), s(R.string.rec_folder_save_info), icon = org.fossify.commons.R.drawable.plenty_ic_backup) {
                    folderSave = true
                    pickFolder.launch(null)
                },
                SettingsRow.Action(s(R.string.rec_folder_add), s(R.string.rec_folder_add_info), icon = org.fossify.commons.R.drawable.plenty_ic_import) {
                    folderSave = false
                    pickFolder.launch(null)
                },
            )
        ),
    ), id = DATA)

    // ---------------------------------------------------------------- about

    private fun about() = SettingsPage(
        ABOUT, s(R.string.rec_about), org.fossify.commons.R.drawable.plenty_ic_about, s(R.string.rec_about_desc), listOf(
            SettingsSection(
                null, listOf(
                    SettingsRow.Action(s(R.string.rec_version), value = { BuildConfig.VERSION_NAME }) {},
                    SettingsRow.Action(s(R.string.rec_made_by), value = { "Plenty Software" }) { open(it, "https://apps.plentysoftware.org") },
                    SettingsRow.Action(s(R.string.rec_licence), value = { "GPL-3.0" }) { open(it, "$REPO/blob/main/LICENSE") },
                    SettingsRow.Action(s(R.string.rec_source), value = { REPO.removePrefix("https://") }) { open(it, REPO) },
                    SettingsRow.Action(s(R.string.rec_whats_new), value = { BuildConfig.VERSION_NAME }) { open(it, "$REPO/releases") },
                )
            ),
            SettingsSection(s(R.string.rec_credits), listOf(
                SettingsRow.Action("whisper.cpp", s(R.string.rec_credit_whisper), value = { "MIT" }) { open(it, "https://github.com/ggml-org/whisper.cpp") },
                SettingsRow.Action(s(R.string.rec_credit_futo_title), s(R.string.rec_credit_futo), value = { "Apache-2.0" }) { open(it, Models.FUTO_PAGE) },
                SettingsRow.Action("LAME", s(R.string.rec_credit_lame), value = { "LGPL-2.0" }) { open(it, "https://lame.sourceforge.io") },
                SettingsRow.Action("Media3", s(R.string.rec_credit_media3), value = { "Apache-2.0" }) { open(it, "https://github.com/androidx/media") },
                SettingsRow.Action("Fossify", s(R.string.rec_credit_fossify), value = { "GPL-3.0" }) { open(it, "https://github.com/FossifyOrg") },
            )),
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
        const val TRANSCRIPTION = "transcription"
        const val DATA = "rec_data"
        const val ABOUT = "about"
        private const val REPO = "https://github.com/plentysoftware/plenty-voice-recorder"
    }
}
