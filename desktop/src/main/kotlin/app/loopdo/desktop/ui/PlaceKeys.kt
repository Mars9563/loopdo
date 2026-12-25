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
import androidx.compose.ui.input.key.utf16CodePoint
import app.loopdo.look.Typing

/** The rail's letters. */
fun placeForKey(c: Char): Place? = Place.entries.firstOrNull { it.key == c }

/**
 * The one-letter keys (`t h g l j`, `d z f b m`, `s ,`, `n`, `w`; on Tasks `r` and Backspace). Handled on the way BACK from what has the
 * keyboard (onKeyEvent, not onPreviewKeyEvent), so a text field that is typing keeps its letters.
 */
fun Modifier.placeKeys(blocked: Boolean, onChar: (Char) -> Unit): Modifier = onKeyEvent { e -> letter(e, blocked, onChar) }

/** Esc closes what is open from anywhere (also when no field has the keyboard). */
fun Modifier.sheetEsc(open: Boolean, close: () -> Unit): Modifier = onKeyEvent { e -> (open && e.isEsc).also { if (it) close() } }

/** The app's outer box: focusable, so the letters arrive when no field has the keyboard. */
fun Modifier.rootKeys(focus: FocusRequester, blocked: Boolean, onChar: (Char) -> Unit): Modifier = focusRequester(focus).focusable().placeKeys(blocked, onChar)

/**
 * The window's last word on a key nothing else took. After a click on something that then went away, nothing has the
 * keyboard and the app's box never hears a key; the window still does.
 */
object WindowKeys {
    @Volatile var handler: ((KeyEvent) -> Boolean)? = null
    fun handle(e: KeyEvent): Boolean = handler?.invoke(e) ?: false
}

val KeyEvent.isEsc: Boolean get() = key == Key.Escape && type == KeyEventType.KeyDown

fun letter(e: KeyEvent, blocked: Boolean, onChar: (Char) -> Unit): Boolean {
    if (blocked || Typing.active || e.type != KeyEventType.KeyDown) return false
    if ((e.nativeKeyEvent as? java.awt.event.KeyEvent)?.let { it.isControlDown || it.isAltDown || it.isMetaDown } == true) return false
    val c = e.utf16CodePoint.toChar()
    if (c !in "thgljdzfbms,nwr\b") return false
    onChar(c); return true
}
