package app.loopdo.screens.life

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.SpanStyle
import java.time.format.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.loopdo.client.life.Goal
import app.loopdo.client.life.Goals
import app.loopdo.client.life.WeighIn
import app.loopdo.client.life.day
import app.loopdo.client.life.hours
import app.loopdo.client.life.kilos
import app.loopdo.client.life.num
import app.loopdo.client.life.weightChange
import app.loopdo.look.Actions
import app.loopdo.look.CASE_SIDES
import app.loopdo.look.Case
import app.loopdo.look.Fact
import app.loopdo.look.Graph
import app.loopdo.look.Hue
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Lcd
import app.loopdo.look.Line
import app.loopdo.look.LocalDesk
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Progress
import app.loopdo.look.RoundKey
import app.loopdo.look.Shelf
import app.loopdo.look.Tape
import app.loopdo.look.Txt
import app.loopdo.look.Vials
import app.loopdo.look.area
import app.loopdo.look.bars
import app.loopdo.look.boards
import app.loopdo.look.type
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Tracker
import java.time.Month
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// The four goals of a year, each with its own way to write things down: books, water, sleep, weight.

/** A year goal's page: the laptop puts its two parts side by side, the phone one under the other. */
class YearPage(val title: String, val hue: Hue, val main: @Composable ColumnScope.() -> Unit, val more: @Composable ColumnScope.() -> Unit)

fun LifeScope.yearPage(k: GoalKind): YearPage {
    val g = goalOf(k); val hue = Hue.of(Goals.KIND_LOOK.getValue(k).second)
    val title = when (k) { GoalKind.BOOKS -> "${g?.target ?: 12} books this year"; GoalKind.WATER -> "${num((g?.target ?: 800_000) / 1000)} L this year"; GoalKind.SLEEP -> "Sleep this year"; else -> "Weight, once a year" }
    if (g == null) return YearPage(title, hue, { Note("Not started this year."); Actions { Key("Start it", kind = Kind.PALE) { startYear(k) } } }, {})
    return when (k) {
        GoalKind.BOOKS -> YearPage(title, hue, { BooksYear(g) }, { BooksPace(g) })
        GoalKind.WATER -> YearPage(title, hue, { WaterYear(g) }, { WaterMonths(g) })
        GoalKind.SLEEP -> YearPage(title, hue, { SleepYear() }, { SleepAll() })
        else -> YearPage(title, hue, { WeightYear(g) }, { EatenBetween(g) })
    }
}

/** This year's; for the weight last year's, until the new one is started. */
private fun LifeScope.goalOf(k: GoalKind): Goal? = ui.goals.yearRow(k) ?: ui.goals.yearRow(k, today.year - 1)?.takeIf { k == GoalKind.WEIGHT && ui.goals.weighed(it, false) != null }
    .let { now -> if (k == GoalKind.WEIGHT) ui.goals.yearGoals.first { it.kind == k }.goal ?: now else now }

@Composable
private fun Big(hue: Hue, label: String, value: String, note: String, modifier: Modifier = Modifier, part: Float? = null) =
    Lcd(hue, label, value, modifier.fillMaxWidth(), note, 36.8f, words = 1.13f, pad = PaddingValues(17.dp, 14.dp, 17.dp, 15.dp), under = part?.let { p -> { Spacer(Modifier.height(8.dp)); Progress(p, hue, height = 7.dp) } })
@Composable
private fun RowScope.Half(hue: Hue, label: String, value: String, note: String, shut: Boolean = false) =
    Lcd(hue, label, value, Modifier.weight(1f).fillMaxHeight().alpha(if (shut) .6f else 1f), note, 25.6f, light = !shut, smallUnits = false, words = 1.13f, pad = PaddingValues(17.dp, 14.dp, 14.dp, 15.dp))

private fun LifeScope.leftWords() = when (val n = ui.goals.daysLeftInYear) { 0 -> "last day"; 1 -> "1 day left"; else -> "$n days left" }

@Composable
private fun LifeScope.BooksYear(g: Goal) {
    val n = (g.target ?: 12).toInt(); val shelf = remember(life) { life.shelfOf(today.year).map { it.book.bound(it.read.id) } }; val d = shelf.size; val togo = n - d; val days = ui.goals.daysLeftInYear.coerceAtLeast(1); val front = life.desk.firstOrNull()
    Big(Hue.PINK, if (togo > 0) "$togo to go, ${leftWords()}" else "You made it", "$d of $n", when {
        togo <= 0 -> "Everything from here is a bonus."
        togo == 1 && front != null -> { val p = front.book.pages - front.at; "${front.book.title}: $p pages left, ${(p + days - 1) / days} a day gets you there" }
        days >= togo -> "That's a book every ${daysWords(days / togo)}."
        else -> "Every one more still counts."
    }, part = d / n.toFloat())
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        val room = maxWidth.value - CASE_SIDES
        Case { boards(shelf, room, plate = "${today.year}" to "$d of $n", places = togo.coerceIn(0, 40)).forEach { Shelf(it, 1f, state.arrived) { b -> state.open("book:${b.book}") } } }
    }
    front?.let { b -> Keys(Modifier.padding(top = 16.dp)) { Key("Pages", kind = Kind.PALE, icon = Icons.plus) { state.open("pages:${b.read.id}") }; Key("Finished it") { hands.finish(b) { state.arrived = b.read.id } } } }
}

/** A number of the goal itself, with its keys at the right of the line. */
@Composable
private fun StepLine(label: String, value: String, first: Boolean = false, less: Boolean = true, more: Boolean = true, onStep: (Int) -> Unit) = Line(label, first = first) {
    RoundKey(Icons.minus, "Less", enabled = less) { onStep(-1) }; Txt(value, Modifier.widthIn(min = 62.dp), type.key, align = TextAlign.Center, maxLines = 1); RoundKey(Icons.plus, "More", enabled = more) { onStep(1) }
}

@Composable
private fun LifeScope.BooksPace(g: Goal) {
    val shelf = life.shelfOf(today.year); val n = (g.target ?: 12).toInt()
    Label("Your pace", first = LocalDesk.current)
    Fact("A book every", if (shelf.isEmpty()) "--" else daysWords((today.dayOfYear.toDouble() / shelf.size).roundToInt().coerceAtLeast(1)), first = true)
    Fact("Pages this year", num(shelf.sumOf { it.book.pages.toLong() }))
    StepLine("Goal", "$n", less = n > 1, more = n < 365) { hands.yearGoal(GoalKind.BOOKS, today.year, n + it.toLong(), null) }
}

@Composable
private fun LifeScope.WaterYear(g: Goal) {
    val months = remember(ui) { ui.goals.litersByMonth(today.year) }; val all = months.sum(); val aim = (g.target ?: 800_000) / 1000; val togo = aim - all; val days = ui.goals.daysLeftInYear.coerceAtLeast(1)
    val usual = remember(life) { (1L..30).mapNotNull { life.drunk[today.minusDays(it)]?.takeIf { ml -> ml > 0 } }.let { if (it.isEmpty()) null else it.average() / 1000 } }
    fun l(x: Double) = "%.1f\u00A0L".format(Locale.ENGLISH, x)
    Big(Hue.BLUE, if (togo > 0) "${num(ceil(togo).toLong())} L to go, ${leftWords()}" else "You made it", "${num(all.roundToLong())} L", if (togo / days > 6 && usual != null) "At your usual ${l(usual)} a day you end the year at ${num((all + usual * days).roundToLong())} L." else if (togo > 0) "That's ${l(togo / days)} a day." + usual?.let { " You usually drink ${l(it)}." }.orEmpty() else "The rest is extra.", part = (all / aim).toFloat())
    val top = maxOf(1.0, months.max() * 1.05)
    Vials(months.map { (it / top).toFloat() }, MONTH_LETTERS, today.monthValue - 1, "Water by month, ${num(all.roundToLong())} liters", Modifier.padding(top = 20.dp))
    Cups()
}

@Composable
private fun LifeScope.WaterMonths(g: Goal) {
    val months = remember(ui) { ui.goals.litersByMonth(today.year) }; val best = months.max(); val names = Month.entries.map { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }; val aim = (g.target ?: 800_000) / 1000
    Label("By month", first = LocalDesk.current)
    Graph("${best.roundToInt()} L", if (best > 0) "best month, ${names[months.indexOf(best)]}" else "no water yet") { w, h ->
        bars(w, h, months.map { listOf(it.toFloat()) }, listOf(Hue.BLUE), maxOf(1f, best.toFloat() * 1.15f), at = letters(), dim = { it == today.monthValue - 1 }) { "${months[it].roundToInt()} L" to names[it] }
    }
    Note("Days you don't log are just blank. They never count against you.", Modifier.padding(top = 13.dp, bottom = 8.dp))
    StepLine("Goal", "${num(aim)} L", first = true, less = aim > 50, more = aim < 3000) { hands.yearGoal(GoalKind.WATER, today.year, (aim + it * 10) * 1000, null) }
}
private fun letters() = MONTH_LETTERS.withIndex().associate { it.index to it.value }

@Composable
private fun LifeScope.SleepYear() {
    val said = life.target(Tracker.SLEEP).toInt(); val real = remember(ui) { ui.goals.sleepAverage(today.year) }; val off = real?.minus(said)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = 22.dp), Arrangement.spacedBy(12.dp)) {
        Half(Hue.VIOLET, "You said", hours(said), "every night")
        Half(Hue.MAGENTA, "You really sleep", real?.let(::hours) ?: "--", when { off == null -> "no nights yet"; off == 0 -> "just as you said"; else -> "${if (abs(off) < 60) "${abs(off)} min" else hours(abs(off))} ${if (off < 0) "short" else "over"}" })
    }
    Night()
}

@Composable
private fun LifeScope.SleepAll() {
    val all = remember(ui) { ui.goals.sleptMinutes(today.year) }; val months = remember(ui) { ui.goals.sleepByMonth(today.year) }; val best = months.filterNotNull().maxOrNull(); val said = life.target(Tracker.SLEEP).toInt(); val names = Month.entries.map { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }
    Label("All of it", first = LocalDesk.current)
    Big(Hue.VIOLET, "Asleep in ${today.year}", "${num(all / 60L)} hours", (all / 1440).let { if (it == 1) "That is one whole day." else "That is $it whole days." })
    Label("By month", "average night")
    Graph(best?.let(::hours) ?: "No nights yet", best?.let { "best month, ${names[months.indexOf(it)]}" }.orEmpty()) { w, h ->
        bars(w, h, months.map { v -> v?.let { listOf(it.toFloat()) } }, listOf(Hue.VIOLET), maxOf(560f, (best ?: 0) * 1.1f), said.toFloat(), "You said ${hours(said)}", at = letters(), dim = { it == today.monthValue - 1 }) { (months[it]?.let(::hours) ?: "Nothing written down") to names[it] }
    }
    Spacer(Modifier.height(6.dp))
    StepLine("What you promise", hours(said), first = true, less = said > 240, more = said < 660) { hands.target(Tracker.SLEEP, said + it * 15L) }
}

@Composable
private fun LifeScope.WeightYear(g: Goal) {
    val year = g.year ?: today.year; val a = ui.goals.weighed(g, false); val b = ui.goals.weighed(g, true); val opens = ui.goals.opensIn(g); val asks = a == null || b == null && opens <= 0
    fun day(w: WeighIn?, y: Int) = w?.let { "${it.on.day()} ${it.on.year}" } ?: "1 Jan $y"
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
        Half(Hue.ORANGE, a?.let { day(it, year) } ?: "The start", a?.let { kilos(it.grams) } ?: "??.?", if (a == null) "today is the day" else "kg, where you started")
        Half(Hue.ORANGE, day(b, year + 1), b?.let { kilos(it.grams) } ?: "??.?", when { a != null && b != null -> weightChange(a.grams, b.grams); opens <= 0 -> "today is the day"; opens == 1 -> "opens tomorrow"; else -> "opens in $opens days" }, shut = b == null && opens > 0)
    }
    if (asks) {
        val old = a ?: ui.goals.yearRow(GoalKind.WEIGHT, year - 1)?.let { ui.goals.weighed(it, true) ?: ui.goals.weighed(it, false) }
        var grams by rememberSaveable(g.id, a == null) { mutableIntStateOf((old?.grams ?: 70_000) / 100 * 100) }
        Label("Step on the scale", "drag the tape")
        Tape(grams, RANGE, "${kilos(grams)} kg on the scale") { grams = it }
        Actions(Modifier.padding(top = 0.dp)) {
            RoundKey(Icons.minus, "100 g less", enabled = grams > RANGE.first) { grams -= 100 }; RoundKey(Icons.plus, "100 g more", enabled = grams < RANGE.last) { grams += 100 }
            Spacer(Modifier.weight(1f)); Key("Save my weight", kind = Kind.PALE) { hands.weigh(g, grams, end = a != null) }
        }
    } else if (b != null) {
        Txt(buildAnnotatedString { append("One year, two numbers. The next one starts at "); withStyle(SpanStyle(Look.ink, fontWeight = FontWeight.SemiBold)) { append("${kilos(b.grams)} kg") }; append(".") }, Modifier.padding(top = 16.dp), type.meta.copy(lineHeight = 21.sp))
        if (year < today.year) Keys(Modifier.padding(top = 14.dp)) { Key("Start ${today.year}", kind = Kind.PALE) { startYear(GoalKind.WEIGHT) } }
    } else Note("You weigh in once, then forget the scale for a year. In between, only the food log speaks.", Modifier.padding(top = 16.dp))
    Label("I want it to")
    Keys { listOf("down" to "Go down", "stay" to "Stay", "up" to "Go up").forEach { (k, l) -> Key(l, on = g.direction == k) { hands.yearGoal(GoalKind.WEIGHT, year, null, k) } } }
}
private val RANGE = 25_000..300_000

@Composable
private fun LifeScope.EatenBetween(g: Goal) {
    val year = g.year ?: today.year; val v = remember(ui, year) { ui.goals.kcalByMonth(year) }; val known = v.filterNotNull(); val aim = life.target(Tracker.FOOD); val names = Month.entries.map { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }
    Label("What you ate in between", "average day", first = LocalDesk.current)
    val from = names[v.indexOfFirst { it != null }.coerceAtLeast(0)]; val to = names[v.indexOfLast { it != null }.coerceAtLeast(0)]
    Graph(when (known.size) { 0 -> "No food yet"; 1 -> "${num(known[0].toLong())} kcal"; else -> "${num(known.first().toLong())} to ${num(known.last().toLong())}" }, when (known.size) { 0 -> ""; 1 -> "a day in $from"; else -> "kcal a day, $from to $to" }) { w, h ->
        val most = maxOf(aim * 1.23f, (known.maxOrNull() ?: 0) * 1.17f); val read = { i: Int -> (v.getOrNull(i)?.let { "${num(it.toLong())} kcal" } ?: "Nothing written down") to "a day in ${names[i]}" }
        // A line needs two months; the first one stands alone as a bar.
        if (known.size > 1) area(w, h, v.take(v.indexOfLast { it != null } + 1).map { it?.toFloat() }, Hue.ORANGE, most, lim = aim.toFloat(), limWords = "Target ${num(aim)}", n = 12, at = letters(), read = read)
        else bars(w, h, v.map { x -> x?.let { listOf(it.toFloat()) } }, listOf(Hue.ORANGE), most, aim.toFloat(), "Target ${num(aim)}", 12, letters(), read = read)
    }
}
