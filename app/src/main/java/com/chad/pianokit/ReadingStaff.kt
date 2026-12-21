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
        fun offset(clef: ReadingClef, position: Int) = readingStaffOffset(clef, position, card.grand)
        val units = card.notes.map { offset(it.clef, it.position) }
        val top = minOf(-10, units.min() - 7)
        val bottom = maxOf(offset(parts.last(), 0) + 2, units.max() + 7)
        val step = minOf(10.dp.toPx(), size.height / (bottom - top + 2), size.width / 48)
        val middle = (top + bottom) / 2f
        fun y(unit: Int) = size.height / 2 + (unit - middle) * step

        val width = minOf(size.width - step * 6, 580.dp.toPx())
        val left = (size.width - width) / 2
        val right = left + width
        parts.forEach { clef ->
            fun staffY(position: Int) = y(offset(clef, position))
            for (line in 0..8 step 2) {
                drawLine(Muted, Offset(left, staffY(line)), Offset(right, staffY(line)), 1.dp.toPx())
            }
            if (clef == ReadingClef.Treble) drawClef("𝄞", font, step * 7.2f, left + step, staffY(2), 0.61f)
            else drawClef("𝄢", font, step * 8.6f, left + step, staffY(6), 0.325f)
            val positions = readingSignaturePositions(clef, card.fifths)
            readingSignature(card.fifths).forEachIndexed { index, (_, accidental) ->
                drawAccidental(accidental, font, left + step * (9 + index * 2.4f), staffY(positions[index]), step)
            }
        }
        if (card.grand) {
            val trebleTop = y(offset(ReadingClef.Treble, 8))
            val bassBottom = y(offset(ReadingClef.Bass, 0))
            val mid = (y(offset(ReadingClef.Treble, 0)) + y(offset(ReadingClef.Bass, 8))) / 2
            val x = left - step
            drawLine(Ink, Offset(left, trebleTop), Offset(left, bassBottom), 1.dp.toPx())
            val brace = Path().apply {
                moveTo(x, trebleTop)
                cubicTo(x - step * 2, trebleTop + step, x + step, mid - step, x - step * 2, mid)
                cubicTo(x + step, mid + step, x - step * 2, bassBottom - step, x, bassBottom)
            }
            drawPath(brace, Ink, style = Stroke(1.3.dp.toPx()))
        }
        val notes = card.notes.sortedBy { it.degree }
        fun noteY(note: WrittenNote) = y(offset(note.clef, note.position))
        val up = notes.maxOf { 4 - it.position } > notes.maxOf { it.position - 4 }
        val centerX = maxOf(left + width * 0.61f, left + step * 22)
        val shifted = mutableSetOf<WrittenNote>()
        val ordered = if (up) notes else notes.reversed()
        ordered.zipWithNext().forEach { (previous, current) ->
            if (abs(previous.degree - current.degree) == 1 && previous !in shifted) shifted.add(current)
        }
        notes.forEach { note ->
            val x = centerX + if (note in shifted) step * if (up) 2.15f else -2.15f else 0f
            val noteY = noteY(note)
            val ledgers = note.ledgers
            val ledgerHalfWidth = step * 2.4f
            ledgers.forEach { line ->
                val ledgerY = y(offset(note.clef, line))
                drawLine(Ink, Offset(x - ledgerHalfWidth, ledgerY), Offset(x + ledgerHalfWidth, ledgerY), 1.5.dp.toPx())
            }
            note.accidental?.let {
                val spacing = if (ledgers.isEmpty()) step * 2.65f else ledgerHalfWidth + step * 1.25f
                drawAccidental(it, font, x - spacing, noteY, step)
            }
            rotate(-17f, Offset(x, noteY)) {
                drawOval(Ink, Offset(x - step * 1.16f, noteY - step * 0.73f), Size(step * 2.32f, step * 1.46f))
            }
        }
        val stemX = centerX + step * if (up) 1.02f else -1.02f
        val start = noteY(if (up) notes.first() else notes.last())
        val end = if (up) noteY(notes.last()) - step * 6.2f else noteY(notes.first()) + step * 6.2f
        drawLine(Ink, Offset(stemX, start), Offset(stemX, end), 1.3.dp.toPx())
    }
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
