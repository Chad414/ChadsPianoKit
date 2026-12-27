package com.chad.pianokit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DoubleState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor

private val TrackColors = listOf(Color(0xFFA3D8AE), Blue, Color(0xFF8096EA), Color(0xFFB2A0EC))
private val HeldKeyBlue = Color(0xFFA3D5F9)
private val WrongKeyCoral = Color(0xFFDB8179)
private const val LOOK_AHEAD = 3.0
private const val KEY_FRACTION = .22f
private fun isBlack(pitch: Int) = when (pitch % 12) { 1, 3, 6, 8, 10 -> true; else -> false }

@Composable
internal fun PianoRoll(
    song: PianoSong,
    position: DoubleState,
    held: Set<Int>,
    expected: Set<Int>,
    touched: Set<Int>,
    wrongKey: Int?,
    showNames: Boolean,
    spelling: NoteSpelling,
    modifier: Modifier,
    onTap: (Int) -> Unit,
) {
    val layout = remember(song) { RollGeometry(song) }
    val tap by rememberUpdatedState(onTap)
    val paint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    val names = remember(spelling) { Array(128) { pitchName(it, spelling) } }
    Canvas(modifier.semantics { contentDescription = "Falling notes and playable piano keys" }
        .pointerInput(layout) {
            detectTapGestures { point ->
                val keyTop = size.height * (1f - KEY_FRACTION)
                if (point.y >= keyTop) {
                    val x = point.x / (size.width / layout.whiteCount)
                    val onBlack = point.y < keyTop + (size.height - keyTop) * .62f
                    layout.keyAt(x, onBlack)?.let(tap)
                }
            }
        },
    ) {
        val now = position.doubleValue
        val keyTop = size.height * (1f - KEY_FRACTION)
        val keyHeight = size.height - keyTop
        val width = size.width / layout.whiteCount
        drawRect(Color(0xFF283443))
        for (p in layout.whites) {
            val x = layout.centers[p] * width - width / 2
            drawLine(Color(0xFF374D61), Offset(x, 0f), Offset(x, keyTop))
        }
        val first = layout.firstEndingAfter(now)
        val noteCount = song.notes.size
        layout.lit.fill(-1)
        clipRect(bottom = keyTop) {
            for (i in first until noteCount) {
                val n = song.notes[i]
                if (n.start > now + LOOK_AHEAD) break
                if (n.end <= now) continue
                if (n.start <= now + .000001) layout.lit[n.pitch] = layout.trackColor[n.track] ?: 0
                val top = keyTop * (1 - (n.end - now) / LOOK_AHEAD).toFloat()
                val bottom = keyTop * (1 - (n.start - now) / LOOK_AHEAD).toFloat()
                val block = width * if (isBlack(n.pitch)) .56f else .84f
                drawRoundRect(
                    TrackColors[layout.trackColor[n.track] ?: 0],
                    Offset(layout.centers[n.pitch] * width - block / 2, top),
                    Size(block, (bottom - top).coerceAtLeast(2.dp.toPx())),
                    CornerRadius(3.dp.toPx()),
                )
            }
        }
        fun keyColor(pitch: Int, off: Color): Color = when {
            pitch == wrongKey -> WrongKeyCoral
            pitch in held || pitch in touched -> HeldKeyBlue
            pitch in expected -> LightBlue
            layout.lit[pitch] != -1 -> TrackColors[layout.lit[pitch]]
            else -> off
        }
        for (p in layout.whites) {
            drawRect(keyColor(p, CardPaper),
                Offset((layout.centers[p] - .5f) * width, keyTop + 2.dp.toPx()),
                Size((width - 1.dp.toPx()).coerceAtLeast(0f), keyHeight))
        }
        for (p in layout.blacks) {
            val blackWidth = width * .63f
            drawRect(keyColor(p, Ink), Offset(layout.centers[p] * width - blackWidth / 2, keyTop),
                Size(blackWidth, keyHeight * .62f))
        }
        if (showNames) {
            paint.textSize = minOf(12.dp.toPx() * fontScale, width * .62f, keyHeight * .24f)
            paint.color = android.graphics.Color.BLACK
            for (p in layout.whites) {
                drawContext.canvas.nativeCanvas.drawText(names[p], layout.centers[p] * width, size.height - keyHeight * .08f, paint)
            }
            if (width >= 20.dp.toPx()) {
                paint.textSize = minOf(paint.textSize, width * .36f)
                for (p in layout.blacks) {
                    paint.color = if (keyColor(p, Ink) == Ink) android.graphics.Color.WHITE else android.graphics.Color.BLACK
                    drawContext.canvas.nativeCanvas.drawText(names[p], layout.centers[p] * width, keyTop + keyHeight * .57f, paint)
                }
            }
        }
        drawLine(Blue, Offset(0f, keyTop), Offset(size.width, keyTop), 2.dp.toPx())
    }
}

private class RollGeometry(song: PianoSong) {
    private val low = song.notes.minOf { it.pitch }
    private val high = song.notes.maxOf { it.pitch }
    private val standard = low >= 21 && high <= 108
    private val range = run {
        val lower = if (standard) 21 else 0
        val ceiling = if (standard) 108 else 127
        val start = minOf(low, high - 24).coerceIn(lower, ceiling - 24)
        val first = (floor(start / 12.0).toInt() * 12).coerceAtLeast(lower)
        val end = (ceil(maxOf(high, first + 24) / 12.0).toInt() * 12).coerceAtMost(ceiling)
        first..if (isBlack(end) && end < ceiling) end + 1 else end
    }
    val whites = range.filterNot(::isBlack).toIntArray()
    val blacks = range.filter(::isBlack).toIntArray()
    val whiteCount = whites.size
    val centers = FloatArray(128).also { result ->
        var white = 0
        for (p in range) result[p] = if (isBlack(p)) white.toFloat() else white++ + .5f
    }
    val lit = IntArray(128)
    val trackColor = if (song.handTracks.isNotEmpty()) {
        mapOf(song.handTracks.getValue(PianoHand.Right) to 0, song.handTracks.getValue(PianoHand.Left) to 1)
    } else song.tracks.keys.withIndex().associate { (i, track) -> track to i % TrackColors.size }
    private val ends = DoubleArray(song.notes.size).apply {
        var max = 0.0
        for (i in indices) {
            max = maxOf(max, song.notes[i].end)
            this[i] = max
        }
    }
    fun firstEndingAfter(time: Double): Int {
        var low = 0
        var high = ends.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (ends[mid] <= time) low = mid + 1 else high = mid
        }
        return low
    }
    fun keyAt(x: Float, onBlack: Boolean): Int? {
        if (onBlack) for (p in blacks) if (kotlin.math.abs(centers[p] - x) < .315f) return p
        return whites.getOrNull(x.toInt())
    }
}
