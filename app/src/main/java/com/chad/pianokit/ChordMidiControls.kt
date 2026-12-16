package com.chad.pianokit

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChordMidiControls(midi: ChordMidi, hold: Boolean, onHoldChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val permissions = remember {
        if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
    var permissionDenied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permissionDenied = permissions.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (!permissionDenied) midi.scanBluetooth()
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically) {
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
        OutlinedButton(
            onClick = {
                if (midi.scanning) midi.stopScan()
                else {
                    permissionDenied = false
                    if (permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) {
                        midi.scanBluetooth()
                    } else launcher.launch(permissions)
                }
            },
            enabled = midi.supported && !midi.connecting,
        ) {
            Text(when {
                midi.scanning -> "Stop scan"
                midi.connecting -> "Connecting…"
                else -> "Connect Bluetooth MIDI"
            })
        }
        FilterChip(selected = hold, onClick = { onHoldChange(!hold) }, label = { Text("Hold") }, enabled = midi.supported)
    }
    val message = when {
        permissionDenied -> "Allow Bluetooth MIDI permissions in Settings to scan for instruments."
        midi.scanning -> "Looking for Bluetooth MIDI devices…"
        else -> midi.bluetoothMessage
    }
    message?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
    if (midi.found.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            midi.found.forEach { candidate ->
                OutlinedButton(onClick = { midi.connectBluetooth(candidate) }) { Text(candidate.name) }
            }
        }
    }
}
