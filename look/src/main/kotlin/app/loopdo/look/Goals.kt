package app.loopdo.look

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.loopdo.client.today.short
import app.loopdo.screens.life.face
import java.util.Locale
import kotlin.math.roundToInt

// What the goals pages are drawn with: the ring of what feeds a goal, the discs, the line of steps, the scale's tape.

/** One thing in a ring: its light, and how full its piece is (0..1). */
class Part(val hue: Hue, val share: Float)

/** How a goal's disc looks: the one being worked on, one still to come, one that is done, or the place it all leads to. */
enum class Face { NOW, LATER, PASSED, PLACE }

/** A goal on a line of steps: the few letters on it, and what stands under it. */
class Stop(val short: String, val under: String, val face: Face)

private val GOLD = Color(0xFFFFE9A8)
private val SUN = listOf(Color(0xFFFFB04A), Color(0xFFFF5F4C), Color(0xFFE03A86))

/** Everything that feeds a goal around it, each its own piece, filled as far as its last week was. */
internal fun DrawScope.ring(parts: List<Part>, c: Offset, r: Float, w: Float) {
    val box = Size(2 * r, 2 * r); val at = c - Offset(r, r); val deg = 180f / Math.PI.toFloat()
    if (parts.isEmpty()) return drawCircle(Color(0x21C8D6F0), r, c, style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 7f))))
    val each = 360f / parts.size; val gap = if (parts.size > 1) (w + 3) / r * deg else 0f
    parts.forEachIndexed { i, p ->
        val from = i * each + gap / 2 - 90; val all = each - gap; val full = all * p.share.coerceIn(.02f, 1f)
        fun arc(color: Color, sweep: Float, wide: Float) = drawArc(color, from, sweep, false, at, box, style = Stroke(wide, cap = StrokeCap.Round))
        arc(p.hue.from.copy(alpha = .2f), all, w)
        for (k in 3 downTo 1) arc(p.hue.from.copy(alpha = .10f), full, w + k * 2f)
        arc(p.hue.from, full, w)
    }
}

internal fun DrawScope.sunDisc(c: Offset, r: Float) {
    drawCircle(Brush.radialGradient(0f to Hue.CORAL.from.copy(alpha = .34f), .55f to Hue.CORAL.from.copy(alpha = .22f), 1f to Color.Transparent, center = c, radius = r + 26), r + 26, c)
    drawCircle(Brush.verticalGradient(SUN, c.y - r, c.y + r), r, c)
}

/** A goal's disc with its letters. Everything in it is measured in 120ths of its size. */
@Composable
fun GoalDisc(face: Face, words: String, parts: List<Part>, modifier: Modifier = Modifier, size: Dp = 128.dp, ring: Pair<Float, Float> = 53f to 7f, letters: Float = 20f, lit: Boolean = false) = Box(
    modifier.size(size).drawBehind {
        scale(this.size.width / 120f, Offset.Zero) {
            val c = Offset(60f, 60f); val r = if (face == Face.NOW) ring.first - 8 else 41f
            if (lit) drawCircle(Brush.radialGradient(.55f to Color.White.copy(alpha = .5f), 1f to Color.Transparent, center = c, radius = 74f), 74f, c)
            if (face == Face.PLACE) return@scale sunDisc(c, 38f)
            for (k in 0..3) drawCircle(Color(0x33000000), r + 2 - k, Offset(60f, 64f))
            drawCircle(METAL(60 - r, 60 + r), r, c); drawCircle(FACE(63 - r, 57 + r), r - 3, c)
            when (face) {
                Face.NOW -> ring(parts, c, ring.first, ring.second)
                Face.PASSED -> { for (k in 3 downTo 1) drawCircle(GOLD.copy(alpha = .10f), r, c, style = Stroke(2.5f + k * 2)); drawCircle(GOLD, r, c, style = Stroke(2.5f)) }
                else -> drawCircle(Color(0x33C8D6F0), r, c, style = Stroke(1.5f))
            }
        }
    }, Alignment.Center,
) {
    val k = size.value / 120f; val px = (if (face == Face.PLACE) 14f else letters) * k
    // Letters on a disc stay inside it, however big the phone's text is.
    Steady(1.1f) { Txt(words, style = type.body.copy(fontSize = px.sp, lineHeight = (px * 1.2f).sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (if (face == Face.PLACE) 0f else -.05f).em), color = if (face == Face.PLACE) Color(0xFF2B0610) else Color.White, maxLines = 1) }
}

/** A chain as a row of discs on a rail: where you are, what is to come, and the place at its end. */
@Composable
fun ChainLine(stops: List<Stop>, parts: List<Part>, words: String, modifier: Modifier = Modifier) {
    val m = rememberTextMeasurer(); val base = type.body
    Spacer(modifier.fillMaxWidth().aspectRatio(344f / 104f).clearAndSetSemantics { contentDescription = words }.drawBehind {
        val k = size.width / 344f
        fun say(t: String, x: Float, y: Float, px: Float, w: FontWeight, c: Color) {
            if (t.isEmpty()) return
            val l = m.measure(t, base.copy(fontSize = (px * k).toSp(), lineHeight = (px * 1.2f * k).toSp(), fontWeight = w, color = c), softWrap = false, maxLines = 1)
            drawText(l, topLeft = Offset(x * k - l.size.width / 2f, y * k - l.size.height / 2f))
        }
        val gap = 276f / maxOf(1, stops.size - 1); fun x(i: Int) = 34 + i * gap
        scale(k, Offset.Zero) {
            drawLine(Color.Black, Offset(x(0), 48f), Offset(x(stops.lastIndex), 48f), 7f); drawLine(Color(0xFF3D404D), Offset(x(0), 48f), Offset(x(stops.lastIndex), 48f), 3f)
            stops.forEachIndexed { i, s ->
                val c = Offset(x(i), 48f); val now = s.face == Face.NOW
                if (s.face == Face.PLACE) return@forEachIndexed sunDisc(c, 22f)
                val r = if (now) 27f else 19f
                drawCircle(Color.Black, r + 1, c); drawCircle(Color(0xFF0C0D12), r, c); drawCircle(FACE(30f, 66f), if (now) 20f else 17f, c)
                if (now) ring(parts, c, 24f, 4.5f) else drawCircle(if (s.face == Face.PASSED) GOLD else Color(0x38C8D6F0), 17.5f, c, style = Stroke(if (s.face == Face.PASSED) 2f else 1f))
            }
        }
        stops.forEachIndexed { i, s ->
            if (s.face != Face.PLACE) say(s.short, x(i), 48f, if (s.face == Face.NOW) 14f else 11f, FontWeight.ExtraBold, if (s.face == Face.LATER) Color(0xFF9DA2B2) else Color.White)
            say(s.under, x(i), 92f, 9.5f, FontWeight.Medium, Color(0xFFA9B0C4))
        }
    })
}

/** The books of a year as a tiny shelf; empty places wait as dashes. */
@Composable
fun MiniShelf(books: List<Bound>, places: Int, modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(36.dp).drawBehind {
    val d = 1.dp.toPx(); val n = maxOf(1, minOf(24, books.size + places)); val gap = 2.5f * d; val w = (size.width - gap * (n - 1)) / n; val floor = size.height - 2 * d
    drawRect(Color(0x59FFFFFF), Offset(0f, floor), Size(size.width, 2 * d))
    for (i in 0 until n) {
        val b = books.getOrNull(i); val h = floor * if (b == null) .62f else .6f + (b.tall % 7) * .06f; val x = i * (w + gap); val p = topRounded(x, floor - h, w, floor, 1.5f * d)
        if (b == null) drawPath(p, Color(0x59FFFFFF), style = Stroke(d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.5f * d, 2.5f * d))))
        else { drawPath(p, b.cloth.color); drawRect(Color(0x40FFFFFF), Offset(x, floor - h + d), Size(d, h - d)) }
    }
})

/** Twelve little tubes, one a month. */
@Composable
fun MiniVials(parts: List<Float>, hue: Hue, modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(36.dp).drawBehind {
    val d = 1.dp.toPx(); val gap = 3 * d; val w = (size.width - gap * (parts.size - 1)) / parts.size
    parts.forEachIndexed { i, p ->
        val x = i * (w + gap); val h = size.height * p.coerceIn(0f, 1f); val r = 4 * d
        if (h > d) { val low = minOf(r, h / 2); drawPath(box(Size(w, h), 0f, 0f, low, low, at = Offset(x, size.height - h)), Brush.verticalGradient(listOf(hue.from, hue.to), size.height - h, size.height)) }
        drawPath(box(Size(w, size.height), 2 * d, 2 * d, r, r, grow = -d / 2, at = Offset(x, 0f)), Color(0x4DC8DCFF), style = Stroke(d))
    }
})

/** The scale: a paper tape behind a red needle. Dragging it sideways turns the number, 100 g a line. */
@Composable
fun Tape(grams: Int, range: IntRange, words: String, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val m = rememberTextMeasurer(); val base = type.body.copy(fontWeight = FontWeight.Bold, color = Color(0xFF1A1B20)); val now by rememberUpdatedState(grams); val change by rememberUpdatedState(onChange)
    val haptic = LocalHapticFeedback.current
    Column(
        modifier.fillMaxWidth().padding(6.dp).drawBehind {
            val d = 1.dp.toPx(); val r = 16 * d
            drawPath(box(size, r, false, 6 * d), Color.Black); drawPath(box(size, r, false, 5 * d), Color(0xFF3B3E4A)); drawPath(box(size, r, false, d), Color.Black)
            val p = box(size, r)
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFFE9E4D6), Color(0xFFC9C3B2))))
            drawPath(p, Brush.verticalGradient(0f to Color(0x80000000), 1f to Color.Transparent, endY = 14 * d))
        }.clip(Soft(16.dp)).semantics { contentDescription = words }
            .pointerInput(Unit) {
                var from = 0; var gone = 0f
                detectHorizontalDragGestures(onDragStart = { from = now; gone = 0f }) { e, by ->
                    e.consume(); gone += by / density
                    val g = (from - (gone / 11f).roundToInt() * 100).coerceIn(range); if (g != now) { haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick); change(g) }
                }
            }.drawWithContent {
                drawContent()
                drawRect(Brush.horizontalGradient(0f to Color(0xBF000000), .22f to Color.Transparent, .78f to Color.Transparent, 1f to Color(0xBF000000)))
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Txt(buildAnnotatedString { append("%.1f".format(Locale.ENGLISH, grams / 1000.0)); withStyle(SpanStyle(fontSize = 15.sp, letterSpacing = 0.em)) { append(" kg") } }, Modifier.padding(top = 9.dp), base.copy(fontSize = 33.5.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.06).em), Color(0xFF1A1B20))
        Spacer(Modifier.fillMaxWidth().height(74.dp).drawBehind {
            val d = 1.dp.toPx(); val line = 11 * d; val mid = size.width / 2; val at = grams / 100; val seen = (mid / line).toInt() + 5
            for (i in at - seen..at + seen) {
                if (i * 100 !in range) continue
                val x = mid + (i - grams / 100f) * line; val big = i % 10 == 0
                drawLine(Color(0xFF2A2B31), Offset(x, 8 * d), Offset(x, (if (big) 34 else if (i % 5 == 0) 26 else 20) * d), 1.4f * d)
                if (big) m.measure("${i / 10}", base.copy(fontSize = 13.sp)).let { drawText(it, topLeft = Offset(x - it.size.width / 2f, 40 * d)) }
            }
            drawLine(Color(0xFFE8442E), Offset(mid, 0f), Offset(mid, 42 * d), 3 * d)
        })
    }
}

/** The goals' table: faint dots on a dark ground with a little light in the middle. */
fun Modifier.dotted(): Modifier = drawWithCache {
    val d = 1.dp.toPx(); val step = 22 * d; val all = size; val at = buildList { var y = step / 2; while (y < all.height) { var x = step / 2; while (x < all.width) { add(Offset(x, y)); x += step }; y += step } }
    val ground = Brush.radialGradient(listOf(Color(0xFF171A26), Color(0xFF0A0B10)), Offset(size.width / 2, size.height * .6f), maxOf(1f, size.width * .75f))
    onDrawBehind { drawRect(ground); drawPoints(at, PointMode.Points, Color(0x21C8D4F5), 2 * d, StrokeCap.Round) }
}

/** A tracker as a node: its picture in a lit well; done, the rim shines. */
@Composable
fun WellNode(icon: ImageVector, hue: Hue, done: Boolean) = Box(Modifier.size(60.dp).drawBehind {
    val d = 1.dp.toPx(); val c = Offset(size.width / 2, size.height / 2); val r = 27 * d
    for (k in 0..3) drawCircle(Color(0x26000000), r + (5 - k) * d, c + Offset(0f, 5 * d))
    if (done) for (k in 4 downTo 1) drawCircle(hue.from.copy(alpha = .10f), r + (3 + k * 2.4f) * d, c)
    drawCircle(Color.Black, r + 4.5f * d, c); drawCircle(if (done) hue.from else Color(0xFF4A4D59), r + 3.5f * d, c); drawCircle(Color.Black, r + 1.5f * d, c); drawCircle(Color(0xFF0A0C13), r, c)
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }) { drawCircle(Brush.radialGradient(0f to hue.from.copy(alpha = .45f), .7f to Color.Transparent, center = Offset(c.x, c.y + r), radius = r * 2), r, c) }
}, Alignment.Center) { Icon(icon, hue.from, size = 22.dp) }

/** A task as a node: the same socket its row has, on a key. */
@Composable
fun TaskNode(done: Boolean) = Spacer(Modifier.size(60.dp).padding(7.dp).drawBehind {
    val d = 1.dp.toPx(); val r = 13 * d; val s = Size(20 * d, 20 * d); val at = Offset((size.width - s.width) / 2, (size.height - s.height) / 2)
    soft(this.size, r, false, Offset(0f, 6 * d), 10 * d, Color.Black.copy(alpha = .6f))
    drawPath(box(size, r, false, d), Color.Black); drawPath(box(size, r), Brush.verticalGradient(listOf(Color(0xFF4A4D59), Color(0xFF262831)))); drawPath(box(size, r), fade(168f, size, 0f to Color(0x29FFFFFF), .45f to Color.Transparent))
    drawPath(box(size, r, false, -d / 2), Brush.verticalGradient(0f to Color(0x4DFFFFFF), .3f to Color.Transparent), style = Stroke(d))
    drawPath(box(s, 6 * d, at = at + Offset(0f, d)), Color(0x33FFFFFF))
    if (done) for (k in 3 downTo 1) drawPath(box(s, 6 * d, false, k * 2.5f * d, at), Look.green.copy(alpha = .10f))
    drawPath(box(s, 6 * d, at = at), if (done) Look.green else Color(0xFF0A0B10))
})
