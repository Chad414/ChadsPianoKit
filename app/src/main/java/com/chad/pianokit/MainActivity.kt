package com.chad.pianokit

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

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
    private val tracking get() = (application as PracticeApplication).tracking
    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = Colors, typography = PianoTypography) {
                PianoKit(tracking.midi, tracking.practice, tracking.play)
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    snapshotFlow { tracking.midi.deviceNames.isNotEmpty() }.collect { connected ->
                        if (connected && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            val prefs = getSharedPreferences("tracking_notification", Context.MODE_PRIVATE)
                            if (!prefs.getBoolean("asked", false)) {
                                prefs.edit().putBoolean("asked", true).apply()
                                requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        tracking.activityStarted()
    }

    override fun onStop() {
        tracking.activityStopped()
        super.onStop()
    }
}

private enum class Tab(val label: String, val icon: Int) {
    Home("Home", R.drawable.ic_tab_home),
    Scales("Scales / Keys", R.drawable.ic_tab_scales),
    Chords("Chords", R.drawable.ic_tab_chords),
    SightReading("Sight-Reading", R.drawable.ic_tab_sight_reading),
    Reference("Cheat Sheet", R.drawable.ic_tab_reference),
    Tuner("Tuner", R.drawable.ic_tab_tuner),
    Settings("Settings", R.drawable.ic_tab_settings),
    Play("Play", R.drawable.ic_tab_play),
}

private val MainTabs = listOf(Tab.Home, Tab.Play, Tab.Scales, Tab.Chords, Tab.SightReading, Tab.Reference, Tab.Tuner)

@Composable
private fun PianoKit(midi: PianoMidi, practice: PracticeStore, play: PlaySession) {
    var active by rememberSaveable { mutableIntStateOf(Tab.Home.ordinal) }
    val holder = rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize().background(Paper).windowInsetsPadding(WindowInsets.safeDrawing)) {
        val rail = maxWidth >= 690.dp
        val compactRail = maxHeight < 575.dp
        Row(Modifier.fillMaxSize()) {
            if (rail) {
                NavigationRail(
                    modifier = Modifier.width(108.dp),
                    containerColor = CardPaper,
                    contentColor = Ink,
                ) {
                    Box(
                        Modifier.padding(
                            top = if (compactRail) 8.dp else 16.dp,
                            bottom = if (compactRail) 6.dp else 14.dp,
                        ).size(42.dp)
                            .clip(RoundedCornerShape(12.dp)).background(Blue),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            modifier = Modifier.requiredSize(42.dp * (108f / 72f)),
                        )
                    }
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (compactRail) 0.dp else 4.dp),
                    ) {
                        MainTabs.forEach { tab ->
                            RailTab(tab, active == tab.ordinal, compactRail) { active = tab.ordinal }
                        }
                    }
                    RailTab(Tab.Settings, active == Tab.Settings.ordinal, compactRail) { active = Tab.Settings.ordinal }
                }
            }
            Column(Modifier.weight(1f).fillMaxSize()) {
                val homeTab = active == Tab.Home.ordinal
                if (homeTab) {
                    Row(
                        Modifier.fillMaxWidth().background(CardPaper).padding(horizontal = 24.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Chad's Piano Kit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (rail) {
                            Text("PIANO PRACTICE COMPANION", color = Muted, fontSize = 11.sp, letterSpacing = 1.7.sp)
                        } else {
                            IconButton(onClick = { active = Tab.Settings.ordinal }) {
                                TabIcon(Tab.Settings, contentDescription = Tab.Settings.label)
                            }
                        }
                    }
                    HorizontalDivider(color = Line)
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    holder.SaveableStateProvider(active) {
                        when (Tab.entries[active]) {
                            Tab.Home -> HomeScreen(midi, practice)
                            Tab.Scales -> ScalesScreen(practice.scale, practice::selectScale)
                            Tab.Chords -> ChordsScreen(midi)
                            Tab.SightReading -> SightReadingScreen(midi)
                            Tab.Reference -> CheatSheet()
                            Tab.Tuner -> TunerScreen(midi.options.spelling)
                            Tab.Settings -> SettingsScreen(practice, midi, play)
                            Tab.Play -> PlayScreen(midi, play) { active = Tab.Settings.ordinal }
                        }
                    }
                }
                if (!rail) {
                    NavigationBar(containerColor = CardPaper) {
                        MainTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = active == tab.ordinal, onClick = { active = tab.ordinal },
                                icon = { TabIcon(tab) }, label = { Text(tab.label, fontSize = 10.sp) },
                            )
                        }
                        if (!homeTab) {
                            NavigationBarItem(
                                selected = active == Tab.Settings.ordinal, onClick = { active = Tab.Settings.ordinal },
                                icon = { TabIcon(Tab.Settings, contentDescription = Tab.Settings.label) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RailTab(tab: Tab, selected: Boolean, compact: Boolean, select: () -> Unit) {
    NavigationRailItem(
        modifier = if (compact) Modifier.heightIn(max = 56.dp) else Modifier,
        selected = selected,
        onClick = select,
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

@Composable
private fun TabIcon(tab: Tab, contentDescription: String? = null) {
    Icon(
        painter = painterResource(tab.icon),
        contentDescription = contentDescription,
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
internal fun Panel(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 16.dp,
    containerColor: Color = CardPaper,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier, shape = RoundedCornerShape(16.dp), color = containerColor,
        border = androidx.compose.foundation.BorderStroke(1.dp, Line),
    ) {
        Column(
            Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}
