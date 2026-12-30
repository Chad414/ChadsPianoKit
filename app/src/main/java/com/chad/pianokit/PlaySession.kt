package com.chad.pianokit

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext

internal class PlaySession(context: Context) {
    val library = MidiLibrary(context)
    val menuScroll = LazyListState()
    var selection by mutableStateOf<PlaySelection?>(null)
    var difficulty by mutableStateOf<Difficulty?>(null)
    var playlistError by mutableStateOf<String?>(null)
    var shuffleRemaining: List<UserMidi>? = null
    var speed by mutableDoubleStateOf(1.0)
    private var opened = false
    private val cache = MidiScanCache(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) { folder ->
        withContext(Dispatchers.IO) { groupMidiFiles(library.list(Uri.parse(folder))) }
    }
    val scan get() = cache.state

    fun open() {
        opened = true
        folderChanged()
    }

    fun folderChanged() {
        if (opened) cache.request(library.folder?.toString())
    }

    fun refresh() {
        cache.request(library.folder?.toString(), refresh = true)
    }

    fun closeSong() {
        selection = null
        playlistError = null
        shuffleRemaining = null
        speed = 1.0
    }
}

internal class PlaySelection(val song: PianoSong, val file: UserMidi? = null, autoplay: Boolean = false) {
    val transport = SongTransport(song).apply { if (autoplay) toggle() }
}
