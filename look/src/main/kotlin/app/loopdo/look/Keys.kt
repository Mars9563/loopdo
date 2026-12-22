package app.loopdo.look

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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * [count] is a quiet number after the words.
 */
@Composable
fun Key(
    label: String, modifier: Modifier = Modifier, kind: Kind = Kind.CAP, on: Boolean? = null, enabled: Boolean = true,
    icon: ImageVector? = null, after: ImageVector? = null, count: String? = null, say: String? = null, onClick: () -> Unit,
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
        modifier.keyGround(kind, lit, press, 11.dp).focusRing(keyFocus(source), 11.dp)
            .combinedClickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (on != null) selected = on; if (say != null) contentDescription = say }
            .heightIn(min = 44.dp).widthIn(min = 44.dp)
            .then(if (enabled) Modifier else Modifier.alpha(.4f))
            .padding(horizontal = if (kind == Kind.TEXT || kind == Kind.HOT_TEXT) 8.dp else 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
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
    kind == Kind.PALE -> graphicsLayer { translationY = 2.dp.toPx() * press.value }.paleCap(radius) { press.value }
    lit -> sinks(press).sunk(radius, Color(0xFF0B0C0E), Color(0xFF131417)).drawBehind {
        // The lamp strip under a lit key.
        val w = size.width - 2 * radius.toPx()
        drawRoundRect(Look.blue.copy(alpha = .8f), Offset(radius.toPx(), size.height - 2.dp.toPx()), Size(w, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
    }
    else -> sinks(press).cap(radius)
}

/** A round key with only an icon; [label] is what it says to a screen reader. [flat] = no cap. */
@Composable
fun RoundKey(icon: ImageVector, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, flat: Boolean = false, color: Color = if (flat) Look.dim else Look.ink, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val press = pressed(source)
    Box(
        modifier.size(44.dp).sinks(press).then(if (flat) Modifier else Modifier.cap(22.dp)).focusRing(keyFocus(source), 22.dp)
            .combinedClickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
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
        modifier.size(56.dp, 52.dp).keyGround(Kind.PALE, false, press, 14.dp)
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
            Modifier.weight(1f).keyGround(Kind.CAP, on, pressed(source), 11.dp)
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
    Row(
        modifier.fillMaxWidth().sunk(12.dp, Color(0xFF050506)).padding(3.dp).drawBehind {
            val w = size.width / options.size; val r = 9.dp.toPx(); val px = 1.dp.toPx()
            val o = Offset(x * w, 0f); val s = Size(w, size.height)
            drawRoundRect(Color.Black, Offset(o.x - px, -px), Size(w + 2 * px, size.height + 3 * px), CornerRadius(r + px))
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF34363C), Color(0xFF1F2024))), o, s, CornerRadius(r))
            drawRoundRect(Brush.verticalGradient(0f to Color(0x29FFFFFF), 1f to Color.Transparent, endY = r), Offset(o.x + px / 2, px / 2), Size(w - px, size.height - px), CornerRadius(r), style = Stroke(px))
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

/** An on/off switch: the knob slides over a green light. */
@Composable
fun Switch(on: Boolean, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val x by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = .65f, stiffness = 700f), label = "switch")
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.size(56.dp, 44.dp).focusRing(keyFocus(source), 14.dp).then(if (enabled) Modifier else Modifier.alpha(.4f))
            .combinedClickable(source, indication = null, enabled = enabled, role = Role.Switch) { onChange(!on) }
            .semantics { contentDescription = label; role = Role.Switch; stateDescription = if (on) "On" else "Off" }
            .drawBehind {
                val px = 1.dp.toPx(); val r = CornerRadius(13 * px); val slot = Size(size.width, 26 * px); val at = Offset(0f, 9 * px); val t = x.coerceIn(0f, 1f)
                drawRoundRect(Look.edge, Offset(0f, 10 * px), slot, r, style = Stroke(px))
                drawRoundRect(lerp(Color(0xFF050506), Color(0xFF143524), t), at, slot, r)
                val knob = Offset(3 * px + (size.width - 30 * px) * x, 12 * px); val ks = Size(24 * px, 20 * px)
                drawRoundRect(Color.Black.copy(alpha = .7f), knob.copy(y = knob.y + 2 * px), ks, CornerRadius(10 * px))
                drawRoundRect(Brush.verticalGradient(listOf(lerp(Color(0xFF555861), Color(0xFFD4D7DF), t), lerp(Color(0xFF2F3137), Color(0xFFAEB1BB), t)), knob.y, knob.y + ks.height), knob, ks, CornerRadius(10 * px))
                drawRoundRect(Brush.verticalGradient(0f to Color(0x55FFFFFF), 1f to Color.Transparent, startY = knob.y, endY = knob.y + 10 * px), knob, ks, CornerRadius(10 * px), style = Stroke(px))
            },
    )
}
