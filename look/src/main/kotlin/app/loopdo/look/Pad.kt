package app.loopdo.look

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A habit's pad. Tap = one step (or the tick), hold = its sheet. Done, it stays pressed in with its words lit.
 * [part] is 0..1 of today's target, shown in [pieces].
 */
@Composable
fun Pad(
    title: String, meta: String, done: Boolean, part: Float, pieces: Int, focus: Boolean, holdLabel: String, onHold: () -> Unit,
    modifier: Modifier = Modifier, minHeight: Dp = 88.dp, onTap: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val press = pressed(source)
    val on by animateFloatAsState(if (done) 1f else 0f, label = "pad")
    val words by animateColorAsState(if (done) Look.lit else Look.ink, label = "pad words")
    Column(
        modifier.sinks(press, .965f).cap(15.dp, lerp(Look.cap0, Color(0xFF121315), on), lerp(Look.cap1, Color(0xFF18191C), on), Look.top.copy(alpha = Look.top.alpha * (1 - on * .5f)), lift = 1f - .8f * on, tall = true)
            .drawBehind {
                // The light under the finger.
                val p = press.value.coerceIn(0f, 1f)
                if (p > 0f) {
                    val r = CornerRadius(15.dp.toPx())
                    drawRoundRect(Brush.radialGradient(listOf(Look.blue.copy(alpha = .26f * p), Look.blue.copy(alpha = .04f * p)), Offset(size.width / 2, size.height * .6f), size.width * .8f), cornerRadius = r)
                    drawRoundRect(Look.blue.copy(alpha = .5f * p), cornerRadius = r, style = Stroke(1.dp.toPx()))
                }
            }
            .focusRing(keyFocus(source), 15.dp)
            .rightClick(onHold)
            .combinedClickable(source, indication = null, role = Role.Checkbox, onLongClickLabel = holdLabel, onLongClick = onHold, onClick = onTap)
            .semantics { stateDescription = if (done) "Done" else "Not done" }
            .heightIn(min = minHeight).padding(14.dp, 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (focus) { FocusLamp(); Spacer(Modifier.padding(start = 8.dp)) }
            Txt(title, style = type.pad.copy(shadow = if (on > .5f) glow(on) else stamped()), color = words, maxLines = 3)
        }
        Txt(meta, Modifier.padding(top = 1.dp, bottom = 9.dp), type.meta, maxLines = 2)
        Spacer(Modifier.weight(1f))
        Segments(part, pieces, color = if (done) Look.green else Look.blue)
    }
}

/** The small blue lamp that marks this week's focus. */
@Composable
fun FocusLamp(modifier: Modifier = Modifier) = Spacer(modifier.size(7.dp).drawBehind { lampAt(Look.blue, Offset.Zero, size, size.width / 2, 1f) })

/** Pads two by two; both pads of a pair are as tall as the taller one. */
@Composable
fun <T> PadGrid(items: List<T>, modifier: Modifier = Modifier, columns: Int = 2, pad: @Composable (T, Modifier) -> Unit) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(13.dp)) {
    items.chunked(columns).forEach { pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
            pair.forEach { pad(it, Modifier.weight(1f).fillMaxHeight()) }
            repeat(columns - pair.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
