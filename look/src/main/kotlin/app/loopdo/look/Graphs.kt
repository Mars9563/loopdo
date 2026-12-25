package app.loopdo.look

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.exp

// Every graph (locked, 2026-12-25, section 10): vivid light with a soft glow and a thin white edge, last month or the
// usual day in gray behind it, the headline on top. Touching it turns the headline into that day's value.

/** What a finger reads: the middle and width of its strip, how high the light stands there, and the words. */
class Hit(val x: Float, val wide: Float, val y: Float, val head: String, val sub: String)

/** A graph worked out for one size, in dp. [light] is what glows, [draw] what is sharp; [grow] runs 0..1 as it rises. */
class Plot(
    val hits: List<Hit>, internal val lines: List<Pair<Float, String>>, internal val tags: List<Tag> = emptyList(), internal val glow: Float, internal val glowShare: Float,
    internal val behind: DrawScope.() -> Unit = {}, internal val light: DrawScope.() -> Unit, internal val draw: DrawScope.(ms: Float) -> Unit, internal val over: DrawScope.() -> Unit = {},
)

internal const val TOP = 26f

/** The screen a graph is shown on, with its read-out line. */
@Composable
fun Graph(head: String, sub: String, modifier: Modifier = Modifier, height: Dp = 196.dp, words: String = "$head $sub", foot: (@Composable ColumnScope.() -> Unit)? = null, plot: (w: Float, h: Float) -> Plot) = Column(modifier.fillMaxWidth()) {
    var at by remember(head, sub) { mutableStateOf<Int?>(null) }
    val ms = remember { Animatable(0f) }
    LaunchedEffect(Unit) { ms.animateTo(900f, tween(900, easing = LinearEasing)) }
    val measure = rememberTextMeasurer(); val style = tagStyle()
    Glass(Modifier.padding(6.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val w = maxWidth.value; val p = remember(w, height, plot) { plot(w, height.value) }; val hit = at?.let(p.hits::getOrNull)
            Column {
                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(14.dp, 11.dp, 14.dp, 0.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    Txt(hit?.head ?: head, style = type.h2.copy(fontSize = type.title.fontSize * .94f), color = Color(0xFFF1F4FF), maxLines = 1)
                    Txt(hit?.sub ?: sub, Modifier.weight(1f), type.meta, align = TextAlign.End, maxLines = 2)
                }
                Box(
                    Modifier.fillMaxWidth().height(height).semantics { contentDescription = words }
                        .reads { o -> at = o?.let { f -> p.hits.indices.minByOrNull { kotlin.math.abs(p.hits[it].x - f.x * w) } } }
                        .drawWithCache {
                            val d = density; val soft = halo(p.glow * d) { scale(d, Offset.Zero) { p.light(this) } }.apply { alpha = p.glowShare }
                            onDrawBehind {
                                scale(d, Offset.Zero) { p.lines.forEach { (x, _) -> drawLine(GRID, Offset(x, TOP - 8), Offset(x, height.value), 1f) }; p.behind(this) }
                                soft.alpha = p.glowShare * (ms.value / 600f).coerceIn(0f, 1f); drawLayer(soft)
                                scale(d, Offset.Zero) { p.draw(this, ms.value); p.over(this) }
                                p.lines.forEach { (x, t) -> tag(measure, style, Tag(t, x, 11f), d) }; p.tags.forEach { tag(measure, style, it, d) }
                                hit?.let { h -> scale(d, Offset.Zero) {
                                    drawLine(Color(0xB3FFFFFF), Offset(h.x, TOP - 8), Offset(h.x, height.value), 1f)
                                    drawCircle(Color(0x59FFFFFF), 7f, Offset(h.x, h.y)); drawCircle(Color.White, 4f, Offset(h.x, h.y))
                                } }
                            }
                        },
                )
            }
        }
    }
    foot?.invoke(this)
}

internal val GRID = Color(0x21C8D2F0)
private val GHOST = Color(0x339EA5BE)

/** 0..1: how far a bar that starts at [i] * 9 ms has grown after [ms]. */
internal fun grown(ms: Float, i: Int): Float = ((ms - i * 9) / 500f).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) * (1f - it) }

private fun step(w: Float, n: Int) = (w - 16) / n
private fun mid(w: Float, n: Int, i: Int) = 8 + step(w, n) * (i + .5f)

/** 1, 8, 15, 22, 29: the faint week lines of a month. */
fun weeks(days: Int = 31): Map<Int, String> = (0 until days step 7).associateWith { "${it + 1}" }

private fun DrawScope.limit(y: Float, x0: Float, x1: Float) =
    drawLine(Color(0xCCE8ECFA), Offset(x0, y), Offset(x1, y), 1.2f, StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(2f, 5f)))

private fun DrawScope.blank(x: Float, y: Float) = drawCircle(Color(0xFF7B8193), 2.6f, Offset(x, y), style = Stroke(1.2f))

/**
 * A line of light over a month. [v] null = nothing written down (a small ring, left out of averages); [ghost] = last
 * month; above [lim] it turns amber when [over] is on. [n] places even if the month has got only [v].size days so far.
 */
fun area(w: Float, h: Float, v: List<Float?>, hue: Hue, max: Float, ghost: List<Float?> = emptyList(), lim: Float? = null, limWords: String = "", over: Boolean = false, n: Int = maxOf(31, v.size), at: Map<Int, String> = weeks(n), read: (Int) -> Pair<String, String>): Plot {
    fun y(q: Float) = h - q / max * (h - TOP - 8)
    fun x(i: Int) = mid(w, n, i)
    val p = v.mapIndexed { i, q -> Offset(x(i), y(q ?: 0f)) }; val shape = curve(p, h); val edge = curve(p); val high = v.maxOf { it ?: 0f }
    val body = Brush.verticalGradient(listOf(hue.from.copy(alpha = .97f), hue.to.copy(alpha = .92f)), y(high), h)
    val hot = Brush.verticalGradient(listOf(Hue.AMBER.from, Hue.AMBER.to), TOP, h)
    val back = ghost.takeIf { it.size > 1 }?.let { g -> Path().apply { moveTo(x(0), h); g.forEachIndexed { i, q -> lineTo(x(i), y(q ?: 0f)) }; lineTo(x(g.lastIndex), h); close() } }
    fun DrawScope.risen(ms: Float, f: DrawScope.() -> Unit) = scale(1f, grown(ms, 0), Offset(0f, h)) { f() }
    return Plot(
        hits = v.mapIndexed { i, q -> read(i).let { (a, b) -> Hit(x(i), step(w, n), y(q ?: 0f), a, b) } }, lines = at.map { (i, t) -> x(i) to t },
        tags = listOfNotNull(lim?.let { Tag(limWords, w - 9, y(it) - 5, 1f, true) }), glow = 13f, glowShare = .55f,
        behind = { back?.let { drawPath(it, GHOST) } }, light = { drawPath(shape, hue.to) },
        draw = { ms -> risen(ms) {
            drawPath(shape, body)
            if (over && lim != null && high > lim) clipRect(0f, 0f, w, y(lim)) { drawPath(shape, hot) }
            drawPath(edge, Color(0x80FFFFFF), style = Stroke(1.2f))
            p.lastOrNull()?.takeIf { v.last() != null }?.let { e -> drawCircle(hue.from.copy(alpha = .35f), 8f, e); drawCircle(Color.White, 3.5f, e) }
        } },
        over = { v.forEachIndexed { i, q -> if (q == null) blank(x(i), h - 6) }; lim?.let { limit(y(it), 8f, w - 8) } },
    )
}

/** Bars; more than one number in a bar is a stack in [hues]. [dim] = drawn faintly. [at] = which bars get which words above. */
fun bars(w: Float, h: Float, v: List<List<Float>?>, hues: List<Hue>, max: Float, lim: Float? = null, limWords: String = "", n: Int = maxOf(1, v.size), at: Map<Int, String> = weeks(n), dim: (Int) -> Boolean = { false }, read: (Int) -> Pair<String, String>): Plot {
    fun y(q: Float) = h - q / max * (h - TOP - 8)
    fun x(i: Int) = mid(w, n, i)
    val wide = minOf(26f, step(w, n) * .66f)
    val fill = hues.map { Brush.verticalGradient(listOf(it.from, it.to), if (hues.size > 1) TOP else TOP + 10, h) }
    val parts = v.mapIndexed { i, q ->
        var t = 0f; val seen = q.orEmpty().withIndex().filter { it.value > 0f }
        seen.mapIndexed { k, (j, z) -> val y1 = y(t) - if (k > 0) 1.5f else 0f; t += z; topRounded(x(i) - wide / 2, y(t), wide, y1, if (k == seen.lastIndex) 4f else 0f) to j }
    }
    fun DrawScope.all(ms: Float?) = parts.forEachIndexed { i, b -> scale(1f, ms?.let { grown(it, i) } ?: 1f, Offset(0f, h)) { b.forEach { (p, j) -> drawPath(p, fill[j % fill.size], if (dim(i)) .45f else 1f) } } }
    return Plot(
        hits = v.mapIndexed { i, q -> read(i).let { (a, b) -> Hit(x(i), step(w, n), y(q?.sum() ?: 0f), a, b) } }, lines = at.map { (i, t) -> x(i) to t },
        tags = listOfNotNull(lim?.let { Tag(limWords, w - 9, y(it) - 5, 1f, true) }), glow = 9f, glowShare = .5f, light = { all(null) }, draw = { all(it) },
        over = { v.forEachIndexed { i, q -> if (q == null) blank(x(i), h - 6) }; lim?.let { limit(y(it), 8f, w - 8) } },
    )
}

internal fun topRounded(x: Float, y0: Float, w: Float, y1: Float, r0: Float): Path = Path().apply {
    val hh = y1 - y0; if (hh <= .5f) return@apply
    val r = minOf(r0, hh, w / 2)
    moveTo(x, y1); lineTo(x, y0 + r); quadraticTo(x, y0, x + r, y0); lineTo(x + w - r, y0); quadraticTo(x + w, y0, x + w, y0 + r); lineTo(x + w, y1); close()
}

/**
 * When the nights were: every bar hangs from falling asleep to waking up. Minutes from midnight, before it negative;
 * the dotted lines are the [usual] times.
 */
fun nights(w: Float, h: Float, v: List<Pair<Int, Int>?>, hue: Hue, usual: List<Int>, n: Int = maxOf(31, v.size), read: (Int) -> Pair<String, String>): Plot {
    val seen = v.filterNotNull(); val lo = minOf(-180, (seen.minOfOrNull { it.first } ?: 0) - 20); val hi = maxOf(570, (seen.maxOfOrNull { it.second } ?: 0) + 20)
    fun x(i: Int) = 28 + mid(w - 24, n, i)
    fun y(m: Int) = TOP + (m - lo) / (hi - lo).toFloat() * (h - TOP - 6)
    val s = step(w - 24, n); val wide = s * .66f; val fill = Brush.verticalGradient(listOf(hue.from, hue.to), TOP, h)
    val bar = v.mapIndexed { i, q -> q?.let { androidx.compose.ui.unit.Density(1f).box(Size(wide, y(it.second) - y(it.first)), wide / 2, true, 0f, Offset(x(i) - wide / 2, y(it.first))) } }
    val hours = ((lo + 119).floorDiv(120) * 120..hi step 120).toList()
    fun DrawScope.all(ms: Float?) = bar.forEachIndexed { i, p -> if (p != null) scale(1f, ms?.let { grown(it, i) } ?: 1f, Offset(0f, y(v[i]!!.second))) { drawPath(p, fill) } }
    return Plot(
        hits = v.mapIndexed { i, q -> read(i).let { (a, b) -> Hit(x(i), s, y(q?.first ?: 180), a, b) } }, lines = weeks(n).map { (i, t) -> x(i) to t },
        tags = hours.map { Tag("%02d".format(it.mod(1440) / 60), 28f, y(it) + 3.5f, 1f) }, glow = 8f, glowShare = .45f,
        behind = { hours.forEach { drawLine(GRID, Offset(34f, y(it)), Offset(w - 6, y(it)), 1f) } }, light = { all(null) }, draw = { all(it) },
        over = { v.forEachIndexed { i, q -> if (q == null) blank(x(i), y(180)) }; usual.forEach { limit(y(it), 34f, w - 6) } },
    )
}

/** One hump of light: where it stands (0..1 of the day), how wide and how high. */
class Hump(val at: Float, val spread: Float, val high: Float, val hue: Hue, val head: String = "", val sub: String = "")

/** Today's parts as humps over the [usual] day in gray. */
fun humps(w: Float, h: Float, list: List<Hump>, usual: List<Hump>, max: Float, lines: List<Pair<Float, String>>): Plot {
    fun x(t: Float) = 8 + t * (w - 16)
    fun y(q: Float) = h - q / max * (h - TOP - 6)
    fun shape(z: Hump) = Path().apply {
        moveTo(x(z.at - 3 * z.spread), h)
        for (i in 0..48) { val t = (i / 24f - 1) * 3; lineTo(x(z.at + t * z.spread), y(z.high * exp(-t * t / 2))) }
        lineTo(x(z.at + 3 * z.spread), h); close()
    }
    val lit = list.filter { it.high > 0f }.map { shape(it) to it }; val back = usual.map(::shape)
    return Plot(
        hits = list.map { Hit(x(it.at), 60f, y(it.high), it.head, it.sub) }, lines = lines.map { (t, s) -> x(t) to s }, glow = 12f, glowShare = .5f,
        behind = { back.forEach { drawPath(it, GHOST) } }, light = { lit.forEach { (p, z) -> drawPath(p, z.hue.to, blendMode = BlendMode.Screen) } },
        draw = { ms -> lit.forEachIndexed { i, (p, z) -> scale(1f, grown(ms, i * 8), Offset(0f, h)) { drawPath(p, Brush.verticalGradient(listOf(z.hue.from.copy(alpha = .95f), z.hue.to.copy(alpha = .9f)), y(z.high), h), blendMode = BlendMode.Screen) } } },
    )
}

/** What the colours under a graph mean. */
@Composable
fun HueLegend(vararg keys: Pair<Hue, String>, modifier: Modifier = Modifier) = FlowRow(modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(6.dp)) {
    keys.forEach { (h, l) -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Dot(h); Txt(l, style = type.tiny) } }
}
