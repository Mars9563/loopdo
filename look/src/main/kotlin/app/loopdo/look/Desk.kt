package app.loopdo.look

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import java.util.concurrent.atomic.AtomicInteger

// What a mouse and a real keyboard add. On the phone none of it does anything.

/** True on the laptop: sheets open in the middle, dates and times can be typed, Enter saves and Esc closes. */
val LocalDesk = staticCompositionLocalOf { false }

/** Whether a text field has the keyboard: the laptop's one-letter keys stay off then (a typed "t" is a "t"). */
object Typing {
    private val count = AtomicInteger()
    val active: Boolean get() = count.get() > 0
    fun focus(on: Boolean) { if (on) count.incrementAndGet() else count.updateAndGet { maxOf(0, it - 1) } }
}

/** Put on every text field: tells [Typing] while it has the keyboard. */
fun Modifier.typingField(): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (focused) Typing.focus(false) } }
    onFocusChanged { if (it.isFocused != focused) { focused = it.isFocused; Typing.focus(it.isFocused) } }
}

/**
 * Like rememberUpdatedState, for something to run. Kotlin calls two references to a form's own function (`::go`) equal even
 * when they hold different values, and rememberUpdatedState keeps the old one of two equals: Enter then ran the form as it
 * was when it opened, still empty (review of 2026-12). Here only the very same object counts as the same.
 */
@Composable
internal fun <T> rememberNewest(act: T): State<T> = remember { mutableStateOf(act, referentialEqualityPolicy()) }.apply { value = act }

/** On the laptop Enter runs [onEnter] (Shift + Enter makes a new line) and Tab goes to the next field. */
internal fun Modifier.deskField(onEnter: (() -> Unit)?): Modifier = composed {
    if (!LocalDesk.current) return@composed Modifier
    val focus = LocalFocusManager.current
    val enter by rememberNewest(onEnter)
    onPreviewKeyEvent { e ->
        when (e.key) {
            Key.Enter, Key.NumPadEnter -> enter?.takeIf { !e.isShiftPressed }?.let { if (e.type == KeyEventType.KeyDown) it(); true } ?: false
            Key.Tab -> { if (e.type == KeyEventType.KeyDown) focus.moveFocus(if (e.isShiftPressed) FocusDirection.Previous else FocusDirection.Next); true }
            else -> false
        }
    }
}

/** A right click does what holding does. */
fun Modifier.rightClick(act: (() -> Unit)?): Modifier = composed {
    if (act == null || !LocalDesk.current) return@composed Modifier
    val now by rememberUpdatedState(act)
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) { e.changes.forEach { it.consume() }; now() }
            }
        }
    }
}

/** A narrow column (the laptop's small window): rows put their details under the name, so the name keeps its room. */
val LocalNarrow = staticCompositionLocalOf { false }
