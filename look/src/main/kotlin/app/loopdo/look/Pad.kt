package app.loopdo.look

import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A habit's pad: a slider for yes or no, a knob and "20/35" for a count. Tap = one step (or the tick), hold = its page.
 * Done, it glows from below in its colour. [aside] puts the slider at the lower right (the laptop's flat pads).
 */
@Composable
fun Pad(
    title: String, meta: String, hue: Hue, count: Int, target: Int, yesNo: Boolean, focus: Boolean, holdLabel: String, onHold: () -> Unit,
    modifier: Modifier = Modifier, minHeight: Dp = 109.dp, aside: Boolean = false, onTap: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val press = pressed(source)
    val done = count >= target
    val on by animateFloatAsState(if (done) 1f else 0f, label = "pad")
    Box(
        modifier.sinks(press, .965f)
            .cap(19.dp, Look.cap0.mix(Color(0xFF292B35), on), Look.cap1.mix(Color(0xFF1A1B23), on), lift = 1f - .6f * on, tall = true)
            .padLight(hue, { on }, { press.value.coerceIn(0f, 1f) })
            .focusRing(keyFocus(source), 19.dp)
            .rightClick(onHold)
            .combinedClickable(source, indication = null, role = Role.Checkbox, onLongClickLabel = holdLabel, onLongClick = onHold, onClick = onTap)
            .semantics { stateDescription = if (done) "Done" else if (yesNo) "Not done" else "$count of $target" }
            .heightIn(min = minHeight),
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight().padding(15.dp, 12.dp, 13.dp, 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (focus) { FocusLamp(hue); Spacer(Modifier.size(8.dp)) }
                Txt(title, style = type.pad.copy(shadow = if (done) null else stamped()), color = if (done) Color.White else Look.ink, maxLines = 2)
            }
            Txt(meta, Modifier.padding(top = 1.dp).then(if (yesNo) Modifier else Modifier.besideKnob()), type.meta, maxLines = 2)
            Spacer(Modifier.weight(1f).heightIn(min = 8.dp))
            if (yesNo) { if (!aside) Slide(done, hue) } else Txt(
                buildAnnotatedString {
                    append(count.toString())
                    withStyle(SpanStyle(Look.dim, type.small.fontSize, type.body.fontWeight, shadow = androidx.compose.ui.graphics.Shadow.None)) { append("/$target") }
                },
                style = type.h2.copy(fontSize = type.date.fontSize, lineHeight = type.date.fontSize, letterSpacing = type.mark.letterSpacing, shadow = glow(.7f, hue.from)), color = if (done) Color.White else hue.from.pale(.35f), maxLines = 1,
            )
        }
        if (!yesNo) Knob(count / target.coerceAtLeast(1).toFloat(), hue, Modifier.align(Alignment.BottomEnd).offset((-7).dp, (-5).dp).roomForCount())
        if (yesNo && aside) Slide(done, hue, Modifier.align(Alignment.BottomEnd).offset((-14).dp, (-9).dp))
    }
}

/** In a very narrow pad (the laptop's smallest window) the knob gives way to the "20/35" beside it. */
private fun Modifier.roomForCount() = layout { knob, room ->
    val k = knob.measure(room); val fits = ((room.maxWidth - 88.dp.toPx()) / k.width).coerceIn(.6f, 1f)
    layout(k.width, k.height) { k.placeWithLayer(0, 0) { scaleX = fits; scaleY = fits; transformOrigin = TransformOrigin(1f, 1f) } }
}

/** The words under a count's name stay clear of the knob, as far as the pad has the room. */
private fun Modifier.besideKnob() = layout { words, room ->
    val gap = (room.maxWidth - 90.dp.roundToPx()).coerceIn(0, 40.dp.roundToPx())
    val w = words.measure(room.copy(minWidth = 0, maxWidth = room.maxWidth - gap)); layout(w.width, w.height) { w.place(0, 0) }
}

/** The light in a pad: from below once it is done, under the finger while it is pressed. */
internal fun Modifier.padLight(hue: Hue, done: () -> Float, press: () -> Float): Modifier = drawWithCache {
    val r = 19.dp.toPx(); val d = 1.dp.toPx(); val w = size.width; val h = size.height; val shape = box(size, r); val inner = box(size, r, false, -.75f * d)
    val below = Brush.radialGradient(0f to hue.from.copy(alpha = .4f), .72f to Color.Transparent, center = Offset(w / 2, h * 1.18f), radius = maxOf(w * .85f, h))
    val line = Brush.verticalGradient((1f - minOf(1f, 1.5f * r / h)) to Color.Transparent, 1f to hue.from.copy(alpha = .85f))
    val touch = Brush.radialGradient(0f to hue.from.copy(alpha = .3f), 1f to Color.Transparent, center = Offset(w / 2, h * .6f), radius = w * .8f)
    onDrawBehind {
        val a = done(); val p = press()
        if (a > 0f) { drawPath(shape, below, a); drawPath(inner, line, a, Stroke(1.5f * d)) }
        if (p > 0f) { drawPath(shape, touch, p); drawPath(inner, hue.from.copy(alpha = .6f * p), style = Stroke(d)) }
    }
}

/** The small lamp that marks this week's focus. */
@Composable
fun FocusLamp(hue: Hue = accent, modifier: Modifier = Modifier) = Dot(hue, modifier, size = 7.dp)

/** Pads two by two; both pads of a pair are as tall as the taller one. */
@Composable
fun <T> PadGrid(items: List<T>, modifier: Modifier = Modifier, columns: Int = 2, pad: @Composable (T, Modifier) -> Unit) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(11.dp)) {
    items.chunked(columns).forEach { pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(11.dp)) {
            pair.forEach { pad(it, Modifier.weight(1f).fillMaxHeight()) }
            repeat(columns - pair.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
