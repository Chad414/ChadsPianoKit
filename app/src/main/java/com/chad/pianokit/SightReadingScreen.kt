package com.chad.pianokit

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun SightReadingScreen(midi: PianoMidi) {
    val context = LocalContext.current.applicationContext
    val progress = remember(context) { ReadingProgress(context) }
    val generator = remember { ReadingGenerator() }
    var level by remember { mutableStateOf(progress.level) }
    var best by remember { mutableStateOf(progress.best(level)) }
    var score by remember { mutableStateOf(ReadingScore()) }
    var card by remember { mutableStateOf(generator.next(level, progress.misses())) }
    var started by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    var grade by remember { mutableStateOf(ReadingGrade.Waiting) }
    var played by remember { mutableStateOf(emptySet<Int>()) }
    var alternative by remember { mutableStateOf(false) }
    var accidental by remember { mutableStateOf(ReadingAccidental.Natural) }
    var hint by remember { mutableStateOf(false) }
    var selectingLevel by remember { mutableStateOf(false) }

    fun advance() {
        val previous = card
        card = generateSequence { generator.next(level, progress.misses()) }.take(12)
            .firstOrNull { it != previous } ?: previous
        played = emptySet()
        grade = ReadingGrade.Waiting
        accidental = ReadingAccidental.Natural
        started = SystemClock.elapsedRealtime()
    }

    fun respond(result: ReadingGrade) {
        if (result == ReadingGrade.Waiting || grade != ReadingGrade.Waiting) return
        grade = result
        val right = result == ReadingGrade.Correct
        score = score.answer(right, SystemClock.elapsedRealtime() - started)
        best = progress.record(level, right, score.streak, if (right) emptySet() else card.pitches - played)
    }

    fun play(pitch: Int) {
        if (grade != ReadingGrade.Waiting || hint || selectingLevel) return
        played = played + pitch
        respond(gradePitches(card, played))
    }

    val onPress by rememberUpdatedState<(Int) -> Unit>(::play)
    DisposableEffect(midi) {
        val stop = midi.listenForPresses { onPress(it) }
        onDispose { stop() }
    }
    LaunchedEffect(grade, card) {
        if (grade != ReadingGrade.Waiting) {
            delay(if (grade == ReadingGrade.Correct) 800 else 3_000)
            advance()
        }
    }
    if (hint) AlertDialog(
        onDismissRequest = { hint = false },
        title = { Text("How to read") },
        text = { Text(level.hint) },
        confirmButton = { TextButton(onClick = { hint = false }) { Text("Got it") } },
    )

    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Sight-reading flashcards", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Box {
                OutlinedButton(onClick = { selectingLevel = true }) { Text(level.title) }
                DropdownMenu(expanded = selectingLevel, onDismissRequest = { selectingLevel = false }) {
                    ReadingLevel.entries.forEach { option ->
                        DropdownMenuItem(text = { Text(option.title) }, onClick = {
                            selectingLevel = false
                            if (option != level) {
                                level = option
                                progress.level = option
                                score = ReadingScore()
                                best = progress.best(option)
                                alternative = false
                                advance()
                            }
                        })
                    }
                }
            }
            TextButton(onClick = { hint = true }) { Text("How to read") }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(level.description, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Muted)
            MidiStatus(midi, disconnected = "USB MIDI optional")
        }
        ReadingStats(score, best)
        val flash by animateColorAsState(
            targetValue = if (grade == ReadingGrade.Correct) LightBlue else CardPaper,
            label = "Correct answer highlight",
        )
        Panel(Modifier.weight(1f).fillMaxWidth(), contentPadding = 8.dp, containerColor = flash) {
            ReadingStaff(card, Modifier.fillMaxWidth().weight(1f))
            val feedback = when (grade) {
                ReadingGrade.Correct -> "Correct · ${card.answer}"
                ReadingGrade.Incorrect -> "Not quite · ${card.answer}" + (card.interval?.let { " · $it" } ?: "")
                ReadingGrade.Waiting -> when {
                    level == ReadingLevel.Triads -> "Play all three pitches in any order (${played.size}/3)."
                    level == ReadingLevel.Intervals -> "Play both pitches or name the interval."
                    else -> "Play the written pitch or choose a note name."
                }
            }
            Text(
                feedback,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
                color = when (grade) {
                    ReadingGrade.Correct -> BlueInk
                    ReadingGrade.Incorrect -> Color(0xFF9E4531)
                    ReadingGrade.Waiting -> Muted
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (level != ReadingLevel.Triads) {
                FilterChip(selected = !alternative, onClick = { alternative = false }, label = { Text("Piano / MIDI") })
                FilterChip(
                    selected = alternative,
                    onClick = { alternative = true },
                    label = { Text(if (level == ReadingLevel.Intervals) "Name interval" else "Note names") },
                )
            } else {
                Text("Piano / MIDI", style = MaterialTheme.typography.labelLarge)
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 72.dp), contentAlignment = Alignment.CenterStart) {
            val ready = grade == ReadingGrade.Waiting
            when {
                grade != ReadingGrade.Waiting || !alternative -> ReadingKeyboard(
                    keys = answerRange(level),
                    highlighted = if (ready) played else card.pitches,
                    enabled = ready,
                    onTap = ::play,
                )
                level == ReadingLevel.Intervals -> IntervalChoices { answer ->
                    respond(if (answer == card.interval) ReadingGrade.Correct else ReadingGrade.Incorrect)
                }
                else -> NoteChoices(accidental, { accidental = it }) { letter ->
                    respond(gradeName(card, namedPitch(letter, accidental)))
                }
            }
        }
    }
}

@Composable
private fun ReadingStats(score: ReadingScore, best: ReadingBest) {
    val accuracy = if (score.attempts == 0) "—" else "${(100.0 * score.correct / score.attempts).roundToInt()}%"
    val speed = if (score.attempts == 0) "—" else String.format(Locale.getDefault(), "%.1f s", score.totalMillis / (1000.0 * score.attempts))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Streak: ${score.streak}", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = BlueInk)
        Text("Accuracy: $accuracy", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = BlueInk)
        Text("Avg. time: $speed", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = BlueInk)
        Text("Level best: ${best.streak} · ${best.correct}/${best.attempts}", Modifier.weight(1.6f), style = MaterialTheme.typography.labelLarge, color = BlueInk)
    }
}

@Composable
private fun NoteChoices(accidental: ReadingAccidental, pickAccidental: (ReadingAccidental) -> Unit, pickNote: (Char) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReadingAccidental.entries.forEach { value ->
                FilterChip(selected = accidental == value, onClick = { pickAccidental(value) }, label = {
                    Text("${value.symbol} ${value.name}")
                })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            "CDEFGAB".forEach { letter ->
                OutlinedButton(onClick = { pickNote(letter) }, modifier = Modifier.weight(1f)) { Text(letter.toString()) }
            }
        }
    }
}

@Composable
private fun IntervalChoices(onChoose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text("Choose an interval") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            readingIntervals.forEach { name ->
                DropdownMenuItem(text = { Text(name) }, onClick = { open = false; onChoose(name) })
            }
        }
    }
}

private fun answerRange(level: ReadingLevel): IntRange = when (level) {
    ReadingLevel.TrebleStart -> 60..72
    ReadingLevel.BassStart -> 48..60
    ReadingLevel.TrebleStaff -> 60..77
    ReadingLevel.BassStaff -> 43..60
    ReadingLevel.GrandStaff -> 48..72
    else -> 41..91
}
