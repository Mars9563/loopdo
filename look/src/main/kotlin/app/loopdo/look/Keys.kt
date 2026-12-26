package app.loopdo.look

import androidx.compose.foundation.interaction.collectIsPressedAsState
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.layout.layout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** CAP a normal key, PALE the one main action, HOT a key that takes something away, TEXT / HOT_TEXT words without a cap. */
enum class Kind { CAP, PALE, HOT, TEXT, HOT_TEXT }

/** Shows the keyboard's place, only while keys (not a finger or mouse) move around. */
@Composable
internal fun keyFocus(source: MutableInteractionSource): Boolean {
    val f by source.collectIsFocusedAsState()
    return f && LocalInputModeManager.current.inputMode == InputMode.Keyboard
}

/**
 * A key. [on] = null for an action; true or false for a choice, which stays pressed in and lit while it is the one.
 * [count] is a quiet number after the words; [lamp] = the lamp of what the key stands for, [square] for a task.
 */
@Composable
fun Key(
    label: String, modifier: Modifier = Modifier, kind: Kind = Kind.CAP, on: Boolean? = null, enabled: Boolean = true,
    icon: ImageVector? = null, after: ImageVector? = null, count: String? = null, say: String? = null, lamp: Hue? = null, square: Boolean = false, /** A friend's [Face], in place of a lamp. */ face: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val press = pressed(source)
    val lit = on == true
    val color = when {
        lit -> Look.lit
        kind == Kind.PALE -> Look.paleInk
        kind == Kind.HOT || kind == Kind.HOT_TEXT -> Look.hot
        kind == Kind.TEXT -> Look.dim
        else -> Look.ink
    }
    Box(
        modifier.then(if (kind == Kind.PALE) Modifier.padding(start = 6.dp) else Modifier).keyGround(kind, lit, press, KEY_ROUND).focusRing(keyFocus(source), KEY_ROUND, pill = true)
            .combinedClickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (on != null) selected = on; if (say != null) contentDescription = say }
            .heightIn(min = 44.dp).widthIn(min = 44.dp)
            .then(if (enabled) Modifier else Modifier.alpha(.4f))
            .padding(horizontal = if (kind == Kind.TEXT || kind == Kind.HOT_TEXT) 8.dp else 15.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            face?.invoke()
            lamp?.let { Dot(it, square = square, dim = if (lit) 1f else .75f) }
            icon?.let { Icon(it, color, size = 18.dp) }
            val shadow = if (kind == Kind.PALE && !lit) null else if (lit) glow() else stamped()
            if (label.isNotEmpty()) Txt(label, style = type.key.copy(shadow = shadow), color = color, align = TextAlign.Center)
            count?.let { Txt(it, style = type.meta, color = color.copy(alpha = .7f)) }
            after?.let { Icon(it, color, size = 16.dp) }
        }
    }
}

@Composable
private fun Modifier.keyGround(kind: Kind, lit: Boolean, press: androidx.compose.runtime.State<Float>, radius: Dp): Modifier = when {
    kind == Kind.TEXT || kind == Kind.HOT_TEXT -> sinks(press)
    kind == Kind.PALE -> graphicsLayer { translationX = 4.dp.toPx() * press.value }.paleCap(radius, accent.from) { press.value }
    lit -> sinks(press).litWell(accent.from, radius)
    else -> sinks(press).metal(radius)
}

private val KEY_ROUND = 22.dp

/** A round key with only an icon; [label] is what it says to a screen reader. [flat] = no cap. */
@Composable
fun RoundKey(icon: ImageVector, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, flat: Boolean = false, color: Color = if (flat) Look.dim else Look.ink, /** Held down, it goes on. */ goesOn: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val press = pressed(source)
    var held by remember { mutableStateOf(false) }; val go by rememberNewest(onClick); val down by source.collectIsPressedAsState()
    if (goesOn) LaunchedEffect(held, down) { if (held && down) while (true) { go(); delay(70) } else if (!down) held = false }
    Box(
        modifier.size(44.dp).sinks(press).then(if (flat) Modifier else Modifier.roundMetal()).focusRing(keyFocus(source), 22.dp)
            .combinedClickable(source, indication = null, enabled = enabled, role = Role.Button, onLongClick = if (goesOn) ({ held = true }) else null, onClick = onClick)
            .semantics { contentDescription = label }.then(if (enabled) Modifier else Modifier.alpha(.4f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, color, size = if (flat) 20.dp else 18.dp) }
}

/** The one big add key at the bottom right. */
@Composable
fun AddKey(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val press = pressed(source)
    Box(
        modifier.size(62.dp, 54.dp).keyGround(Kind.PALE, false, press, 28.dp)
            .combinedClickable(source, indication = null, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.plus, Look.paleInk, size = 24.dp) }
}

/** Keys side by side, wrapping onto the next line. */
@Composable
fun Keys(modifier: Modifier = Modifier, end: Boolean = false, content: @Composable () -> Unit) = FlowRow(
    modifier.fillMaxWidth(), horizontalArrangement = if (end) Arrangement.spacedBy(9.dp, Alignment.End) else Arrangement.spacedBy(9.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
) { content() }

/** Keys in one row that is pushed sideways, out to the edges of the phone's page ([edge] = the page's margin). */
@Composable
fun SideKeys(modifier: Modifier = Modifier, edge: Dp = 16.dp, content: @Composable () -> Unit) { val at = rememberScrollState(); Row(
    modifier.wheel(at).layout { row, room ->
        val out = edge.roundToPx(); val wide = room.maxWidth + 2 * out
        val p = row.measure(room.copy(minWidth = wide, maxWidth = wide)); layout(room.maxWidth, p.height) { p.place(-out, 0) }
    }.horizontalScroll(at).padding(start = edge, end = edge, top = 2.dp, bottom = 10.dp),
    Arrangement.spacedBy(9.dp),
) { content() } }

/** A mouse has no finger to push a row with: its wheel does it, until the row's end. */
private fun Modifier.wheel(at: androidx.compose.foundation.ScrollState) = pointerInput(at) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            if (e.type != androidx.compose.ui.input.pointer.PointerEventType.Scroll) continue
            val d = e.changes.first().scrollDelta
            if (d.x == 0f && d.y != 0f && at.dispatchRawDelta(d.y * 48.dp.toPx()) != 0f) e.changes.forEach { it.consume() }
        }
    }
}

/** The bottom row of a sheet or editor: what takes away on the left, what goes on at the right. */
@Composable
fun Actions(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically, content)

/** Seven day keys, Monday first. */
@Composable
fun DayKeys(days: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
    DayOfWeek.entries.forEach { d ->
        val on = d in days
        val source = remember { MutableInteractionSource() }
        Box(
            Modifier.weight(1f).keyGround(Kind.CAP, on, pressed(source), 18.dp)
                .combinedClickable(source, indication = null, role = Role.Checkbox) { onChange(if (on) days - d else days + d) }
                .semantics { contentDescription = d.getDisplayName(TextStyle.FULL, Locale.ENGLISH); selected = on }.heightIn(min = 44.dp),
            contentAlignment = Alignment.Center,
        ) { Txt(d.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), style = type.key.copy(shadow = if (on) glow() else stamped()), color = if (on) Look.lit else Look.ink) }
    }
}

/** A selector: one cap that slides along its slot. */
@Composable
fun <T> Selector(options: List<Pair<T, String>>, chosen: T, modifier: Modifier = Modifier, onChoose: (T) -> Unit) {
    val at = options.indexOfFirst { it.first == chosen }.coerceAtLeast(0)
    val x by animateFloatAsState(at.toFloat(), spring(dampingRatio = .72f, stiffness = 700f), label = "selector")
    val light = accent.from
    Row(
        modifier.fillMaxWidth().sunk(23.dp, Color(0xFF050508), Color(0xFF111219), pill = true).padding(3.dp).drawBehind {
            val w = size.width / options.size; val r = 20.dp.toPx(); val d = 1.dp.toPx(); val s = Size(w, size.height)
            translate(x * w) {
                val shape = box(s, r, true)
                soft(s, r, true, Offset(0f, 2 * d), 5 * d, Color.Black.copy(alpha = .9f))
                drawPath(shape, Brush.verticalGradient(listOf(Color(0xFF4B4E5A), Color(0xFF2A2C35)), 0f, s.height))
                drawPath(shape, fade(172f, s, 0f to Color(0x33FFFFFF), .45f to Color.Transparent))
                oval(shape, w / 2, s.height * 1.3f, w * .7f, s.height, 0f to light.copy(alpha = .55f), .75f to Color.Transparent)()
                drawPath(box(s, r, true, -d / 2), Brush.verticalGradient(0f to Color(0x59EBF0FF), 1f to Color.Transparent, endY = r), style = Stroke(d))
            }
        },
    ) {
        options.forEachIndexed { i, (v, label) ->
            val c by animateColorAsState(if (i == at) Look.lit else Look.dim, label = "selector words")
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { onChoose(v) }
                    .semantics { selected = i == at }.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) { Steady(1.15f) { Txt(label, style = type.key, color = c, align = TextAlign.Center, maxLines = 1) } }
        }
    }
}

/** An on/off switch in Settings: the slider, always in one blue. */
@Composable
fun Switch(on: Boolean, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.size(82.dp, 44.dp).focusRing(keyFocus(source), 20.dp, pill = true).then(if (enabled) Modifier else Modifier.alpha(.4f))
            .combinedClickable(source, indication = null, enabled = enabled, role = Role.Switch) { onChange(!on) }
            .semantics { contentDescription = label; role = Role.Switch; stateDescription = if (on) "On" else "Off" },
        contentAlignment = Alignment.Center,
    ) { Slide(on, Hue.SWITCH) }
}
