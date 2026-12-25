package app.loopdo.screens.life

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.loopdo.client.life.Chain
import app.loopdo.client.life.Feed
import app.loopdo.client.life.GoalStep
import app.loopdo.client.life.Linked
import app.loopdo.client.life.full
import app.loopdo.client.life.percent
import app.loopdo.client.today.short
import app.loopdo.look.Face
import app.loopdo.look.GoalDisc
import app.loopdo.look.Hue
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Knob
import app.loopdo.look.LocalAccent
import app.loopdo.look.LocalDesk
import app.loopdo.look.Look
import app.loopdo.look.TaskNode
import app.loopdo.look.Txt
import app.loopdo.look.WellNode
import app.loopdo.look.dotted
import app.loopdo.look.halo
import app.loopdo.look.type
import app.loopdo.screens.DateSheet
import app.loopdo.screens.name
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.life.canPass
import app.loopdo.shared.life.slip
import io.ktor.client.request.get
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// One chain as a graph: the goal you are on in the middle, what feeds it around it, the steps to come and the place at the end.

/** What is picked on the graph, what is being moved, and the day a missed goal would be tried again. */
@Stable
class GraphState {
    var picked by mutableStateOf<String?>(null)
    var moving by mutableStateOf<Linked?>(null)
    var retry by mutableStateOf<LocalDate?>(null)
    var asking by mutableStateOf(false)
    /** Why a tap did nothing. */
    var word by mutableStateOf<String?>(null)
    fun rest() { picked = null; moving = null; retry = null; word = null }
    fun step(c: Chain): GoalStep = picked?.takeIf { it.startsWith("g:") }?.let { c[it.drop(2)] } ?: c.now
    fun link(c: Chain): Pair<GoalStep, Linked>? = picked?.takeIf { !it.startsWith("g:") }?.let { k -> spots(c).firstOrNull { it.key == k } }?.let { s -> s.link?.let { s.step to it } }
}

@Composable
fun rememberGraph(chain: Chain): GraphState = remember(chain.steps.first().goal.id) { GraphState() }

private class Spot(val key: String, val step: GoalStep, val link: Linked?)
private fun spots(c: Chain): List<Spot> = c.steps.flatMap { s -> listOf(Spot("g:${s.goal.id}", s, null)) + if (s.passed) emptyList() else s.fed.map { Spot("${s.goal.id}/${it.source.key}", s, it) } }

/** Where everything stands until it is dragged somewhere else, in dp, and how high the graph is. [room] = the height there is. */
private fun places(c: Chain, wide: Boolean, w: Float, room: Float): Pair<Map<String, Offset>, Float> {
    val out = mutableMapOf<String, Offset>(); val now = c.now; val at = c.steps.indexOf(now); val one = c.steps.size == 1; val m = c.steps.lastIndex - at; var h: Float
    fun goal(i: Int) = "g:${c.steps[i].goal.id}"
    if (wide) {
        h = maxOf(480f, room); val x0 = if (one) w / 2 else maxOf(300f, w * .36f); val step = (w - x0 - 90) / maxOf(1, m); val rise = minOf(34f, (h / 2 - 90) / maxOf(1, m))
        c.steps.indices.forEach { i -> out[goal(i)] = Offset(if (i < at) maxOf(44f, x0 - (at - i) * 120) else x0 + (i - at) * step, h / 2 - (if (i > at) (i - at) * rise else 0f) + if (one) 0f else 24f) }
    } else {
        val way = when (m) { 0 -> emptyList(); 1 -> listOf(.76f to 78f); 2 -> listOf(.2f to 132f, .78f to 76f); 3 -> listOf(.16f to 146f, .44f to 82f, .81f to 62f); else -> List(m) { j -> (if (j == m - 1) .81f else if (j % 2 == 1) .66f else .16f) to 74f + (m - 1 - j) * 78 } }
        val cy = if (one) 226f else if (m > 0) way[0].second + 110 else 90f + at * 40; h = if (one) 470f else cy + 90
        c.steps.indices.forEach { i -> out[goal(i)] = if (i < at) Offset(44f, cy - 30 + (at - 1 - i) * 74) else if (i == at) Offset(w / 2, cy) else Offset(way[i - at - 1].first * w, way[i - at - 1].second) }
    }
    c.steps.forEach { s ->
        val p = out.getValue("g:${s.goal.id}"); val kids = if (s.passed) emptyList() else s.fed; val n = kids.size
        kids.forEachIndexed { i, l ->
            val key = "${s.goal.id}/${l.source.key}"
            out[key] = when {
                one -> { val t = -PI.toFloat() / 2 + i * 2 * PI.toFloat() / n; val r = (if (wide) 190f else 134f) * if (n > 9 && i % 2 == 1) .72f else 1f; Offset(p.x + cos(t) * r * if (wide) 1.25f else 1f, p.y + sin(t) * r * if (wide) 1f else 1.12f) }
                s === now && wide -> { val t = PI.toFloat() * (.62f + (if (n > 1) i / (n - 1f) else .5f) * .76f); val r = if (n > 6 && i % 2 == 1) 136f else 215f; Offset(p.x + cos(t) * r, p.y + sin(t) * r * 1.02f) }
                s === now -> {
                    val rows = if (n <= 3) 1 else maxOf(2, (n + 3) / 4); val each = (n + rows - 1) / rows; val row = i / each; val here = if (row == rows - 1) n - row * each else each; val y = p.y + 148 + row * 104
                    h = maxOf(h, y + 92); Offset(w / 2 + (i % each - (here - 1) / 2f) * (w / (maxOf(here, 2) + .35f)), y)
                }
                wide -> Offset(p.x - 34 + i * 92, p.y + 138)
                else -> Offset(p.x + i * 84, p.y + 96)
            }.let { Offset(it.x.coerceIn(44f, maxOf(44f, w - 44)), it.y.coerceAtLeast(46f)) }
        }
    }
    return out to maxOf(h, room)
}

private val CENTER = HorizontalAlignmentLine(::minOf)

/** A disc with its words under it, or above it while [up]; its place on the table is the disc's middle. */
@Composable
private fun Node(size: Dp, up: () -> Boolean, wide: Dp, modifier: Modifier, disc: @Composable () -> Unit, words: @Composable ColumnScope.() -> Unit) = Layout({
    Box(Modifier.size(size), Alignment.Center) { disc() }; Column(horizontalAlignment = Alignment.CenterHorizontally, content = words)
}, modifier) { m, _ ->
    val d = m[0].measure(Constraints()); val t = m[1].measure(Constraints(maxWidth = wide.roundToPx())); val gap = 3.dp.roundToPx(); val above = up(); val w = maxOf(d.width, t.width); val top = if (above) t.height + gap else 0
    layout(w, d.height + t.height + gap, mapOf(CENTER to top + d.height / 2)) { d.place((w - d.width) / 2, top); t.place((w - t.width) / 2, if (above) 0 else d.height + gap) }
}

/** The graph of [c]. A tap picks something for [GoalBar]; a drag puts it somewhere else, on this kind of device. */
@Composable
fun LifeScope.GoalGraph(c: Chain, g: GraphState, wide: Boolean, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxSize().dotted()) {
    val w = maxWidth.value; val room = maxHeight.value; val now = c.now; val one = c.steps.size == 1; val saved = if (wide) now.goal.laptop else now.goal.phone
    val spots = remember(c) { spots(c) }; val (base, high) = remember(c, w, room, wide) { places(c, wide, w, room) }
    val moved = remember(now.goal.id, wide, saved) { mutableStateMapOf<String, Pair<Float, Float>>().apply { putAll(saved) } }
    fun at(key: String): Offset = moved[key]?.let { Offset(it.first * w, it.second * high) } ?: base[key] ?: Offset(w / 2, high / 2)
    val retry = g.retry; val dates = remember(c, retry) { retry?.let { c.slip(now.goal.id, it) }.orEmpty() }
    val lights = spots.mapNotNull { s -> s.link?.let { l -> s.key to animateFloatAsState(if (l.source.done) 1f else 0f, tween(500), label = "wire") } }.toMap()
    fun save() = hands.place(now.goal.id, moved.toMap().filterKeys { k -> spots.any { it.key == k } }, wide)

    Layout({
        spots.forEach { s ->
            val l = s.link; val mine = "g:${s.step.goal.id}"; val face = s.step.face
            val up = { if (l != null) one && at(s.key).y < at(mine).y - 30 else face == Face.LATER || face == Face.PASSED }
            val name = l?.source?.name ?: s.step.goal.title
            val touch = Modifier.semantics(mergeDescendants = true) { contentDescription = name; selected = g.picked == s.key }
                .pointerInput(s.key, w, high) {
                    detectDragGestures(onDragEnd = ::save) { e, by -> e.consume(); val p = at(s.key) + by / density; moved[s.key] = p.x.coerceIn(40f, w - 40) / w to p.y.coerceIn(44f, high - 60) / high }
                }
                .combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                    val m = g.moving
                    if (m == null) { g.retry = null; g.picked = if (g.picked == s.key) null else s.key }
                    else if (l == null) when {
                        s.step.place -> g.word = "${s.step.goal.title} is fed by the steps before it."
                        s.step.passed -> g.word = "You have already been there."
                        else -> { hands.move(m, s.step); g.moving = null; g.picked = null; g.word = null }
                    }
                }
            val shade = Shadow(Color(0xFF0A0B10), Offset.Zero, with(LocalDensity.current) { 5.dp.toPx() }); val words = type.tiny.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Look.ink, shadow = shade)
            if (l != null) Node(60.dp, up, 96.dp, touch.then(if (g.picked == s.key) Modifier.halo() else Modifier), {
                val x = l.source; val hue = Hue.of(x.color)
                when (val f = x.feed) { is Feed.OfTracker -> WellNode(f.tracker.icon, hue, x.done); is Feed.OfTask -> TaskNode(x.done); is Feed.OfHabit -> Knob(x.share, hue, size = 60.dp) }
            }) { Txt(name, style = words, align = TextAlign.Center, maxLines = 3) }
            else {
                val late = dates[UUID.fromString(s.step.goal.id)]; val end = late ?: s.step.goal.end; val big = face == Face.NOW; val lit = g.picked == s.key || g.moving != null && !s.step.place && !s.step.passed
                Node(if (big) 128.dp else if (face == Face.PLACE) 112.dp else 82.dp, up, 130.dp, touch, { GoalDisc(face, s.step.letters, s.step.parts(), size = if (big) 128.dp else if (face == Face.PLACE) 112.dp else 82.dp, lit = lit) }) {
                    val left = end?.let { ChronoUnit.DAYS.between(today, it).toInt() }; val top = if (big) words.copy(fontSize = 16.sp, lineHeight = 21.sp, color = Color.White) else words
                    if (s.step.short == null && !one) Txt(s.step.goal.title, style = words, align = TextAlign.Center, maxLines = 2)
                    if (end != null && left != null) {
                        val date = if (s.step.place) end.placeDate() else end.full()
                        if (s.step.passed) Txt("done", style = words.copy(fontWeight = FontWeight.Normal), color = Look.dim)
                        else if (big || late != null) { Txt(if (left > 0) daysWords(left) else if (left == 0) "Today" else "${daysWords(-left)} ago", style = top, color = if (late != null || left <= 0) Hue.AMBER.from else top.color); Txt(if (big && late == null) date else date.substringAfter(' ').takeIf { !s.step.place } ?: date, style = words.copy(fontWeight = FontWeight.Normal, fontSize = 11.8.sp), color = Look.dim, maxLines = 1) }
                        else Txt(if (s.step.place) date else end.full().split(' ').drop(2).joinToString(" "), style = words, maxLines = 1)
                    }
                }
            }
        }
    }, Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().height(high.dp)
        .pointerInput(g) { detectTapGestures { g.picked = null; g.word = null } }
        .drawBehind { scale(density, Offset.Zero) {
            c.steps.zipWithNext().forEach { (a, b) -> road(at("g:${a.goal.id}"), at("g:${b.goal.id}"), if (a.current) 60f else 32f, if (b.current) 60f else if (b.place) 38f else 32f, if (retry != null && a in c.steps.dropWhile { !it.current }) Hue.AMBER.from else if (a.current) Color(0xFFFFE9B0) else Color(0xFF8D93A6), a.current) }
            spots.forEach { s -> s.link?.let { l -> wire(at(s.key), at("g:${s.step.goal.id}"), if (s.step.current) 57f else 31f, Hue.of(l.source.color).from, lights.getValue(s.key).value) } }
        } }) { list, k ->
        val p = list.map { it.measure(Constraints()) }
        layout(k.maxWidth, k.maxHeight) { p.forEachIndexed { i, x -> val o = at(spots[i].key); x.place((o.x * density).roundToInt() - x.width / 2, (o.y * density).roundToInt() - x[CENTER]) } }
    }
}

private val Tracker.icon get() = when (this) { Tracker.WATER -> Icons.drop; Tracker.SLEEP -> Icons.moon; Tracker.FOOD -> Icons.food; Tracker.READING -> Icons.library; Tracker.MONEY -> Icons.money }
private val PLACE_DATE = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private fun LocalDate.placeDate(): String = format(PLACE_DATE)

/** A white ring around what is picked. The disc stands at the top or the bottom of its words, so it is drawn from the well itself. */
private fun Modifier.halo(): Modifier = layout { m, k -> val p = m.measure(k); layout(p.width, p.height, mapOf(CENTER to p[CENTER])) { p.place(0, 0) } }.then(HaloElement)

private object HaloElement : ModifierNodeElement<HaloNode>() { override fun create() = HaloNode(); override fun update(node: HaloNode) {}; override fun hashCode() = 1; override fun equals(other: Any?) = other === this }
private class HaloNode : Modifier.Node(), LayoutModifierNode, DrawModifierNode {
    private var middle = 0
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult { val p = measurable.measure(constraints); middle = p[CENTER]; return layout(p.width, p.height, mapOf(CENTER to middle)) { p.place(0, 0) } }
    override fun ContentDrawScope.draw() {
        val c = Offset(size.width / 2, middle.toFloat()); val d = density
        for (k in 4 downTo 1) drawCircle(Color.White.copy(alpha = .07f), 34 * d, c, style = Stroke((1.5f + k * 4) * d))
        drawCircle(Color.White, 34 * d, c, style = Stroke(1.5f * d)); drawContent()
    }
}

/** From one goal to the next: a dark rail with three arrows, in dp. */
private fun DrawScope.road(p: Offset, q: Offset, r1: Float, r2: Float, color: Color, now: Boolean) {
    val v = q - p; val l = v.getDistance(); if (l < r1 + r2 + 8) return
    val u = v / l; val a = p + u * r1; val b = q - u * r2; val m = (a + b) / 2f; val turn = atan2(u.y, u.x) * 180 / PI.toFloat()
    drawLine(Color.Black, a, b, 9f); drawLine(Color(0xFF2A2C36), a, b, 6f)
    val n = if (l - r1 - r2 > 46) listOf(-14f, 0f, 14f) else listOf(0f)
    n.forEach { z -> val c = m + u * z; rotate(turn, c) { drawPath(Path().apply { moveTo(c.x - 2.5f, c.y - 4); lineTo(c.x + 2, c.y); lineTo(c.x - 2.5f, c.y + 4) }, color, if (now) 1f else .6f, Stroke(2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
}

/** From what feeds a goal to the goal: dots until it is done today, then a line of light. */
private fun DrawScope.wire(p: Offset, q: Offset, r2: Float, color: Color, lit: Float) {
    val v = q - p; val l = v.getDistance(); if (l < 34 + r2) return
    val u = v / l; val a = p + u * 30f; val b = q - u * r2; val bend = l * .08f; val m = (a + b) / 2f + Offset(-u.y, u.x) * bend
    val path = Path().apply { moveTo(a.x, a.y); quadraticTo(m.x, m.y, b.x, b.y) }
    if (lit < 1f) drawPath(path, color, .42f * (1 - lit), Stroke(2f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 6f))))
    if (lit > 0f) { for (k in 3 downTo 1) drawPath(path, color, .10f * lit, Stroke(2f + k * 2.6f, cap = StrokeCap.Round)); drawPath(path, color, .95f * lit, Stroke(2f, cap = StrokeCap.Round)) }
    drawCircle(color, 3f, b, .55f + .45f * lit)
}

// ---- the plate under the graph: what is picked, and what can be done with it ----

@Composable
fun LifeScope.GoalBar(c: Chain, g: GraphState) {
    val link = g.link(c); val moving = g.moving; val retry = g.retry
    val hue = link?.second?.source?.let { Hue.of(it.color) } ?: Hue.YELLOW
    CompositionLocalProvider(LocalAccent provides hue) {
        when {
            moving != null -> Bar("Now tap the goal it should feed.", AnnotatedString(g.word.orEmpty())) { Key("Never mind", kind = Kind.TEXT) { g.moving = null; g.word = null } }
            link != null -> LinkBar(c, g, link.second)
            retry != null -> SlipBar(c, g, retry)
            else -> StepBar(c, g, g.step(c))
        }
    }
    if (g.asking) DateSheet("When would you try again?", c.now.retry, today, maxOf(today, c.now.goal.end ?: today).plusDays(1), { g.picked = null; g.retry = it }, { g.asking = false }, far = true)
}

@Composable
private fun Bar(title: String, words: AnnotatedString, color: Color = Look.ink, keys: @Composable () -> Unit) {
    val text = @Composable { m: Modifier -> Column(m) { Txt(title, style = type.body.copy(fontWeight = FontWeight.SemiBold), color = color); if (words.isNotEmpty()) Txt(words, style = type.meta.copy(fontSize = 13.4.sp, lineHeight = 21.sp)) } }
    if (LocalDesk.current) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { text(Modifier.weight(1f)); Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { keys() } }
    else Column(Modifier.fillMaxWidth().padding(horizontal = 3.dp), Arrangement.spacedBy(11.dp)) { text(Modifier.fillMaxWidth()); Keys { keys() } }
}
private fun bold(before: String, bold: String, after: String) = buildAnnotatedString { append(before); withStyle(SpanStyle(Look.ink, fontWeight = FontWeight.SemiBold)) { append(bold) }; append(after) }

@Composable
private fun LifeScope.LinkBar(c: Chain, g: GraphState, l: Linked) {
    val s = l.source; val task = s.task; val habit = s.habit
    Bar(s.name, AnnotatedString(s.say.replaceFirstChar(Char::uppercase) + "." + s.percent?.let { " $it% in the last 7 days." }.orEmpty())) {
        when (val f = s.feed) {
            is Feed.OfHabit -> { if (habit != null) Key(if (s.done) "Not done" else "Log it", kind = Kind.PALE) { ways.tickHabit(habit) }; Key("Open") { ways.habit(f.id) } }
            is Feed.OfTask -> { if (task != null) Key(if (s.done) "Not done" else "Done", kind = Kind.PALE) { ways.tickTask(task) }; Key("Open") { ways.task(f.id) } }
            is Feed.OfTracker -> { Key("Log it", kind = Kind.PALE) { log(f.tracker) }; Key("Open") { ways.tracker(f.tracker) } }
        }
        if (c.steps.count { !it.passed && !it.place } > 1) Key("Move") { g.moving = l }
        Key("Detach", kind = Kind.TEXT) { hands.detach(l); g.picked = null }
    }
}

/** The quickest way to write something down for [t]. */
private fun LifeScope.log(t: Tracker) = when (t) {
    Tracker.WATER -> life.prefs.cups.firstOrNull()?.let { hands.pour(it.ml, today) } ?: ways.tracker(t)
    Tracker.SLEEP -> ways.tracker(t)
    Tracker.FOOD -> state.open("meal:${life.partNow}")
    Tracker.READING -> life.desk.firstOrNull()?.let { state.open("pages:${it.read.id}") } ?: ways.tracker(t)
    Tracker.MONEY -> state.open("spend")
}

@Composable
private fun LifeScope.StepBar(c: Chain, g: GraphState, s: GoalStep) {
    val at = c.steps.indexOf(s); val picked = g.picked != null; val chain = c.steps.size > 1; val left = s.daysLeft; val pace = remember(ui, s) { ui.goals.pacing(s) }
    val title = s.goal.title + if (!s.passed && left != null && left > 0) ", ${daysWords(left)}" else ""
    val words = when {
        s.passed -> AnnotatedString(s.standing() + ".")
        s.due -> AnnotatedString("The day has come. Did you make it?")
        s.place && !s.current -> AnnotatedString("What all of this is for.")
        s.place -> AnnotatedString("Every step before it is done.")
        !s.current -> AnnotatedString("Opens up after ${c.steps.getOrNull(at - 1)?.goal?.title ?: "the one before"}.")
        pace != null -> bold("Keep today's pace and ${s.short ?: s.goal.title} day comes with ", pace, " more behind you.")
        s.fed.isEmpty() -> AnnotatedString("Nothing feeds it yet.")
        s.percent == null -> AnnotatedString("The first days are still being counted.")
        else -> AnnotatedString("Fed ${s.percent}% in the last 7 days.")
    }
    fun pass() { hands.pass(c, s); g.rest() }
    Bar(title, words, if (s.due) Hue.AMBER.from else Look.ink) {
        if (s.due) { Key(if (s.place) "I'm there" else "Passed it", kind = Kind.PALE) { pass() }; Key("Missed it") { s.retry?.let { g.picked = null; g.retry = it } ?: run { g.asking = true } } }
        else if (!s.place && !s.passed) Key("Attach", kind = Kind.PALE, icon = Icons.plus) { state.open("attach:${s.goal.id}") }
        if (s.current && !s.due && !s.place && s.goal.end != null && s !== c.last) Key("What if I miss it?") { s.retry?.let { g.picked = null; g.retry = it } ?: run { g.asking = true } }
        if (!s.due && (s === c.last || picked && !s.passed && !s.current)) Key("Goal after this", icon = Icons.plus) { state.open("after:${s.goal.id}") }
        if (picked && s.current && s.canPass && !s.due) Key(if (s.place) "I'm there" else if (chain) "Passed it" else "Reached it", kind = Kind.TEXT) { pass() }
    }
}

@Composable
private fun LifeScope.SlipBar(c: Chain, g: GraphState, day: LocalDate) {
    val a = c.now; val dates = remember(c, day) { c.slip(a.goal.id, day) }; val last = c.steps.lastOrNull { UUID.fromString(it.goal.id) in dates && it !== a }
    val end = last?.let { dates.getValue(UUID.fromString(it.goal.id)) }; val date = day.full().substringAfter(' ')
    val head = if (last == null) "${a.goal.title} moves to $date." else "${last.goal.title} moves to ${if (last.place) end!!.placeDate() else end!!.full().substringAfter(' ')}."
    Bar(head, AnnotatedString(if (a.due) "You try again on $date${if (last != null) ", and everything after it moves along" else ""}." else "${a.goal.title} would have to wait for $date${if (last != null) ", and everything after it waits too" else ""}."), Hue.AMBER.from) {
        if (a.due) { Key("Move the dates", kind = Kind.PALE) { hands.moveDates(dates, "Next try: ${day.full()}"); g.rest() }; Key("Another day") { g.asking = true }; Key("Never mind", kind = Kind.TEXT) { g.retry = null } }
        else { Key("Not letting that happen", kind = Kind.PALE) { g.retry = null }; if (a.retry == null) Key("Another day") { g.asking = true } }
    }
}
