package com.chad.pianokit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayScreen(midi: PianoMidi, session: PlaySession, openSettings: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = LocalView.current
    LifecycleStartEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onStopOrDispose { view.keepScreenOn = previous }
    }
    LaunchedEffect(session) { session.open() }
    val library = session.library
    val scan = session.scan
    val groups = scan.groups
    val current = session.selection
    if (current != null) {
        val file = current.file
        val playNext: suspend (Boolean, ListenRepeat) -> Unit = next@{ shuffle, repeat ->
            if (file != null) {
                session.playlistError = null
                val playlist = groupRepeatOrder(groups, file)
                val candidates = if (shuffle) shuffleOrder(playlist, file, session.shuffleRemaining, repeat == ListenRepeat.All)
                    else playlist
                if (shuffle && candidates.isEmpty()) return@next
                val next = withContext(Dispatchers.IO) {
                    candidates.firstNotNullOfOrNull { candidate ->
                        try {
                            PlaySelection(library.load(candidate), candidate, autoplay = true)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return@next
                if (next != null) {
                    if (shuffle) session.shuffleRemaining = candidates.dropWhile { it != next.file }.drop(1)
                    session.selection = next
                } else session.playlistError = "Couldn’t play the next MIDI file. Check the folder and refresh."
            }
        }
        key(current) {
            SongPlayer(current, midi, session.playlistError, session.speed, { session.speed = it }, close = session::closeSong, changeShuffle = {
                midi.listenShuffle = it
                session.shuffleRemaining = null
            }, playNext = playNext)
        }
        return
    }
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    var songError by remember { mutableStateOf<String?>(null) }
    val folder = library.folder
    val difficulty = session.difficulty
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp), state = session.menuScroll,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(Modifier.padding(top = 16.dp, bottom = 5.dp)) {
                Text("PLAY AT YOUR PACE", color = BlueInk, style = MaterialTheme.typography.labelLarge)
                Text("Play", style = MaterialTheme.typography.headlineLarge)
                Text("Listen to a song or learn it one note at a time.", color = Muted)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Your MIDI files", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (scan.loading) CircularProgressIndicator(
                    Modifier.size(16.dp).semantics { contentDescription = "Scanning for MIDI files" }, strokeWidth = 2.dp,
                )
                if (folder != null) TextButton(onClick = session::refresh, enabled = !scan.loading) { Text("Refresh") }
                else TextButton(onClick = openSettings) { Text("Open Settings") }
            }
            val status = when {
                folder == null -> "Choose a MIDI folder in Settings."
                scan.loading -> null
                scan.failed -> "Couldn’t read the MIDI folder. Check access in Settings and refresh."
                groups.isEmpty() -> "No .mid or .midi files found in this folder."
                else -> null
            }
            if (status != null) Text(status, color = Muted, modifier = Modifier.padding(bottom = 4.dp))
            if (songError != null) Text(songError.orEmpty(), color = BlueInk)
        }
        val openFile: (UserMidi) -> Unit = { file ->
            opening = true
            songError = null
            scope.launch {
                try {
                    val loaded = withContext(Dispatchers.IO) { library.load(file) }
                    file.folder?.let { midi.expandedMidiFolders += it.id }
                    session.selection = PlaySelection(loaded, file)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    songError = "Couldn’t play ${file.name}. Use a format 0 or 1 MIDI with PPQ timing."
                } finally {
                    opening = false
                }
            }
        }
        userMidiRows(groups[null].orEmpty(), !opening, openFile)
        for ((folderGroup, songs) in groups) {
            if (folderGroup == null) continue
            val expanded = folderGroup.id in midi.expandedMidiFolders
            item(key = "folder:${folderGroup.id}") {
                MidiFolderRow(folderGroup.name, songs.size, expanded) {
                    if (expanded) midi.expandedMidiFolders -= folderGroup.id
                    else midi.expandedMidiFolders += folderGroup.id
                }
            }
            if (expanded) userMidiRows(songs, !opening, openFile)
        }
        item {
            Text("Built-in", style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(difficulty == null, { session.difficulty = null }, label = { Text("All") })
                Difficulty.entries.forEach { level ->
                    FilterChip(difficulty == level, { session.difficulty = level }, label = { Text(level.name) })
                }
            }
        }
        items(builtInSongs.filter { difficulty == null || it.difficulty == difficulty }, key = { it.song.title }) { entry ->
            SongRow(entry.song.title, "${entry.difficulty.name} · ${songTime(entry.song.duration)} · ${trackCount(entry.song.tracks.size)}", !opening) {
                session.selection = PlaySelection(entry.song)
            }
        }
        item { Text("Practice arrangements of public-domain music.", color = Muted, modifier = Modifier.padding(bottom = 14.dp)) }
    }
}

private fun trackCount(n: Int) = "$n playable " + if (n == 1) "track" else "tracks"

private fun LazyListScope.userMidiRows(files: List<UserMidi>, enabled: Boolean, open: (UserMidi) -> Unit) {
    items(files, key = { it.uri }) { file ->
        val detail = file.duration?.let { "${songTime(it)} · ${trackCount(file.tracks ?: 0)}" } ?: "Unsupported or unreadable MIDI"
        SongRow(file.name, detail, enabled, file.subpath) { open(file) }
    }
}

@Composable
private fun MidiFolderRow(name: String, count: Int, expanded: Boolean, toggle: () -> Unit) {
    Panel(
        Modifier.fillMaxWidth().clickable(onClick = toggle)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" },
        contentPadding = 10.dp,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(R.drawable.ic_midi_folder), contentDescription = null, tint = BlueInk)
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text("$count " + if (count == 1) "file" else "files", color = Muted)
            Icon(painterResource(R.drawable.ic_expand_more), contentDescription = null,
                modifier = Modifier.rotate(if (expanded) 180f else 0f), tint = Muted)
        }
    }
}

@Composable
private fun SongRow(title: String, detail: String, enabled: Boolean, subpath: String = "", open: () -> Unit) {
    Panel(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = open), contentPadding = 10.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subpath.isNotEmpty()) Text(subpath, color = Muted, style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(detail, color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SongPlayer(
    selection: PlaySelection,
    midi: PianoMidi,
    playlistError: String?,
    speed: Double,
    changeSpeed: (Double) -> Unit,
    close: () -> Unit,
    changeShuffle: (Boolean) -> Unit,
    playNext: suspend (Boolean, ListenRepeat) -> Unit,
) {
    val song = selection.song
    val transport = selection.transport
    val audio = remember { SongAudio() }
    val options = midi.options
    SideEffect { audio.tabletVolume = options.tabletVolume }
    val assets = LocalContext.current.assets
    var pianoLoading by remember { mutableStateOf(true) }
    var pianoError by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(transport.revision) }
    val position = remember { mutableDoubleStateOf(transport.time) }
    var timeline by remember { mutableDoubleStateOf(transport.time) }
    var scrubPosition by remember { mutableStateOf<Float?>(null) }
    var scoreSeconds by remember { mutableIntStateOf(transport.elapsed.toInt()) }
    var wrongFlash by remember { mutableStateOf<WrongKeyFlash?>(null) }
    var output by remember { mutableStateOf(false) }
    var outputError by remember { mutableStateOf(false) }
    var advancing by remember { mutableStateOf(false) }
    var tracksOpen by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentSpeed by rememberUpdatedState(speed)
    val userMidi = selection.file != null
    val repeat = midi.listenRepeat.forSong(userMidi)
    val currentRepeat by rememberUpdatedState(repeat)
    val shuffle = userMidi && midi.listenShuffle
    val currentShuffle by rememberUpdatedState(shuffle)
    val nextSong by rememberUpdatedState(playNext)
    val hands = remember(song) {
        val right = song.handTracks[PianoHand.Right]
        val left = song.handTracks[PianoHand.Left]
        if (right != null && left != null) {
            listOf("Left" to setOf(left), "Both" to song.tracks.keys, "Right" to setOf(right))
        } else null
    }

    LaunchedEffect(audio, assets) {
        try {
            audio.samples = withContext(Dispatchers.IO) { PianoSamples.load(assets) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            pianoError = true
        }
        pianoLoading = false
    }
    fun sync(force: Boolean = false, cut: Boolean = false) {
        if (cut) {
            scrubPosition = null
            wrongFlash = null
        }
        if (position.doubleValue != transport.time) position.doubleValue = transport.time
        if (scoreSeconds != transport.elapsed.toInt()) scoreSeconds = transport.elapsed.toInt()
        if (force || revision != transport.revision || kotlin.math.abs(timeline - transport.time) >= 0.08) timeline = transport.time
        if (force || revision != transport.revision) {
            revision = transport.revision
            val notes = transport.sounding()
            val midiNotes = if (output) transport.midiOutputNotes(notes, midi.held) else emptyList()
            if (!audio.play(notes, midiNotes, cut, midi.playbackVolume)) {
                output = false
                outputError = true
            }
        }
    }
    fun press(pitch: Int, touch: Boolean = false) {
        if (transport.press(pitch, touch) == SongPress.Wrong) wrongFlash = WrongKeyFlash(pitch)
        sync()
    }
    fun changeTracks(tracks: Set<Int>) {
        if (tracks == transport.practiceTracks) return
        val at = transport.time
        transport.configure(PlayMode.Along, tracks)
        if (transport.learning) transport.seek(at)
        sync(cut = true)
    }
    DisposableEffect(lifecycle, transport, midi) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    transport.resumeLearning()
                    sync()
                }
                Lifecycle.Event.ON_STOP -> {
                    advancing = false
                    transport.pause()
                    sync(force = true, cut = true)
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        val unsubscribe = midi.listenForPresses { pitch -> press(pitch) }
        onDispose {
            unsubscribe()
            lifecycle.removeObserver(observer)
            transport.pause()
            audio.close()
        }
    }
    LaunchedEffect(midi.outputDeviceIds, midi.playbackRequested, audio) {
        audio.disableOutput()
        if (midi.playbackAvailable && midi.playbackRequested) {
            output = audio.enableOutput(midi)
            outputError = !output
        } else {
            output = false
            outputError = false
        }
        sync(force = true, cut = true)
    }
    LaunchedEffect(midi.held) {
        if (output && transport.mode == PlayMode.Along) sync(force = true)
    }
    val state = revision.let { transport }
    LaunchedEffect(advancing, state.mode, repeat, shuffle, transport) {
        if (advancing && state.mode == PlayMode.Listen &&
            (repeat == ListenRepeat.All || repeat == ListenRepeat.Off && shuffle)
        ) nextSong(shuffle, repeat)
        advancing = false
    }
    LaunchedEffect(wrongFlash) {
        if (wrongFlash != null) {
            delay(400L)
            wrongFlash = null
        }
    }
    LaunchedEffect(state.playing, state.mode, pianoLoading, transport) {
        if (!transport.playing || pianoLoading) return@LaunchedEffect
        sync(force = true)
        var last = withFrameNanos { it }
        while (transport.playing) {
            val now = withFrameNanos { it }
            transport.advance(((now - last) / 1e9).coerceAtMost(.1), currentSpeed)
            last = now
            if (transport.mode == PlayMode.Listen && transport.finished) {
                when (currentRepeat) {
                    ListenRepeat.One -> {
                        transport.toggle()
                        sync(cut = true)
                    }
                    ListenRepeat.All -> {
                        sync(cut = true)
                        advancing = true
                    }
                    ListenRepeat.Off -> {
                        sync(cut = currentShuffle)
                        advancing = currentShuffle
                    }
                }
            } else sync()
        }
    }
    if (tracksOpen) PracticeTracks(song, state.practiceTracks, onDismiss = { tracksOpen = false }) { tracks ->
        tracksOpen = false
        changeTracks(tracks)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconButton(onClick = close, modifier = Modifier.size(48.dp)) {
                        Icon(painterResource(R.drawable.ic_back), contentDescription = "Back to songs", tint = BlueInk)
                    }
                    Text(song.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlayMode.entries.forEach { mode ->
                        FilterChip(state.mode == mode, {
                            if (transport.mode != mode) { transport.switchMode(mode); sync(cut = true) }
                        }, label = { Text(mode.label) })
                    }
                    if (state.mode == PlayMode.Along && song.tracks.size > 1) {
                        if (state.learning && hands != null) {
                            ChoiceSegments(hands, state.practiceTracks, ::changeTracks)
                        } else {
                            OutlinedButton(onClick = { tracksOpen = true }) {
                                Text(when (val count = state.practiceTracks.size) {
                                    song.tracks.size -> "Practice all tracks"
                                    1 -> if (hands != null) song.tracks.getValue(state.practiceTracks.single()) else "Practice 1 track"
                                    else -> "Practice $count tracks"
                                })
                            }
                        }
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 280.dp).padding(top = 4.dp)) {
                MidiStatus(midi, disconnected = "No MIDI keyboard")
                if (midi.playbackAvailable) FilterChip(midi.playbackRequested, {
                    midi.playbackRequested = !midi.playbackRequested
                }, label = { Text("USB MIDI out") })
            }
        }
        if (pianoLoading) Text("Loading grand piano sounds…", color = Muted)
        if (pianoError) Text("Couldn’t load the grand piano sounds.", color = BlueInk)
        if (outputError) Text("Couldn’t send MIDI to the USB keyboard.", color = BlueInk)
        if (playlistError != null) Text(playlistError, color = BlueInk)
        PianoRoll(
            song, position, midi.held, state.expected, state.touchKeys.toSet(),
            wrongFlash?.pitch, options.rollNames, options.spelling, Modifier.weight(1f).fillMaxWidth(),
        ) { pitch ->
            if (transport.mode == PlayMode.Along) audio.preview(pitch)
            press(pitch, touch = true)
        }
        if (!state.scoring) {
            val sliderTime = scrubPosition ?: timeline.toFloat()
            val checkpoint = state.checkpoint?.takeIf { state.learning }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(songTime(scrubPosition?.toDouble() ?: timeline))
                TimelineSlider(
                    value = sliderTime,
                    checkpoint = checkpoint,
                    onValueChange = {
                        if (state.learning) scrubPosition = it
                        else { transport.seek(it.toDouble()); sync(cut = true) }
                    },
                    onValueChangeFinished = {
                        scrubPosition?.let { transport.seek(it.toDouble()); sync(cut = true) }
                    },
                    enabled = !advancing && (!state.learning || !pianoLoading),
                    valueRange = 0f..song.duration.toFloat(),
                    modifier = Modifier.weight(1f),
                )
                Text(songTime(song.duration))
            }
        }
        if (state.mode == PlayMode.Along) {
            val expected = state.expected
            val cue = when {
                state.finished -> if (state.scoring) "Results" else "End of song"
                expected.isNotEmpty() -> "Waiting for " + expected.sorted().joinToString(" + ") { pitchName(it, options.spelling) + octave(it) }
                state.playing -> "Follow the falling notes"
                state.learning -> null
                else -> "Start to play along"
            }
            val score: @Composable () -> Unit = {
                if (cue != null) Text(cue, color = BlueInk, style = MaterialTheme.typography.titleMedium)
                if (state.scoring) Text("Correct: ${state.correct}   ·   Wrong: ${state.wrong}   ·   Accuracy: ${state.accuracy}%   ·   Time: ${songTime(scoreSeconds.toDouble())}", color = Muted)
            }
            if (state.scoring && state.finished) Panel(Modifier.fillMaxWidth(), contentPadding = 8.dp) { score() }
            else Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) { score() }
        }
        val backToCheckpoint = state.learning && state.checkpoint != null
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!state.learning) {
                    Button(onClick = { transport.toggle(); sync(cut = !transport.playing) }, enabled = !pianoLoading && !advancing) {
                        Text(if (state.playing) "Pause" else "Start")
                    }
                }
                OutlinedButton(
                    onClick = { transport.restart(); sync(cut = true) },
                    enabled = !advancing && (!backToCheckpoint || !pianoLoading),
                ) {
                    if (state.learning) {
                        val icon = if (backToCheckpoint) R.drawable.ic_checkpoint else R.drawable.ic_restart
                        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (!backToCheckpoint) {
                                Text("Back to checkpoint", Modifier.alpha(0f).clearAndSetSemantics {}, maxLines = 1)
                            }
                            Text(if (backToCheckpoint) "Back to checkpoint" else "Restart", maxLines = 1)
                        }
                    } else {
                        Text("Restart")
                    }
                }
                if (state.mode == PlayMode.Listen) {
                    PlaybackSpeedMenu(speed, changeSpeed)
                    IconButton(
                        onClick = { midi.listenRepeat = repeat.next(userMidi) },
                    ) {
                        Icon(painterResource(if (repeat == ListenRepeat.One) R.drawable.ic_repeat_one else R.drawable.ic_repeat),
                            contentDescription = repeat.label,
                            modifier = if (repeat == ListenRepeat.Off) Modifier else Modifier.clip(CircleShape).background(CardPaper),
                            tint = if (repeat == ListenRepeat.Off) Muted else BlueInk)
                    }
                    IconToggleButton(
                        checked = shuffle, onCheckedChange = changeShuffle, enabled = userMidi,
                        modifier = Modifier.semantics { contentDescription = "Shuffle" },
                    ) {
                        Icon(painterResource(R.drawable.ic_shuffle), contentDescription = null,
                            modifier = if (shuffle) Modifier.clip(CircleShape).background(CardPaper) else Modifier,
                            tint = when {
                                !userMidi -> Muted.copy(alpha = .38f)
                                shuffle -> BlueInk
                                else -> Muted
                            })
                    }
                }
                if (state.mode == PlayMode.Along) {
                    ChoiceSegments(AlongChoices, state.alongMode) { choice ->
                        if (choice != transport.alongMode) {
                            transport.switchMode(PlayMode.Along, choice)
                            sync(cut = true)
                        }
                    }
                }
                if (state.learning) {
                    OutlinedButton(onClick = { transport.stepBack(); sync(cut = true) }, enabled = state.canStepBack && !pianoLoading) {
                        Text("Previous step")
                    }
                    OutlinedButton(onClick = { transport.stepForward(); sync(cut = true) }, enabled = state.canStepForward && !pianoLoading) {
                        Text("Next step")
                    }
                }
            }
            if (state.learning) {
                IconButton(
                    onClick = { transport.toggleCheckpoint(); sync() },
                    modifier = Modifier.semantics { contentDescription = if (backToCheckpoint) "Clear checkpoint" else "Set checkpoint" },
                ) {
                    Icon(painterResource(R.drawable.ic_checkpoint), contentDescription = null, tint = if (backToCheckpoint) BlueInk else Muted)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimelineSlider(
    value: Float,
    checkpoint: Double?,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    enabled: Boolean,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var thumbSize by remember { mutableStateOf(IntSize.Zero) }
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        enabled = enabled,
        valueRange = valueRange,
        modifier = modifier.semantics { contentDescription = "Timeline" },
        interactionSource = interactionSource,
        thumb = {
            SliderDefaults.Thumb(interactionSource, Modifier.onSizeChanged { thumbSize = it }, enabled = enabled)
        },
        track = { state ->
            SliderDefaults.Track(
                sliderState = state,
                enabled = enabled,
                modifier = Modifier.drawWithContent {
                    drawContent()
                    val duration = valueRange.endInclusive - valueRange.start
                    if (checkpoint != null && duration > 0 && thumbSize.width > 0) {
                        val fraction = ((checkpoint.toFloat() - valueRange.start) / duration).coerceIn(0f, 1f)
                        val offset = (size.width * fraction).roundToInt()
                        val left = if (layoutDirection == LayoutDirection.Ltr) offset - thumbSize.width / 2
                            else size.width.toInt() - offset - (thumbSize.width + 1) / 2
                        val top = (size.height.toInt() - thumbSize.height) / 2
                        val markerSize = Size(thumbSize.width.toFloat(), thumbSize.height.toFloat())
                        val radius = markerSize.width / 2
                        drawRoundRect(Color.White, Offset(left.toFloat(), top.toFloat()), markerSize, CornerRadius(radius))
                        val stroke = 0.5.dp.toPx().coerceAtMost(radius)
                        drawRoundRect(
                            BlueInk.copy(alpha = 0.28f), Offset(left + stroke / 2, top + stroke / 2),
                            Size(markerSize.width - stroke, markerSize.height - stroke),
                            CornerRadius(radius - stroke / 2), style = Stroke(stroke),
                        )
                    }
                },
            )
        },
    )
}

private class WrongKeyFlash(val pitch: Int)

private val AlongChoices = AlongMode.entries.map { it.name to it }

@Composable
private fun <T> ChoiceSegments(choices: List<Pair<String, T>>, current: T, choose: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.width((96 * choices.size).dp)) {
        choices.forEachIndexed { index, (label, option) ->
            SegmentedButton(
                selected = current == option,
                onClick = { choose(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = choices.size),
                label = { Text(label) },
            )
        }
    }
}

private val PlaybackSpeeds = listOf(.25, .5, .75, 1.0, 1.25, 1.5, 2.0)

private fun speedLabel(speed: Double) = speed.toString().removeSuffix(".0") + "×"

@Composable
private fun PlaybackSpeedMenu(speed: Double, select: (Double) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text("Speed ${speedLabel(speed)}")
            Text("▾", Modifier.padding(start = 6.dp).clearAndSetSemantics {})
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (option in PlaybackSpeeds) {
                val current = option == speed
                DropdownMenuItem(
                    text = { Text(speedLabel(option)) },
                    trailingIcon = if (current) {
                        { Text("✓", Modifier.clearAndSetSemantics {}, color = BlueInk) }
                    } else null,
                    onClick = {
                        expanded = false
                        select(option)
                    },
                    modifier = Modifier.semantics { selected = current },
                )
            }
        }
    }
}

@Composable
private fun PracticeTracks(song: PianoSong, tracks: Set<Int>, onDismiss: () -> Unit, apply: (Set<Int>) -> Unit) {
    var selected by remember { mutableStateOf(tracks) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tracks to practice") },
        text = {
            LazyColumn {
                item { Text("Unchecked tracks play automatically.") }
                items(song.tracks.entries.toList()) { (id, name) ->
                    FilterChip(id in selected, { selected = if (id in selected) selected - id else selected + id }, label = { Text(name) })
                }
            }
        },
        confirmButton = { TextButton(onClick = { apply(selected) }, enabled = selected.isNotEmpty()) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

internal fun songTime(seconds: Double): String {
    val rounded = seconds.toLong()
    return String.format(Locale.ROOT, "%d:%02d", rounded / 60, rounded % 60)
}
