package com.chad.pianokit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val MusicFont = FontFamily(Font(R.font.noto_music))

@Composable
internal fun CheatSheet() {
    Page("03 / READ THE PAGE", "Sheet music cheat sheet", "A quick reference for the symbols and markings you’ll see at the piano.") {
        BoxWithConstraints {
            if (maxWidth >= 720.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        StaffCard()
                        RhythmCard()
                        PerformanceCard()
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SignatureCard()
                        TimingCard()
                        MarkingsCard()
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    StaffCard()
                    RhythmCard()
                    TimingCard()
                    SignatureCard()
                    PerformanceCard()
                    MarkingsCard()
                }
            }
        }
    }
}

@Composable
private fun StaffCard() {
    Panel(Modifier.fillMaxWidth()) {
        Text("The grand staff", style = MaterialTheme.typography.titleLarge)
        Text("Treble is the upper staff; bass is the lower. Middle C sits on a short ledger line between them.", color = Muted)
        GrandStaff()
        ReferenceEntry("Treble lines", "E G B D F · Every Good Boy Does Fine")
        ReferenceEntry("Treble spaces", "F A C E · spells FACE")
        ReferenceEntry("Bass lines", "G B D F A · Good Boys Do Fine Always")
        ReferenceEntry("Bass spaces", "A C E G · All Cows Eat Grass")
        Text("Read lines and spaces from bottom to top.", color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun GrandStaff() {
    Box(Modifier.fillMaxWidth().height(144.dp).semantics { contentDescription = "Grand staff with treble clef above bass clef and middle C on its ledger line" }) {
        Canvas(Modifier.matchParentSize()) {
            val left = 18.dp.toPx()
            val gap = 8.dp.toPx()
            val top = 32.dp.toPx()
            val bottom = 80.dp.toPx()
            for (staff in listOf(top, bottom)) {
                for (line in 0..4) {
                    val y = staff + line * gap
                    drawLine(Muted, Offset(left, y), Offset(size.width - left, y), 1.dp.toPx())
                }
            }
            drawLine(Ink, Offset(left, top), Offset(left, bottom + gap * 4), 1.5.dp.toPx())
            val middle = Offset(size.width * 0.57f, (top + 4 * gap + bottom) / 2)
            val brace = Path().apply {
                val x = 10.dp.toPx()
                moveTo(x + gap / 2, top)
                cubicTo(x - gap, top + gap, x + gap, middle.y - gap, x - gap / 2, middle.y)
                cubicTo(x + gap, middle.y + gap, x - gap, bottom + 3 * gap, x + gap / 2, bottom + 4 * gap)
            }
            drawPath(brace, Ink, style = Stroke(1.3.dp.toPx()))
            drawLine(Green, middle.copy(x = middle.x - gap * 1.6f), middle.copy(x = middle.x + gap * 1.6f), 1.2.dp.toPx())
            drawOval(Green, topLeft = Offset(middle.x - gap * 0.73f, middle.y - gap / 2), size = Size(gap * 1.46f, gap))
            drawLine(Green, Offset(middle.x + gap * 0.65f, middle.y), Offset(middle.x + gap * 0.65f, middle.y - 3 * gap), 1.2.dp.toPx())
        }
        Text("𝄞", Modifier.offset(23.dp, 15.dp), fontFamily = MusicFont, fontSize = 36.sp, lineHeight = 46.sp)
        Text("𝄢", Modifier.offset(23.dp, 56.dp), fontFamily = MusicFont, fontSize = 39.sp, lineHeight = 55.sp)
        Text("Middle C", Modifier.align(Alignment.CenterEnd).padding(end = 20.dp), color = Green, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun RhythmCard() {
    val rhythms = listOf(
        Rhythm("Whole", "𝅝", "𝄻", "4"), Rhythm("Half", "𝅗𝅥", "𝄼", "2"),
        Rhythm("Quarter", "𝅘𝅥", "𝄽", "1"), Rhythm("Eighth", "𝅘𝅥𝅮", "𝄾", "½"),
        Rhythm("Sixteenth", "𝅘𝅥𝅯", "𝄿", "¼"),
    )
    Panel(Modifier.fillMaxWidth()) {
        Text("Notes & rests", style = MaterialTheme.typography.titleLarge)
        Text("A note sounds; a rest is silent for the same duration. These counts assume a quarter-note beat.", color = Muted)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            rhythms.forEach { rhythm ->
                Column(Modifier.width(66.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(rhythm.label, style = MaterialTheme.typography.labelMedium)
                    MusicSymbol(rhythm.note, "${rhythm.label} note")
                    MusicSymbol(rhythm.rest, "${rhythm.label} rest")
                    Text(rhythm.beats, color = Green, fontWeight = FontWeight.Bold)
                }
            }
        }
        ReferenceEntry("Dot · tie", "A dot adds half the value. A tie joins identical pitches and adds their durations.")
    }
}

private data class Rhythm(val label: String, val note: String, val rest: String, val beats: String)

@Composable
private fun SignatureCard() {
    Panel(Modifier.fillMaxWidth()) {
        Text("Circle of fifths", style = MaterialTheme.typography.titleLarge)
        Text("Each step clockwise adds a sharp; counterclockwise adds a flat. Outer ring: major. Inner ring: relative minor.", color = Muted)
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val diameter = minOf(maxWidth, 295.dp)
            val radius = diameter / 2
            Box(Modifier.width(diameter).height(diameter)) {
                Canvas(Modifier.matchParentSize()) {
                    drawCircle(Line, radius = size.width * 0.365f, style = Stroke(1.dp.toPx()))
                    drawCircle(Line, radius = size.width * 0.23f, style = Stroke(1.dp.toPx()))
                }
                for (position in 0..11) {
                    val angle = position * PI / 6
                    val fifths = if (position <= 6) position else position - 12
                    val key = signature(fifths)
                    for (outer in listOf(true, false)) {
                        val factor = if (outer) 0.89f else 0.59f
                        val name = if (outer) key.majorName else key.minorName + "m"
                        val label = if (position == 6) {
                            name + "/" + if (outer) "G♭" else "E♭m"
                        } else name
                        Box(
                            Modifier.align(Alignment.Center).offset(
                                x = radius * (sin(angle).toFloat() * factor),
                                y = radius * (-cos(angle).toFloat() * factor),
                            ),
                        ) { Text(label, color = if (outer) Ink else Green, fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                    }
                }
                Text("FIFTHS", Modifier.align(Alignment.Center), color = Muted, fontSize = 10.sp, letterSpacing = 1.3.sp)
            }
        }
        ReferenceEntry("Sharp order", "F♯ C♯ G♯ D♯ A♯ E♯ B♯")
        ReferenceEntry("Flat order", "B♭ E♭ A♭ D♭ G♭ C♭ F♭")
        ReferenceEntry("Also used", "C♯ major / A♯ minor (7♯) and C♭ major / A♭ minor (7♭) are enharmonic alternatives.")
    }
}

@Composable
private fun TimingCard() {
    Panel(Modifier.fillMaxWidth()) {
        Text("Time signatures & accidentals", style = MaterialTheme.typography.titleLarge)
        Text("The top number counts written beat units in a bar. The bottom number gives the unit: 4 is a quarter note, 8 is an eighth.", color = Muted)
        ReferenceEntry("4/4 · common time", "Four quarter-note beats")
        ReferenceEntry("3/4 · waltz time", "Three quarter-note beats")
        ReferenceEntry("6/8 · compound duple", "Six eighth notes grouped into two dotted-quarter beats")
        HorizontalDivider(color = Line)
        ReferenceEntry("♯ Sharp / ♭ Flat / ♮ Natural", "Raise / lower by a semitone, or cancel a sharp or flat.")
        Text("An accidental normally lasts through the bar for the same note and octave. A key signature applies across octaves until it changes.", color = Muted)
    }
}

@Composable
private fun PerformanceCard() {
    Panel(Modifier.fillMaxWidth()) {
        Text("Dynamics & tempo", style = MaterialTheme.typography.titleLarge)
        ReferenceEntry("pp · p · mp · mf · f · ff", "Very soft → soft → moderately soft → moderately loud → loud → very loud")
        ReferenceEntry("Crescendo < / diminuendo >", "Gradually get louder / softer")
        HorizontalDivider(color = Line)
        ReferenceEntry("Largo / Adagio", "Broad and slow / slow")
        ReferenceEntry("Andante / Moderato", "Walking pace / moderate")
        ReferenceEntry("Allegro / Presto", "Fast and lively / very fast")
        ReferenceEntry("rit. / accel. / a tempo", "Slow down / speed up / return to the original tempo")
    }
}

@Composable
private fun MarkingsCard() {
    Panel(Modifier.fillMaxWidth()) {
        Text("Articulation & repeats", style = MaterialTheme.typography.titleLarge)
        SymbolEntry("𝅘𝅥𝅼", "Staccato", "Play short and detached.")
        SymbolEntry("𝅘𝅥𝅻", "Accent", "Emphasize the note.")
        SymbolEntry("𝅘𝅥𝅽", "Tenuto", "Hold for its full value.")
        SymbolEntry("𝄐", "Fermata", "Hold longer than written.")
        ReferenceEntry("Slur", "A curved line over different notes means play smoothly.")
        SymbolEntry("𝄆 𝄇", "Repeat signs", "Repeat between the dots, or from the start if there is no opening sign.")
        ReferenceEntry("1. / 2. endings", "Take the first ending before repeating, then skip to the second ending on the next pass.")
    }
}

@Composable
private fun ReferenceEntry(name: String, description: String) {
    Column {
        Text(name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
        Text(description, color = Muted, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun MusicSymbol(symbol: String, label: String) {
    Text(
        symbol, Modifier.semantics { contentDescription = label },
        fontFamily = MusicFont, color = Green, fontSize = 25.sp, lineHeight = 31.sp,
    )
}

@Composable
private fun SymbolEntry(symbol: String, label: String, description: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(55.dp), contentAlignment = Alignment.Center) { MusicSymbol(symbol, label) }
        ReferenceEntry(label, description)
    }
}
