package com.chad.pianokit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun MidiStatus(midi: PianoMidi, disconnected: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (midi.deviceNames.isEmpty()) Paper else MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            when {
                !midi.supported -> "MIDI unavailable"
                midi.deviceNames.isEmpty() -> disconnected
                else -> "MIDI: ${midi.deviceNames.joinToString()}"
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
internal fun ChordMidiControls(midi: PianoMidi, hold: Boolean, onHoldChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        MidiStatus(midi, disconnected = "No MIDI device")
        FilterChip(selected = hold, onClick = { onHoldChange(!hold) }, label = { Text("Hold") }, enabled = midi.supported)
    }
}
