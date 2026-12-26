package app.loopdo.desktop.ui

import androidx.compose.foundation.focusable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type

// No letter does anything by itself (owner, 2026-12-26): only Esc, and Ctrl with + - 0 for the zoom ([Zoom]).

/** Esc closes what is open from anywhere (also when no field has the keyboard). */
fun Modifier.sheetEsc(open: Boolean, close: () -> Unit): Modifier = onKeyEvent { e -> (open && e.isEsc).also { if (it) close() } }

/** The app's outer box: it can hold the keyboard, so Esc arrives when no field has it. */
fun Modifier.root(focus: FocusRequester): Modifier = focusRequester(focus).focusable()

/**
 * The window's last word on a key nothing else took. After a click on something that then went away, nothing has the
 * keyboard and the app's box never hears a key; the window still does.
 */
object WindowKeys {
    @Volatile var handler: ((KeyEvent) -> Boolean)? = null
    fun handle(e: KeyEvent): Boolean = handler?.invoke(e) ?: false
}

val KeyEvent.isEsc: Boolean get() = key == Key.Escape && type == KeyEventType.KeyDown
