package app.loopdo.screens.life

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.loopdo.client.life.Chain
import app.loopdo.client.life.Feed
import app.loopdo.client.life.GoalDraft
import app.loopdo.client.life.GoalStep
import app.loopdo.client.life.Goals
import app.loopdo.client.life.Source
import app.loopdo.client.life.YearGoal
import app.loopdo.client.life.full
import app.loopdo.client.today.HabitItem
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.short
import app.loopdo.look.Actions
import app.loopdo.look.ChainLine
import app.loopdo.look.Chip
import app.loopdo.look.Dot
import app.loopdo.look.Face
import app.loopdo.look.Field
import app.loopdo.look.Foot
import app.loopdo.look.GoalDisc
import app.loopdo.look.Hue
import app.loopdo.look.Icon
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Lcd
import app.loopdo.look.Look
import app.loopdo.look.MiniShelf
import app.loopdo.look.MiniVials
import app.loopdo.look.Note
import app.loopdo.look.PadGrid
import app.loopdo.look.Part
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Spark
import app.loopdo.look.Stop
import app.loopdo.look.Tile
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.cap
import app.loopdo.look.opens
import app.loopdo.look.stamped
import app.loopdo.look.type
import app.loopdo.screens.DateSheet
import app.loopdo.screens.name
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.life.chains
import app.loopdo.shared.life.jlptIn
import app.loopdo.shared.life.nextJlpt
import io.ktor.client.request.get
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

// Goals: the list with its chains and the four goals of the year, and the sheets that make and change them.

/** The ways out of a life page, to where other things live. */
@Stable
class LifeWays(
    /** A goal's id, or "year:books". */ val goal: (String) -> Unit = {}, val tracker: (Tracker) -> Unit = {}, val habit: (String) -> Unit = {}, val task: (String) -> Unit = {},
    /** One step of a habit, as a tap on its pad. */ val tickHabit: (HabitItem) -> Unit = {}, val tickTask: (TaskItem) -> Unit = {},
)

internal val MONTH_LETTERS = "JFMAMJJASOND".map(Char::toString)
private val MONTH_YEAR = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)

internal fun GoalStep.parts(): List<Part> = fed.filter { it.source.task == null }.map { Part(Hue.of(it.source.color), it.source.week?.share?.toFloat() ?: if (it.source.done) 1f else 0f) }
internal val GoalStep.face get() = when { place -> Face.PLACE; passed -> Face.PASSED; current -> Face.NOW; else -> Face.LATER }
/** In its circle: a short name, how well it is fed, a tick once reached, or its first letters while it waits for its turn. */
internal val GoalStep.letters get() = short ?: when {
    passed -> "\u2713"
    percent != null -> "$percent%"
    current -> "--"
    else -> goal.title.split(' ').filter { it.isNotEmpty() }.let { w -> if (w.size == 1) w[0].take(2) else w.take(2).joinToString("") { it.take(1) } }.uppercase()
}
/** A long chain shows the steps around you, and always where it leads. */
internal fun Chain.seen(): List<GoalStep> { val at = steps.indexOf(now); return if (steps.size <= 6) steps else steps.drop((at - 1).coerceIn(0, steps.size - 5)).take(4).let { l -> if (last in l) l else l + last } }
internal fun stops(seen: List<GoalStep>): List<Stop> = seen.mapIndexed { i, s -> Stop(s.short ?: "${i + 1}", s.goal.end?.format(MONTH_YEAR) ?: if (s.short != null) "" else s.goal.title.cut(12), s.face) }
private fun String.cut(n: Int) = if (length > n) take(n - 1) + "…" else this
/** What stands at a chain's right: the number that is written big, the words after it, and whether its day has come. */
internal fun Chain.nowWords(): Triple<String, String, Boolean> { val left = now.daysLeft; return when {
    finished -> Triple("", "all done", false)
    now.due -> Triple("", "${now.short ?: now.goal.title} is here", true)
    left == null -> Triple("", "no end date", false)
    else -> Triple("$left", " ${if (left == 1) "day" else "days"} to ${now.short?.takeIf { !now.place } ?: now.goal.title.cut(9)}", false)
} }
/** "194 days", "1 day". */
internal fun daysWords(n: Int) = "$n ${if (abs(n) == 1) "day" else "days"}"

@Composable
fun LifeScope.GoalList() {
    val g = ui.goals
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        if (g.chains.isEmpty()) Note("Nothing here yet. Make a goal, then let your habits, trackers and tasks feed it.")
        g.chains.forEach { if (it.steps.size > 1) ChainCard(it) else GoalCard(it.now) }
    }
    Label("This year", "${today.year}")
    PadGrid(g.yearGoals, Modifier.padding(top = 4.dp)) { y, m -> YearTile(y, m) }
}

@Composable
private fun LifeScope.ChainCard(c: Chain) {
    val now = c.now; val seen = remember(c) { c.seen() }; val (big, rest, due) = c.nowWords()
    Column(Modifier.fillMaxWidth().opens("Open") { ways.goal(now.goal.id) }.cap(19.dp, tall = true).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Txt("${c.last.goal.title}, step by step", Modifier.weight(1f), type.pad.copy(fontSize = 15.sp, shadow = stamped()), maxLines = 2)
            Txt(buildAnnotatedString {
                if (due) withStyle(SpanStyle(Look.amber, fontWeight = FontWeight.SemiBold)) { append(rest) }
                else { if (big.isNotEmpty()) withStyle(SpanStyle(Color(0xFFFFE9A8), 20.sp, FontWeight.Bold, letterSpacing = (-.04).em)) { append(big) }; append(rest) }
            }, style = type.meta, maxLines = 1)
        }
        ChainLine(stops(seen), now.parts(),
            c.steps.joinToString(", then ") { s -> s.goal.title + s.date?.let { " by $it" }.orEmpty() }, Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun LifeScope.GoalCard(s: GoalStep) = Row(Modifier.fillMaxWidth().opens("Open") { ways.goal(s.goal.id) }.cap(19.dp, tall = true).padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
    GoalDisc(s.face, s.letters, s.parts(), size = 104.dp, ring = 52f to 8f)
    Column(Modifier.weight(1f)) {
        Txt(s.goal.title, style = type.pad.copy(fontSize = 17.sp, lineHeight = 23.sp, shadow = stamped()), maxLines = 2)
        Txt(s.standing(), style = type.meta, color = if (s.due) Look.amber else Look.dim)
        FlowRow(Modifier.padding(top = 7.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(3.dp)) {
            val steady = s.fed.filter { it.source.task == null }; val tasks = s.fed.size - steady.size
            if (s.fed.isEmpty() && !s.passed) Txt("Nothing connected yet", style = type.meta) else if (steady.isEmpty() && tasks > 0) Txt("$tasks ${if (tasks == 1) "task" else "tasks"}", style = type.meta)
            steady.forEach { l -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Dot(Hue.of(l.source.color), size = 8.dp); Txt(l.source.name, style = type.meta, color = Look.ink, maxLines = 1) } }
        }
    }
}
internal fun GoalStep.standing(): String = when {
    passed -> "Reached on ${goal.passedOn!!.full().substringAfter(' ')}"; goal.end == null -> "No end date"; due -> "The day has come"; else -> "${daysWords(daysLeft!!)} left"
}

private val YEAR_ICON = mapOf(GoalKind.BOOKS to Icons.library, GoalKind.WATER to Icons.drop, GoalKind.SLEEP to Icons.moon, GoalKind.WEIGHT to Icons.scale)

internal fun LifeScope.startYear(k: GoalKind) = hands.yearGoal(k, today.year, when (k) { GoalKind.BOOKS -> 12; GoalKind.WATER -> 800_000; else -> null }, null) { ways.goal("year:${k.key}") }

@Composable
private fun LifeScope.YearTile(y: YearGoal, m: Modifier) {
    val (name, color) = Goals.KIND_LOOK.getValue(y.kind); val hue = Hue.of(color); val g = ui.goals
    if (y.goal == null) return Column(m.opens("Start $name") { startYear(y.kind) }.cap(19.dp, tall = true).heightIn(min = 144.dp).padding(16.dp, 14.dp), Arrangement.spacedBy(2.dp)) {
        Txt(name, style = type.pad.copy(fontSize = 15.sp, shadow = stamped())); Txt("Start this one", style = type.meta); Spacer(Modifier.weight(1f)); Icon(Icons.plus, hue.from, Modifier.align(Alignment.End), 24.dp)
    }
    Tile(m.opens("Open $name") { ways.goal("year:${y.kind.key}") }, PaddingValues(6.dp)) {
        Lcd(hue, name, y.head, Modifier.fillMaxWidth().weight(1f).heightIn(min = 130.dp), y.sub, 19.5f, smallUnits = false) {
            when (y.kind) {
                GoalKind.BOOKS -> { val b = remember(life) { life.shelfOf(today.year).map { it.book.bound() } }; MiniShelf(b, ((y.goal!!.target ?: 12).toInt() - b.size).coerceAtLeast(0)) }
                GoalKind.WATER -> { val l = remember(ui) { g.litersByMonth(today.year) }; MiniVials(l.map { (it / maxOf(1.0, l.max() * 1.02)).toFloat() }, hue) }
                GoalKind.SLEEP -> { val l = remember(ui) { g.sleepByMonth(today.year) }; Spark(l.map { v -> v?.let { (it - 300) / 240f } }, hue, height = 32.dp) }
                else -> Icon(Icons.scale, hue.from, Modifier.align(Alignment.End), 34.dp)
            }
        }
    }
}

// ---- making and changing ----

/** By when: none, the JLPT's next test when the name says so, or a day of one's own. */
@Composable
private fun LifeScope.EndKeys(title: String, end: LocalDate?, after: LocalDate?, onEnd: (LocalDate?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val test = remember(title, after) { jlptIn(title)?.let { nextJlpt(maxOf(after ?: today, today)) } }
    Keys {
        Key("No end date", on = end == null) { onEnd(null) }
        test?.let { Key("Next test, ${it.full().substringAfter(' ')}", on = end == it) { onEnd(it) } }
        Key(if (end != null && end != test) end.full() else "Pick a date", on = end != null && end != test) { open = true }
    }
    if (open) DateSheet("By when?", end, today, today, onEnd, { open = false }, far = true)
}

@Composable
private fun KindKeys(place: Boolean, onPlace: (Boolean) -> Unit) = Field("What is it?") {
    Keys { Key("A goal", on = !place) { onPlace(false) }; Key("A place", on = place) { onPlace(true) } }
    if (place) Note("The sun at the end of the road. The steps before it feed it.", Modifier.padding(top = 9.dp))
}

private fun draft(title: String, place: Boolean, end: LocalDate?, after: String?, feeds: List<Feed>) =
    GoalDraft(title, if (place) GoalKind.PLACE else GoalKind.GOAL, end, after, jlptIn(title).takeIf { !place }, feeds.takeIf { !place }.orEmpty())

private val DATE = Saver<LocalDate?, String>({ it?.toString().orEmpty() }, { it.ifEmpty { null }?.let(LocalDate::parse) })

/** A new goal, from nothing: the four ready ones of the year, or one of your own. */
@Composable
fun LifeScope.GoalNew(onClose: () -> Unit) {
    val g = ui.goals; val scope = this
    var title by rememberSaveable { mutableStateOf("") }; var place by rememberSaveable { mutableStateOf(false) }; var end by rememberSaveable(stateSaver = DATE) { mutableStateOf(null) }
    var after by rememberSaveable { mutableStateOf<String?>(null) }; var feeds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    fun go() { if (title.isNotBlank()) hands.createGoal(draft(title, place, end, after, g.sources.filter { it.key in feeds }.map { it.feed })) { onClose(); ways.goal(it) } }
    Label("Ready made", "with their own log screen", first = true)
    PadGrid(g.yearGoals) { y, m ->
        val hue = Hue.of(Goals.KIND_LOOK.getValue(y.kind).second)
        Column(m.opens("Open") { onClose(); if (y.goal == null) scope.startYear(y.kind) else ways.goal("year:${y.kind.key}") }.cap(19.dp, tall = true).padding(14.dp, 13.dp), Arrangement.spacedBy(2.dp)) {
            Icon(YEAR_ICON.getValue(y.kind), hue.from, Modifier.padding(bottom = 5.dp), 26.dp)
            Txt(when (y.kind) { GoalKind.BOOKS -> "Books this year"; GoalKind.WATER -> "Water this year"; GoalKind.SLEEP -> "Hours of sleep"; else -> "Weight, 1 Jan to 1 Jan" }, style = type.key.copy(shadow = stamped()))
            Txt(if (y.goal != null) "Already running" else "Start", style = type.meta)
        }
    }
    Label("Or your own")
    Field("What do you want?") { Well(title, { title = it }, "Run a 10k, learn guitar...", onDone = ::go) }
    if (g.ends.isNotEmpty()) Field("Does it come after another goal?") {
        Keys { Key("No, on its own", on = after == null) { after = null }; g.ends.forEach { e -> Key("After ${e.title}", on = after == e.id) { after = e.id } } }
    }
    KindKeys(place) { place = it }
    Field("By when") { EndKeys(title, end, g.ends.firstOrNull { it.id == after }?.end) { end = it } }
    if (!place) Field("What gets you there?") { SourceChips(feeds.toSet()) { s, on -> feeds = if (on) feeds + s.key else feeds - s.key } }
    Actions { Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key("Create", kind = Kind.PALE, enabled = title.isNotBlank(), onClick = ::go) }
}

@Composable
private fun LifeScope.SourceChips(on: Set<String>, onChange: (Source, Boolean) -> Unit) = Keys { ui.goals.sources.forEach { s -> Chip(s.name, Hue.of(s.color), s.key in on) { onChange(s, s.key !in on) } } }

@Composable
internal fun LifeScope.NewGoalSheet(onClose: () -> Unit) = Sheet("New goal", onClose, width = 560.dp) { SheetTitle("New goal"); GoalNew(onClose) }

@Composable
internal fun LifeScope.AfterSheet(id: String, onClose: () -> Unit) = Sheet("Next goal", onClose) {
    val before = ui.goals.chainOf(id)?.get(id)?.goal
    if (before == null) { LaunchedEffect(Unit) { onClose() }; return@Sheet }
    var title by rememberSaveable { mutableStateOf("") }; var place by rememberSaveable { mutableStateOf(false) }; var end by rememberSaveable(stateSaver = DATE) { mutableStateOf(null) }
    fun go() { if (title.isNotBlank()) hands.createGoal(draft(title, place, end, id, emptyList())) { onClose() } }
    SheetTitle("What comes after ${before.title}?")
    Field("Goal") { Well(title, { title = it }, "Name of the next goal", field = rememberFirstField(), onDone = ::go) }
    KindKeys(place) { place = it }
    Field("By when") { EndKeys(title, end, before.end) { end = it } }
    Foot { Actions { Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key("Add to the chain", kind = Kind.PALE, enabled = title.isNotBlank(), onClick = ::go) } }
}

@Composable
internal fun LifeScope.EditGoalSheet(id: String, onClose: () -> Unit) = Sheet("Change the goal", onClose) {
    val g = remember(id) { ui.goals.chainOf(id)?.get(id)?.goal }
    if (g == null) { LaunchedEffect(Unit) { onClose() }; return@Sheet }
    var title by rememberSaveable { mutableStateOf(g.title) }; var end by rememberSaveable(stateSaver = DATE) { mutableStateOf(g.end) }
    fun go() { if (title.isNotBlank()) { hands.editGoal(g, title, end); onClose() } }
    SheetTitle("Change it")
    Field("Goal") { Well(title, { title = it }, "Name of the goal", onDone = ::go) }
    Field("By when") { EndKeys(title, end, null) { end = it } }
    Foot { Actions { Key("Delete", kind = Kind.HOT_TEXT) { hands.removeGoal(g) {}; onClose() }; Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key("Save", kind = Kind.PALE, enabled = title.isNotBlank(), onClick = ::go) } }
}

/** What feeds a goal: tapping connects it at once, tapping again lets it go. */
@Composable
internal fun LifeScope.AttachSheet(id: String, onClose: () -> Unit) = Sheet("Attach", onClose) {
    val s = ui.goals.chainOf(id)?.get(id)
    if (s == null) { LaunchedEffect(Unit) { onClose() }; return@Sheet }
    val linked = s.fed.associateBy { it.source.key }; val mine = s.fed.mapNotNull { l -> l.source.takeIf { it.task != null } }
    // What was shown stays where it is, also after it has been connected.
    val free = remember(id) { ui.goals.freeTasks.take(8) }; var more by rememberSaveable { mutableStateOf("") }
    fun turn(x: Source, on: Boolean) = if (on) hands.attach(id, listOf(x.feed)) else linked[x.key]?.let(hands::detach) ?: Unit
    fun go() { if (more.isNotBlank()) hands.attachNewTask(id, more); onClose() }
    SheetTitle("Attach to ${s.goal.title}")
    Label("Habits and trackers", first = true); SourceChips(linked.keys, ::turn)
    Label("Tasks")
    Keys { (mine.filter { m -> free.none { it.key == m.key } } + free).forEach { t -> Chip(t.name, Hue.GREEN, t.key in linked, square = true) { turn(t, t.key !in linked) } } }
    Well(more, { more = it }, "Or write a new task", Modifier.padding(top = 14.dp), onDone = ::go)
    Foot { Actions { Spacer(Modifier.weight(1f)); Key("Done", kind = Kind.PALE, onClick = ::go) } }
}
