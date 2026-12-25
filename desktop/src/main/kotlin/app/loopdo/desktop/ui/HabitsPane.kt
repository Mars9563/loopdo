package app.loopdo.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.loopdo.client.habits.CellState
import app.loopdo.client.habits.HabitsData
import app.loopdo.client.habits.habitDetail
import app.loopdo.look.Hue
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.LampDot
import app.loopdo.look.Meter
import app.loopdo.look.Note
import app.loopdo.look.Txt
import app.loopdo.look.type
import app.loopdo.screens.HabitDetailView
import app.loopdo.screens.HabitListUi
import app.loopdo.screens.HabitPower
import app.loopdo.screens.HabitWays
import app.loopdo.screens.HabitsOverview
import app.loopdo.screens.lamp
import app.loopdo.screens.onAndOff
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.LocalDate
import java.time.YearMonth

/** 16 weeks of one habit, oldest first, built from its month cells. */
fun weeksGrid(data: HabitsData, id: String, weeks: Int = 16): List<Pair<LocalDate, CellState>> {
    val row = data.habit(id) ?: return emptyList()
    val end = data.today
    val start = end.minusWeeks(weeks.toLong() - 1).with(DayOfWeek.MONDAY)
    val months = generateSequence(YearMonth.from(start)) { it.plusMonths(1) }.takeWhile { it <= YearMonth.from(end) }
    val byDate = months.flatMap { m -> habitDetail(row, data.schedules, data.logs, data.today, m)?.cells.orEmpty() }.associate { it.date to it.state }
    return generateSequence(start) { it.plusDays(1) }.takeWhile { it <= end.with(DayOfWeek.SUNDAY) }.map { it to (byDate[it] ?: CellState.FUTURE) }.toList()
}

/** How many of the days it was due in the last 30 were done, in percent; null = none was due. */
fun last30(grid: List<Pair<LocalDate, CellState>>, today: LocalDate): Int? {
    val days = grid.filter { it.first > today.minusDays(30) && it.first <= today }.map { it.second }
    val due = days.count { it == CellState.DONE || it == CellState.MISSED || it == CellState.FROZEN }
    return if (due == 0) null else days.count { it == CellState.DONE } * 100 / due
}

/** The habits on the left, the picked one on the right: its numbers and month, its last 16 weeks, how often it is done. */
@Composable
fun HabitsPane(data: HabitsData, selected: String?, ui: HabitListUi, onSelect: (String) -> Unit, onNew: () -> Unit, ways: (String) -> HabitWays = { HabitWays() }, onEdit: (String) -> Unit) = Page({
    PageTop("Habits", data.list.onAndOff()) { Key("Habit", kind = Kind.PALE, icon = Icons.plus, say = "New habit", onClick = onNew) }
}) {
    val list = data.list
    val pick = selected?.takeIf { data.habit(it) != null } ?: list.all.firstOrNull()?.id
    Pocket(1f) { HabitsOverview(list, ui, pick, onSelect) }
    Pocket(1.9f) {
        val row = pick?.let(data::habit) ?: return@Pocket Note(if (list.all.isEmpty()) "What you do each day shows here." else "Pick a habit on the left.")
        var month by remember(pick) { mutableStateOf(YearMonth.from(data.today)) }
        val d = remember(data, pick, month) { habitDetail(row, data.schedules, data.logs, data.today, month, data.colors[pick] ?: "cyan") } ?: return@Pocket
        val grid = remember(data, pick) { weeksGrid(data, pick) }
        val hue = Hue.of(d.color); val line = list.all.firstOrNull { it.id == pick }
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
            Txt(d.title, Modifier.weight(1f), type.title)
            line?.let { l -> HabitPower(d) { ui.power(l) } }
            if (row.archivedOn == null) Key("Edit", say = "Edit ${d.title}") { onEdit(row.id) }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val history = @Composable { m: Modifier ->
                Column(m) {
                    Label("Last 16 weeks", first = true)
                    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "The last 16 weeks, a lamp a day" }, Arrangement.SpaceBetween) {
                        grid.chunked(7).forEach { week -> Column(verticalArrangement = Arrangement.spacedBy(7.dp)) { week.forEach { (_, s) -> LampDot(lamp(s), size = 14.dp, hue = hue) } } }
                    }
                    Label("Completion")
                    val month30 = last30(grid, data.today); val all = d.donePercent
                    if (month30 == null && all == null) Note("It wasn't due yet.")
                    month30?.let { Meter("30 days", it, hue) }
                    all?.let { Meter("All time", it, hue) }
                }
            }
            if (maxWidth < 620.dp) Column(verticalArrangement = Arrangement.spacedBy(24.dp)) { HabitDetailView(d, data.today, ways(pick)) { month = it }; history(Modifier) }
            else Row(horizontalArrangement = Arrangement.spacedBy(38.dp)) { Column(Modifier.weight(1f)) { HabitDetailView(d, data.today, ways(pick)) { month = it } }; history(Modifier.weight(1f).padding(top = 2.dp)) }
        }
    }
}
