package app.loopdo.look

import androidx.compose.foundation.layout.size
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** One day of a year view: how much ([part] 0..1), its light, the white dot of a perfect day, and what it says when read. */
class YearBar(val part: Float, val light: Color, val perfect: Boolean, val head: String, val sub: String)

private const val TAU = 2 * PI.toFloat()
private val EMPTY = Color(0xFF2B2E38)
private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private fun starts(year: Int) = (1..12).map { LocalDate.of(year, it, 1).dayOfYear - 1 }

/** The year as a dial, a line a day (phone). [days] has one place per day of the year, null = still to come. */
@Composable
fun YearDial(year: Int, days: List<YearBar?>, head: String, sub: String, modifier: Modifier = Modifier) {
    var at by remember(year, days) { mutableStateOf<Int?>(null) }
    val measure = rememberTextMeasurer(); val style = tagStyle()
    val last = days.indexOfLast { it != null }.coerceAtLeast(0); val n = days.size
    val turn by animateFloatAsState((at ?: last) * 360f / n, spring(stiffness = 900f), label = "year")
    Glass(modifier.fillMaxWidth().padding(6.dp)) {
        Box(Modifier.align(Alignment.Center).padding(9.dp).widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "The year $year, one line a day. $head $sub" }
            .pointerInput(days) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(); val c = e.changes.first(); val dx = c.position.x - size.width / 2; val dy = c.position.y - size.height / 2; val r = hypot(dx, dy) / size.width * 340
                        if (e.type == PointerEventType.Exit) { if (!c.pressed) at = null; continue }
                        // Only the ring of lines takes the finger; the corners leave it to the page.
                        if (e.type == PointerEventType.Release || r < 26 || r > 165) continue
                        if (c.pressed) c.consume()
                        at = (((atan2(dx, -dy) + TAU) % TAU) / TAU * n).toInt().coerceAtMost(last).takeIf { days[it] != null } ?: at
                    }
                }
            }
            .drawWithCache {
                val k = size.width / 340f; val q = Offset(170f, 170f); val r0 = 76f; val long = 58f; val first = starts(year)
                fun on(i: Float, r: Float) = Offset(q.x + sin(i / n * TAU) * r, q.y - cos(i / n * TAU) * r)
                fun DrawScope.lines(w: Float) = days.forEachIndexed { i, d ->
                    drawLine(d?.light ?: EMPTY, on(i.toFloat(), r0), on(i.toFloat(), r0 + if (d == null) 3f else 4f + d.part * long), w, StrokeCap.Round)
                }
                val soft = halo(7f * k) { scale(k, Offset.Zero) { lines(2.2f) } }.apply { alpha = .55f }
                onDrawBehind {
                    scale(k, Offset.Zero) { first.forEach { drawLine(GRID, on(it.toFloat(), r0 - 4), on(it.toFloat(), r0 + long + 12), 1f) } }
                    MONTHS.forEachIndexed { i, m -> on(first[i] + 15f, r0 + long + 21).let { tag(measure, style, Tag(m, it.x, it.y + 3.5f), k) } }
                    drawLayer(soft)
                    scale(k, Offset.Zero) {
                        lines(1.75f)
                        days.forEachIndexed { i, d -> if (d?.perfect == true) drawCircle(Color.White, 1.15f, on(i.toFloat(), r0 + long + 7.5f)) }
                        for (g in 0..2) drawCircle(Color(0x40000000), r0 - 9 + g, Offset(q.x, q.y + 3))
                        drawCircle(METAL(q.y - r0 + 10, q.y + r0 - 10), r0 - 10, q); drawCircle(FACE(q.y - r0 + 13, q.y + r0 - 13), r0 - 13, q)
                    }
                }
            }
            .drawBehind {
                val k = size.width / 340f
                scale(k, Offset.Zero) { rotate(turn, Offset(170f, 170f)) { drawLine(Color.White, Offset(170f, 110f), Offset(170f, 119f), 3f, StrokeCap.Round) } }
            }, Alignment.Center) {
            val d = at?.let(days::getOrNull)
            Column(Modifier.widthIn(max = 104.dp).padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Steady(1f) {
                    Txt(d?.head ?: head, style = type.small.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold), color = Color.White, align = TextAlign.Center, maxLines = 1)
                    Txt((d?.sub ?: sub).replace(", ", "\n"), style = type.tiny.copy(fontSize = 11.2.sp), align = TextAlign.Center, maxLines = 3)
                }
            }
        }
    }
}

@Suppress("FunctionName") internal fun METAL(y0: Float, y1: Float) = Brush.verticalGradient(0f to Color(0xFF777B8A), .4f to Color(0xFF363944), 1f to Color(0xFF16171C), startY = y0, endY = y1)
@Suppress("FunctionName") internal fun FACE(y0: Float, y1: Float) = Brush.verticalGradient(listOf(Color(0xFF454854), Color(0xFF2A2C35)), y0, y1)

/** The year as one bar a day with a wave of the weeks over it (laptop). [wave] = each week's mean height and its light. */
@Composable
fun YearWave(year: Int, days: List<YearBar?>, wave: List<Pair<Float, Color>>, head: String, sub: String, modifier: Modifier = Modifier, height: Dp = 236.dp) =
    Graph(head, sub, modifier, height, "The year $year, one bar a day. $head $sub") { w, h ->
        val n = days.size
        fun x(i: Float) = 10 + i / (n - 1) * (w - 20)
        fun y(v: Float) = h - 4 - v * (h - TOP - 22)
        val last = days.indexOfLast { it != null }.coerceAtLeast(1)
        val p = wave.mapIndexed { i, (v, _) -> Offset(x((i * 7 + 3f).coerceAtMost(last.toFloat())), y(v)) }.distinctBy { it.x }.let { l -> if (l.isEmpty()) l else listOf(Offset(x(0f), l[0].y)) + l }
        val body = curve(p, h); val edge = curve(p)
        val across = if (wave.size < 2) Brush.horizontalGradient(listOf(Color.Gray, Color.Gray)) else Brush.horizontalGradient(wave.map { it.second }, x(0f), x(last.toFloat()))
        val fade = Brush.verticalGradient(listOf(Color.Transparent, Color(0x8C07080C)), TOP, h)
        fun DrawScope.bars(only: Color?, a: Float) = days.forEachIndexed { i, d ->
            val at = x(i.toFloat()); if (d == null) { if (only == null) drawLine(EMPTY, Offset(at, h), Offset(at, h - 3), 1.9f) } else drawLine(only ?: d.light, Offset(at, h), Offset(at, y(d.part * .98f + .012f)), 1.9f, alpha = a)
        }
        val first = starts(year)
        Plot(
            hits = days.mapIndexedNotNull { i, d -> d?.let { Hit(x(i.toFloat()), (w - 20) / (n - 1), y(it.part), it.head, it.sub) } }, lines = first.mapIndexed { i, s -> x(s.toFloat()) to MONTHS[i] },
            glow = 16f, glowShare = .55f, behind = { bars(Color(0xFFAEB6CC), .30f) }, light = { drawPath(body, across) },
            draw = { ms -> scale(1f, grown(ms, 0), Offset(0f, h)) { drawPath(body, across, .82f); drawPath(body, fade); drawPath(edge, Color(0x8CFFFFFF), style = Stroke(1.3f)); bars(null, .9f) } },
            over = { days.forEachIndexed { i, d -> if (d?.perfect == true) drawCircle(Color.White, 1.7f, Offset(x(i.toFloat()), TOP + 6)) } },
        )
    }

/** What the colours of the year mean. */
@Composable
fun MoodLegend(modifier: Modifier = Modifier) = androidx.compose.foundation.layout.FlowRow(
    modifier.padding(top = 12.dp), androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp), androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
) {
    @Composable fun word(t: String) = Txt(t, style = type.tiny)
    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Spacer(Modifier.padding(end = 8.dp).size(68.dp, 12.dp).drawBehind {
            val s = size.height; for (i in 0..4) drawPath(box(androidx.compose.ui.geometry.Size(s, s), s / 4, at = Offset(i * s * 1.166f, 0f)), MOOD_LIGHT[i + 1])
        })
        word("Awful to Great")
    }
    word("Longer: more done")
    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Spacer(Modifier.padding(end = 8.dp).size(5.dp).drawBehind { drawCircle(Color.White) }); word("Perfect day")
    }
}
