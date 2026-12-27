package com.chad.pianokit

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun HomeScreen(midi: PianoMidi, practice: PracticeStore) {
    LaunchedEffect(practice) {
        while (true) {
            practice.refresh()
            delay(30_000)
        }
    }
    val held = midi.held
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp)) {
        val compact = maxHeight < 580.dp
        val wide = maxWidth >= 720.dp || (compact && maxWidth >= 560.dp)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!compact) {
                    Text("YOUR PIANO", color = BlueInk, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.6.sp)
                }
                Text("Practice dashboard", style = MaterialTheme.typography.headlineLarge)
                if (!compact) {
                    Text("Play your USB MIDI keyboard to see and track your practice.", color = Muted, style = MaterialTheme.typography.bodyLarge)
                }
            }
            Panel(Modifier.fillMaxWidth(), contentPadding = if (compact) 12.dp else 16.dp) {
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
                LiveKeyboard(held, Modifier.height(if (compact) 72.dp else 100.dp))
                PianoReadout(held, midi.options.spelling)
            }
            PracticeOverview(practice.summary, midi.options.goalMinutes, wide, compact, Modifier.weight(1f))
        }
    }
}

private data class PianoReading(val chord: String?, val notes: String)

@Composable
private fun PianoReadout(held: Set<Int>, spelling: NoteSpelling) {
    val reading = remember(held, spelling) {
        val chord = identifyChords(held, spelling).firstOrNull()
        PianoReading(
            chord = chord?.let { "${it.name} · ${it.position}" },
            notes = held.sorted().joinToString("   ·   ") { pitchName(it, spelling) + octave(it) },
        )
    }
    Crossfade(
        targetState = reading,
        modifier = Modifier.fillMaxWidth(),
        animationSpec = tween(durationMillis = 140),
        label = "Piano readout",
    ) { value ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                value.chord ?: if (value.notes.isEmpty()) "Play some notes" else "Held notes",
                style = MaterialTheme.typography.titleMedium,
                color = if (value.chord == null) Muted else BlueInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                value.notes.ifEmpty { "\u00A0" },
                style = MaterialTheme.typography.bodyLarge,
                color = Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PracticeOverview(summary: PracticeSummary, goal: Int, wide: Boolean, compact: Boolean, modifier: Modifier) {
    if (wide) {
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PracticeStats(summary, goal, compact, Modifier.weight(1f).fillMaxHeight())
            WeeklyPractice(summary, goal, Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PracticeStats(summary, goal, compact, Modifier.weight(2f).fillMaxWidth())
            WeeklyPractice(summary, goal, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun PracticeStats(summary: PracticeSummary, goal: Int, compact: Boolean, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PracticeStat("Practice today", practiceDuration(summary.today.millis), Modifier.weight(1f), compact,
                if (goal > 0) "Goal · $goal min" else null,
                if (goal > 0) (summary.today.millis.toFloat() / practiceGoalMillis(goal)).coerceIn(0f, 1f) else null)
            PracticeStat("Notes today", summary.today.notes.toString(), Modifier.weight(1f), compact)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val streakUnit = if (summary.streak == 1) "day" else "days"
            PracticeStat("Streak · 1 min/day", "${summary.streak} $streakUnit", Modifier.weight(1f), compact)
            val session = summary.lastSession
            val started = session?.let {
                DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                    .format(it.startedAt.atZone(ZoneId.systemDefault()))
            }
            PracticeStat("Last session", session?.let { practiceDuration(it.millis) } ?: "—", Modifier.weight(1f), compact, started ?: "\u00A0")
        }
    }
}

@Composable
private fun PracticeStat(label: String, value: String, modifier: Modifier, compact: Boolean, detail: String? = null, progress: Float? = null) {
    val typography = MaterialTheme.typography
    val labelStyle = if (compact) typography.labelMedium else typography.labelLarge
    val valueStyle = if (compact) typography.titleMedium.copy(lineHeight = 20.sp) else typography.titleLarge
    Panel(modifier.fillMaxHeight(), contentPadding = if (compact) 6.dp else 10.dp) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 2.dp, Alignment.CenterVertically),
            ) {
                Text(label, style = labelStyle, color = Muted)
                Text(value, style = valueStyle, color = BlueInk)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            if (progress != null) CircularProgressIndicator(progress = { progress },
                modifier = Modifier.size(if (compact) 26.dp else 38.dp)
                    .semantics { contentDescription = "Daily practice goal progress" },
                color = Blue, trackColor = Line, strokeWidth = 3.dp)
        }
    }
}

@Composable
private fun WeeklyPractice(summary: PracticeSummary, goal: Int, modifier: Modifier) {
    val pager = rememberPagerState { summary.oldestWeekOffset + 1 }
    val scope = rememberCoroutineScope()
    Panel(modifier, contentPadding = 12.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val week = summary.weekAt(pager.currentPage)
            val start = week.first().first
            val end = week.last().first
            val date = DateTimeFormatter.ofPattern("MMM d")
            val range = "${start.format(date)} – ${if (start.month == end.month) end.dayOfMonth else end.format(date)}"
            Text("$range · ${practiceDuration(week.sumOf { it.second.millis })}", Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                enabled = pager.currentPage < summary.oldestWeekOffset,
                modifier = Modifier.semantics { contentDescription = "Previous week" }) { Text("‹") }
            IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                enabled = pager.currentPage > 0,
                modifier = Modifier.semantics { contentDescription = "Next week" }) { Text("›") }
        }
        HorizontalPager(pager, Modifier.weight(1f), reverseLayout = true,
            userScrollEnabled = summary.oldestWeekOffset > 0) { index ->
        val week = summary.weekAt(index)
        val goalMillis = practiceGoalMillis(goal)
        val peak = maxOf(week.maxOf { it.second.millis }, goalMillis, 1)
        val shortDay = DateTimeFormatter.ofPattern("EEE")
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            week.forEach { (date, day) ->
                val label = date.format(shortDay)
                val met = goalMillis > 0 && day.millis >= goalMillis
                Column(
                    Modifier.weight(1f).fillMaxHeight().semantics(mergeDescendants = true) {
                        contentDescription = "$label: ${practiceDuration(day.millis)}" + if (met) ", goal met" else ""
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        val barHeight = if (day.millis == 0L) Modifier.height(2.dp)
                            else Modifier.fillMaxHeight(day.millis.toFloat() / peak)
                        Box(
                            Modifier.fillMaxWidth(.65f).then(barHeight)
                                .background(if (day.millis == 0L) Line else Blue, RoundedCornerShape(5.dp)),
                        )
                        if (goalMillis > 0) Box(Modifier.fillMaxWidth().fillMaxHeight(goalMillis.toFloat() / peak),
                            contentAlignment = Alignment.TopCenter) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(BlueInk))
                        }
                    }
                    Text(if (met) "$label ✓" else label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = Muted)
                }
            }
        }
        }
    }
}
