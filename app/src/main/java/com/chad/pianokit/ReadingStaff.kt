package com.chad.pianokit

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable
internal fun ReadingStaff(card: ReadingCard, modifier: Modifier) {
    val resources = LocalContext.current.resources
    val font = remember(resources) { resources.getFont(R.font.noto_music) }
    val parts = if (card.grand) ReadingClef.entries else listOf(card.notes.first().clef)
    Canvas(modifier.semantics {
        contentDescription = buildString {
            append(if (card.grand) "Grand staff" else "${parts.single().name} staff")
            if (card.fifths != 0) append(", ${abs(card.fifths)} ${if (card.fifths > 0) "sharps" else "flats"}")
            card.notes.forEach {
                val position = it.position
                append(", ${it.clef.name.lowercase()} note, ")
                append(when {
                    position > 8 -> "${position - 8} staff steps above the top line"
                    position < 0 -> "${-position} staff steps below the bottom line"
                    position % 2 == 0 -> "line ${position / 2 + 1} from the bottom"
                    else -> "space ${position / 2 + 1} from the bottom"
                })
                it.accidental?.let { a -> append(", ${a.name.lowercase()} sign") }
            }
        }
    }) {
        fun base(clef: ReadingClef) = if (card.grand && clef == ReadingClef.Bass) 12 else 0
        val units = card.notes.map { base(it.clef) - it.position }
        val top = minOf(-10, units.min() - 7)
        val bottom = maxOf(if (card.grand) 14 else 2, units.max() + 7)
        val step = minOf(10.dp.toPx(), size.height / (bottom - top + 2), size.width / 48)
        val middle = (top + bottom) / 2f
        fun y(unit: Int) = size.height / 2 + (unit - middle) * step

        val width = minOf(size.width - step * 6, 580.dp.toPx())
        val left = (size.width - width) / 2
        val right = left + width
        parts.forEach { clef ->
            val staff = base(clef)
            for (line in 0..8 step 2) {
                drawLine(Muted, Offset(left, y(staff - line)), Offset(right, y(staff - line)), 1.dp.toPx())
            }
            if (clef == ReadingClef.Treble) drawClef("𝄞", font, step * 7.2f, left + step, y(staff - 2), 0.61f)
            else drawClef("𝄢", font, step * 8.6f, left + step, y(staff - 6), 0.325f)
            val positions = signaturePositions(clef, card.fifths > 0)
            readingSignature(card.fifths).forEachIndexed { index, (_, accidental) ->
                drawAccidental(accidental, font, left + step * (9 + index * 2.4f), y(staff - positions[index]), step)
            }
        }
        if (card.grand) {
            val mid = y(2)
            val x = left - step
            drawLine(Ink, Offset(left, y(-8)), Offset(left, y(12)), 1.dp.toPx())
            val brace = Path().apply {
                moveTo(x, y(-8))
                cubicTo(x - step * 2, y(-7), x + step, mid - step, x - step * 2, mid)
                cubicTo(x + step, mid + step, x - step * 2, y(11), x, y(12))
            }
            drawPath(brace, Ink, style = Stroke(1.3.dp.toPx()))
        }
        val notes = card.notes.sortedBy { it.degree }
        val staff = base(notes.first().clef)
        val up = notes.maxOf { 4 - it.position } > notes.maxOf { it.position - 4 }
        val centerX = maxOf(left + width * 0.61f, left + step * 22)
        val shifted = mutableSetOf<WrittenNote>()
        val ordered = if (up) notes else notes.reversed()
        ordered.zipWithNext().forEach { (previous, current) ->
            if (abs(previous.degree - current.degree) == 1 && previous !in shifted) shifted.add(current)
        }
        notes.forEach { note ->
            val x = centerX + if (note in shifted) step * if (up) 2.15f else -2.15f else 0f
            val noteY = y(staff - note.position)
            note.ledgers.forEach { line ->
                drawLine(Ink, Offset(x - step * 1.7f, y(staff - line)), Offset(x + step * 1.7f, y(staff - line)), 1.2.dp.toPx())
            }
            note.accidental?.let { drawAccidental(it, font, x - step * 2.65f, noteY, step) }
            rotate(-17f, Offset(x, noteY)) {
                drawOval(Ink, Offset(x - step * 1.16f, noteY - step * 0.73f), Size(step * 2.32f, step * 1.46f))
            }
        }
        val stemX = centerX + step * if (up) 1.02f else -1.02f
        val start = if (up) y(staff - notes.first().position) else y(staff - notes.last().position)
        val end = if (up) y(staff - notes.last().position) - step * 6.2f else y(staff - notes.first().position) + step * 6.2f
        drawLine(Ink, Offset(stemX, start), Offset(stemX, end), 1.3.dp.toPx())
    }
}

private fun signaturePositions(clef: ReadingClef, sharp: Boolean): List<Int> = when {
    clef == ReadingClef.Treble && sharp -> listOf(8, 5, 9, 6)
    clef == ReadingClef.Treble -> listOf(4, 7, 3, 6)
    sharp -> listOf(6, 3, 7, 4)
    else -> listOf(2, 5, 1, 4)
}

private fun DrawScope.drawAccidental(accidental: ReadingAccidental, font: Typeface, x: Float, y: Float, step: Float) {
    val symbol = when (accidental) {
        ReadingAccidental.Flat -> "♭"
        ReadingAccidental.Natural -> "♮"
        ReadingAccidental.Sharp -> "♯"
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ink.toArgb()
        textSize = step * 4.2f
        typeface = font
    }
    val bounds = Rect()
    paint.getTextBounds(symbol, 0, symbol.length, bounds)
    val anchor = if (accidental == ReadingAccidental.Flat) 0.75f else 0.5f
    drawContext.canvas.nativeCanvas.drawText(symbol, x - bounds.exactCenterX(), y - bounds.top - bounds.height() * anchor, paint)
}
