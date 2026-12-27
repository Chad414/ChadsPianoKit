package com.chad.pianokit

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

@Composable
internal fun TunerScreen(spelling: NoteSpelling) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var requested by remember { mutableStateOf(false) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var reference by rememberSaveable { mutableDoubleStateOf(440.0) }
    val currentReference by rememberUpdatedState(reference)
    var reading by remember { mutableStateOf<PitchReading?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        requested = granted
    }
    LaunchedEffect(requested, lifecycle) {
        if (requested) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                capturePitch(reference = { currentReference }) { reading = it }
            } catch (_: SecurityException) {
                denied = true
                requested = false
            } catch (_: IllegalStateException) {
                error = "The microphone is unavailable. Check whether another app is using it and try again."
                requested = false
            } finally {
                reading = null
            }
        }
    }
    val detectedHz = reading?.frequency
    val note = reading?.let { if (it.reference == reference) it.note else tunedNote(it.frequency, reference) }
    Page("04 / CHECK YOUR PITCH", "Tuner", "Play or hum one sustained note. The meter shows how far it is from the closest note.") {
        Panel(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val status = when {
                    note == null && requested -> "LISTENING"
                    note == null -> "MICROPHONE OFF"
                    abs(note.cents) <= 3 -> "IN TUNE"
                    note.cents < 0 -> "FLAT"
                    else -> "SHARP"
                }
                Text(status, color = BlueInk, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Text(note?.let { pitchName(it.midi, spelling) + octave(it.midi) } ?: "—", style = MaterialTheme.typography.headlineLarge)
                Text(
                    if (detectedHz == null || note == null) "— Hz  ·  — cents"
                    else String.format(Locale.getDefault(), "%.1f Hz  ·  %+.0f cents", detectedHz, note.cents),
                    color = Muted,
                )
            }
            CentsMeter(note?.cents, reading?.fading == true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Button(onClick = {
                    error = null
                    if (requested) {
                        requested = false
                        reading = null
                    } else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        denied = false
                        requested = true
                    } else {
                        permission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }) { Text(if (requested) "Stop listening" else "Start listening") }
            }
            if (denied) {
                Text("Microphone access is needed to detect notes. Allow it in Settings if Android no longer prompts you.", color = Muted)
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BlueInk),
                ) { Text("Open app settings") }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Panel(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Concert pitch · A4 = ${reference.toInt()} Hz", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(
                    onClick = { reference = 440.0 },
                    enabled = reference != 440.0,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = BlueInk),
                ) { Text("Reset") }
            }
            Slider(
                value = reference.toFloat(), onValueChange = { reference = it.roundToInt().toDouble() },
                valueRange = 415f..466f, steps = 50,
                modifier = Modifier.semantics { contentDescription = "A4 reference in hertz" },
            )
            Text("Audio stays on this device and is not recorded or saved.", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CentsMeter(cents: Double?, fading: Boolean) {
    val meterBlue = Color(0xFF348AC3)
    val position by animateFloatAsState((cents ?: 0.0).toFloat(), tween(110), label = "Tuner needle")
    val opacity by animateFloatAsState(
        when {
            cents == null -> 0f
            fading -> 0.3f
            else -> 1f
        },
        tween(170),
        label = "Tuner needle opacity",
    )
    Canvas(Modifier.fillMaxWidth().height(46.dp)) {
        val margin = 16.dp.toPx()
        val width = size.width - 2 * margin
        val center = size.height * 0.66f
        drawLine(Line, Offset(margin, center), Offset(margin + width, center), 5.dp.toPx(), StrokeCap.Round)
        for (index in 0..10) {
            val x = margin + width * index / 10
            val major = index % 5 == 0
            val top = center - if (major) 12.dp.toPx() else 6.dp.toPx()
            drawLine(if (index == 5) meterBlue else Muted, Offset(x, top), Offset(x, center + 5.dp.toPx()), 1.dp.toPx())
        }
        if (opacity > 0f) {
            val x = margin + width * ((position.coerceIn(-50f, 50f) + 50f) / 100f)
            val color = meterBlue.copy(alpha = opacity)
            drawLine(color, Offset(x, 6.dp.toPx()), Offset(x, center + 8.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
            drawCircle(color, 4.dp.toPx(), Offset(x, 6.dp.toPx()))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("−50 · Flat", color = Muted)
        Text("0", color = BlueInk)
        Text("Sharp · +50", color = Muted)
    }
}

private suspend fun capturePitch(
    reference: () -> Double,
    onReading: (PitchReading?) -> Unit,
) = withContext(Dispatchers.IO) {
    val rate = 48000
    val samples = ShortArray(8192)
    val hopSize = 4096
    val format = AudioFormat.CHANNEL_IN_MONO
    val encoding = AudioFormat.ENCODING_PCM_16BIT
    val minBuffer = AudioRecord.getMinBufferSize(rate, format, encoding)
    check(minBuffer > 0)
    val record = AudioRecord(MediaRecorder.AudioSource.MIC, rate, format, encoding, maxOf(minBuffer, samples.size * 4))
    try {
        check(record.state == AudioRecord.STATE_INITIALIZED)
        val detector = YinDetector(rate, samples.size)
        val stabilizer = PitchStabilizer()
        record.startRecording()
        check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING)
        var offset = 0
        var previous: PitchReading? = null
        while (currentCoroutineContext().isActive) {
            while (offset < samples.size && currentCoroutineContext().isActive) {
                val read = record.read(samples, offset, samples.size - offset, AudioRecord.READ_BLOCKING)
                check(read > 0)
                offset += read
            }
            if (offset == samples.size) {
                val reading = stabilizer.update(detector.frequency(samples), reference())
                if (reading != previous) {
                    previous = reading
                    withContext(Dispatchers.Main) { onReading(reading) }
                }
                samples.copyInto(samples, startIndex = hopSize)
                offset = samples.size - hopSize
            }
        }
    } finally {
        try {
            if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) record.stop()
        } finally {
            record.release()
        }
    }
}
