package app.loopdo.look

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/** The dark glass the day is shown on. */
@Composable
fun Glass(modifier: Modifier = Modifier, radius: Dp = 14.dp, content: @Composable BoxScope.() -> Unit) = Box(
    modifier.drawWithCache {
        val r = CornerRadius(radius.toPx()); val px = 1.dp.toPx()
        val ground = Brush.verticalGradient(listOf(Color(0xFF050506), Color(0xFF0C0D0F)))
        val shade = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, endY = 9 * px)
        val below = Brush.verticalGradient(0f to Color.Transparent, .8f to Color.Transparent, 1f to Look.edge)
        val shine = Brush.linearGradient(0f to Color(0x0DFFFFFF), .42f to Color.Transparent, start = Offset.Zero, end = Offset(size.width * .25f, size.height))
        onDrawWithContent {
            drawRoundRect(below, Offset(-2 * px, 2.5f * px), Size(size.width + 4 * px, size.height), CornerRadius(r.x + 2 * px), style = Stroke(px))
            drawRoundRect(Color.Black, Offset(-2 * px, -2 * px), Size(size.width + 4 * px, size.height + 4 * px), CornerRadius(r.x + 2 * px))
            drawRoundRect(ground, cornerRadius = r); drawRoundRect(shade, cornerRadius = r)
            drawContent()
            drawRoundRect(shine, cornerRadius = r)
        }
    }, content = content,
)

/** One thing done today: when (0 = the day's start, 1 = its end) and how much it swells (0..1). */
data class Swell(val at: Float, val strength: Float)

private fun jitter(c: Int): Float = .55f + .45f * abs((sin(c * 12.9898) * 43758.5453) % 1.0).toFloat()

internal fun heightAt(t: Float, swells: List<Swell>): Float =
    swells.fold(0f) { a, s -> a + s.strength * exp(-((t - s.at) / .016f) * ((t - s.at) / .016f)) }.coerceAtMost(1f)

/**
 * The day as a line of dots from day end to day end. It swells where something was done, a bright column marks now,
 * and a new action rises (an undone one falls) with a small spring.
 */
@Composable
fun DayDots(swells: List<Swell>, now: Float, modifier: Modifier = Modifier, height: Dp = 60.dp, pitch: Dp = 6.dp, words: String = "Your day so far") {
    val p = remember { Animatable(1f) }
    var from by remember { mutableStateOf(swells) }
    var to by remember { mutableStateOf(swells) }
    LaunchedEffect(swells) {
        if (swells == to) return@LaunchedEffect
        from = to; p.snapTo(0f); to = swells
        p.animateTo(1f, spring(dampingRatio = .45f, stiffness = 180f))
    }
    Box(modifier.fillMaxWidth().height(height).semantics { contentDescription = words }.drawWithCache {
        val pit = pitch.toPx(); val cols = (size.width / pit).toInt().coerceAtLeast(2)
        val rows = ((size.height / pit).toInt() - 1).coerceAtLeast(1) or 1
        val mid = (rows - 1) / 2; val x0 = (size.width - (cols - 1) * pit) / 2; val y0 = (size.height - (rows - 1) * pit) / 2
        val nowCol = (now.coerceIn(0f, 1f) * (cols - 1)).roundToInt()
        val a0 = FloatArray(cols) { heightAt(it / (cols - 1f), from) * jitter(it) }
        val a1 = FloatArray(cols) { heightAt(it / (cols - 1f), to) * jitter(it) }
        val off = mutableListOf<Offset>(); val ahead = mutableListOf<Offset>()
        fun at(c: Int, r: Int) = Offset(x0 + c * pit, y0 + r * pit)
        for (c in 0 until cols) for (r in 0 until rows) if (c > nowCol && r == mid) ahead += at(c, r) else off += at(c, r)
        val dot = pit * .58f
        onDrawBehind {
            // Three batches instead of a circle each: hundreds of dots cost three draw calls plus the lit ones.
            drawPoints(off, PointMode.Points, Color(0x13C8D6F0), dot, StrokeCap.Round)
            drawPoints(ahead, PointMode.Points, Color(0x3DB0CCE8), dot, StrokeCap.Round)
            val lit = Array(mid + 1) { mutableListOf<Offset>() }; val calm = mutableListOf<Offset>(); val white = mutableListOf<Offset>()
            for (c in 0..nowCol) {
                val a = (a0[c] + (a1[c] - a0[c]) * p.value).coerceIn(0f, 1f); val reach = (a * mid).roundToInt()
                for (r in 0 until rows) {
                    val d = abs(r - mid)
                    if (c == nowCol) { if (d <= maxOf(2, reach)) white += at(c, r) } else if (d <= reach) { if (a > .12f) lit[d] += at(c, r) else calm += at(c, r) }
                }
            }
            drawPoints(calm, PointMode.Points, Color(0xD9B0CCE8), dot, StrokeCap.Round)
            lit.forEachIndexed { d, l -> if (l.isNotEmpty()) drawPoints(l, PointMode.Points, Color(0xFF62D696).copy(alpha = .95f - .35f * d / maxOf(1, mid)), dot, StrokeCap.Round) }
            drawPoints(white, PointMode.Points, Color.White, dot, StrokeCap.Round)
        }
    })
}

/** A year: one row per month, one dot per day. [value] gives 0 (nothing) to 1 (full), or null for no such day. */
@Composable
fun YearDots(modifier: Modifier = Modifier, color: Color, dot: Dp? = null, words: String, value: (month: Int, day: Int) -> Float?) = Column(modifier.fillMaxWidth().semantics { contentDescription = words }, Arrangement.spacedBy(3.dp)) {
    "JFMAMJJASOND".forEachIndexed { m, letter ->
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Txt(letter.toString(), Modifier.padding(end = 6.dp), type.tiny.copy(fontSize = type.tiny.fontSize * .8f, lineHeight = type.tiny.fontSize))
            Box(Modifier.weight(1f).then(if (dot != null) Modifier.height(dot) else Modifier.height(9.dp)).drawWithCache {
                val step = size.width / 31; val d = minOf(step * .76f, size.height); val w = if (dot != null) step * .8f else d
                val cells = (0 until 31).mapNotNull { i -> value(m + 1, i + 1)?.let { i to it } }
                onDrawBehind {
                    cells.forEach { (i, v) ->
                        drawRoundRect(if (v <= 0f) Color(0x14C8D6F0) else color.copy(alpha = v), Offset(i * step + (step - w) / 2, (size.height - d) / 2), Size(w, d), CornerRadius(d / 2))
                    }
                }
            })
        }
    }
}
