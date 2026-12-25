package app.loopdo.look

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** A small lit screen: [label] on top, [value] in the thing's own light, [note] and whatever [under] draws below. */
@Composable
fun Lcd(
    hue: Hue, label: String?, value: String, modifier: Modifier = Modifier, note: String? = null, size: Float = 19.2f, light: Boolean = true, /** "7h" with a small h. */ smallUnits: Boolean = true, /** How big its words are. */ words: Float = 1f,
    /** What is under stands at the bottom of a screen that has a height of its own. */ tall: Boolean = false, align: Alignment.Horizontal = Alignment.Start, pad: PaddingValues = PaddingValues(11.dp, 9.dp, 11.dp, 8.dp), between: (@Composable ColumnScope.() -> Unit)? = null, under: (@Composable ColumnScope.() -> Unit)? = null,
) = Column(modifier.lcd(hue, 18.dp.takeIf { size > 30 } ?: 13.dp, light).padding(pad), horizontalAlignment = align) {
    val t = type.body.copy(fontWeight = if (size > 30) FontWeight.ExtraBold else FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.3f).sp, letterSpacing = (-.05).em, color = hue.from.pale(.3f))
    label?.let { Txt(it, style = type.tiny.copy(fontWeight = FontWeight.SemiBold, fontSize = (11.8f * words).sp), color = hue.from, maxLines = 1) }
    Txt(buildAnnotatedString {
        // Letters after a number ("7h 05m") are smaller than the number.
        if (!smallUnits || !Regex("""\d+h \d+m""").matches(value)) append(value)
        else value.forEach { c -> if (c.isLetter()) withStyle(SpanStyle(hue.from.pale(.3f).copy(alpha = .85f), fontSize = (size * .7f).sp, fontWeight = FontWeight.Medium)) { append(c) } else append(c) }
    }, style = t, maxLines = 1)
    between?.invoke(this)
    note?.let { Txt(it, style = type.tiny.copy(fontSize = (11.5f * words).sp, lineHeight = (16 * words).sp), color = Color(0xFFE4E8F5).mix(hue.from, .35f), maxLines = 2) }
    if (under != null) { if (tall) Spacer(Modifier.weight(1f)) else Spacer(Modifier.height(5.dp)); under() }
}

/** The last days as little lit columns; null = nothing written down. */
@Composable
fun Spark(values: List<Float?>, hue: Hue, modifier: Modifier = Modifier, height: Dp = 26.dp) = Spacer(modifier.fillMaxWidth().padding(top = 5.dp, bottom = 4.dp).height(height).drawBehind {
    if (values.isEmpty()) return@drawBehind
    val gap = 3.dp.toPx(); val w = (size.width - gap * (values.size - 1)) / values.size; val low = 3.dp.toPx(); val fill = Brush.verticalGradient(listOf(hue.from, hue.to))
    values.forEachIndexed { i, v ->
        val h = if (v == null) low else maxOf(low, size.height * v.coerceIn(.1f, 1f))
        drawPath(topRounded(i * (w + gap), size.height - h, w, size.height, 2.dp.toPx()), fill, if (v == null) .35f else 1f)
    }
})

/** How far: a thin lit bar. */
@Composable
fun Progress(part: Float, hue: Hue, modifier: Modifier = Modifier, height: Dp = 5.dp, mark: Float? = null) {
    val p by animateFloatAsState(part.coerceIn(0f, 1f), label = "progress")
    Spacer(modifier.fillMaxWidth().height(height).drawBehind {
        val r = size.height / 2; val d = 1.dp.toPx()
        drawPath(box(size, r, true, at = Offset(0f, d)), Color(0x1AFFFFFF)); drawPath(box(size, r, true), Color(0xFF050609))
        if (p > 0f) {
            val s = Size(maxOf(size.height, size.width * p), size.height)
            for (k in 3 downTo 1) drawPath(box(s, r, true, k * 1.6f * d), hue.from.copy(alpha = .09f))
            drawPath(box(s, r, true), Brush.horizontalGradient(listOf(hue.to, hue.from), 0f, s.width))
        }
        mark?.let { drawRect(Look.lit, Offset(size.width * it - d, -4 * d), Size(2 * d, size.height + 8 * d)) }
    })
}

/** Today's four parts as small humps in their colours. */
@Composable
fun PartHumps(parts: List<Float>, modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(20.dp).drawBehind {
    val gap = 3.dp.toPx(); val w = (size.width - gap * 3) / 4; val low = 3.dp.toPx()
    parts.forEachIndexed { i, p ->
        val h = maxOf(low, size.height * p.coerceIn(0f, 1f)); val x = i * (w + gap); val y = size.height - h
        drawPath(Path().apply { moveTo(x, size.height); cubicTo(x, y + h * .35f, x + w * .22f, y, x + w / 2, y); cubicTo(x + w * .78f, y, x + w, y + h * .35f, x + w, size.height); close() }, Brush.verticalGradient(listOf(Hue.PARTS[i].from, Hue.PARTS[i].to), y, size.height))
    }
})

/** A graphite tile on Today that holds a lit screen and its key. */
@Composable
fun Tile(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(8.dp), content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.cap(19.dp, tall = true).padding(padding), Arrangement.spacedBy(8.dp), content = content)

/** What opens a page when tapped, without looking like a key. */
@Composable
fun Modifier.opens(label: String, role: Role = Role.Button, onHold: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    return sinks(pressed(source), .985f).focusRing(keyFocus(source), 13.dp).rightClick(onHold)
        .combinedClickable(source, indication = null, role = role, onClickLabel = label, onLongClick = onHold, onClick = onClick)
}

/** Three quiet numbers under a graph. */
@Composable
fun ThreeFacts(vararg facts: Pair<String, String>, modifier: Modifier = Modifier) = Layout({
    facts.forEach { (v, l) -> Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "$v $l" }) { Txt(v, style = type.h2.copy(fontSize = 17.sp)); Txt(l, style = type.tiny) } }
}, modifier.fillMaxWidth().padding(top = 14.dp)) { parts, c ->
    // Each as wide as its words, from side to side; when that is too much, all equally wide with their words on more lines.
    val gap = 10.dp.roundToPx(); val w = c.maxWidth; val wide = parts.map { it.maxIntrinsicWidth(c.maxHeight) }
    val fits = wide.sum() + gap * (parts.size - 1) <= w; val each = (w - gap * (parts.size - 1)) / parts.size.coerceAtLeast(1)
    val put = parts.mapIndexed { i, p -> p.measure(Constraints(maxWidth = if (fits) wide[i] else each)) }
    val room = if (fits && put.size > 1) (w - put.sumOf { it.width }) / (put.size - 1) else gap
    layout(w, put.maxOfOrNull { it.height } ?: 0) { var x = 0; put.forEach { p -> p.placeRelative(x, 0); x += (if (fits) p.width else each) + room } }
}

/** A row of a thing in its colour: its lamp, its name, and what belongs at the right. */
@Composable
fun HueLine(hue: Hue, label: String, first: Boolean = false, color: Color = Look.ink, right: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().groove(!first).heightIn(min = 46.dp).padding(vertical = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) { Dot(hue); Txt(label, Modifier.weight(1f), type.small, color); right() }

/** A key with the thing's lamp, that can stay pressed in: chosen things to feed a goal, or whose year to show. */
@Composable
fun Chip(label: String, hue: Hue?, on: Boolean, modifier: Modifier = Modifier, square: Boolean = false, onClick: () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(LocalAccent provides (hue ?: Hue.ICE)) { Key(label, modifier, on = on, lamp = hue, square = square, onClick = onClick) }
