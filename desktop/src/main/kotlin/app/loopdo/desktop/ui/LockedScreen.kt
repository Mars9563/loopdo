package app.loopdo.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import app.loopdo.desktop.lock.PinLock
import app.loopdo.desktop.lock.Unlock
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.SheetHost
import app.loopdo.look.Txt
import app.loopdo.look.type
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The pin lock (owner 2026-11-19): shown instead of the app when the window is opened more than an hour
 * after the last unlock. The 4th digit opens it (no enter); a wrong pin clears; 5 wrong tries wait 30 s.
 */
@Composable
fun LockedScreen(lock: PinLock, onForgot: suspend () -> Boolean) {
    var digits by remember { mutableStateOf("") }
    var line by remember { mutableStateOf<String?>(null) }
    var waitUntil by remember { mutableStateOf<Instant?>(null) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    // "forgot?": the pin goes only once the sign-out really happened (offline it fails; removing it then would open
    // the app without the password).
    val forgot: () -> Unit = {
        scope.launch {
            if (onForgot()) lock.clear() else line = "Signing out needs the internet. Try again when you're online."
        }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // The wait counts down on screen, then the field works again.
    LaunchedEffect(waitUntil) {
        val until = waitUntil ?: return@LaunchedEffect
        while (Instant.now() < until) {
            line = "Too many tries. Wait ${Duration.between(Instant.now(), until).seconds + 1} s"
            delay(500)
        }
        line = null; waitUntil = null
    }
    val typed = { d: String ->
        if (waitUntil == null) digits = d
        if (digits.length == 4) {
            when (val r = lock.tryUnlock(digits)) {
                Unlock.Ok -> line = null
                is Unlock.Wrong -> line = "Wrong pin, ${r.left} ${if (r.left == 1) "try" else "tries"} left"
                is Unlock.Wait -> waitUntil = r.until
            }
            digits = ""
        }
    }
    Middle(560.dp) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
            Txt("loopdo_", style = type.mark)
            Note("Locked after an hour away. Type your 4 digits.")
            PinWells(digits, focus) { typed(it) }
            line?.let { Note(it, color = Look.hot) }
            Key("Forgot it? Sign in again", kind = Kind.TEXT, onClick = forgot)
            Note("Reminders, the tray and quick add keep working.")
        }
    }
}

/**
 * The lock covers the app instead of replacing it (D8 review I2): the app stays composed underneath — an open
 * editor keeps its text, nothing is rebuilt or leaked — but it is invisible, gets no clicks and no keys while locked.
 */
@Composable
fun LockLayer(locked: Boolean, lockScreen: @Composable () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().onPreviewKeyEvent { locked }.then(if (locked) Modifier.alpha(0f) else Modifier)) { SheetHost { content() } }
        if (locked) Box(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            },
        ) { lockScreen() }
    }
}
