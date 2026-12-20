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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
internal fun rememberChordMidi(onPress: () -> Unit): ChordMidi {
    val context = LocalContext.current.applicationContext
    val press by rememberUpdatedState(onPress)
    val midi = remember(context) { ChordMidi(context) { press() } }
    DisposableEffect(midi) {
        midi.start()
        onDispose { midi.close() }
    }
    return midi
}

@Composable
internal fun ChordMidiControls(midi: ChordMidi, hold: Boolean, onHoldChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (midi.deviceNames.isEmpty()) Paper else MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Text(
                when {
                    !midi.supported -> "MIDI unavailable"
                    midi.deviceNames.isEmpty() -> "No MIDI device"
                    else -> "MIDI: ${midi.deviceNames.joinToString()}"
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        FilterChip(selected = hold, onClick = { onHoldChange(!hold) }, label = { Text("Hold") }, enabled = midi.supported)
    }
}
