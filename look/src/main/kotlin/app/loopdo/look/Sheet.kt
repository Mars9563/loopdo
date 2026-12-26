package app.loopdo.look

import androidx.compose.ui.input.key.type as kind
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key as code
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key as KeyCode
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private class Layer(val id: String, val content: @Composable () -> Unit)

private val LocalLayers = staticCompositionLocalOf<MutableList<Layer>> { error("SheetHost is missing") }

/**
 * The app plus everything that lies on top of it. A [Sheet] opened deep inside a screen is drawn here, above the
 * navigation too, and stays part of the same window (so the keyboard pushes it up like any other content).
 * [insets] keeps sheets clear of the keyboard and the system bars.
 */
@Composable
fun SheetHost(insets: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val layers = remember { mutableStateListOf<Layer>() }
    CompositionLocalProvider(LocalLayers provides layers, LocalSheetInsets provides insets) {
        Box(Modifier.fillMaxSize()) {
            content()
            layers.forEachIndexed { i, l -> key(l.id) { CompositionLocalProvider(LocalOnTop provides (i == layers.lastIndex)) { l.content() } } }
        }
    }
}

/** Whether any sheet lies over the app. */
@Composable
fun sheetsOpen(): Boolean = LocalLayers.current.isNotEmpty()

/** Whether this sheet is the topmost one. */
private val LocalOnTop = staticCompositionLocalOf { true }

private val LocalSheetInsets = staticCompositionLocalOf<Modifier> { Modifier }

/** Draws [content] over the whole app while this is in the composition. */
@Composable
fun OnTop(name: String, content: @Composable () -> Unit) {
    val layers = LocalLayers.current
    val now by rememberUpdatedState(content)
    val light by rememberUpdatedState(LocalAccent.current) // a sheet shines like the page that opened it
    DisposableEffect(layers) {
        // A steady id, so what a sheet remembers survives a rotation.
        val l = Layer(name + layers.count { it.id.startsWith(name) }) { CompositionLocalProvider(LocalAccent provides light) { now() } }
        layers += l
        onDispose { layers -= l }
    }
}

/** Where a sheet lies: the phone's bottom, the laptop's middle or its right side. */
enum class Spot { BOTTOM, MIDDLE, SIDE }

/** A plate over the screen. Tapping beside it or going back calls [onClose]; what was typed is the caller's to keep. */
@Composable
fun Sheet(name: String, onClose: () -> Unit, spot: Spot = if (LocalDesk.current) Spot.MIDDLE else Spot.BOTTOM, width: Dp = 464.dp, content: @Composable ColumnScope.() -> Unit) = OnTop(name) {
    val insets = LocalSheetInsets.current
    LocalBack.current(onClose)
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(220)) }
    val close by rememberUpdatedState(onClose)
    // The laptop: the topmost sheet has the keyboard (before a field in it asks for it), so Esc closes that one.
    val focus = remember { FocusRequester() }
    val top = LocalDesk.current && LocalOnTop.current
    LaunchedEffect(top) { if (top) runCatching { focus.requestFocus() } }
    val keys = if (!LocalDesk.current) Modifier else Modifier.onKeyEvent { e -> (e.code == KeyCode.Escape && e.kind == KeyEventType.KeyDown).also { if (it) close() } }.focusRequester(focus).focusable()
    Box(
        keys.fillMaxSize().graphicsLayer { alpha = (rise.value * 1.6f).coerceAtMost(1f) }.background(Color(0x9E000000))
            // By finger or mouse only: a clickable also takes Space or Enter from a field inside as a tap on it (owner, 2026-11-19).
            .pointerInput(Unit) { detectTapGestures { close() } }.then(insets).padding(11.dp),
        contentAlignment = when (spot) { Spot.BOTTOM -> Alignment.BottomCenter; Spot.MIDDLE -> Alignment.Center; Spot.SIDE -> Alignment.CenterEnd },
    ) {
        Column(
            Modifier.widthIn(max = width).fillMaxWidth().then(if (spot == Spot.SIDE) Modifier.fillMaxSize() else Modifier)
                .graphicsLayer { translationY = 26.dp.toPx() * (1 - rise.value) }
                .plate(22.dp).pointerInput(Unit) { detectTapGestures { } }
                .semantics { paneTitle = name },
        ) {
            val foot = remember { mutableStateOf<(@Composable () -> Unit)?>(null) }; val at = rememberScrollState()
            CompositionLocalProvider(LocalFoot provides foot) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(at).padding(18.dp, 19.dp, 18.dp, if (foot.value == null) 18.dp else 4.dp), content = content)
                foot.value?.let { Column(Modifier.groove(at.canScrollForward).padding(18.dp, 0.dp, 18.dp, 18.dp)) { it() } /* the edge: there is more above it */ }
            }
        }
    }
}

private val LocalFoot = staticCompositionLocalOf<MutableState<(@Composable () -> Unit)?>> { error("Foot is only for a Sheet") }

/** A sheet's keys that stay in sight while the rest scrolls, so the keyboard never hides the one that saves. */
@Composable
fun Foot(content: @Composable () -> Unit) {
    val foot = LocalFoot.current
    val now by rememberUpdatedState(content)
    DisposableEffect(foot) { foot.value = { now() }; onDispose { foot.value = null } }
}

/** A sheet's title, with a quiet word at the right. */
@Composable
fun SheetTitle(text: String, right: String? = null, hot: Boolean = false) = Row(
    Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) {
    Txt(text, Modifier.weight(1f).semantics { heading() }, type.h2, maxLines = 4)
    right?.let { Txt(it, style = type.meta, color = if (hot) Look.hot else Look.dim) }
}

/** "Delete this?": what happens, Cancel, and the one key that does it. */
@Composable
fun Confirm(title: String, body: String, act: String, onAct: () -> Unit, onClose: () -> Unit) = Sheet(title, onClose) {
    SheetTitle(title)
    Txt(body, style = type.small, color = Look.dim)
    Actions { Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key(act, kind = Kind.HOT, onClick = onAct) }
}

/** The strip that says what just happened. */
@Composable
fun Tell(text: String, modifier: Modifier = Modifier, bad: Boolean = false, action: String? = null, onAction: () -> Unit = {}) = Row(
    modifier.fillMaxWidth().cap(12.dp, Color(0xFF0B0C0E), Color(0xFF060708), tall = true).padding(start = 17.dp, end = 8.dp)
        .semantics { contentDescription = text },
    Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    Txt(text, Modifier.weight(1f).padding(vertical = 14.dp), type.small, if (bad) Look.hot else Look.green)
    action?.let { Key(it, kind = Kind.TEXT, onClick = onAction) }
}
