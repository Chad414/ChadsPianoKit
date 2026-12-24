package com.chad.pianokit

internal enum class PlayMode(val label: String) { Listen("Listen"), Along("Play along") }
internal enum class SongPress { Ignored, Expected, Wrong }

internal class SongTransport(val song: PianoSong) {
    private data class Event(val time: Double, val index: Int, val on: Boolean)
    private data class Gate(val time: Double, val pitches: MutableSet<Int>)
    private val events = song.notes.flatMapIndexed { i, n -> listOf(Event(n.start, i, true), Event(n.soundingEnd, i, false)) }
        .sortedWith(compareBy<Event> { it.time }.thenBy { it.on })
    private val active = linkedSetOf<Int>()
    private var cursor = 0
    private var gates = emptyList<Gate>()
    private var next = 0
    private var waiting = false
    private val touched = mutableSetOf<Int>()
    var mode = PlayMode.Listen
        private set
    var practiceTracks = song.tracks.keys
        private set
    var playing = false
        private set
    var time = 0.0
        private set
    var elapsed = 0.0
        private set
    var correct = 0
        private set
    var wrong = 0
        private set
    var revision = 0
        private set
    val finished get() = time >= song.duration
    val expected: Set<Int> get() = if (waiting) gates[next].pitches else emptySet()
    val touchKeys: Set<Int> get() = touched
    val accuracy get() = if (correct + wrong == 0) 0 else 100 * correct / (correct + wrong)

    fun configure(mode: PlayMode, tracks: Set<Int> = practiceTracks) {
        this.mode = mode
        practiceTracks = tracks
        val map = ArrayList<Gate>()
        for (note in song.notes) {
            if (mode != PlayMode.Along || note.track !in tracks) continue
            val last = map.lastOrNull()
            if (last != null && note.start - last.time < 0.000001) {
                last.pitches.add(note.pitch)
            } else map.add(Gate(note.start, mutableSetOf(note.pitch)))
        }
        gates = map
        restart()
    }

    fun toggle() {
        if (finished) restart()
        playing = !playing
        if (playing) advance(0.0, 1.0)
        revision++
    }

    fun pause() {
        if (playing) { playing = false; revision++ }
    }

    fun restart() {
        playing = false
        waiting = false
        next = 0
        touched.clear()
        elapsed = 0.0
        correct = 0
        wrong = 0
        seek(0.0)
    }

    fun seek(to: Double) {
        time = to.coerceIn(0.0, song.duration)
        cursor = 0
        active.clear()
        updateNotes()
        revision++
    }

    fun advance(seconds: Double, speed: Double) {
        if (!playing) return
        if (mode == PlayMode.Along) elapsed += seconds
        if (waiting) return
        val target = (time + seconds * speed).coerceAtMost(song.duration)
        val gate = gates.getOrNull(next)
        if (gate != null && target >= gate.time) {
            time = gate.time
            waiting = true
            touched.clear()
        } else {
            time = target
            if (finished) playing = false
        }
        updateNotes()
        if (finished) revision++
    }

    fun press(pitch: Int, held: Set<Int>, touch: Boolean = false): SongPress {
        if (!playing || !waiting) return SongPress.Ignored
        if (pitch !in expected) {
            wrong++
            revision++
            return SongPress.Wrong
        }
        if (touch) touched.add(pitch)
        if (expected.all { it in held || it in touched }) {
            correct += expected.size
            touched.clear()
            waiting = false
            next++
        }
        revision++
        return SongPress.Expected
    }

    fun sounding(): List<SongNote> =
        if (!playing) emptyList() else active.mapNotNull { index ->
            song.notes[index].takeUnless { mode == PlayMode.Along && it.track in practiceTracks }
        }

    private fun updateNotes() {
        var changed = false
        while (cursor < events.size && events[cursor].time <= time) {
            val event = events[cursor++]
            changed = (if (event.on) active.add(event.index) else active.remove(event.index)) || changed
        }
        if (changed) revision++
    }
}
