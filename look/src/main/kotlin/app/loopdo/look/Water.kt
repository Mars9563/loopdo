package app.loopdo.look

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.loopdo.client.journal.shown
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private class Tank { var shown by mutableFloatStateOf(0f); var swing by mutableFloatStateOf(0f); var pour by mutableFloatStateOf(0f); var ms by mutableFloatStateOf(0f) }

/**
 * The glass: [ml] of [target] stands in it. A new drink pours in and the water swings until it is calm again; the
 * first time it is seen it is simply full to where it is. [marks] = the lines on its side in ml, with their words.
 */
@Composable
fun Tumbler(ml: Float, target: Float, words: String, modifier: Modifier = Modifier, marks: List<Pair<Float, String?>> = emptyList()) {
    val t = remember { Tank().also { it.shown = ml } }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(ml) {
        if (first[0]) { first[0] = false; t.shown = ml; return@LaunchedEffect }
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) { t.shown = ml; t.swing = 0f; t.pour = 0f; return@LaunchedEffect } // "remove animations"
        if (ml > t.shown) { t.swing = 1f; t.pour = 1f } else t.swing = .6f
        var last = withFrameNanos { it }
        while (t.shown != ml || t.swing > 0f || t.pour > 0f) withFrameNanos { now ->
            val f = ((now - last) / 16_666_667f).coerceIn(0f, 4f); last = now; t.ms = now / 1e6f % 1_000_000f
            t.shown += (ml - t.shown) * (1f - .955f.pow(f)); if (abs(ml - t.shown) < 2f) t.shown = ml
            t.swing *= .975f.pow(f); if (t.swing < .02f) t.swing = 0f
            t.pour = maxOf(0f, t.pour - .018f * f)
        }
    }
    val measure = rememberTextMeasurer(); val style = type.tiny.copy(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xD9D6DCEB))
    val big = marks.isNotEmpty()
    Spacer(modifier.semantics { contentDescription = words }.drawBehind {
        val d = density; val g = GlassShape(size.width / d, size.height / d, big)
        scale(d, Offset.Zero) { glass(g, (t.shown / target).coerceIn(0f, 1.06f), t.swing, t.pour, t.ms) }
        if (big) marks.forEach { (at, w) ->
            val y = g.y(at / target); val x = g.x(y, 1f)
            scale(d, Offset.Zero) { drawLine(Color(0xFFEBF2FF).copy(alpha = if (w != null) .8f else .4f), Offset(x - g.wall - 1, y), Offset(x - g.wall - if (w != null) 14 else 8, y), 1f) }
            w?.let { tag(measure, style, Tag(it, x + 7, y + 4, 0f), d) }
        }
    })
}

/** Where the glass stands in its box, in dp: a little narrower at the foot. */
private class GlassShape(w: Float, h: Float, big: Boolean) {
    val high = h - 10; val wide = minOf(w * if (big) .8f else .72f, high * .8f); val cx = if (big) wide / 2 + 5 else w / 2
    val top = 5f; val bottom = top + high - 4; val foot = if (big) 13f else 6f; val wall = if (big) 5f else 3f; val brim = top + high * .1f; val base = bottom - foot
    val swing = if (big) 9f else 4f; val line = if (big) 2f else 1.3f; val lip = if (big) 4f else 2f; val stream = if (big) 9f else 4f
    fun x(y: Float, side: Float) = cx + side * (wide * .74f + wide * .26f * (bottom - y) / (bottom - top)) / 2
    fun y(part: Float) = base - (base - brim) * part
}

private fun DrawScope.glass(g: GlassShape, level: Float, swing: Float, pour: Float, ms: Float) = g.run {
    val sy = y(level); val a = minOf(this.swing, swing * this.swing)
    fun wave(x: Float) = sy + a * sin((x - cx) / wide * 5 + ms / 130) * cos(ms / 210)
    fun ring(y: Float, rx: Float, ry: Float, c: Color, s: Stroke? = null) = drawOval(c, Offset(cx - rx, y - ry), Size(rx * 2, ry * 2), style = s ?: Fill)
    ring(bottom + 3, wide * .52f, 4f, Color(0x1A96B9FF))
    if (level > .005f) {
        val l = x(sy, -1f) + wall; val r = x(sy, 1f) - wall; val bl = x(base, -1f) + wall; val br = x(base, 1f) - wall
        val water = Path().apply {
            moveTo(l, wave(l)); for (i in 0..24) { val x = l + (r - l) * i / 24; lineTo(x, wave(x)) }
            lineTo(br, base - 3); quadraticTo(br, base, br - 4, base); lineTo(bl + 4, base); quadraticTo(bl, base, bl, base - 3); close()
        }
        drawPath(water, Brush.verticalGradient(0f to Color(0xFF8FBCFF), .12f to Color(0xFF5F97EE), 1f to Color(0xFF234A8C), startY = sy, endY = base))
        ring(sy, (r - l) / 2, if (wall > 4) 5f else 2.5f, Color(0xFFC4DCFF).copy(alpha = if (a > .8f) .2f else .5f))
    }
    if (pour > 0f) {
        val w = stream * minOf(1f, pour * 3)
        drawRect(Brush.verticalGradient(0f to Color(0x008FBCFF), .2f to Color(0xE6AACDFF), 1f to Color(0xE6C4DCFF), startY = 0f, endY = sy), Offset(cx - w / 2 + sin(ms / 60) * .7f, 0f), Size(w, sy + 2))
        ring(sy, w * 2.5f, if (wall > 4) 3f else 1.5f, Color(0x99DCEBFF), Stroke(1f))
    }
    val edge = Brush.horizontalGradient(0f to Color(0xBFE1EBFF), .5f to Color(0x40E1EBFF), 1f to Color(0x99E1EBFF), startX = cx - wide / 2, endX = cx + wide / 2)
    drawPath(Path().apply {
        moveTo(x(top, -1f), top); lineTo(x(bottom, -1f), bottom - 5); quadraticTo(x(bottom, -1f), bottom, x(bottom, -1f) + 6, bottom)
        lineTo(x(bottom, 1f) - 6, bottom); quadraticTo(x(bottom, 1f), bottom, x(bottom, 1f), bottom - 5); lineTo(x(top, 1f), top)
    }, edge, style = Stroke(line))
    drawOval(edge, Offset(cx - wide / 2, top - lip), Size(wide, lip * 2), style = Stroke(1f))
    fun quad(c: Color, vararg p: Float) = drawPath(Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]); close() }, c)
    quad(Color(0x1AD2E1FF), x(bottom, -1f) + 3, bottom - 2, x(base, -1f) + 2, base, x(base, 1f) - 2, base, x(bottom, 1f) - 3, bottom - 2)
    quad(Color(0x33FFFFFF), x(brim, -1f) + wide * .1f, brim, x(brim, -1f) + wide * .16f, brim, x(base, -1f) + wide * .14f, base - 10, x(base, -1f) + wide * .1f, base - 10)
}

/** One of the cups: its picture, its name, how much it holds. */
@Composable
fun CupKey(icon: ImageVector, name: String, amount: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.sinks(pressed(source)).metal(18.dp, pill = false).focusRing(keyFocus(source), 18.dp).combinedClickable(source, indication = null, role = Role.Button, onClickLabel = "Pour", onClick = onClick)
            .semantics(mergeDescendants = true) {}.heightIn(min = 76.dp).padding(horizontal = 5.dp, vertical = 6.dp),
        Arrangement.spacedBy(1.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Icon(icon, Hue.BLUE.from, size = 24.dp)
        Steady { Txt(name, style = type.key.copy(shadow = stamped()), maxLines = 1, align = TextAlign.Center) }
        Steady { Txt(amount, style = type.tiny.copy(fontSize = 12.5.sp), maxLines = 1) }
    }
}

/** Twelve glass tubes, one a month, filled as high as that month was. [now] = the month that is open. */
@Composable
fun Vials(parts: List<Float>, names: List<String>, now: Int, words: String, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = words }, Arrangement.spacedBy(7.dp)) {
    parts.forEachIndexed { i, p ->
        val fill by animateFloatAsState(p.coerceIn(0f, 1f), tween(500), label = "vial")
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.fillMaxWidth().height(150.dp).drawBehind {
                val d = 1.dp.toPx(); val out = box(size, 5 * d, 5 * d, 12 * d, 12 * d)
                drawPath(out, Brush.horizontalGradient(0f to Color(0x38FFFFFF), .32f to Color(0x08FFFFFF), .7f to Color(0x08FFFFFF), 1f to Color(0x24FFFFFF)))
                if (fill > 0f) {
                    val h = maxOf(3 * d, (size.height - 4 * d) * fill); val s = Size(size.width - 4 * d, h); val at = Offset(2 * d, size.height - 2 * d - h); val r = minOf(10 * d, h / 2)
                    for (k in 3 downTo 1) drawPath(box(s, 2 * d, 2 * d, r, r, false, k * 2.2f * d, at), Color(0xFF4F93FF).copy(alpha = .08f))
                    val w = box(s, 2 * d, 2 * d, r, r, at = at)
                    drawPath(w, Brush.verticalGradient(0f to Color(0xFF6FB0FF), .45f to Color(0xFF4F7DFF), 1f to Color(0xFF6A45E0), startY = at.y, endY = at.y + h))
                    drawPath(w, Brush.horizontalGradient(0f to Color(0x66FFFFFF), .35f to Color.Transparent))
                }
                drawPath(box(size, 5 * d, 5 * d, 12 * d, 12 * d, grow = -d / 2), Color(0x57DCE8FF), style = Stroke(d))
            })
            Spacer(Modifier.height(6.dp))
            Steady { Txt(names[i], style = type.tiny.copy(fontWeight = if (i == now) FontWeight.Bold else FontWeight.Normal), color = if (i == now) Color.White else Look.dim) }
        }
    }
}
