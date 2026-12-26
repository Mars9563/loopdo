package app.loopdo.look

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** A small lit shape with its light spilling onto the plate. */
internal fun DrawScope.lampAt(color: Color, at: Offset, s: Size, r: Float, spill: Float) {
    if (spill > 0f) {
        val c = Offset(at.x + s.width / 2, at.y + s.height / 2)
        val reach = maxOf(s.width, s.height) / 2 + 6.dp.toPx()
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = .38f * spill), Color.Transparent), c, reach), reach, c)
    }
    drawPath(box(s, r, at = at), color)
}

// ---- words and rows ----

/** A section's name, with something quiet at the right. */
@Composable
fun Label(text: String, right: String? = null, modifier: Modifier = Modifier, hot: Boolean = false, first: Boolean = false) = Row(
    modifier.fillMaxWidth().padding(top = if (first) 2.dp else 24.dp, bottom = 9.dp), Arrangement.SpaceBetween, Alignment.Bottom,
) {
    Txt(text, Modifier.semantics { heading() }, type.label, if (hot) Look.hot else Look.ink)
    right?.let { Txt(it, style = type.meta) }
}

/** A section that folds away. */
@Composable
fun Fold(text: String, open: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth()) {
    val turn by animateFloatAsState(if (open) 90f else 0f, label = "fold")
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 46.dp)
            .combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = if (open) "Open" else "Closed" },
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) { Txt(text, style = type.label); Icon(Icons.fwd, Look.dim, Modifier.rotate(turn), 16.dp) }
    if (open) content()
}

@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = Look.dim) = Txt(text, modifier, type.meta.copy(lineHeight = type.small.lineHeight), color)

/** A setting or fact: words left, its control or value right. */
@Composable
fun Line(label: String, modifier: Modifier = Modifier, first: Boolean = false, note: String? = null, right: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth().groove(!first).heightIn(min = 54.dp).padding(vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) { Txt(label, style = type.small); note?.let { Note(it) } }
    right()
}

@Composable
fun Fact(label: String, value: String, modifier: Modifier = Modifier, first: Boolean = false, color: Color = Look.ink) = Row(
    modifier.fillMaxWidth().groove(!first).heightIn(min = 40.dp).padding(vertical = 6.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) { Txt(label, Modifier.widthIn(max = 200.dp), type.small, Look.dim); Txt(value, Modifier.weight(1f), type.small, color, TextAlign.End) }

/** A quiet row that leads somewhere else. */
@Composable
fun More(text: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().groove().combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick).heightIn(min = 52.dp),
    Arrangement.SpaceBetween, Alignment.CenterVertically,
) { Txt(text, style = type.small, color = Look.dim); Icon(Icons.fwd, Look.dim, size = 16.dp) }

// ---- wells ----

/**
 * A text field let into the plate. The caller keeps the text; the cursor starts after it. Only real typing is
 * reported: when a field closes, the keyboard ends its last word and Compose reports the same text again (#8).
 */
@Composable
fun Well(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, field: Modifier = Modifier, lines: Int = 1, label: String = hint, /** How many lines it may grow to while typing. */ grow: Int = if (lines == 1) 1 else 10,
    keyboard: KeyboardOptions = KeyboardOptions.Default, onDone: (() -> Unit)? = null, hidden: VisualTransformation = VisualTransformation.None, enabled: Boolean = true, style: androidx.compose.ui.text.TextStyle? = null,
    before: (@Composable () -> Unit)? = null, after: (@Composable RowScope.() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val light = accent.from
    var text by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (text.text != value) text = TextFieldValue(value, TextRange(value.length))
    // The field itself only scrolls its line of text into view; half under the keyboard, the box stayed cut (review of 2026-12).
    val view = remember { BringIntoViewRequester() }; var whole by remember { mutableStateOf(IntSize.Zero) }; val room = with(LocalDensity.current) { 14.dp.toPx() }
    LaunchedEffect(focused) { if (focused) runCatching { view.bringIntoView(Rect(0f, -room, whole.width.toFloat(), whole.height + room)) } }
    Row(
        modifier.bringIntoViewRequester(view).onSizeChanged { whole = it }.fillMaxWidth().sunk(16.dp).drawBehind { if (focused) drawPath(box(size, 16.dp.toPx(), false, -1.dp.toPx()), light, style = Stroke(1.5.dp.toPx())) }
            .heightIn(min = 50.dp).padding(start = 15.dp, end = if (after == null) 15.dp else 4.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        before?.invoke()
        BasicTextField(
            text, { val typed = it.text != text.text; text = it; if (typed) onChange(it.text) },
            field.deskField(onDone).typingField().weight(1f).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label }.padding(vertical = 13.dp),
            enabled = enabled, textStyle = style ?: type.body, cursorBrush = SolidColor(light), singleLine = grow == 1, minLines = lines, maxLines = grow,
            keyboardOptions = if (keyboard != KeyboardOptions.Default) keyboard else KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = if (onDone == null) ImeAction.Next else ImeAction.Done),
            keyboardActions = if (onDone == null) KeyboardActions.Default else KeyboardActions { onDone() }, visualTransformation = hidden,
            decorationBox = { inner -> Box { if (text.text.isEmpty()) Txt(hint, style = style ?: type.body, color = Look.dim, maxLines = 1); inner() } },
        )
        after?.invoke(this)
    }
}

/** A named part of an editor. */
@Composable
fun Field(label: String, right: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().padding(bottom = 21.dp)) {
    Row(Modifier.fillMaxWidth().padding(bottom = 7.dp), Arrangement.SpaceBetween) { Txt(label, style = type.meta); right?.let { Txt(it, style = type.meta) } }
    content()
}

// ---- numbers ----

/** Digits on little wheels; a change rolls up or down. */
@Composable
fun Odometer(text: String, size: Int = 1, modifier: Modifier = Modifier) = Row(modifier.clearAndSetSemantics { contentDescription = text }, Arrangement.spacedBy(2.dp)) {
    val light = accent.from.pale(.45f)
    val (w, h, st) = when (size) {
        0 -> Triple(19.dp, 28.dp, type.key)
        1 -> Triple(26.dp, 38.dp, type.h2)
        else -> Triple(44.dp, 66.dp, type.mark)
    }
    text.forEachIndexed { i, c ->
        // Keyed from the right, so 9 → 10 rolls the last wheel and adds a new one before it.
        androidx.compose.runtime.key(text.length - i) {
            Box(
                Modifier.widthIn(min = w).heightIn(min = h).drawBehind {
                    val px = 1.dp.toPx(); val r = CornerRadius(4 * px)
                    drawRoundRect(Look.edge, Offset(0f, 2 * px), this.size, r, style = Stroke(px))
                    drawRoundRect(Color.Black, Offset(-px, -px), Size(this.size.width + 2 * px, this.size.height + 2 * px), r)
                    drawRoundRect(Brush.verticalGradient(0f to Color(0xFF050506), .48f to Color(0xFF24262A), .52f to Color(0xFF17181B), 1f to Color(0xFF040405)), cornerRadius = r)
                }.clipToBounds().padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(c, transitionSpec = {
                    val up = targetState > initialState
                    (slideInVertically(spring(.75f, 500f)) { if (up) it else -it } togetherWith slideOutVertically(tween(180)) { if (up) -it else it }) using SizeTransform(clip = false)
                }, label = "wheel") { Txt(it.toString(), style = st, color = light) }
            }
        }
    }
}

@Composable
fun Stepper(value: String, less: String, more: String, onLess: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier) =
    Row(modifier, Arrangement.spacedBy(11.dp), Alignment.CenterVertically) { RoundKey(Icons.minus, less, onClick = onLess); Odometer(value); RoundKey(Icons.plus, more, onClick = onMore) }

/** Small lit pieces in a row: [done] of [of] (0..[pieces]). */
@Composable
fun Segments(done: Float, pieces: Int, modifier: Modifier = Modifier, color: Color = accent.from, height: Dp = 3.dp, gap: Dp = 3.dp) {
    val fill by animateFloatAsState(done, spring(dampingRatio = .8f, stiffness = 300f), label = "segments")
    val c by animateColorAsState(color, label = "segments colour")
    Box(modifier.fillMaxWidth().height(height).drawBehind {
        val g = gap.toPx(); val w = (size.width - g * (pieces - 1)) / pieces
        repeat(pieces) { i ->
            val on = (fill * pieces - i).coerceIn(0f, 1f); val at = Offset(i * (w + g), 0f); val s = Size(w, size.height)
            val r = CornerRadius(1.5.dp.toPx()); val spill = 3.dp.toPx()
            drawRoundRect(Look.slot, at, s, r)
            if (on > .02f) {
                // The light around a lit piece, fading out in steps too small to see.
                val steps = 5; val light = (if (size.height > 4.dp.toPx()) .16f else .3f) * on / steps
                for (k in 1..steps) { val e = 1.5f * spill * k / steps; drawRoundRect(c.copy(alpha = light), Offset(at.x - e, -e), Size(w + 2 * e, size.height + 2 * e), CornerRadius(r.x + e)) }
                drawRoundRect(c.copy(alpha = on), at, s, r)
            }
        }
    })
}

/** `Water ▪▪▪▪▫ 84%`. */
@Composable
fun Meter(label: String, percent: Int, hue: Hue = Hue.GREEN) = Row(Modifier.fillMaxWidth().heightIn(min = 38.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
    Txt(label, Modifier.weight(1f), type.small, maxLines = 2)
    Segments(percent / 100f, 14, Modifier.width(118.dp), hue.from, 8.dp, 2.dp)
    Txt("$percent%", Modifier.widthIn(min = 44.dp), type.key, align = TextAlign.End)
}

/** A bar from the middle: green to the right, red to the left. [part] is -1..1. */
@Composable
fun Balance(label: String, part: Float, value: String) = Row(Modifier.fillMaxWidth().heightIn(min = 38.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
    Txt(label, Modifier.weight(1f), type.small, maxLines = 2)
    Box(Modifier.width(118.dp).height(8.dp).sunk(2.dp).drawBehind {
        val w = 1.dp.toPx(); val mid = size.width / 2; val len = mid * .96f * kotlin.math.abs(part)
        drawRoundRect(if (part < 0) Look.missed else Look.green, Offset(if (part < 0) mid - len else mid, w), Size(len, size.height - 2 * w), CornerRadius(2 * w))
        drawRect(Color(0xFF565962), Offset(mid - w / 2, -3 * w), Size(w, size.height + 6 * w))
    })
    Txt(value, Modifier.widthIn(min = 44.dp), type.key, align = TextAlign.End)
}

// ---- lamps ----

/** A day of a habit, as one small lamp. [ASK] = done, but the time couldn't be proven. */
enum class Lamp(val words: String) { DONE("Done"), MISSED("Missed"), FROZEN("Freeze"), NOT_DUE("Not due"), OPEN("Today"), ASK("Time not proven"), NONE("") }

/** The two-tone stripes of a freeze, everywhere the same. */
internal fun ice(step: Float): Brush = Brush.linearGradient(
    0f to Color(0xFFDCECFF), .5f to Color(0xFFDCECFF), .5f to Color(0xFF5B7EA6), 1f to Color(0xFF5B7EA6), start = Offset.Zero, end = Offset(step, step), tileMode = androidx.compose.ui.graphics.TileMode.Repeated,
)

/** [hue] = the habit's own colour; [many] = "done, in its colour" in a legend, drawn in four colours. */
@Composable
fun LampDot(lamp: Lamp, modifier: Modifier = Modifier, size: Dp = 12.dp, hue: Hue = Hue.GREEN, many: Boolean = false) = Box(modifier.size(size).drawBehind {
    val r = this.size.width / 3; val w = 1.5.dp.toPx(); val shape = box(this.size, r); val inner = box(this.size, r, false, -w / 2)
    when (lamp) {
        Lamp.DONE, Lamp.ASK -> if (many) clipPath(shape) { fourColours(this.size) } else lampAt(hue.from, Offset.Zero, this.size, r, 1f)
        Lamp.FROZEN -> drawPath(shape, ice(this.size.width * .5f))
        Lamp.MISSED -> { drawPath(shape, Color.Black); drawPath(inner, Look.missed, style = Stroke(w)) }
        Lamp.OPEN -> { drawPath(shape, Color.Black); drawPath(inner, Color(0xFF8C909B), style = Stroke(w)) }
        Lamp.NOT_DUE -> drawCircle(Color(0xFF4A4D55), this.size.width / 8)
        Lamp.NONE -> drawPath(shape, Color(0xFF1B1D21))
    }
}, Alignment.Center) { if (lamp == Lamp.ASK) Txt("?", style = type.tiny.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = Color(0xFF16241C)) }

internal fun DrawScope.fourColours(s: Size) {
    val h = Size(s.width / 2, s.height / 2)
    drawRect(Hue.CYAN.from, Offset(h.width, 0f), h); drawRect(Hue.YELLOW.from, Offset(h.width, h.height), h); drawRect(Hue.PINK.from, Offset(0f, h.height), h); drawRect(Hue.LIME.from, Offset.Zero, h)
}

@Composable
fun Lamps(lamps: List<Lamp>, modifier: Modifier = Modifier, hue: Hue = Hue.GREEN) = Row(
    modifier.clearAndSetSemantics { contentDescription = "Last ${lamps.size} days: " + lamps.joinToString { it.words } }, Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
) { lamps.forEach { LampDot(it, hue = hue) } }

/** The key under a list: drawn with the same lamps. */
@Composable
fun Legend(vararg lamps: Lamp, modifier: Modifier = Modifier) = FlowRow(modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(6.dp)) {
    lamps.forEach { l -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { LampDot(l, many = l == Lamp.DONE || l == Lamp.ASK); Txt(if (l == Lamp.DONE) "Done, in its colour" else l.words, style = type.tiny) } }
}

/** The key under one habit's month: the month's own tiles in its colour. */
@Composable
fun MonthLegend(hue: Hue, modifier: Modifier = Modifier) = FlowRow(modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(8.dp)) {
    listOf(DayFace.DONE to "Done", DayFace.MISSED to "Missed", DayFace.FROZEN to "Freeze", null to "Time not proven").forEach { (f, words) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.size(20.dp, 19.dp).then(Modifier.dayGround(f ?: DayFace.DONE, hue, 5.dp, 0))) { if (f == null) Txt("?", Modifier.align(Alignment.TopEnd).padding(end = 2.dp), type.tiny.copy(fontSize = type.tiny.fontSize * .8f, lineHeight = type.tiny.fontSize), Look.amber) }
            Txt(words, style = type.tiny)
        }
    }
}

/** A round socket: empty, late (red), or done (green). */
@Composable
fun Socket(done: Boolean, late: Boolean, label: String, modifier: Modifier = Modifier, onTick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val press = pressed(source)
    val fill by animateFloatAsState(if (done) 1f else 0f, spring(dampingRatio = .5f, stiffness = 500f), label = "socket")
    Box(
        modifier.size(48.dp, 52.dp).combinedClickable(source, indication = null, role = Role.Checkbox, onClick = onTick)
            .semantics { contentDescription = label; stateDescription = if (done) "Done" else if (late) "Late" else "Not done" }
            .drawBehind {
                val px = 1.dp.toPx(); val c = center; val lit = maxOf(fill, press.value * .5f).coerceAtLeast(0f)
                drawCircle(Look.edge, 13 * px, c.copy(y = c.y + 1.5f * px)); drawCircle(Color.Black, 13 * px, c)
                val base = if (late) Look.lateLamp else Color(0xFF1D1F23)
                val color = lerp(base, Look.green, lit.coerceIn(0f, 1f))
                val spill = if (late && lit < .5f) .9f else lit.coerceIn(0f, 1f)
                val r = (6f + .8f * lit) * px
                if (spill > 0f) drawCircle(Brush.radialGradient(listOf(color.copy(alpha = .45f * spill), Color.Transparent), c, 15 * px), 15 * px, c)
                drawCircle(color, r, c)
                drawCircle(Color.White.copy(alpha = .10f + .2f * lit.coerceIn(0f, 1f)), r * .42f, Offset(c.x - r * .25f, c.y - r * .3f))
            },
    )
}

// ---- mood ----

/** Five round keys, at most one lit; tapping the lit one clears it. They shrink together where [size] has no room (the smallest window). */
@Composable
fun MoodKeys(mood: Int?, modifier: Modifier = Modifier, size: Dp = 52.dp, onMood: (Int?) -> Unit) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val each = minOf(size, (maxWidth - 24.dp) / 5)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
    (1..5).forEach { m ->
        val on = mood == m
        val source = remember { MutableInteractionSource() }
        Box(
            Modifier.size(each).sinks(pressed(source), .94f).then(if (on) Modifier.sunk(each / 2, Color(0xFF0A0B0D)) else Modifier.roundMetal())
                .focusRing(keyFocus(source), each / 2)
                .combinedClickable(source, indication = null, role = Role.RadioButton) { onMood(if (on) null else m) }
                .semantics { contentDescription = "Mood: ${MOOD_WORDS[m - 1]}"; selected = on }
                .drawBehind { if (on) drawCircle(Brush.radialGradient(listOf(MOOD_LIGHT[m].copy(alpha = .5f), Color.Transparent), center, this.size.width / 2)) },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.face(m), if (on) MOOD_LIGHT[m].pale(.25f) else Look.dim, size = each / 2) }
    }
}
}

// ---- month ----

/** M T W T F S S over a month. */
@Composable
fun WeekHead(modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.spacedBy(7.dp)) {
    DayOfWeek.entries.forEach { Box(Modifier.weight(1f), Alignment.Center) { Steady { Txt(it.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), style = type.tiny) } } }
}

/** What a day of a month looks like. */
enum class DayFace { PLAIN, DONE, MISSED, FROZEN, WRITTEN }

private fun Modifier.dayGround(face: DayFace, hue: Hue, r: Dp, mood: Int): Modifier = when (face) {
    DayFace.PLAIN -> Modifier
    DayFace.DONE -> Modifier.cap(r).drawBehind { val px = 1.dp.toPx(); val w = minOf(12 * px, size.width * .45f); lampAt(hue.from, Offset((size.width - w) / 2, size.height - if (size.height < 24 * px) 5 * px else 6 * px), Size(w, 2 * px), px, 1f) }
    DayFace.MISSED -> Modifier.sunk(r).rim(Look.missed, r)
    DayFace.FROZEN -> Modifier.drawBehind { val s = box(size, r.toPx()); drawPath(s, ice((if (size.height < 24.dp.toPx()) 4.2f else 7f).dp.toPx() * 2)); drawPath(s, Color(0xFF0A101C).copy(alpha = if (size.height < 24.dp.toPx()) .35f else .62f)) }.rim(Color(0xFF6D8FB8), r)
    DayFace.WRITTEN -> if (mood == 0) Modifier.cap(r) else MOOD_LIGHT[mood].let { c -> Modifier.cap(r, Look.cap0.mix(c, .85f), Look.cap1.mix(c, .7f)) }
}

/** One day of a month grid, in the habit's own [hue]. A WRITTEN day has its mood's colour; [ask] = the tick's time wasn't proven. */
@Composable
fun DayTile(day: Int, face: DayFace, now: Boolean, future: Boolean, modifier: Modifier = Modifier, mood: Int? = null, ask: Boolean = false, height: Dp = 42.dp, hue: Hue = accent, words: String, onClick: (() -> Unit)? = null) {
    val r = 9.dp
    val bright = face == DayFace.WRITTEN && (mood ?: 0) > 2
    Box(
        modifier.height(height).then(if (now) Modifier.drawBehind { val w = 2.dp.toPx(); drawPath(box(size, r.toPx(), false, 1.5f * w), hue.from, style = Stroke(w)) } else Modifier)
            .then(Modifier.dayGround(face, hue, r, mood ?: 0)).then(if (onClick != null) Modifier.combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick) else Modifier)
            .clearAndSetSemantics { contentDescription = words },
        contentAlignment = Alignment.Center,
    ) {
        Txt(day.toString(), style = type.meta, color = when {
            future -> Look.dim.copy(alpha = .5f)
            bright -> Color(0xFF14101C)
            face == DayFace.MISSED -> Color(0xFFFF8D80)
            face == DayFace.FROZEN -> Color.White
            face == DayFace.PLAIN -> if (now) Look.ink else Look.dim
            else -> Look.lit
        })
        if (ask) Txt("?", Modifier.align(Alignment.TopEnd).padding(end = 3.dp), type.tiny, Look.amber)
    }
}

private fun Modifier.rim(color: Color, r: Dp) = drawBehind { val w = 1.5.dp.toPx(); drawPath(box(size, r.toPx(), false, -w / 2), color, style = Stroke(w)) }

/** A month of tiles: [lead] empty places before day 1. */
@Composable
fun <T> MonthGrid(lead: Int, days: List<T>, modifier: Modifier = Modifier, tile: @Composable RowScope.(T) -> Unit) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp)) {
    (List<T?>(lead) { null } + days).chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(7.dp)) { repeat(7) { i -> val d = week.getOrNull(i); if (d == null) Spacer(Modifier.weight(1f)) else tile(d) } }
    }
}

/** The row over a month: the month before, its name, the month after. */
@Composable
fun MonthHead(name: String, before: String, after: String, canBack: Boolean, canForward: Boolean, onBack: () -> Unit, onForward: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically,
) { RoundKey(Icons.back, before, enabled = canBack, onClick = onBack); Txt(name, Modifier.semantics { heading() }, type.label); RoundKey(Icons.fwd, after, enabled = canForward, onClick = onForward) }
