package app.loopdo.look

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Goes a little too far and comes back, like a heavy switch. */
val OVERSHOOT = CubicBezierEasing(.3f, 1.4f, .5f, 1f)

/**
 * The slider switch (the owner's reference pictures 3 and 4): a bevelled slot, a plate of colour inside it, and a
 * satin cap that sits over both. Only the picture: what holds it takes the tap.
 */
@Composable
fun Slide(on: Boolean, hue: Hue, modifier: Modifier = Modifier) {
    val x by animateFloatAsState(if (on) 1f else 0f, tween(300, easing = OVERSHOOT), label = "slide")
    Spacer(modifier.size(78.dp, 26.dp).drawBehind { scale(density, Offset.Zero) { slide(x, hue.from) } })
}

/** Drawn in dp: the scale is set by the caller. */
private fun DrawScope.slide(x: Float, c: Color) {
    val t = x.coerceIn(0f, 1f); val black = Color.Black
    fun DrawScope.part(w: Float, h: Float, r: Float, at: Offset, grow: Float = 0f) = androidx.compose.ui.unit.Density(1f).box(Size(w, h), r, true, grow, at)
    // The slot and its floor.
    drawPath(part(78f, 24f, 12f, Offset(0f, 1f), .5f), black)
    drawPath(part(78f, 24f, 12f, Offset(0f, 1f)), Brush.verticalGradient(0f to Color(0xFF08090C), .45f to Color(0xFF16171C), 1f to Color(0xFF4A4C54), startY = 1f, endY = 25f))
    val floor = part(73f, 19f, 9.5f, Offset(2.5f, 3.5f))
    drawPath(floor, Brush.verticalGradient(listOf(Color(0xFF030305), Color(0xFF0C0D11)), 3.5f, 22.5f))
    clipPath(floor) {
        val at = Offset(7.5f + 15f * x, 1f); val plate = part(46f, 24f, 13f, at)
        fun across(vararg s: Pair<Float, Color>) = Brush.horizontalGradient(*s, startX = at.x, endX = at.x + 46f)
        drawPath(part(46f, 24f, 13f, at, 1.5f), Color(0x99000000))
        drawPath(plate, across(.7f to Color(0xFF1A1B20), 1f to Color(0xFF3A3C44)))
        if (t > 0f) {
            drawPath(plate, across(0f to c.mix(black, .12f), .087f to c, .217f to c.pale(.28f)), t)
            drawPath(plate, Brush.verticalGradient(0f to Color(0x33000000), .28f to Color.Transparent, .8f to Color.Transparent, 1f to Color(0x2E000000), startY = 1f, endY = 25f), t)
        }
        drawPath(floor, Brush.verticalGradient(listOf(Color(0xE6000000), Color.Transparent), 3.5f, 8.5f))
    }
    // The cap.
    val at = Offset(32f * x, 0f); val s = Size(46f, 26f); val cap = part(46f, 26f, 13f, at)
    androidx.compose.ui.unit.Density(1f).run {
        for (k in 0..4) drawPath(box(s, 13f, true, 4f - 2f * k * .8f, Offset(at.x - 2f, 4f)), black.copy(alpha = .3f))
    }
    drawPath(part(46f, 26f, 13f, at, .5f), black)
    fun g(a: Long, b: Long) = Color(a).mix(Color(b), t)
    drawPath(cap, fade(195f, s, 0f to g(0xFF8D8F96, 0xFFB9BBC1), .45f to g(0xFF606269, 0xFF8A8C93), 1f to g(0xFF3C3E45, 0xFF5F6169), at = at))
    if (t > 0f) oval(cap, at.x + 12f, 14.3f, 14f, 16f, 0f to c.copy(alpha = .34f * t), 1f to Color.Transparent)()
    oval(cap, at.x + 40.5f, 0f, 18f, 12f, 0f to Color.White.copy(alpha = .55f + .15f * t), 1f to Color.Transparent)()
    drawPath(part(46f, 26f, 13f, at, -.5f), Brush.verticalGradient(0f to Color(0x9EFFFFFF), .5f to Color(0x1AFFFFFF), 1f to Color(0x38FFFFFF), startY = 0f, endY = 26f), style = Stroke(1f))
    // The dip for a thumb.
    val dip = Offset(at.x + 32.5f, 13f)
    drawCircle(Brush.linearGradient(0f to Color(0x6B000000), .6f to Color(0x1F000000), 1f to Color.Transparent, start = Offset(dip.x + 3f, dip.y - 8.5f), end = Offset(dip.x - 3f, dip.y + 8.5f)), 8.5f, dip)
    drawCircle(Brush.radialGradient(0f to Color(0x6BFFFFFF), .58f to Color.Transparent, center = Offset(dip.x - 2.7f, dip.y + 6.5f), radius = 14f), 8.5f, dip)
}

/** A knob for a count: 11 dots over 270° light up with [part] (0..1), and a lit pointer turns with it. */
@Composable
fun Knob(part: Float, hue: Hue, modifier: Modifier = Modifier, size: Dp = 66.dp) {
    val p by animateFloatAsState(part.coerceIn(0f, 1f), tween(480, easing = CubicBezierEasing(.3f, 1.3f, .5f, 1f)), label = "knob")
    Spacer(modifier.size(size).drawBehind {
        scale(this.size.width / 60f, Offset.Zero) {
            for (i in 0..10) {
                val a = (-135 + i * 27) * PI.toFloat() / 180; val at = Offset(30 + sin(a) * 27.5f, 30 - cos(a) * 27.5f); val on = part > 0f && i / 10f <= p + .001f
                if (on) drawCircle(Brush.radialGradient(listOf(hue.from.copy(alpha = .55f), Color.Transparent), at, 4f), 4f, at)
                drawCircle(if (on) hue.from else Color(0xFF3D404C), 1.5f, at)
            }
            for (k in 0..3) drawCircle(Color(0x33000000), 23f - k * 1.2f, Offset(30f, 33.5f))
            drawCircle(Color(0xFF050508), 20.5f, Offset(30f, 30f))
            drawCircle(Brush.verticalGradient(0f to Color(0xFF777B8A), .4f to Color(0xFF363944), 1f to Color(0xFF16171C), startY = 10.5f, endY = 49.5f), 19.5f, Offset(30f, 30f))
            drawCircle(Brush.verticalGradient(listOf(Color(0xFF454854), Color(0xFF2A2C35)), 14f, 46f), 16f, Offset(30f, 30f))
            rotate(-135 + p * 270, Offset(30f, 30f)) {
                drawLine(hue.from.copy(alpha = .3f), Offset(30f, 17.5f), Offset(30f, 24.5f), 7f, StrokeCap.Round)
                drawLine(hue.from, Offset(30f, 17.5f), Offset(30f, 24.5f), 3.4f, StrokeCap.Round)
            }
        }
    })
}

/** The power key: its symbol glows in the thing's colour while it is on. */
@Composable
fun PowerKey(on: Boolean, name: String, hue: Hue, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.size(44.dp).sinks(pressed(source)).roundMetal(if (on) hue.from else null).focusRing(keyFocus(source), 22.dp)
            .combinedClickable(source, indication = null, role = Role.Switch, onClick = onClick)
            .semantics { contentDescription = name; role = Role.Switch; stateDescription = if (on) "On" else "Off" }
            .drawBehind { if (on) drawCircle(Brush.radialGradient(listOf(hue.from.copy(alpha = .35f), Color.Transparent), center, 15.dp.toPx()), 15.dp.toPx()) },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.power, if (on) hue.from else Color(0xFF6D7180), size = 19.dp) }
}

/** The nine colours as small lamps. */
@Composable
fun HueKeys(chosen: Hue, onChoose: (Hue) -> Unit) = FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
    Hue.PICK.forEach { h -> LampKey(h.from, h.to, h.key.sentence(), h == chosen) { onChoose(h) } }
}

/** One round lamp to choose a colour with. */
@Composable
fun LampKey(from: Color, to: Color, label: String, chosen: Boolean, onChoose: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Spacer(
        Modifier.size(44.dp).sinks(pressed(source)).focusRing(keyFocus(source), 22.dp)
            .combinedClickable(source, indication = null, role = Role.RadioButton, onClick = onChoose).semantics { contentDescription = label; selected = chosen }
            .drawWithCache {
                val d = 1.dp.toPx(); val c = size.center(); val r = size.width / 2
                val ground = Brush.radialGradient(0f to Color(0xFF3B3E49), .97f to Color(0xFF202229), 1f to Color(0xFF0C0D11), center = c.copy(y = size.height * .62f), radius = r * .98f)
                val lamp = Brush.radialGradient(0f to Color.White, .09f to Color.White, .45f to from, .73f to from, .91f to to, 1f to Color.Transparent, center = c, radius = 11 * d)
                onDrawBehind {
                    if (chosen) { drawCircle(Brush.radialGradient(.7f to from.copy(alpha = .6f), 1f to Color.Transparent, center = c, radius = r + 14 * d), r + 14 * d, c) }
                    for (k in 0..3) drawCircle(Color(0x40000000), r + (3 - k) * d, c.copy(y = c.y + 3 * d))
                    drawCircle(Color.Black, r + d, c); drawCircle(Color(0xFF0C0D11), r, c); drawCircle(ground, r, c); drawCircle(lamp, 11 * d, c)
                    if (chosen) drawCircle(from, r + d, c, style = Stroke(2 * d))
                }
            },
    )
}

private fun Size.center() = Offset(width / 2, height / 2)

/** The small round lamp before a name; [square] for a task. [dim] < 1 = not lit up (alpha() would cut its glow off in a square). */
@Composable
fun Dot(hue: Hue, modifier: Modifier = Modifier, square: Boolean = false, size: Dp = 9.dp, dim: Float = 1f) = Spacer(modifier.size(size).drawBehind {
    val r = this.size.width / 2
    drawCircle(Brush.radialGradient(listOf(hue.from.copy(alpha = .5f), Color.Transparent), center, r * 2.6f), r * 2.6f, alpha = dim)
    drawPath(box(this.size, if (square) r * .66f else r), hue.from, dim)
})
