package com.chad.pianokit

internal enum class PlayMode(val label: String) { Listen("Listen"), Along("Play along") }
internal enum class AlongMode { Learn, Score }
internal enum class SongPress { Ignored, Expected, Wrong }

private const val EARLY_NOTE_WINDOW = 0.4
private const val CHORD_TIME_TOLERANCE = 0.000001

internal class SongTransport(val song: PianoSong) {
    private data class Event(val time: Double, val index: Int, val on: Boolean)
    private data class Gate(val time: Double, val pitches: MutableSet<Int>)
    private val events = song.notes.flatMapIndexed { i, n -> listOf(Event(n.start, i, true), Event(n.soundingEnd, i, false)) }
        .sortedWith(compareBy<Event> { it.time }.thenBy { it.on })
    private val active = linkedSetOf<Int>()
    private val learnReleases = mutableMapOf<Int, Double>()
    private var waitTime = 0.0
    private var cursor = 0
    private var gates = emptyList<Gate>()
    private var next = 0
    private var waiting = false
    private var checkpointTailHold = false
    private val accepted = mutableSetOf<Int>()
    private val touched = mutableSetOf<Int>()
    var mode = PlayMode.Listen
        private set
    var alongMode = AlongMode.Learn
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
    var checkpoint: Double? = null
        private set
    val finished get() = time >= song.duration
    val expected: Set<Int> get() = if (waiting) gates[next].pitches else emptySet()
    val touchKeys: Set<Int> get() = touched
    val accuracy get() = if (correct + wrong == 0) 0 else 100 * correct / (correct + wrong)
    val learning get() = mode == PlayMode.Along && alongMode == AlongMode.Learn
    val scoring get() = mode == PlayMode.Along && alongMode == AlongMode.Score
    private val previousStep get() = next - 1
    private val nextStep get() = if (waiting) next + 1 else next
    val canStepBack get() = learning && previousStep in gates.indices
    val canStepForward get() = learning && nextStep in gates.indices

    fun switchMode(mode: PlayMode, alongMode: AlongMode = this.alongMode) {
        val at = time
        configure(mode, alongMode = alongMode)
        when {
            mode == PlayMode.Listen -> seek(at)
            learning -> {
                val step = upcomingStep(at)
                if (step in gates.indices) {
                    jumpToStep(step)
                } else {
                    next = gates.size
                    waiting = false
                    playing = false
                    reposition(at)
                    resumeLearning()
                }
            }
        }
    }

    fun configure(mode: PlayMode, tracks: Set<Int> = practiceTracks, alongMode: AlongMode = this.alongMode) {
        this.mode = mode
        this.alongMode = alongMode
        practiceTracks = tracks
        val map = ArrayList<Gate>()
        for (note in song.notes) {
            if (mode != PlayMode.Along || note.track !in tracks) continue
            val last = map.lastOrNull()
            if (last != null && note.start - last.time < CHORD_TIME_TOLERANCE) {
                last.pitches.add(note.pitch)
            } else map.add(Gate(note.start, mutableSetOf(note.pitch)))
        }
        gates = map
        resetToStart()
    }

    fun toggle() {
        if (finished) {
            resetToStart()
            if (playing) return
        }
        if (playing) {
            pause()
            return
        }
        start()
    }

    fun resumeLearning() {
        if (learning && !playing && !finished && !checkpointTailHold) start()
    }

    private fun start() {
        playing = true
        advance(0.0, 1.0)
        revision++
    }

    fun pause() {
        if (playing) {
            playing = false
            clearAnswer()
            revision++
        }
    }

    fun restart() {
        val at = checkpoint
        if (!learning || at == null) {
            resetToStart()
            return
        }
        next = upcomingStep(at)
        waiting = next in gates.indices
        checkpointTailHold = !waiting
        playing = waiting
        clearAnswer()
        reposition(at)
    }

    private fun resetToStart() {
        playing = false
        waiting = false
        checkpointTailHold = false
        next = 0
        clearAnswer()
        elapsed = 0.0
        correct = 0
        wrong = 0
        reposition(0.0)
        resumeLearning()
    }

    fun seek(to: Double) {
        if (scoring) return
        if (!learning || gates.isEmpty()) {
            reposition(to)
            return
        }
        jumpToStep(upcomingStep(to).coerceAtMost(gates.lastIndex))
    }

    fun toggleCheckpoint() {
        if (!learning) return
        checkpoint = if (checkpoint == null) time else null
        revision++
    }

    private fun upcomingStep(to: Double): Int {
        val index = gates.binarySearchBy(to.coerceIn(0.0, song.duration)) { it.time }
        return if (index >= 0) index else -index - 1
    }

    fun stepBack() {
        if (canStepBack) jumpToStep(previousStep)
    }

    fun stepForward() {
        if (canStepForward) jumpToStep(nextStep)
    }

    private fun jumpToStep(step: Int) {
        checkpointTailHold = false
        next = step
        waiting = true
        playing = true
        clearAnswer()
        reposition(gates[step].time)
    }

    private fun reposition(to: Double) {
        time = to.coerceIn(0.0, song.duration)
        cursor = 0
        active.clear()
        learnReleases.clear()
        waitTime = 0.0
        updateNotes()
        revision++
    }

    fun advance(seconds: Double, speed: Double) {
        if (!playing) return
        if (scoring) elapsed += seconds
        if (waiting) {
            if (learning) {
                waitTime += seconds * speed
                releaseLearnNotes()
            }
            return
        }
        val target = (time + seconds * speed).coerceAtMost(song.duration)
        val gate = gates.getOrNull(next)
        if (gate != null && target >= gate.time) {
            time = gate.time
            waiting = true
            completeGateIfReady(gate)
            revision++
        } else {
            time = target
            if (finished) playing = false
        }
        updateNotes()
        if (finished) revision++
    }

    fun press(pitch: Int, touch: Boolean = false): SongPress {
        val gate = gates.getOrNull(next) ?: return SongPress.Ignored
        if (!playing || (!waiting && gate.time - time > EARLY_NOTE_WINDOW + CHORD_TIME_TOLERANCE)) return SongPress.Ignored
        if (pitch !in gate.pitches) {
            if (!waiting) return SongPress.Ignored
            if (scoring) wrong++
            revision++
            return SongPress.Wrong
        }
        accepted.add(pitch)
        if (touch) touched.add(pitch)
        if (waiting) {
            completeGateIfReady(gate)
            if (learning && !waiting) scheduleLearnReleases()
        }
        revision++
        return SongPress.Expected
    }

    private fun completeGateIfReady(gate: Gate) {
        if (!accepted.containsAll(gate.pitches)) return
        if (scoring) correct += gate.pitches.size
        clearAnswer()
        waiting = false
        next++
        if (time < gate.time) {
            time = gate.time
            updateNotes()
        }
    }

    private fun clearAnswer() {
        accepted.clear()
        touched.clear()
    }

    fun sounding(): List<SongNote> {
        if (!playing) return emptyList()
        val waitingAt = if (waiting) gates[next].time else null
        return active.mapNotNull { index ->
            song.notes[index].takeUnless {
                mode == PlayMode.Along && (it.track in practiceTracks || (waitingAt != null && it.start >= waitingAt))
            }
        }
    }

    fun midiOutputNotes(accompaniment: List<SongNote>, held: Set<Int>): List<SongNote> {
        if (mode == PlayMode.Listen) return accompaniment
        val waitingFor = expected
        return accompaniment.filterNot { it.pitch in waitingFor || it.pitch in held }
    }

    private fun updateNotes() {
        var changed = false
        while (cursor < events.size && events[cursor].time <= time) {
            val event = events[cursor++]
            if (!event.on) learnReleases.remove(event.index)
            changed = (if (event.on) active.add(event.index) else active.remove(event.index)) || changed
        }
        if (learning) {
            scheduleLearnReleases()
            releaseLearnNotes()
        }
        if (changed) revision++
    }

    private fun scheduleLearnReleases() {
        val waitingAt = if (waiting) gates[next].time else null
        for (index in active) {
            val note = song.notes[index]
            if (note.track !in practiceTracks && (waitingAt == null || note.start < waitingAt)) {
                learnReleases.putIfAbsent(index, note.soundingEnd + waitTime)
            }
        }
    }

    private fun releaseLearnNotes() {
        val releaseTime = time + waitTime
        val releases = learnReleases.iterator()
        while (releases.hasNext()) {
            val (index, end) = releases.next()
            if (end <= releaseTime) {
                active.remove(index)
                releases.remove()
                revision++
            }
        }
    }
}
