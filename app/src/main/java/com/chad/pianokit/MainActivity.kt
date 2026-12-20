package com.chad.pianokit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val Ink = Color(0xFF222B35)
internal val Muted = Color(0xFF526170)
internal val Blue = Color(0xFF55ADEA)
internal val LightBlue = Color(0xFFD6ECFB)
internal val BlueInk = Color(0xFF276B9B)
internal val Paper = Color(0xFFF7F5EF)
internal val CardPaper = Color(0xFFFFFDF8)
internal val Line = Color(0xFFDDDCD1)

private val Colors = lightColorScheme(
    primary = Blue, onPrimary = Ink,
    primaryContainer = LightBlue, onPrimaryContainer = Ink,
    secondaryContainer = Color(0xFFC6E7FC), onSecondaryContainer = Ink,
    surface = CardPaper, onSurface = Ink, onSurfaceVariant = Muted,
    background = Paper, onBackground = Ink, outline = Color(0xFF748495), outlineVariant = Line,
)
private val PianoTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Normal, fontSize = 39.sp, lineHeight = 44.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 29.sp),
)

class MainActivity : ComponentActivity() {
    private lateinit var practice: PracticeStore
    private lateinit var midi: PianoMidi

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        practice = PracticeStore(applicationContext)
        midi = PianoMidi(applicationContext, practice::record)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = Colors, typography = PianoTypography) {
                PianoKit(midi, practice)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        practice.refresh()
        midi.start()
    }

    override fun onStop() {
        midi.close()
        practice.endSession()
        super.onStop()
    }
}

private enum class Tab(val label: String, val icon: Int) {
    Home("Home", R.drawable.ic_tab_home),
    Scales("Scales / Keys", R.drawable.ic_tab_scales),
    Chords("Chords", R.drawable.ic_tab_chords),
    Reference("Cheat Sheet", R.drawable.ic_tab_reference),
    Tuner("Tuner", R.drawable.ic_tab_tuner),
}

@Composable
private fun PianoKit(midi: PianoMidi, practice: PracticeStore) {
    var active by rememberSaveable { mutableIntStateOf(Tab.Home.ordinal) }
    val holder = rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize().background(Paper).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val rail = maxWidth >= 690.dp
        Row(Modifier.fillMaxSize()) {
            if (rail) {
                NavigationRail(
                    modifier = Modifier.width(108.dp),
                    containerColor = CardPaper,
                    contentColor = Ink,
                ) {
                    Box(
                        Modifier.padding(top = 16.dp, bottom = 14.dp).size(42.dp)
                            .clip(RoundedCornerShape(12.dp)).background(Blue),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            modifier = Modifier.requiredSize(42.dp * (108f / 72f)),
                        )
                    }
                    Tab.entries.forEachIndexed { i, tab ->
                        NavigationRailItem(
                            selected = active == i, onClick = { active = i },
                            icon = { TabIcon(tab) },
                            label = {
                                Text(
                                    tab.label,
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center,
                                )
                            },
                        )
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().background(CardPaper).padding(horizontal = 24.dp, vertical = 13.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Chad's Piano Kit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (rail) Text("PIANO PRACTICE COMPANION", color = Muted, fontSize = 11.sp, letterSpacing = 1.7.sp)
                }
                HorizontalDivider(color = Line)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    holder.SaveableStateProvider(active) {
                        when (Tab.entries[active]) {
                            Tab.Home -> HomeScreen(
                                midi = midi,
                                practice = practice,
                                openScales = { active = Tab.Scales.ordinal },
                                openChords = { active = Tab.Chords.ordinal },
                                openTuner = { active = Tab.Tuner.ordinal },
                                openReference = { active = Tab.Reference.ordinal },
                            )
                            Tab.Scales -> ScalesScreen(practice.scale, practice::selectScale)
                            Tab.Chords -> ChordsScreen(midi)
                            Tab.Reference -> CheatSheet()
                            Tab.Tuner -> TunerScreen()
                        }
                    }
                }
                if (!rail) {
                    NavigationBar(containerColor = CardPaper) {
                        Tab.entries.forEachIndexed { i, tab ->
                            NavigationBarItem(
                                selected = active == i, onClick = { active = i },
                                icon = { TabIcon(tab) }, label = { Text(tab.label, fontSize = 10.sp) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: Tab) {
    Icon(
        painter = painterResource(tab.icon),
        contentDescription = null,
        modifier = Modifier.size(24.dp),
    )
}

@Composable
internal fun Page(section: String, title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(section, color = BlueInk, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.6.sp)
            Text(title, style = MaterialTheme.typography.headlineLarge, color = Ink)
            Text(subtitle, color = Muted, style = MaterialTheme.typography.bodyLarge)
        }
        content()
    }
}

@Composable
internal fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier, shape = RoundedCornerShape(16.dp), color = CardPaper,
        border = androidx.compose.foundation.BorderStroke(1.dp, Line),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}
