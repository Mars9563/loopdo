package app.loopdo.android.onboarding

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.loopdo.android.settings.ZonePage
import app.loopdo.android.ui.Bare
import app.loopdo.android.ui.Gap
import app.loopdo.android.ui.Mark
import app.loopdo.client.onboarding.Onboarding
import app.loopdo.look.Actions
import app.loopdo.look.Field
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Line
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Segments
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.sentence
import app.loopdo.look.type
import app.loopdo.screens.HourKeys
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/** Time zone, day end and name. Once, and it can't be skipped. */
@Composable
fun OnboardingScreen(onboarding: Onboarding, settingsAlreadySaved: Boolean) {
    var zone by rememberSaveable { mutableStateOf(ZoneId.systemDefault().id) }
    var hour by rememberSaveable { mutableIntStateOf(4) }
    var name by rememberSaveable { mutableStateOf("") }
    var picking by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(Instant.now()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = Instant.now() } }
    if (picking) return Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) { ZonePage({ zone = it; picking = false }) { picking = false } }
    fun start() {
        if (busy) return
        busy = true; error = null
        scope.launch {
            onboarding.submit(ZoneId.of(zone), LocalTime.of(hour, 0), name, settingsAlreadySaved).onFailure { error = it.message }
            busy = false // on success the synced settings row moves the app on
        }
    }
    Bare {
        Txt("Set up your day", Modifier.padding(bottom = 22.dp).semantics { heading() }, type.title)
        if (settingsAlreadySaved) Note("Your time zone and day end are saved. One last thing:", Modifier.padding(bottom = 18.dp))
        else {
            Field("Time zone") { Line(zone.replace('_', ' '), first = true, note = if (zone == ZoneId.systemDefault().id) "Found on this phone" else null) { Key("Change", say = "Change the time zone") { picking = true } } }
            Field("My day ends at") {
                HourKeys(hour) { hour = it }
                Note(Onboarding.example(now, ZoneId.of(zone), LocalTime.of(hour, 0)), Modifier.padding(top = 10.dp))
            }
        }
        Field("Name") { Well(name, { name = it.take(60) }, "Your name", keyboard = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done), onDone = ::start) }
        error?.let { Note(it.sentence(), Modifier.padding(bottom = 4.dp), Look.hot) }
        Actions { Key(if (busy) "One moment" else "Start", Modifier.weight(1f), Kind.PALE, enabled = !busy, onClick = ::start) }
        Note("You can change these later in Settings.", Modifier.padding(top = 16.dp))
    }
}

/** Shown until the first sync finishes (nothing can be ticked before). */
@Composable
fun FirstSyncScreen(rows: Long) = Bare(center = true) {
    val run by rememberInfiniteTransition(label = "restoring").animateFloat(0f, 1f, infiniteRepeatable(tween(4_000, easing = LinearEasing)), label = "restoring")
    Mark()
    Txt("Restoring your data", Modifier.padding(top = 8.dp, bottom = 16.dp))
    Segments(run, 20, Modifier.fillMaxWidth(), height = 8.dp)
    Gap(16.dp)
    Note("${String.format(Locale.ENGLISH, "%,d", rows)} rows so far. Nothing can be ticked until this finishes, so nothing can clash with your history. It continues when you're back online.")
}
