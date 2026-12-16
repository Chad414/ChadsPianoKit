package com.chad.pianokit

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun ScalesScreen() {
    var root by rememberSaveable { mutableIntStateOf(0) }
    var typeIndex by rememberSaveable { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    val type = ScaleType.entries[typeIndex]
    val scale = remember(root, type) { pianoScale(root, type) }
    Page("01 / PLAY IN KEY", "Scales & keys", "Pick a root and a scale to see which piano keys belong together.") {
        Panel(Modifier.fillMaxWidth()) {
            val roots: @Composable () -> Unit = {
                Column {
                    Text("Root note", style = MaterialTheme.typography.labelLarge, color = Muted)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        chromaticNames.forEachIndexed { index, name ->
                            FilterChip(selected = root == index, onClick = { root = index }, label = { Text(name) })
                        }
                    }
                }
            }
            val types: @Composable () -> Unit = {
                Column {
                    Text("Scale type", style = MaterialTheme.typography.labelLarge, color = Muted)
                    OutlinedButton(onClick = { expanded = true }) { Text("${type.label}  ▾") }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        ScaleType.entries.forEachIndexed { index, scaleType ->
                            DropdownMenuItem(text = { Text(scaleType.label) }, onClick = {
                                typeIndex = index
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
        Panel(Modifier.fillMaxWidth()) {
            Text("${scale.notes[root]} · ${type.label}", style = MaterialTheme.typography.titleLarge)
            Text(scale.notes.values.joinToString("   ·   "), color = Green, fontWeight = FontWeight.Bold)
            Keyboard(
                highlighted = { pitchClass(it) in scale.notes },
                name = { scale.notes[pitchClass(it)] ?: chromaticNames[pitchClass(it)] },
                isRoot = { pitchClass(it) == root },
            )
            Text("● Root note  ·  Green keys are in the scale  ·  Scroll the keyboard if needed", color = Muted, style = MaterialTheme.typography.bodySmall)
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
internal fun ChordsScreen() {
    var selected by rememberSaveable { mutableStateOf(intArrayOf()) }
    val notes = selected.toSet()
    val matches = remember(selected) { identifyChords(notes) }
    Page("02 / NAME A VOICING", "Chord identifier", "Tap the keys in your voicing. The lowest selected note is treated as the bass.") {
        Panel(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Select notes", style = MaterialTheme.typography.titleLarge)
                Button(onClick = { selected = intArrayOf() }, enabled = selected.isNotEmpty()) { Text("Clear") }
            }
            Keyboard(
                highlighted = { it in notes },
                name = { chromaticNames[pitchClass(it)] },
                onToggle = { midi -> selected = (if (midi in notes) notes - midi else notes + midi).sorted().toIntArray() },
            )
            Text(
                if (selected.isEmpty()) "No notes selected" else selected.joinToString("   ·   ") { chromaticNames[pitchClass(it)] + octave(it) },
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
                        Text(match.name, style = MaterialTheme.typography.headlineSmall, color = Green)
                        Text(match.position, style = MaterialTheme.typography.bodyMedium)
                        Text(match.symbol, style = MaterialTheme.typography.labelMedium, color = Muted)
                    }
                }
            }
        }
    }
}
