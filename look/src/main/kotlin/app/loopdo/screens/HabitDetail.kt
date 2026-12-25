package app.loopdo.screens

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.loopdo.client.habits.CellState
import app.loopdo.client.habits.HabitDetail
import app.loopdo.client.habits.MonthCell
import app.loopdo.client.habits.PauseInfo
import app.loopdo.client.habits.StripCell
import app.loopdo.client.today.short
import app.loopdo.look.DayFace
import app.loopdo.look.DayTile
import app.loopdo.look.Hue
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Lamp
import app.loopdo.look.LocalAccent
import app.loopdo.look.MonthGrid
import app.loopdo.look.MonthHead
import app.loopdo.look.MonthLegend
import app.loopdo.look.Note
import app.loopdo.look.Odometer
import app.loopdo.look.PowerKey
import app.loopdo.look.Txt
import app.loopdo.look.WeekHead
import app.loopdo.look.sunk
import app.loopdo.look.type
import app.loopdo.shared.habit.DayOutcome.PENDING
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

fun lamp(c: StripCell): Lamp = when (c) {
    StripCell.DONE -> Lamp.DONE
    StripCell.MISSED -> Lamp.MISSED
    StripCell.FROZEN -> Lamp.FROZEN
    StripCell.NOT_DUE -> Lamp.NOT_DUE
    StripCell.TODAY -> Lamp.OPEN
}

fun lamp(c: CellState, unverified: Boolean = false): Lamp = when (c) {
    CellState.DONE -> if (unverified) Lamp.ASK else Lamp.DONE
    CellState.MISSED -> Lamp.MISSED
    CellState.FROZEN -> Lamp.FROZEN
    CellState.OFF -> Lamp.NOT_DUE
    CellState.PENDING -> Lamp.OPEN
    CellState.FUTURE -> Lamp.NONE
}

fun words(c: CellState): String = when (c) {
    CellState.DONE -> "done"
    CellState.MISSED -> "missed"
    CellState.FROZEN -> "saved by a freeze"
    CellState.OFF -> "not due"
    CellState.PENDING -> "not done yet"
    CellState.FUTURE -> "still to come"
}

private val LONG = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** What a habit's page can do besides showing it. [feeds] = the goals it feeds, as id and name. */
class HabitWays(val feeds: List<Pair<String, String>> = emptyList(), val onGoal: (String) -> Unit = {}, /** The last day it is off; null = until it is switched on. */ val offUntil: (LocalDate?) -> Unit = {})

/** The key in a habit's header. */
@Composable
fun HabitPower(d: HabitDetail, onPower: () -> Unit) = PowerKey(d.pause == null, d.title, Hue.of(d.color), onClick = onPower)

/** While it is off: what that means, and for how long. */
@Composable
private fun OffBox(d: HabitDetail, p: PauseInfo, today: LocalDate, until: (LocalDate?) -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 20.dp).sunk(16.dp, Color(0xFF0A0B10)).padding(18.dp, 16.dp)) {
    var pick by rememberSaveable { mutableStateOf(false) }
    val from = maxOf(p.from, today); val week = p.from.plusDays(6)
    Txt("${d.title} is off.", style = type.body.copy(fontWeight = FontWeight.Bold))
    val open = !p.started && d.cells.any { it.today && it.state == CellState.PENDING }
    Note((if (open) "Today still counts. From tomorrow there are no reminders and" else "No reminders,") + " nothing counts as missed" + if (d.streak > 0) ", and the ${days(d.streak)} ${if (d.streak == 1) "waits" else "wait"} for you." else ".")
    Keys(Modifier.padding(top = 13.dp)) {
        Key("Until I turn it on", on = p.until == null) { until(null) }
        Key("For a week", on = p.until == week) { until(maxOf(week, from)) }
        Key(p.until?.takeIf { it != week }?.let { "Until ${it.short()}" } ?: "Until a date", on = p.until != null && p.until != week) { pick = true }
    }
    if (pick) DateSheet("Off until", p.until, today, from, { until(it) }, { pick = false })
}

/** One habit's numbers: its days, the streak in large figures, three facts, the month, and what comes next. */
@Composable
fun HabitDetailView(d: HabitDetail, today: LocalDate, ways: HabitWays = HabitWays(), onMonth: (YearMonth) -> Unit) = CompositionLocalProvider(LocalAccent provides Hue.of(d.color)) { Column(Modifier.fillMaxWidth()) {
    Note(d.scheduleLine, Modifier.padding(bottom = 16.dp))
    d.pause?.let { OffBox(d, it, today, ways.offUntil) }
    if (ways.feeds.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(bottom = 17.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        Txt("Feeds", style = type.tiny); ways.feeds.forEach { (id, name) -> Key(name) { ways.onGoal(id) } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Odometer(d.streak.toString(), 2)
        Column { Txt(if (d.streak == 1) "day in a row" else "days in a row"); Note("Best ${d.best}") }
    }
    Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 22.dp), Arrangement.spacedBy(8.dp)) {
        @Composable
        fun fact(value: String, label: String, m: Modifier) = Column(m) { Txt(value, style = type.h2.copy(fontWeight = FontWeight.Bold)); Txt(label, style = type.tiny) }
        fact("${d.freezes} of 2", "freezes held", Modifier.weight(1f))
        fact(d.donePercent?.let { "$it%" } ?: "None yet", "done", Modifier.weight(1f))
        fact("${d.monthDone} of ${d.monthDue}", if (d.month == YearMonth.from(today)) "this month" else "in ${d.month.name(year = false)}", Modifier.weight(1f))
    }
    MonthOf(d, today, onMonth)
    MonthLegend(Hue.of(d.color))
    val next = d.nextDue?.let { n -> "Next: " + when (n) { today -> "today"; today.plusDays(1) -> "tomorrow"; else -> n.short() } + (d.reminder?.let { " at $it" } ?: "") + "." }
    val freeze = d.toNextFreeze?.let { "${count(it, "more done day")} ${if (it == 1) "earns" else "earn"} a freeze." } ?: "Both freezes are held."
    Note(listOfNotNull(next, freeze).joinToString(" "), Modifier.padding(top = 18.dp))
    d.since?.let { Note("Since ${it.format(LONG)}, ${d.totalDone} done.") }
} }

/** The month as tiles, with the month before and after (also by swiping). */
@Composable
private fun MonthOf(d: HabitDetail, today: LocalDate, onMonth: (YearMonth) -> Unit) {
    val before = d.month.minusMonths(1).takeIf { it >= (d.since?.let(YearMonth::from) ?: d.month) }
    val after = d.month.plusMonths(1).takeIf { it <= YearMonth.from(today) }
    val back by rememberUpdatedState { before?.let(onMonth) }
    val forward by rememberUpdatedState { after?.let(onMonth) }
    Column(Modifier.pointerInput(Unit) {
        var dx = 0f
        detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = { if (dx < -32.dp.toPx()) forward() else if (dx > 32.dp.toPx()) back() }) { change, amount -> change.consume(); dx += amount }
    }) {
        MonthHead(d.month.name(year = d.month.year != today.year), "Month before", "Month after", before != null, after != null, { back() }, { forward() })
        WeekHead()
        MonthGrid(d.month.atDay(1).dayOfWeek.value - 1, d.cells) { c -> Day(c, Modifier.weight(1f)) }
        Spacer(Modifier.height(1.dp))
    }
}

@Composable
private fun Day(c: MonthCell, modifier: Modifier) = DayTile(
    c.date.dayOfMonth,
    when (c.state) { CellState.DONE -> DayFace.DONE; CellState.MISSED -> DayFace.MISSED; CellState.FROZEN -> DayFace.FROZEN; else -> DayFace.PLAIN },
    c.today, c.state == CellState.FUTURE, modifier, ask = c.unverified,
    words = "${c.date.short()}, ${words(c.state)}" + if (c.unverified) ", time not proven" else "",
)
