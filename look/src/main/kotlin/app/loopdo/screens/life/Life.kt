package app.loopdo.screens.life

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.loopdo.client.life.Feed
import app.loopdo.client.life.LifeHands
import app.loopdo.client.life.LifeUi
import app.loopdo.client.life.MonthGraph
import app.loopdo.client.life.day
import app.loopdo.look.Actions
import app.loopdo.look.Graph
import app.loopdo.look.Hue
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Line
import app.loopdo.look.LocalAccent
import app.loopdo.look.LocalDesk
import app.loopdo.look.Note
import app.loopdo.look.Odometer
import app.loopdo.look.RoundKey
import app.loopdo.look.ThreeFacts
import app.loopdo.look.Txt
import app.loopdo.look.accent
import app.loopdo.look.area
import app.loopdo.look.bars
import app.loopdo.look.type
import app.loopdo.look.weeks
import app.loopdo.screens.DateSheet
import app.loopdo.screens.days
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Tracker
import io.ktor.client.request.get
import java.time.LocalDate
import kotlinx.coroutines.delay

// The five pages of what you track: water, sleep, food, library, money. Each is written once, as a few blocks; the
// phone shows them under each other, the laptop side by side ([LifePage]).

/** What is open on a life page: the day that is looked at, and the sheet above it ("cups", "meal:2", "book:<id>"). */
@Stable
class LifeState(day: String? = null, sheet: String? = null) {
    private var other by mutableStateOf(day?.let(LocalDate::parse))
    var sheet by mutableStateOf(sheet)
    /** The book that has just been finished: it slides into its shelf. */
    var arrived by mutableStateOf<String?>(null)
    /** The day the page shows; null = today, also after midnight. */
    fun day(today: LocalDate): LocalDate = other?.takeIf { it < today } ?: today
    fun look(d: LocalDate, today: LocalDate) { other = d.takeIf { it < today } }
    fun open(sheet: String) { this.sheet = sheet }
    fun close() { sheet = null }

    companion object { val Saver = listSaver<LifeState, String>({ listOf(it.other?.toString().orEmpty(), it.sheet.orEmpty()) }, { LifeState(it[0].ifEmpty { null }, it[1].ifEmpty { null }) }) }
}

@Composable
fun rememberLifeState(): LifeState = rememberSaveable(saver = LifeState.Saver) { LifeState() }

/** Everything a block needs: what there is, what can be done, what is open. */
@Stable
class LifeScope(val ui: LifeUi, val hands: LifeHands, val state: LifeState, val ways: LifeWays = LifeWays()) {
    val life get() = ui.life
    val today get() = life.today
    val day get() = state.day(today)
}

/** A page: its words, its keys, and its blocks in [columns], which the phone shows one after the other ([order] when that is another one). */
class LifePage(
    val title: String, /** The laptop's second line. */ val sub: String, val hue: Hue,
    val right: List<LifeKey>, /** The phone's round key at the bottom. */ val add: LifeKey? = null,
    val shares: List<Float>, val columns: List<@Composable ColumnScope.() -> Unit>,
    val phone: (@Composable ColumnScope.() -> Unit)? = null,
)
class LifeKey(val label: String, val sheet: String, val pale: Boolean = false, /** The phone has no room for the whole name. */ val short: String = label)

val TRACKER_HUE = mapOf(Tracker.WATER to Hue.BLUE, Tracker.SLEEP to Hue.VIOLET, Tracker.FOOD to Hue.ORANGE, Tracker.READING to Hue.PINK, Tracker.MONEY to Hue.TEAL)

fun LifeScope.page(t: Tracker): LifePage = when (t) {
    Tracker.WATER -> waterPage(); Tracker.SLEEP -> sleepPage(); Tracker.FOOD -> foodPage(); Tracker.READING -> libraryPage(); Tracker.MONEY -> moneyPage()
}

// ---- pieces the pages share ----

/** Which day is looked at, with a way to the days before it: any of them can still be filled in. */
@Composable
internal fun LifeScope.DayRow(right: String? = null, first: Boolean = false, name: String = life.dayName(day)) = Row(
    Modifier.fillMaxWidth().padding(top = if (first) 2.dp else 14.dp, bottom = if (first) 9.dp else 2.dp)
        // At the top of a page its words stand as high as every other section's; its keys are taller than they are.
        .then(if (first) Modifier.height(24.dp).wrapContentHeight(unbounded = true) else Modifier), Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
) {
    Txt(name, Modifier.weight(1f).semantics { heading() }, type.label)
    right?.let { Txt(it, Modifier.padding(end = 4.dp), type.meta) }
    RoundKey(Icons.back, "The day before", flat = true) { state.look(day.minusDays(1), today) }
    RoundKey(Icons.fwd, "The day after", enabled = day < today, flat = true) { state.look(day.plusDays(1), today) }
}

/** "20 Dec" inside a sentence, "today" when it is. */
internal fun LifeScope.onDay(d: LocalDate = day): String = if (d == today) "today" else "on ${life.dayName(d).replaceFirstChar(Char::lowercase)}"

/** The goals this feeds, each a way to it. */
@Composable
internal fun LifeScope.Feeds(t: Tracker) {
    val goals = remember(ui) { ui.goals.fedBy(Feed.OfTracker(t)) }
    val year = remember(ui) { ui.goals.yearGoals.firstOrNull { it.kind == (when (t) { Tracker.WATER -> GoalKind.WATER; Tracker.SLEEP -> GoalKind.SLEEP; Tracker.READING -> GoalKind.BOOKS; else -> null }) } }
    if (goals.isEmpty() && year?.goal == null) return
    FlowRow(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Txt("Feeds", style = type.tiny)
        year?.let { y -> if (y.goal != null) Key("This year") { ways.goal("year:${y.kind.key}") } }
        goals.forEach { g -> Key(g.title) { ways.goal(g.id) } }
    }
}

/** A month as one line of light, with what stands under it. */
@Composable
internal fun MonthLight(g: MonthGraph, hue: Hue, over: Boolean = false) {
    Graph(g.head, g.sub, words = "${g.head} ${g.sub}. ${g.targetWords}") { w, h -> area(w, h, g.values, hue, g.max, g.before, g.target, g.targetWords, over, g.days) { g.tips[it] } }
    Under(g)
}

/** A month as bars, one a day. */
@Composable
internal fun MonthBars(g: MonthGraph, hue: Hue) {
    Graph(g.head, g.sub, words = "${g.head} ${g.sub}. ${g.targetWords}") { w, h -> bars(w, h, g.values.map { v -> v?.let(::listOf) }, listOf(hue), g.max, g.target, g.targetWords, g.days, weeks(g.days)) { g.tips[it] } }
    Under(g)
}

@Composable
private fun Under(g: MonthGraph) {
    if (g.facts.size == 3) ThreeFacts(g.facts[0], g.facts[1], g.facts[2])
    g.note?.let { Note(it, Modifier.padding(top = if (g.facts.isEmpty()) 4.dp else 12.dp)) }
}

// ---- sheets ----

/** The sheet that is open, if any. */
@Composable
fun LifeScope.LifeSheets() {
    val (name, id) = (state.sheet ?: return).let { it.substringBefore(':') to it.substringAfter(':', "") }
    val close = state::close
    when (name) {
        "other" -> OtherAmount(close); "cups" -> CupsSheet(close); "drink" -> DrinkSheet(id, close)
        "promise" -> PromiseSheet(close)
        "meal" -> MealSheet(id.toInt(), close); "editmeal" -> EditMealSheet(id, close); "foodtarget" -> FoodTargetSheet(close)
        "pages" -> PagesSheet(id, close); "book" -> BookSheet(id, close); "addbook" -> BookEditor(null, close); "editbook" -> BookEditor(id, close); "pagestarget" -> PagesTargetSheet(close)
        "newgoal" -> NewGoalSheet(close); "attach" -> AttachSheet(id, close); "after" -> AfterSheet(id, close); "editgoal" -> EditGoalSheet(id, close)
        "spend" -> SpendSheet(close); "spent" -> SpentSheet(id, close); "editspend" -> EditSpendSheet(id, close); "money" -> MoneySheet(close); "friendnew" -> NewFriendSheet(close); "friend" -> FriendSheet(id, close); "editfriend" -> EditFriendSheet(id) { state.open("friend:$id") }; "settle" -> SettleSheet(id, close); "paid" -> PaidSheet(id, close)
        "currencies" -> CurrencySheet { state.open("money") }; "category" -> CategorySheet(id) { state.open("money") }
    }
}

/** The day something is written down for: a key that opens the days before today. */
@Composable
internal fun LifeScope.WhenLine(day: LocalDate, first: Boolean = false, onDay: (LocalDate) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Line("Day", Modifier.padding(top = 8.dp), first = first) { Key(life.dayName(day), after = Icons.fwd) { open = true } }
    if (open) DateSheet("Which day?", day, today, today.minusYears(5), onDay, { open = false }, latest = today)
}

/** A number with a key on each side, and what it counts. */
@Composable
internal fun TargetStepper(value: Long, unit: String, step: Long, range: LongRange, onChange: (Long) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    // Several quick taps count from what was tapped last, not from what has been saved; only the number it stops at is written.
    var now by remember(value) { mutableLongStateOf(value) }; val save by rememberUpdatedState(onChange); val stored by rememberUpdatedState(value)
    LaunchedEffect(now) { if (now != stored) { delay(350); save(now) } }
    val leave by rememberUpdatedState { if (now != stored) save(now) }
    DisposableEffect(Unit) { onDispose { leave() } }
    fun go(by: Long) { now = (now + by).coerceIn(range) }
    RoundKey(Icons.minus, "Less", enabled = now > range.first, goesOn = true) { go(-step) }
    Odometer("$now")
    if (unit.isNotEmpty()) Txt(unit, style = type.meta)
    RoundKey(Icons.plus, "More", enabled = now < range.last, goesOn = true) { go(step) }
}

@Composable
internal fun Done(onClose: () -> Unit) = Actions { Spacer(Modifier.weight(1f)); Key("Done", kind = Kind.PALE, onClick = onClose) }

/** The laptop starts typing at once; on the phone the keyboard waits for a tap, unless [always]. */
@Composable
internal fun rememberFirstField(always: Boolean = true): Modifier {
    val f = remember { FocusRequester() }; val desk = LocalDesk.current
    LaunchedEffect(Unit) { if (always || desk) { delay(80); runCatching { f.requestFocus() } } }
    return Modifier.focusRequester(f)
}
