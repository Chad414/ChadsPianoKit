package com.chad.pianokit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
internal fun SettingsScreen(practice: PracticeStore, midi: PianoMidi) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
    val progress = remember(context) { ReadingProgress(context) }
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PracticeBackup?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val library = remember(context) { MidiLibrary(context) }
    var folder by remember { mutableStateOf(library.folderName) }
    var folderError by remember { mutableStateOf(false) }
    val chooseFolder = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch {
            folderError = try {
                withContext(Dispatchers.IO) { library.select(uri) }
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
                val snapshot = PracticeBackup(practice.history(), practice.scale, progress.history(), midi.playbackVolume)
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
                Text(if (snapshot.midiOutVolume != null) {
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
        Panel(Modifier.fillMaxWidth()) {
            Text("MIDI folder", style = MaterialTheme.typography.titleLarge)
            Text(folder ?: "No folder selected. Choose a folder for your MIDI files in Play.", color = Muted)
            if (folderError) Text("Could not open that folder. Choose a different folder.", color = BlueInk)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { chooseFolder.launch(library.folder) }) { Text("Choose MIDI folder") }
                if (folder != null) TextButton(onClick = {
                    library.clear()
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
            Text("Save your practice history, streak, sight-reading progress, last selected scale, and MIDI out volume to a file, or restore them from a backup.", color = Muted)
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
