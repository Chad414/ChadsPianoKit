package com.chad.pianokit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val blackPitches = setOf(1, 3, 6, 8, 10)

@Composable
internal fun Keyboard(
    highlighted: (Int) -> Boolean,
    name: (Int) -> String,
    isRoot: (Int) -> Boolean = { false },
    onToggle: ((Int) -> Unit)? = null,
    keys: IntRange = defaultKeyboardRange,
    inputEnabled: Boolean = true,
) = PianoDiagram(keys, false, highlighted, name, isRoot, onToggle, inputEnabled)

@Composable
internal fun LiveKeyboard(notes: Set<Int>, modifier: Modifier) {
    val (blackKeys, whiteKeys) = remember { (21..108).partition { pitchClass(it) in blackPitches } }
    Canvas(modifier.fillMaxWidth().background(Ink, RoundedCornerShape(8.dp)).padding(4.dp)) {
        val whiteWidth = size.width / whiteKeys.size
        val blackWidth = whiteWidth * 0.65f
        val gap = 1.dp.toPx().coerceAtMost(whiteWidth * 0.2f)
        whiteKeys.forEachIndexed { index, midi ->
            drawRect(
                color = if (midi in notes) Blue else CardPaper,
                topLeft = Offset(index * whiteWidth + gap / 2, 0f),
                size = Size(whiteWidth - gap, size.height),
            )
        }
        blackKeys.forEach { midi ->
            val center = whiteWidth * whiteKeys.count { it < midi }
            drawRect(Ink, Offset(center - blackWidth / 2, 0f), Size(blackWidth, size.height * 0.62f))
            drawRect(
                color = if (midi in notes) Blue else Color(0xFF34393F),
                topLeft = Offset(center - blackWidth / 2 + gap / 2, 0f),
                size = Size(blackWidth - gap, size.height * 0.62f - gap / 2),
            )
        }
    }
}

@Composable
internal fun TriadKeyboard(triad: ScaleTriad) {
    val root = 48 + triad.root
    val start = if (triad.root in blackPitches) root - 1 else root
    PianoDiagram(
        keys = start..(start + 12),
        compact = true,
        highlighted = { it < start + 12 && pitchClass(it) in triad.notes },
        name = { triad.notes[pitchClass(it)] ?: chromaticNames[pitchClass(it)] },
        isRoot = { it == root },
    )
}

@Composable
internal fun ReadingKeyboard(keys: IntRange, highlighted: Set<Int>, enabled: Boolean, onTap: (Int) -> Unit) =
    PianoDiagram(
        keys = keys,
        compact = true,
        highlighted = { it in highlighted },
        name = { chromaticNames[pitchClass(it)] },
        isRoot = { false },
        onToggle = onTap,
        inputEnabled = enabled,
        reading = true,
    )

@Composable
private fun PianoDiagram(
    keys: IntRange,
    compact: Boolean,
    highlighted: (Int) -> Boolean,
    name: (Int) -> String,
    isRoot: (Int) -> Boolean,
    onToggle: ((Int) -> Unit)? = null,
    inputEnabled: Boolean = true,
    reading: Boolean = false,
) {
    val (blackKeys, whiteKeys) = remember(keys) { keys.partition { pitchClass(it) in blackPitches } }
    val whiteHeight = if (compact) 69.dp else 164.dp
    val blackHeight = if (compact) 43.dp else 101.dp
    BoxWithConstraints {
        val whiteWidth = maxOf((maxWidth - 8.dp) / whiteKeys.size, if (compact) 0.dp else 44.dp)
        val blackWidth = whiteWidth * 0.65f
        val keyboardWidth = whiteWidth * whiteKeys.size
        val scroll = if (compact) Modifier else Modifier.horizontalScroll(rememberScrollState())
        Box(
            scroll.background(Ink, RoundedCornerShape(if (compact) 8.dp else 11.dp)).padding(4.dp),
        ) {
            Box(Modifier.width(keyboardWidth).height(whiteHeight)) {
                Row {
                    whiteKeys.forEach { midi ->
                        PianoKey(midi, name(midi), whiteWidth, whiteHeight, false, compact, highlighted(midi), isRoot(midi), onToggle, inputEnabled, reading)
                    }
                }
                blackKeys.forEach { midi ->
                    val index = whiteKeys.count { it < midi }
                    Box(Modifier.offset(x = whiteWidth * index - blackWidth / 2)) {
                        PianoKey(midi, name(midi), blackWidth, blackHeight, true, compact, highlighted(midi), isRoot(midi), onToggle, inputEnabled, reading)
                    }
                }
            }
        }
    }
}

@Composable
private fun PianoKey(
    midi: Int, name: String, width: Dp, height: Dp, black: Boolean,
    compact: Boolean, active: Boolean, root: Boolean, toggle: ((Int) -> Unit)?,
    inputEnabled: Boolean, reading: Boolean,
) {
    val background = when {
        root -> Blue
        active && black -> Color(0xFFA3D5F9)
        active -> LightBlue
        black -> Color(0xFF34393F)
        else -> CardPaper
    }
    val foreground = if (black && !root && !active) Color.White else Ink
    val radius = if (compact) 4.dp else 6.dp
    val shape = RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
    val input = if (toggle == null) Modifier else Modifier.toggleable(active, enabled = inputEnabled, role = Role.Checkbox) { toggle(midi) }
    Box(
        Modifier.size(width, height).padding(horizontal = 0.5.dp)
            .background(background, shape).border(1.dp, if (black) Ink else Line, shape)
            .semantics {
                contentDescription = "$name ${octave(midi)}" + when {
                    root -> ", root"
                    active && reading -> ", highlighted"
                    active && compact -> ", in chord"
                    active && toggle == null -> ", in scale"
                    else -> ""
                }
            }
            .then(input),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (root) {
            Box(
                Modifier.align(Alignment.TopCenter)
                    .padding(top = if (!compact) height * 0.52f else if (black) 8.dp else 30.dp)
                    .size(if (compact) 3.dp else 5.dp)
                    .background(foreground, CircleShape),
            )
        }
        Column(Modifier.padding(bottom = if (compact) 3.dp else if (black) 9.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!compact || active || (reading && !black)) {
                KeyLabel(if (reading && !black) "$name${octave(midi)}" else name, foreground, if (black) 10.sp else if (compact) 11.sp else 13.sp, active,
                    if (compact) 23.dp else 29.dp)
            }
            if (!compact && !black && pitchClass(midi) == 0) {
                KeyLabel("C${octave(midi)}", if (root) foreground else foreground.copy(alpha = 0.8f), 9.sp, false, 20.dp)
            }
        }
    }
}

@Composable
private fun KeyLabel(name: String, color: Color, maxSize: TextUnit, bold: Boolean, height: Dp) {
    Box(Modifier.height(height), contentAlignment = Alignment.BottomCenter) {
        BasicText(
            name,
            style = TextStyle(color = color, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 4.sp, maxFontSize = maxSize, stepSize = 0.5.sp),
        )
    }
}
