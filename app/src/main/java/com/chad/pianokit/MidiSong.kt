package com.chad.pianokit

internal data class SongNote(
    val pitch: Int, val start: Double, val end: Double, val velocity: Int, val track: Int, val channel: Int = 0,
    val soundingEnd: Double = end,
)

internal data class PianoSong(
    val title: String, val notes: List<SongNote>, val tracks: Map<Int, String>, val duration: Double,
) {
    val handTracks: Map<PianoHand, Int> = if (tracks.size == 2) {
        PianoHand.entries.mapNotNull { hand ->
            tracks.entries.singleOrNull { it.value == hand.label }?.let { hand to it.key }
        }.toMap().takeIf { it.size == 2 }.orEmpty()
    } else emptyMap()
}

internal enum class PianoHand(val label: String) { Right("Right hand"), Left("Left hand") }

internal object StandardMidi {
    const val MAX_BYTES = 8 * 1024 * 1024

    fun parse(bytes: ByteArray, title: String): PianoSong {
        require(bytes.size <= MAX_BYTES) { "MIDI file is too large" }
        val file = Reader(bytes)
        val header = file.chunk("MThd")
        val format = header.word()
        val count = header.word()
        val ppq = header.word()
        require(format in 0..1 && count in 1..256 && (format != 0 || count == 1)) { "Only MIDI format 0 and 1 are supported" }
        require(ppq in 1..0x7fff) { "SMPTE timing is not supported" }
        val tempos = ArrayList<Tempo>()
        val pedals = List(16) { ArrayList<Pedal>() }
        val notes = ArrayList<TickNote>()
        val tracks = linkedMapOf<Int, String>()
        var lastTick = 0L
        var pedalCount = 0
        repeat(count) { track ->
            val stream = file.chunk("MTrk")
            val open = arrayOfNulls<ArrayDeque<Press>>(16 * 128)
            val firstNote = notes.size
            var name = ""
            var tick = 0L
            var running = 0
            fun finish(pitch: Int, channel: Int, press: Press) {
                if (tick > press.tick) notes.add(TickNote(pitch, press.tick, tick, press.velocity, track, channel))
                require(notes.size <= 100_000) { "Too many MIDI notes" }
            }
            while (!stream.done) {
                tick += stream.variable()
                val head = stream.byte()
                val command = if (head < 128) {
                    require(running != 0) { "Invalid MIDI running status" }
                    running
                } else head
                when (command) {
                    in 0x80..0xef -> {
                        running = command
                        val first = if (head < 128) head else stream.data()
                        val kind = command shr 4
                        val second = if (kind == 0xc || kind == 0xd) 0 else stream.data()
                        val channel = command and 15
                        if (channel == 9) continue
                        if (kind == 0xb && first == 64) {
                            require(++pedalCount <= 100_000) { "Too many sustain pedal events" }
                            pedals[channel].add(Pedal(tick, second >= 64))
                        }
                        if (kind !in 8..9) continue
                        val key = channel * 128 + first
                        if (kind == 9 && second > 0) {
                            val queue = open[key] ?: ArrayDeque<Press>().also { open[key] = it }
                            queue.addLast(Press(tick, second))
                        } else {
                            open[key]?.removeFirstOrNull()?.let { finish(first, channel, it) }
                        }
                    }
                    0xff -> {
                        val kind = stream.byte()
                        val length = stream.variable()
                        when {
                            kind == 0x2f -> { require(length == 0); break }
                            kind == 3 && length <= 1_024 -> name = stream.text(length).trim()
                            kind == 0x51 && length == 3 -> {
                                val micros = (stream.byte() shl 16) or (stream.byte() shl 8) or stream.byte()
                                if (micros > 0) tempos.add(Tempo(tick, micros))
                            }
                            else -> stream.skip(length)
                        }
                    }
                    0xf0, 0xf7 -> { running = 0; stream.skip(stream.variable()) }
                    else -> throw IllegalArgumentException("Unsupported MIDI event")
                }
            }
            open.forEachIndexed { key, queue -> queue?.forEach { finish(key % 128, key / 128, it) } }
            lastTick = maxOf(lastTick, tick)
            if (notes.size > firstNote) tracks[track] = name.ifBlank { "Track ${track + 1}" }
        }
        require(notes.isNotEmpty()) { "No playable notes in this MIDI file" }
        if (tracks.size == 2) {
            val (first, second) = tracks.keys.toList()
            fun averagePitch(track: Int) = notes.asSequence().filter { it.track == track }.map { it.pitch }.average()
            val (left, right) = if (averagePitch(first) < averagePitch(second)) first to second else second to first
            tracks[left] = PianoHand.Left.label
            tracks[right] = PianoHand.Right.label
        }
        val timing = TempoMap(ppq, tempos)
        val sustain = pedals.map { Sustain(it, lastTick) }
        val converted = notes.sortedBy { it.start }.map {
            SongNote(
                it.pitch, timing.seconds(it.start), timing.seconds(it.end), it.velocity, it.track, it.channel,
                timing.seconds(sustain[it.channel].extend(it.end)),
            )
        }
        return PianoSong(title, converted, tracks, converted.maxOf { it.soundingEnd })
    }

    private data class Press(val tick: Long, val velocity: Int)
    private data class TickNote(val pitch: Int, val start: Long, val end: Long, val velocity: Int, val track: Int, val channel: Int)
    private data class Tempo(val tick: Long, val micros: Int)
    private data class Pedal(val tick: Long, val down: Boolean)

    private class Sustain(events: List<Pedal>, lastTick: Long) {
        private val spans = buildList {
            var start: Long? = null
            for ((tick, down) in events.sortedBy { it.tick }) {
                if (down && start == null) start = tick
                else if (!down && start != null) {
                    if (start < tick) add(start until tick)
                    start = null
                }
            }
            if (start != null && start < lastTick) add(start until lastTick)
        }

        fun extend(keyUp: Long): Long {
            val index = spans.binarySearchBy(keyUp) { it.first }
            val span = spans.getOrNull(if (index >= 0) index else -index - 2)
            return if (span != null && keyUp in span) span.last + 1 else keyUp
        }
    }

    private class TempoMap(private val ppq: Int, tempos: List<Tempo>) {
        private val changes = listOf(Tempo(0, 500_000)) + tempos.sortedBy { it.tick }
        private val start = DoubleArray(changes.size).apply {
            for (i in 1 until size) this[i] = this[i - 1] +
                span(changes[i].tick - changes[i - 1].tick, changes[i - 1].micros)
        }
        private fun span(ticks: Long, micros: Int) = ticks.toDouble() * micros / (ppq * 1_000_000.0)
        fun seconds(tick: Long): Double {
            var lo = 0
            var hi = changes.size
            while (lo + 1 < hi) {
                val mid = (lo + hi) / 2
                if (changes[mid].tick <= tick) lo = mid else hi = mid
            }
            return start[lo] + span(tick - changes[lo].tick, changes[lo].micros)
        }
    }

    private class Reader(private val bytes: ByteArray, private var at: Int = 0, private val end: Int = bytes.size) {
        val done get() = at == end
        fun byte(): Int {
            require(at < end) { "Truncated MIDI file" }
            return bytes[at++].toInt() and 255
        }
        fun data() = byte().also { require(it < 128) { "Invalid MIDI data byte" } }
        fun word() = (byte() shl 8) or byte()
        fun variable(): Int {
            var value = 0
            repeat(4) {
                val next = byte()
                value = (value shl 7) or (next and 127)
                if (next < 128) return value
            }
            throw IllegalArgumentException("Invalid MIDI variable length value")
        }
        fun skip(size: Int) {
            require(size in 0..(end - at)) { "Invalid MIDI chunk size" }
            at += size
        }
        fun text(size: Int): String {
            val start = at
            skip(size)
            return bytes.decodeToString(start, at)
        }
        fun chunk(id: String): Reader {
            require(text(4) == id) { "Missing MIDI chunk: $id" }
            val size = (word() shl 16) or word()
            val start = at
            skip(size)
            return Reader(bytes, start, at)
        }
    }
}
