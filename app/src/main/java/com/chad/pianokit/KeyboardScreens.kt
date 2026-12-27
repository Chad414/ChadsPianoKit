package com.chad.pianokit

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun ScalesScreen(selection: ScaleSelection, onSelect: (ScaleSelection) -> Unit) {
    val (root, type) = selection
    var showTriads by rememberSaveable { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val scale = remember(root, type) { pianoScale(root, type) }
    Page("01 / PLAY IN KEY", "Scales & keys", "Pick a root and a scale to see which piano keys belong together.") {
        Panel(Modifier.fillMaxWidth()) {
            val roots: @Composable () -> Unit = {
                Column {
                    Text("Root note", style = MaterialTheme.typography.labelLarge, color = Muted)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        chromaticNames.forEachIndexed { index, name ->
                            FilterChip(selected = root == index, onClick = { onSelect(selection.copy(root = index)) }, label = { Text(name) })
                        }
                    }
                }
            }
            val types: @Composable () -> Unit = {
                Column {
                    Text("Scale type", style = MaterialTheme.typography.labelLarge, color = Muted)
                    OutlinedButton(
                        onClick = { expanded = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BlueInk),
                    ) { Text("${type.label}  ▾") }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        ScaleType.entries.forEach { scaleType ->
                            DropdownMenuItem(text = { Text(scaleType.label) }, onClick = {
                                onSelect(selection.copy(type = scaleType))
                                expanded = false
                            })
                        }
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth >= 940.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        roots()
                        types()
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        roots()
                        types()
                    }
                }
            }
        }
        val scaleTitle = "${scale.notes[root]} · ${type.label}"
        val triads = if (showTriads) remember(scale) { scaleTriads(scale) } else emptyList()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val heading: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(scaleTitle, style = MaterialTheme.typography.titleLarge)
                    if (triads.isNotEmpty()) {
                        Text("Each triad uses every other scale note. The dot marks the chord root.", color = Muted)
                    }
                }
            }
            if (maxWidth >= 820.dp) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) { heading() }
                    ScaleViewPicker(showTriads) { showTriads = it }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScaleViewPicker(showTriads) { showTriads = it }
                    heading()
                }
            }
        }
        if (showTriads) {
            ScaleTriadGrid(triads)
        } else {
            Panel(Modifier.fillMaxWidth()) {
                Text(scale.notes.values.joinToString("   ·   "), color = BlueInk, fontWeight = FontWeight.Bold)
                Keyboard(
                    highlighted = { pitchClass(it) in scale.notes },
                    name = { scale.notes[pitchClass(it)] ?: chromaticNames[pitchClass(it)] },
                    isRoot = { pitchClass(it) == root },
                )
                Text("● Root note  ·  Blue keys are in the scale  ·  Scroll the keyboard if needed", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("Key signature · ${scale.signature.description}", style = MaterialTheme.typography.titleLarge)
            Text(
                listOf("${scale.signature.majorName} major / ${scale.signature.minorName} minor", scale.signature.accidentals)
                    .filter(String::isNotEmpty).joinToString("   ·   "),
                color = Muted,
            )
        }
    }
}

@Composable
private fun ScaleViewPicker(showTriads: Boolean, onSelect: (Boolean) -> Unit) {
    val width = 260.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    SingleChoiceSegmentedButtonRow(Modifier.width(width)) {
        SegmentedButton(
            selected = !showTriads,
            onClick = { onSelect(false) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
        ) { Text("Keyboard") }
        SegmentedButton(
            selected = showTriads,
            onClick = { onSelect(true) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
        ) { Text("Chords in key") }
    }
}

@Composable
private fun ScaleTriadGrid(triads: List<ScaleTriad>) {
    if (triads.isEmpty()) {
        Panel(Modifier.fillMaxWidth()) {
            Text("Choose a seven-note scale to see its diatonic triads.", color = Muted)
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = when {
            maxWidth >= 1000.dp -> 4
            maxWidth >= 750.dp -> 3
            maxWidth >= 500.dp -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            triads.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { triad ->
                        Panel(Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        triad.numeral, Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelLarge, color = BlueInk,
                                    )
                                }
                                Text(triad.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Text(triad.notes.values.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium, color = Muted)
                            TriadKeyboard(triad)
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun ChordsScreen(midi: PianoMidi) {
    var selected by rememberSaveable { mutableStateOf(intArrayOf()) }
    var hold by rememberSaveable { mutableStateOf(false) }
    var manualAtPress by rememberSaveable { mutableLongStateOf(0L) }
    val useMidi = midi.held.isNotEmpty() || midi.lastPressTime > manualAtPress
    val manualNotes = remember(selected) { selected.toSet() }
    val notes = if (!useMidi) manualNotes else if (hold) midi.latched else midi.held
    val spelling = midi.options.spelling
    val matches = remember(notes, spelling) { identifyChords(notes, spelling) }
    Page("02 / NAME A VOICING", "Chord identifier", "Play a MIDI keyboard or tap the keys. The lowest selected note is treated as the bass.") {
        Panel(Modifier.fillMaxWidth()) {
            ChordMidiControls(midi, hold) {
                midi.clearLatch()
                hold = it
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Select notes", style = MaterialTheme.typography.titleLarge)
                Button(
                    onClick = {
                        selected = intArrayOf()
                        midi.clearLatch()
                    },
                    enabled = notes.isNotEmpty() && (!useMidi || midi.held.isEmpty()),
                ) { Text("Clear") }
            }
            Keyboard(
                highlighted = { it in notes },
                name = { pitchName(it, spelling) },
                onToggle = { key ->
                    val tapped = if (useMidi) emptySet() else manualNotes
                    selected = (if (key in tapped) tapped - key else tapped + key).sorted().toIntArray()
                    manualAtPress = midi.lastPressTime
                    midi.clearLatch()
                },
                keys = chordKeyboardRange(notes),
                inputEnabled = midi.held.isEmpty(),
            )
            Text(
                if (notes.isEmpty()) "No notes selected" else notes.sorted().joinToString("   ·   ") { pitchName(it, spelling) + octave(it) },
                color = Muted,
            )
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("Chord matches", style = MaterialTheme.typography.titleLarge)
            if (matches.isEmpty()) {
                Text(if (notes.map(::pitchClass).distinct().size < 3) "Choose at least three different notes." else "No matching chord for this set of notes.", color = Muted)
            } else {
                matches.forEachIndexed { index, match ->
                    if (index > 0) HorizontalDivider(color = Line)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(match.name, style = MaterialTheme.typography.headlineSmall, color = BlueInk)
                        Text(match.position, style = MaterialTheme.typography.bodyMedium)
                        Text(match.symbol, style = MaterialTheme.typography.labelMedium, color = Muted)
                    }
                }
            }
        }
    }
}
