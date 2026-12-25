package app.loopdo.look

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.abs

class Slip(val id: String, val what: String, val from: String, val amount: String)
class SlipDay(val label: String, val total: String, val rows: List<Slip>)

private val PAPER = Color(0xFFD3D5DA)
private val INK = Color(0xFF1B1C20)

/** The money spent, as a strip of paper hanging out of its printer. A new spend is printed: the paper comes out in steps. */
@Composable
fun Receipt(days: List<SlipDay>, modifier: Modifier = Modifier, onRow: (String) -> Unit) = Column(modifier.fillMaxWidth()) {
    val ids = days.flatMap { d -> d.rows.map { it.id } }.toSet(); val seen = remember { mutableStateOf(ids) }; val out = remember { Animatable(0f) }
    LaunchedEffect(ids) {
        val more = (ids - seen.value).isNotEmpty(); seen.value = ids
        if (more) { out.snapTo(-52f); out.animateTo(0f, keyframes { durationMillis = 760; -52f at 0; -34f at 228; -34f at 304; -14f at 532; -14f at 593; 0f at 760 }) }
    }
    Spacer(Modifier.zIndex(1f).fillMaxWidth().height(20.dp).drawWithCache {
        val d = 1.dp.toPx(); val r = size.height / 2; val shape = box(size, r, true); val gap = Size(size.width - 24 * d, 5 * d)
        onDrawBehind {
            soft(size, r, true, Offset(0f, 4 * d), 6 * d, Color.Black.copy(alpha = .7f)); drawPath(box(size, r, true, d), Color.Black)
            drawPath(shape, Brush.verticalGradient(listOf(Color(0xFF303238), Color(0xFF141518)))); drawLine(Color(0x33FFFFFF), Offset(r, .5f * d), Offset(size.width - r, .5f * d), d)
            drawPath(box(gap, 3 * d, at = Offset(12 * d, size.height - 9 * d)), Color(0x1FFFFFFF)); drawPath(box(gap, 3 * d, at = Offset(12 * d, size.height - 10 * d)), Color.Black)
        }
    })
    // The paper starts inside the slot, so it seems to come out of it.
    Box(Modifier.padding(horizontal = 20.dp).offset(y = (-9).dp).clipToBounds()) {
        Column(Modifier.graphicsLayer { translationY = out.value * density }.fillMaxWidth().drawWithCache {
            val d = 1.dp.toPx(); val tooth = size.width / 40; val low = size.height - 7 * d
            val shape = Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, low); for (i in 1..40) lineTo(size.width - i * tooth, if (i % 2 == 1) size.height else low); close() }
            val shade = Brush.verticalGradient(0f to Color(0x73000000), 1f to Color.Transparent, endY = 24 * d)
            onDrawBehind { drawPath(shape, PAPER); drawPath(shape, grain); drawPath(shape, shade) }
        }.padding(16.dp, 28.dp, 16.dp, 22.dp)) {
            days.forEach { day ->
                Row(Modifier.fillMaxWidth().drawBehind { drawLine(Color(0xFF83868F), Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))) }.padding(top = 9.dp, bottom = 3.dp), Arrangement.SpaceBetween) {
                    Txt(day.label, style = type.small.copy(fontWeight = FontWeight.Bold), color = INK); Txt(day.total, style = type.small.copy(fontWeight = FontWeight.Bold), color = INK)
                }
                day.rows.forEach { s ->
                    val source = remember { MutableInteractionSource() }
                    Row(Modifier.fillMaxWidth().focusRing(keyFocus(source), 6.dp).combinedClickable(source, indication = null, role = Role.Button) { onRow(s.id) }.heightIn(min = 46.dp).padding(vertical = 5.dp), Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) { Txt(s.what, style = type.small, color = INK, maxLines = 2); Txt(s.from, style = type.tiny, color = Color(0xFF4D5059)) }
                        Txt(s.amount, style = type.small.copy(fontWeight = FontWeight.SemiBold), color = INK)
                    }
                }
            }
        }
    }
}

/** One bar cut into the shares of what it is made of. */
@Composable
fun MixBar(parts: List<Pair<Hue, Float>>, modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(22.dp).drawWithCache {
    val d = 1.dp.toPx(); val gap = 3 * d; val room = size.width - gap * (parts.size - 1); val all = parts.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(1e-6f)
    var x = 0f; val shapes = parts.mapIndexed { i, (h, v) ->
        val w = maxOf(4 * d, room * v / all); val l = if (i == 0) 11 * d else 4 * d; val r = if (i == parts.lastIndex) 11 * d else 4 * d
        (box(Size(w, size.height), l, r, r, l, at = Offset(x, 0f)) to h).also { x += w + gap }
    }
    val soft = halo(6 * d) { shapes.forEach { (p, h) -> drawPath(p, h.from) } }.apply { alpha = .55f }
    onDrawBehind { drawLayer(soft); shapes.forEach { (p, h) -> drawPath(p, Brush.verticalGradient(listOf(h.from, h.to))) } }
})

/** Months above or below a line in the middle: orange above it, [low] under it. The [open] one, not over yet, is fainter. */
fun overUnder(w: Float, h: Float, v: List<Float>, names: List<String>, low: Hue, open: Int?, words: String, read: (Int) -> Pair<String, String>): Plot {
    val middle = (TOP + h - 8) / 2 + 2; val wide = 28f; val room = (w - 16) / v.size; val most = v.maxOfOrNull { abs(it) }?.coerceAtLeast(1f) ?: 1f
    fun x(i: Int) = 8 + room * (i + .5f)
    val up = Brush.verticalGradient(listOf(Hue.AMBER.from, Hue.AMBER.to), TOP, middle); val down = Brush.verticalGradient(listOf(low.from, low.to), middle, h)
    val shapes = v.mapIndexed { i, q -> val s = Size(wide, (abs(q) / most * 50).coerceAtLeast(2f)); Density(1f).box(s, 4f, at = Offset(x(i) - wide / 2, if (q > 0) middle - s.height else middle)) }
    fun DrawScope.all(ms: Float?) = shapes.forEachIndexed { i, p -> scale(1f, ms?.let { grown(it, i * 5) } ?: 1f, Offset(0f, middle)) { drawPath(p, if (v[i] > 0) up else down, if (i == open) .55f else 1f) } }
    return Plot(
        hits = v.mapIndexed { i, _ -> read(i).let { (a, b) -> Hit(x(i), room, middle, a, b) } }, lines = names.mapIndexed { i, n -> x(i) to n }, tags = listOf(Tag(words, w - 9, h - 8, 1f, true)),
        glow = 8f, glowShare = .5f, light = { all(null) }, draw = { all(it) }, over = { drawLine(Color(0xFFE6EBFA), Offset(8f, middle), Offset(w - 8, middle), 1.4f) },
    )
}

/** A month as little bars on a line, one a day; null = nothing written down (a gray stub). [n] places. */
@Composable
fun Strip(values: List<Float?>, max: Float, n: Int, hue: Hue, words: String, modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(30.dp).semantics { contentDescription = words }.drawBehind {
    val d = 1.dp.toPx(); val gap = 2 * d; val w = (size.width - gap * (n - 1)) / n; val floor = size.height - d; val fill = Brush.verticalGradient(listOf(hue.from, hue.to))
    values.forEachIndexed { i, v -> val x = i * (w + gap); if (v == null) drawRect(Color(0x59C8D2F0), Offset(x, floor - 2 * d), Size(w, 2 * d)) else drawPath(topRounded(x, floor - (floor * v / max).coerceIn(3 * d, floor), w, floor, 2 * d), fill) }
    drawRect(Color(0x29C8D2F0), Offset(0f, floor), Size(size.width, d))
})

/** The well for one big number, with what it counts after it. [before] stands in front ("₹"). */
@Composable
fun BigWell(value: String, onChange: (String) -> Unit, unit: String, label: String, modifier: Modifier = Modifier, field: Modifier = Modifier, before: String? = null, decimals: Boolean = false, onDone: () -> Unit) {
    val big = type.body.copy(fontSize = 32.sp, lineHeight = 42.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.05).em)
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        before?.let { Txt(it, style = big.copy(fontWeight = FontWeight.SemiBold), color = Look.dim) }
        Well(
            value, { t -> onChange(t.filter { it.isDigit() || decimals && it == '.' }.take(if (decimals) 12 else 6)) }, "0", Modifier.weight(1f), field, label = label, style = big,
            keyboard = KeyboardOptions(keyboardType = if (decimals) KeyboardType.Decimal else KeyboardType.Number, imeAction = ImeAction.Done), onDone = onDone,
        )
        if (unit.isNotEmpty()) Txt(unit, style = type.h2.copy(fontWeight = FontWeight.Normal), color = Look.dim)
    }
}
