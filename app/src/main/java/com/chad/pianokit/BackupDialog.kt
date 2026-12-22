package com.chad.pianokit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

@Composable
internal fun BackupDialog(practice: PracticeStore, visible: Boolean, dismiss: () -> Unit) {
    val context = LocalContext.current
    val progress = remember(context) { ReadingProgress(context) }
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PracticeBackup?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val snapshot = PracticeBackup(practice.history(), practice.scale, progress.history())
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
            text = { Text("This backup will replace your practice history, sight-reading progress, and last selected scale. It won’t merge them.") },
            confirmButton = {
                TextButton(onClick = {
                    practice.restore(snapshot.history, snapshot.scale)
                    progress.restore(snapshot.reading)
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
        visible -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Backup & restore") },
            text = { Text("Save your practice history, streak, sight-reading progress, and last selected scale to a file, or restore them from a backup.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    dismiss()
                    export.launch("chads-piano-kit-backup-${LocalDate.now()}.json")
                }) { Text("Export backup") }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = {
                    dismiss()
                    import.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                }) { Text("Restore backup") }
            },
        )
    }
}

private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8_192)
    while (out.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (count < 0) break
        out.write(buffer, 0, count)
    }
    return out.toByteArray()
}
