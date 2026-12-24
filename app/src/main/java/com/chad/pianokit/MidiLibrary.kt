package com.chad.pianokit

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import kotlinx.coroutines.ensureActive
import java.io.IOException
import kotlin.coroutines.coroutineContext

internal data class UserMidi(val uri: Uri, val name: String, val duration: Double?, val tracks: Int?)

internal class MidiLibrary(context: Context) {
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
        val directories = ArrayDeque<String>()
        directories.add(DocumentsContract.getTreeDocumentId(tree))
        val visited = HashSet<String>()
        val entries = mutableListOf<Pair<Uri, String>>()
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        while (directories.isNotEmpty()) {
            coroutineContext.ensureActive()
            val parent = directories.removeFirst()
            if (!visited.add(parent)) continue
            require(visited.size <= 1_000) { "This folder has too many subfolders" }
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
            resolver.query(children, columns, null, null, null)?.use { rows ->
                while (rows.moveToNext()) {
                    val id = rows.getString(0)
                    val name = rows.getString(1) ?: id
                    if (rows.getString(2) == Document.MIME_TYPE_DIR) directories.add(id)
                    else if (name.substringAfterLast('.').lowercase() in setOf("mid", "midi")) {
                        entries.add(DocumentsContract.buildDocumentUriUsingTree(tree, id) to name)
                        require(entries.size <= 1_000) { "This folder has too many MIDI files" }
                    }
                }
            } ?: throw IOException("Cannot read the MIDI folder")
        }
        return entries.sortedBy { it.second.lowercase() }.map { (uri, name) ->
            coroutineContext.ensureActive()
            val song = try { load(uri, name) } catch (_: IllegalArgumentException) { null } catch (_: IOException) { null }
            UserMidi(uri, name, song?.duration, song?.tracks?.size)
        }
    }

    fun load(uri: Uri, name: String): PianoSong {
        val bytes = resolver.openInputStream(uri)?.use { it.readNBytesCompat(StandardMidi.MAX_BYTES + 1) }
            ?: throw IOException("Cannot open MIDI file")
        return StandardMidi.parse(bytes, name.substringBeforeLast('.'))
    }
}
