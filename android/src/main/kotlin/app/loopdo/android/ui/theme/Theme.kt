package app.loopdo.android.ui.theme

import app.loopdo.look.Hue
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.loopdo.android.R
import app.loopdo.look.Look
import app.loopdo.look.LookTheme
import app.loopdo.look.SheetHost
import app.loopdo.look.plate
import app.loopdo.screens.LocalTimeDial
import java.time.LocalTime

/** JetBrains Mono everywhere (the owner's choice). */
val Mono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
    Font(R.font.jetbrains_mono_extrabold, FontWeight.ExtraBold),
)

/** Shippori Mincho (OFL): book covers and spines only. */
val BookSerif = FontFamily(Font(R.font.shippori_mincho_bold, FontWeight.Bold))

// Material draws only the clock dial; everything else is the shared kit (look/).
private val scheme = darkColorScheme(
    primary = Hue.SWITCH.from, onPrimary = Look.paleInk, background = Look.plate0, surface = Look.plate0, onSurface = Look.ink,
    onBackground = Look.ink, onSurfaceVariant = Look.dim, error = Look.hot,
)

/** The phone's world: the dark plate under everything, and a place for sheets above it. Pop-ups over the home screen pass [ground] false. */
@Composable
fun LoopDoTheme(ground: Boolean = true, content: @Composable () -> Unit) = MaterialTheme(scheme, typography = mono()) {
    LookTheme(Mono, BookSerif, back = { BackHandler(onBack = it) }) {
        CompositionLocalProvider(LocalTimeDial provides { start, onChange -> ClockDial(start, onChange) }) {
            Box(if (ground) Modifier.fillMaxSize().plate(light = false) else Modifier.fillMaxSize()) {
                SheetHost(Modifier.systemBarsPadding().imePadding()) { content() }
            }
        }
    }
}

private fun mono() = Typography().run { copy(displayLarge = displayLarge.copy(fontFamily = Mono), displayMedium = displayMedium.copy(fontFamily = Mono), bodyLarge = bodyLarge.copy(fontFamily = Mono), titleMedium = titleMedium.copy(fontFamily = Mono)) }

/** Android's own clock dial, in the app's colours. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ClockDial(start: LocalTime, onChange: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(start.hour, start.minute, is24Hour = true)
    LaunchedEffect(state.hour, state.minute) { onChange(LocalTime.of(state.hour, state.minute)) }
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        TimePicker(state, colors = TimePickerDefaults.colors(
            clockDialColor = Look.pocket0, clockDialSelectedContentColor = Look.paleInk, clockDialUnselectedContentColor = Look.ink, selectorColor = Hue.SWITCH.from,
            timeSelectorSelectedContainerColor = Look.cap0, timeSelectorUnselectedContainerColor = Look.pocket0,
            timeSelectorSelectedContentColor = Look.lit, timeSelectorUnselectedContentColor = Look.dim,
        ))
    }
}
