package com.chad.pianokit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(practice: PracticeStore, midi: PianoMidi, play: PlaySession) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    val progress = remember(context) { ReadingProgress(context) }
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PracticeBackup?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val library = play.library
    var folder by remember { mutableStateOf(library.folderName) }
    var folderError by remember { mutableStateOf(false) }
    val chooseFolder = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch {
            folderError = try {
                withContext(Dispatchers.IO) { library.select(uri) }
                play.folderChanged()
                folder = library.folderName
                false
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                true
            }
        }
    }

    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val snapshot = PracticeBackup(practice.history(), practice.scale, progress.history(), midi.playbackVolume, midi.options)
                message = try {
                    withContext(Dispatchers.IO) {
                        val bytes = snapshot.encode().encodeToByteArray()
                        require(bytes.size <= PracticeBackup.MAX_BYTES)
                        val output = context.contentResolver.openOutputStream(uri, "wt")
                            ?: throw IOException("Cannot open backup destination")
                        output.use { it.write(bytes) }
                    }
                    "Backup saved."
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    "Couldn’t save the backup. Try another location."
                } finally {
                    busy = false
                }
            }
        }
    }
    val import = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                try {
                    pending = withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: throw IOException("Cannot open backup file")
                        val bytes = input.use { it.readNBytesCompat(PracticeBackup.MAX_BYTES + 1) }
                        require(bytes.size <= PracticeBackup.MAX_BYTES)
                        PracticeBackup.decode(bytes.decodeToString(throwOnInvalidSequence = true))
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    message = "Couldn’t read a valid Chad’s Piano Kit backup. Your data was not changed."
                } finally {
                    busy = false
                }
            }
        }
    }

    val snapshot = pending
    val result = message
    when {
        snapshot != null -> AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Replace current data?") },
            text = {
                Text(if (snapshot.options != null) {
                    "This backup will replace your practice history, sight-reading progress, last selected scale, and saved preferences. It won’t merge them."
                } else if (snapshot.midiOutVolume != null) {
                    "This backup will replace your practice history, sight-reading progress, last selected scale, and MIDI out volume. It won’t merge them."
                } else {
                    "This backup will replace your practice history, sight-reading progress, and last selected scale. It won’t merge them."
                })
            },
            confirmButton = {
                TextButton(onClick = {
                    practice.restore(snapshot.history, snapshot.scale)
                    progress.restore(snapshot.reading)
                    snapshot.midiOutVolume?.let(midi::changePlaybackVolume)
                    snapshot.options?.let(midi::updateOptions)
                    pending = null
                    message = "Backup restored."
                }) { Text("Replace data") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
        )
        result != null -> AlertDialog(
            onDismissRequest = { message = null },
            title = { Text("Backup & restore") },
            text = { Text(result) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
        )
    }

    Page("YOUR APP", "Settings", "Manage your saved piano practice data.") {
        val options = midi.options
        Panel(Modifier.fillMaxWidth()) {
            Text("Playback & display", style = MaterialTheme.typography.titleLarge)
            Text("Tablet piano volume · ${options.tabletVolume}%")
            Slider(
                value = options.tabletVolume.toFloat(),
                onValueChange = { midi.updateOptions(options.copy(tabletVolume = it.roundToInt())) },
                valueRange = 0f..100f,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Tablet piano volume" },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Note names on piano roll keys")
                Switch(options.rollNames, { midi.updateOptions(options.copy(rollNames = it)) },
                    Modifier.semantics { contentDescription = "Note names on piano roll keys" })
            }
            Text("Accidental spelling")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NoteSpelling.entries.forEach { spelling ->
                    FilterChip(options.spelling == spelling, { midi.updateOptions(options.copy(spelling = spelling)) },
                        label = { Text(when (spelling) {
                            NoteSpelling.Mixed -> "Default"
                            NoteSpelling.Sharps -> "Sharps (♯)"
                            NoteSpelling.Flats -> "Flats (♭)"
                        }) })
                }
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("Practice", style = MaterialTheme.typography.titleLarge)
            var chooseGoal by remember { mutableStateOf(false) }
            val goal = if (options.goalMinutes == 0) "Off" else "${options.goalMinutes} min"
            OutlinedButton(onClick = { chooseGoal = true }) { Text("Daily practice goal · $goal") }
            DropdownMenu(chooseGoal, { chooseGoal = false }) {
                (0..120 step 5).forEach { minutes ->
                    DropdownMenuItem(text = { Text(if (minutes == 0) "Off" else "$minutes min") }, onClick = {
                        midi.updateOptions(options.copy(goalMinutes = minutes))
                        chooseGoal = false
                    })
                }
            }
        }
        if ((midi.inputChoices + midi.outputChoices).distinctBy { it.key }.size > 1) {
            Panel(Modifier.fillMaxWidth()) {
                Text("USB MIDI devices", style = MaterialTheme.typography.titleLarge)
                if (midi.inputChoices.isNotEmpty()) MidiDevicePicker("MIDI input", midi.inputChoices, options.midiInput) {
                    midi.updateOptions(options.copy(midiInput = it))
                }
                if (midi.outputChoices.isNotEmpty()) MidiDevicePicker("MIDI output", midi.outputChoices, options.midiOutput) {
                    midi.updateOptions(options.copy(midiOutput = it))
                }
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("MIDI folder", style = MaterialTheme.typography.titleLarge)
            Text(folder ?: "No folder selected. Choose a folder for your MIDI files in Play.", color = Muted)
            if (folderError) Text("Could not open that folder. Choose a different folder.", color = BlueInk)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { chooseFolder.launch(library.folder) }) { Text("Choose MIDI folder") }
                if (folder != null) TextButton(onClick = {
                    library.clear()
                    play.folderChanged()
                    folder = null
                    folderError = false
                }) { Text("Clear") }
            }
            val volume = midi.playbackVolume
            Text("MIDI out volume · $volume%", style = MaterialTheme.typography.titleMedium)
            Slider(
                value = volume.toFloat(),
                onValueChange = { midi.changePlaybackVolume(it.roundToInt()) },
                valueRange = MIDI_OUT_VOLUME_RANGE.first.toFloat()..MIDI_OUT_VOLUME_RANGE.last.toFloat(),
                modifier = Modifier.fillMaxWidth().semantics {
                    contentDescription = "MIDI out volume"
                    stateDescription = "$volume%"
                },
            )
            Text("Adjusts notes sent to your keyboard, not the notes you play.", color = Muted)
            Text("Above 100% plays notes harder; notes already at full strength can't get louder.", color = Muted)
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("Backup & restore", style = MaterialTheme.typography.titleLarge)
            Text("Save or restore practice history, sight-reading progress, your last selected scale, and preferences.", color = Muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !busy, onClick = {
                    export.launch("chads-piano-kit-backup-${LocalDate.now()}.json")
                }) { Text("Export backup") }
                OutlinedButton(enabled = !busy, onClick = {
                    import.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                }) { Text("Restore backup") }
            }
        }
        Text("Version $version", color = Muted, style = MaterialTheme.typography.bodyMedium)
        Panel(Modifier.fillMaxWidth()) {
            Text("About / Credits", style = MaterialTheme.typography.titleLarge)
            Text("Piano recordings: Salamander Grand Piano by Alexander Holm (CC BY 3.0). Selected, downmixed, trimmed, and re-encoded for Play.", color = Muted)
            TextButton(onClick = { uriHandler.openUri("https://creativecommons.org/licenses/by/3.0/") }) {
                Text("View sample license")
            }
        }
    }
}

@Composable
private fun MidiDevicePicker(label: String, choices: List<MidiDeviceChoice>, preferred: String?, change: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val selected = choices.firstOrNull { it.key == preferred }?.name ?: "Automatic"
    Box {
        OutlinedButton(onClick = { open = true }) { Text("$label · $selected") }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("Automatic") }, onClick = { change(null); open = false })
            choices.forEach { choice ->
                DropdownMenuItem(text = { Text(choice.name) }, onClick = { change(choice.key); open = false })
            }
        }
    }
}

internal fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8_192)
    while (out.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (count < 0) break
        out.write(buffer, 0, count)
    }
    return out.toByteArray()
}
