package app.loopdo.look

import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.loopdo.shared.life.monotoneSlopes
import kotlin.math.abs
import kotlin.math.exp

/** Dark glass in a thick graphite frame: the display on Today and the ground of every graph. Leave 6 dp around it. */
@Composable
fun Glass(modifier: Modifier = Modifier, radius: Dp = 20.dp, content: @Composable BoxScope.() -> Unit) = Box(
    modifier.drawWithCache {
        val r = radius.toPx(); val d = 1.dp.toPx(); val shape = box(size, r)
        val rings = listOf(6f to Color.Black, 5f to Color(0xFF3B3E4A), 1f to Color.Black).map { (g, c) -> box(size, r, false, g * d) to c }
        val lip = box(size, r, false, d, Offset(0f, -5 * d))
        val ground = Brush.verticalGradient(listOf(Color(0xFF0A0D14), Color(0xFF07080C)))
        val shade = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, endY = 15 * d)
        onDrawBehind {
            drawPath(rings[0].first, rings[0].second); drawPath(lip, Color(0x2EECF0FF)); drawPath(rings[1].first, rings[1].second); drawPath(rings[2].first, rings[2].second)
            drawPath(shape, ground); drawPath(shape, shade)
        }
    }.clip(Soft(radius)), content = content,
)

/** The soft light around what [draw] draws. */
internal fun CacheDrawScope.halo(blur: Float, draw: DrawScope.() -> Unit): GraphicsLayer =
    obtainGraphicsLayer().apply { record { draw() }; renderEffect = BlurEffect(blur, blur, TileMode.Decal) }

/** A curve through every point that never overshoots one; [to] closes it down to that height as an area. */
internal fun curve(p: List<Offset>, to: Float? = null): Path = Path().apply {
    if (p.isEmpty()) return@apply
    moveTo(p[0].x, p[0].y)
    if (p.size > 1) {
        val m = monotoneSlopes(FloatArray(p.size) { p[it].x }, FloatArray(p.size) { p[it].y })
        for (i in 0 until p.lastIndex) {
            val h = (p[i + 1].x - p[i].x) / 3
            cubicTo(p[i].x + h, p[i].y + m[i] * h, p[i + 1].x - h, p[i + 1].y - m[i + 1] * h, p[i + 1].x, p[i + 1].y)
        }
    }
    if (to != null) { lineTo(p.last().x, to); lineTo(p[0].x, to); close() }
}

/** The small words on a graph. [side] 0 = starts at x, .5 = middle, 1 = ends at x; [y] is the bottom of the letters. */
class Tag(val text: String, val x: Float, val y: Float, val side: Float = .5f, val bright: Boolean = false)

internal fun DrawScope.tag(m: TextMeasurer, style: TextStyle, t: Tag, d: Float) {
    val l = m.measure(t.text, if (t.bright) style.copy(color = Color(0xFFE8ECFA), fontWeight = FontWeight.SemiBold) else style)
    val at = Offset(t.x * d - l.size.width * t.side, t.y * d - l.firstBaseline)
    if (t.bright) drawText(l, Color(0xBF080A10), at, drawStyle = Stroke(3 * d)) // a dark edge, so it reads over any light
    drawText(l, topLeft = at, drawStyle = Fill) // Android keeps the edge's pen for the next text, unless told
}

@Composable
internal fun tagStyle(): TextStyle = type.tiny.copy(fontSize = 9.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFFA9B0C4))

/**
 * Reads a graph: tells [onRead] where the finger or mouse is (0..1 across), and null once a mouse has left it.
 * A finger that moves up or down still scrolls the page.
 */
internal fun Modifier.reads(onRead: (Offset?) -> Unit): Modifier = composed {
    val now by rememberUpdatedState(onRead)
    pointerInput(Unit) {
        fun at(p: Offset) = Offset(p.x / size.width, p.y / size.height)
        awaitPointerEventScope {
            var sideways = false; var sum = Offset.Zero
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Main); val c = e.changes.first()
                when (e.type) {
                    PointerEventType.Press -> { sideways = false; sum = Offset.Zero; now(at(c.position)) }
                    PointerEventType.Move, PointerEventType.Enter -> {
                        if (c.pressed) {
                            sum += c.positionChange()
                            if (!sideways && abs(sum.x) > viewConfiguration.touchSlop && abs(sum.x) > abs(sum.y)) sideways = true
                            if (sideways) c.consume()
                            if (sideways || abs(sum.y) < viewConfiguration.touchSlop) now(at(c.position))
                        } else now(at(c.position))
                    }
                    PointerEventType.Exit -> if (!c.pressed) now(null)
                }
            }
        }
    }
}

/** One thing done today: when (0 = the day's start, 1 = its end), how big it was (0..1), its colour and its words. */
data class Glow(val id: String, val at: Float, val strength: Float, val hue: Hue, val words: String = "")

/**
 * The day as light, from day end to day end: one hump per thing done, in its colour, blending where they overlap.
 * Gray behind is the [usual] day, the white line is [now] and what lies after it is dimmed. A new log rises on it.
 * [marks] = where to write which hour. [onRead] gets the thing under the finger (null = nothing near).
 */
@Composable
fun DayLight(things: List<Glow>, usual: List<Float>, now: Float, marks: List<Pair<Float, String>>, words: String, modifier: Modifier = Modifier, height: Dp = 104.dp, onRead: (Glow?) -> Unit = {}) {
    val rise = remember { Animatable(1f) }
    var from by remember { mutableStateOf(things.associate { it.id to it.strength }) }
    var shown by remember { mutableStateOf(things) }
    LaunchedEffect(things) {
        if (things == shown) return@LaunchedEffect
        from = shown.associate { it.id to it.strength * rise.value.coerceIn(0f, 1f) }.let { was -> if (rise.value >= 1f) shown.associate { it.id to it.strength } else was }
        rise.snapTo(0f); shown = things
        rise.animateTo(1f, spring(dampingRatio = .5f, stiffness = 180f))
    }
    val measure = rememberTextMeasurer(); val style = tagStyle(); val read by rememberUpdatedState(onRead); val list by rememberUpdatedState(things)
    Box(modifier.fillMaxWidth().height(height).semantics { contentDescription = words }
        .reads { p -> read(p?.let { list.filter { g -> g.words.isNotEmpty() }.minByOrNull { g -> abs(g.at - it.x) }?.takeIf { g -> abs(g.at - it.x) < .05f } }) }
        .drawWithCache {
            val d = 1.dp.toPx(); val w = size.width; val h = size.height; val top = 17 * d
            fun y(a: Float) = h - a * (h - top - 3 * d)
            val behind = if (usual.size < 2) null else curve(usual.mapIndexed { i, a -> Offset(i * w / (usual.size - 1), y(a.coerceIn(0f, 1f))) }, h)
            val gray = Brush.verticalGradient(listOf(Color(0x8CB2B9D2), Color(0x38787E96)), top, h)
            val glows = shown.filter { it.strength > 0f }.map { g ->
                val was = from[g.id] ?: 0f; val a = (was + (g.strength - was) * rise.value).coerceIn(0f, 1.1f); val s = .020f + .012f * a
                val path = Path().apply {
                    moveTo((g.at - s * 3.2f) * w, h)
                    for (i in -32..32) { val t = i / 10f * s; lineTo((g.at + t) * w, y(a * exp(-(t / s) * (t / s) / 2))) }
                    lineTo((g.at + s * 3.2f) * w, h); close()
                }
                Triple(path, Brush.verticalGradient(listOf(g.hue.from, g.hue.to), y(a), h), a)
            }.filter { it.third > .02f }
            val soft = halo(16 * d) { glows.forEach { (p, b) -> drawPath(p, b, .55f, blendMode = BlendMode.Screen) } }
            onDrawBehind {
                marks.forEach { (x, t) -> drawLine(Color(0x1FC8D2F0), Offset(x * w, 14 * d), Offset(x * w, h), d); tag(measure, style, Tag(t, x * w / d, 9f), d) }
                behind?.let { drawPath(it, gray) }
                drawLayer(soft)
                glows.forEach { (p, b) -> drawPath(p, b, .92f, blendMode = BlendMode.Screen) }
                val x = now.coerceIn(0f, 1f) * w
                drawRect(Color(0x8008090D), Offset(x, 14 * d), Size(w - x, h))
                for (k in 1..3) drawLine(Color(0xFFCFDCFF).copy(alpha = .10f), Offset(x, 14 * d), Offset(x, h), (1.5f + 3f * k) * d)
                drawLine(Color.White, Offset(x, 14 * d), Offset(x, h), 1.5f * d); drawCircle(Color.White, 3 * d, Offset(x, 14 * d))
            }
        })
}
