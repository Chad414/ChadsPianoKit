package com.chad.pianokit

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.coroutines.coroutineContext

internal data class MidiFolder(val id: String, val name: String)

internal data class UserMidi(
    val uri: String,
    val name: String,
    val duration: Double?,
    val tracks: Int?,
    val folder: MidiFolder?,
    val subpath: String,
)

internal fun groupMidiFiles(files: List<UserMidi>): Map<MidiFolder?, List<UserMidi>> =
    files.sortedWith(compareBy<UserMidi> { it.folder != null }
        .thenBy { it.folder?.name?.lowercase() }
        .thenBy { it.folder?.id }
        .thenBy { it.name.lowercase() }
        .thenBy { it.subpath.lowercase() })
        .groupBy { it.folder }

internal fun groupRepeatOrder(groups: Map<MidiFolder?, List<UserMidi>>, current: UserMidi): List<UserMidi> =
    repeatOrder(groups[current.folder].orEmpty().filter { it.duration != null || it == current }, current)

internal data class MidiScan(
    val groups: Map<MidiFolder?, List<UserMidi>> = emptyMap(),
    val loading: Boolean = false,
    val failed: Boolean = false,
)

internal class MidiScanCache(
    private val scope: CoroutineScope,
    private val scan: suspend (String) -> Map<MidiFolder?, List<UserMidi>>,
) {
    var state by mutableStateOf(MidiScan())
        private set
    private var folder: String? = null
    private var job: Job? = null

    fun request(folder: String?, refresh: Boolean = false) {
        if (!refresh && this.folder == folder) return
        job?.cancel()
        val previous = if (this.folder == folder) state.groups else emptyMap()
        this.folder = folder
        state = MidiScan(previous, loading = folder != null)
        job = folder?.let { key ->
            scope.launch {
                val result = try {
                    MidiScan(scan(key))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    MidiScan(failed = true)
                }
                coroutineContext.ensureActive()
                state = result
            }
        }
    }
}

internal class MidiLibrary(context: Context) {
    private data class Directory(val id: String, val folder: MidiFolder?, val subpath: String)

    private val resolver = context.contentResolver
    private val prefs = context.getSharedPreferences("midi_library", Context.MODE_PRIVATE)
    val folder get() = prefs.getString("tree", null)?.let(Uri::parse)
    val folderName get() = prefs.getString("name", null)

    fun select(uri: Uri) {
        resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val previous = folder
        val id = DocumentsContract.getTreeDocumentId(uri)
        val name = try {
            resolver.query(DocumentsContract.buildDocumentUriUsingTree(uri, id), arrayOf(Document.COLUMN_DISPLAY_NAME),
                null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (_: RuntimeException) { null }
        prefs.edit().putString("tree", uri.toString()).putString("name", name ?: id.substringAfterLast(':').substringAfterLast('/')).apply()
        if (previous != null && previous != uri) release(previous)
    }

    fun clear() {
        folder?.let(::release)
        prefs.edit().clear().apply()
    }

    private fun release(uri: Uri) {
        try { resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        catch (_: SecurityException) {}
    }

    suspend fun list(tree: Uri): List<UserMidi> {
        val directories = ArrayDeque<Directory>()
        directories.add(Directory(DocumentsContract.getTreeDocumentId(tree), null, ""))
        val visited = HashSet<String>()
        val entries = mutableListOf<UserMidi>()
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        while (directories.isNotEmpty()) {
            coroutineContext.ensureActive()
            val parent = directories.removeFirst()
            if (!visited.add(parent.id)) continue
            require(visited.size <= 1_000) { "This folder has too many subfolders" }
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent.id)
            resolver.query(children, columns, null, null, null)?.use { rows ->
                while (rows.moveToNext()) {
                    val id = rows.getString(0)
                    val name = rows.getString(1) ?: id
                    if (rows.getString(2) == Document.MIME_TYPE_DIR) {
                        val subpath = if (parent.folder == null) "" else parent.subpath + name + "/"
                        directories.add(Directory(id, parent.folder ?: MidiFolder(id, name), subpath))
                    } else if (name.substringAfterLast('.').lowercase() in setOf("mid", "midi")) {
                        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString()
                        entries.add(UserMidi(uri, name, null, null, parent.folder, parent.subpath))
                        require(entries.size <= 1_000) { "This folder has too many MIDI files" }
                    }
                }
            } ?: throw IOException("Cannot read the MIDI folder")
        }
        return entries.map { file ->
            coroutineContext.ensureActive()
            val song = try { load(file) } catch (_: IllegalArgumentException) { null } catch (_: IOException) { null }
            file.copy(duration = song?.duration, tracks = song?.tracks?.size)
        }
    }

    fun load(file: UserMidi): PianoSong {
        val bytes = resolver.openInputStream(Uri.parse(file.uri))?.use { it.readNBytesCompat(StandardMidi.MAX_BYTES + 1) }
            ?: throw IOException("Cannot open MIDI file")
        return StandardMidi.parse(bytes, file.name.substringBeforeLast('.'))
    }
}
