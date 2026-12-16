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
private val whiteKeys = (48..72).filterNot { pitchClass(it) in blackPitches }
private val blackKeys = (48..72).filter { pitchClass(it) in blackPitches }

@Composable
internal fun Keyboard(
    highlighted: (Int) -> Boolean,
    name: (Int) -> String,
    isRoot: (Int) -> Boolean = { false },
    onToggle: ((Int) -> Unit)? = null,
) {
    BoxWithConstraints {
        val whiteWidth = maxOf((maxWidth - 8.dp) / whiteKeys.size, 44.dp)
        val blackWidth = whiteWidth * 0.65f
        val keyboardWidth = whiteWidth * whiteKeys.size
        Box(
            Modifier.horizontalScroll(rememberScrollState()).background(Ink, RoundedCornerShape(11.dp))
                .padding(4.dp)
        ) {
            Box(Modifier.width(keyboardWidth).height(164.dp)) {
                Row {
                    whiteKeys.forEach { midi ->
                        PianoKey(midi, name(midi), whiteWidth, 164.dp, false, highlighted(midi), isRoot(midi), onToggle)
                    }
                }
                blackKeys.forEach { midi ->
                    val index = whiteKeys.count { it < midi }
                    Box(Modifier.offset(x = whiteWidth * index - blackWidth / 2)) {
                        PianoKey(midi, name(midi), blackWidth, 101.dp, true, highlighted(midi), isRoot(midi), onToggle)
                    }
                }
            }
        }
    }
}

@Composable
private fun PianoKey(
    midi: Int, name: String, width: Dp, height: Dp, black: Boolean,
    active: Boolean, root: Boolean, toggle: ((Int) -> Unit)?,
) {
    val background = when {
        root -> Green
        active && black -> Color(0xFF357B5C)
        active -> Color(0xFFCEE8D9)
        black -> Color(0xFF303932)
        else -> CardPaper
    }
    val foreground = if (root || black) Color.White else Ink
    val shape = RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp)
    val input = if (toggle == null) Modifier else Modifier.toggleable(active, role = Role.Checkbox) { toggle(midi) }
    Box(
        Modifier.size(width, height).padding(horizontal = 0.5.dp)
            .background(background, shape).border(1.dp, if (black) Ink else Line, shape)
            .semantics { contentDescription = "$name ${octave(midi)}" + if (root) ", root" else if (active && toggle == null) ", in scale" else "" }
            .then(input),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(Modifier.padding(bottom = if (black) 9.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (root) Text("●", color = foreground, fontSize = 9.sp)
            Text(name, color = foreground, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                fontSize = if (black) 10.sp else 13.sp, maxLines = 1, softWrap = false)
            if (!black && pitchClass(midi) == 0) Text("C${octave(midi)}", color = foreground.copy(alpha = 0.72f), fontSize = 9.sp)
        }
    }
}
