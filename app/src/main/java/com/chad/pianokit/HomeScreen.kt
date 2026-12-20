package com.chad.pianokit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun HomeScreen(
    midi: PianoMidi,
    practice: PracticeStore,
    openScales: () -> Unit,
    openChords: () -> Unit,
    openTuner: () -> Unit,
    openReference: () -> Unit,
) {
    LaunchedEffect(practice) {
        while (true) {
            practice.refresh()
            delay(30_000)
        }
    }
    val held = midi.held
    val chord = remember(held) { identifyChords(held).firstOrNull() }
    val selection = practice.scale
    Page("YOUR PIANO", "Practice dashboard", "Play your USB MIDI keyboard to see and track your practice.") {
        Panel(Modifier.fillMaxWidth()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 520.dp) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Live piano", style = MaterialTheme.typography.titleLarge)
                        MidiStatus(midi, disconnected = "Connect a USB MIDI keyboard")
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Live piano", style = MaterialTheme.typography.titleLarge)
                        MidiStatus(midi, disconnected = "Connect a USB MIDI keyboard")
                    }
                }
            }
            LiveKeyboard(held)
            if (chord != null) {
                Text("${chord.name} · ${chord.position}", style = MaterialTheme.typography.titleMedium, color = BlueInk)
            }
            Text(
                if (held.isEmpty()) "No notes held" else held.sorted().joinToString("   ·   ") { chromaticNames[pitchClass(it)] + octave(it) },
                color = Muted,
            )
        }
        PracticeOverview(practice.summary)
        Text("Quick shortcuts", style = MaterialTheme.typography.titleLarge)
        val scaleName = remember(selection) { pianoScale(selection.root, selection.type).notes.getValue(selection.root) }
        DashboardColumns(
            first = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Shortcut("Resume scale", "$scaleName · ${selection.type.label}", openScales, Modifier.weight(1f))
                    Shortcut("Chord identifier", "Name a voicing", openChords, Modifier.weight(1f))
                }
            },
            second = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Shortcut("Tuner", "Check your pitch", openTuner, Modifier.weight(1f))
                    Shortcut("Cheat sheet", "Read sheet music", openReference, Modifier.weight(1f))
                }
            },
        )
    }
}

@Composable
private fun PracticeOverview(summary: PracticeSummary) {
    DashboardColumns(
        first = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PracticeStat("Practice today", practiceDuration(summary.today.millis), Modifier.weight(1f))
                    PracticeStat("Notes today", summary.today.notes.toString(), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val streakUnit = if (summary.streak == 1) "day" else "days"
                    PracticeStat("Streak · 1 min/day", "${summary.streak} $streakUnit", Modifier.weight(1f))
                    val session = summary.lastSession
                    val started = session?.let {
                        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                            .format(it.startedAt.atZone(ZoneId.systemDefault()))
                    }
                    PracticeStat("Last session", session?.let { practiceDuration(it.millis) } ?: "—", Modifier.weight(1f), started)
                }
            }
        },
        second = { WeeklyPractice(summary) },
    )
}

@Composable
private fun DashboardColumns(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 720.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { first() }
                Box(Modifier.weight(1f)) { second() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                first()
                second()
            }
        }
    }
}

@Composable
private fun PracticeStat(label: String, value: String, modifier: Modifier, detail: String? = null) {
    Panel(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Muted)
        Text(value, style = MaterialTheme.typography.titleLarge, color = BlueInk)
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

@Composable
private fun WeeklyPractice(summary: PracticeSummary) {
    Panel(Modifier.fillMaxWidth()) {
        Text("This week · ${practiceDuration(summary.weekMillis)}", style = MaterialTheme.typography.titleLarge)
        val peak = summary.week.maxOf { it.second.millis }.coerceAtLeast(1)
        val shortDay = DateTimeFormatter.ofPattern("EEE")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            summary.week.forEach { (date, day) ->
                val label = date.format(shortDay)
                Column(
                    Modifier.weight(1f).semantics(mergeDescendants = true) {
                        contentDescription = "$label: ${practiceDuration(day.millis)}"
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        Modifier.fillMaxWidth(0.65f).height(90.dp),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        val barHeight = if (day.millis == 0L) 2.dp else maxOf(3.dp, 90.dp * (day.millis.toFloat() / peak))
                        Box(
                            Modifier.fillMaxWidth().height(barHeight)
                                .background(if (day.millis == 0L) Line else Blue, RoundedCornerShape(5.dp)),
                        )
                    }
                    Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = Muted)
                }
            }
        }
    }
}

@Composable
private fun Shortcut(title: String, detail: String, onClick: () -> Unit, modifier: Modifier) {
    Panel(modifier.clickable(role = Role.Button, onClick = onClick)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = BlueInk)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

private fun practiceDuration(millis: Long): String {
    val seconds = millis / 1_000
    return when {
        seconds >= 3_600 -> "${seconds / 3_600} hr ${seconds % 3_600 / 60} min"
        seconds >= 60 -> "${seconds / 60} min ${seconds % 60} sec"
        millis in 1..999 -> "<1 sec"
        else -> "$seconds sec"
    }
}
