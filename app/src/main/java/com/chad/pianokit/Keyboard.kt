package com.chad.pianokit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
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
private fun PianoDiagram(
    keys: IntRange,
    compact: Boolean,
    highlighted: (Int) -> Boolean,
    name: (Int) -> String,
    isRoot: (Int) -> Boolean,
    onToggle: ((Int) -> Unit)? = null,
    inputEnabled: Boolean = true,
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
                        PianoKey(midi, name(midi), whiteWidth, whiteHeight, false, compact, highlighted(midi), isRoot(midi), onToggle, inputEnabled)
                    }
                }
                blackKeys.forEach { midi ->
                    val index = whiteKeys.count { it < midi }
                    Box(Modifier.offset(x = whiteWidth * index - blackWidth / 2)) {
                        PianoKey(midi, name(midi), blackWidth, blackHeight, true, compact, highlighted(midi), isRoot(midi), onToggle, inputEnabled)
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
    inputEnabled: Boolean,
) {
    val background = when {
        root -> Green
        active && black -> Color(0xFF357B5C)
        active -> Color(0xFFCEE8D9)
        black -> Color(0xFF303932)
        else -> CardPaper
    }
    val foreground = if (root || black) Color.White else Ink
    val radius = if (compact) 4.dp else 6.dp
    val shape = RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
    val input = if (toggle == null) Modifier else Modifier.toggleable(active, enabled = inputEnabled, role = Role.Checkbox) { toggle(midi) }
    Box(
        Modifier.size(width, height).padding(horizontal = 0.5.dp)
            .background(background, shape).border(1.dp, if (black) Ink else Line, shape)
            .semantics {
                contentDescription = "$name ${octave(midi)}" + when {
                    root -> ", root"
                    active && compact -> ", in chord"
                    active && toggle == null -> ", in scale"
                    else -> ""
                }
            }
            .then(input),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(Modifier.padding(bottom = if (compact) 4.dp else if (black) 9.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (root) Text("●", color = foreground, fontSize = if (compact) 7.sp else 9.sp)
            if (!compact || active) {
                Text(name, color = foreground, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    fontSize = if (black) 10.sp else if (compact) 11.sp else 13.sp, maxLines = 1, softWrap = false)
            }
            if (!compact && !black && pitchClass(midi) == 0) {
                Text("C${octave(midi)}", color = foreground.copy(alpha = 0.72f), fontSize = 9.sp)
            }
        }
    }
}
