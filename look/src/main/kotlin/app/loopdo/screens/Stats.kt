package app.loopdo.screens

import app.loopdo.look.Foot
import app.loopdo.look.SideKeys
import app.loopdo.look.Legend
import androidx.compose.ui.graphics.Color
import app.loopdo.look.mix
import app.loopdo.look.YearWave
import app.loopdo.look.YearDial
import app.loopdo.look.YearBar
import app.loopdo.look.MoodLegend
import app.loopdo.look.MOOD_LIGHT
import app.loopdo.look.Keys
import app.loopdo.look.Hue
import app.loopdo.look.Chip
import app.loopdo.client.stats.YearShow
import app.loopdo.client.stats.DayBar
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.loopdo.client.stats.PickItem
import app.loopdo.client.stats.ReviewUi
import app.loopdo.client.stats.StatsUi
import app.loopdo.client.stats.weekRange
import app.loopdo.look.Actions
import app.loopdo.look.Balance
import app.loopdo.look.Fact
import app.loopdo.look.FocusLamp
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Lamp
import app.loopdo.look.LampDot
import app.loopdo.look.Look
import app.loopdo.look.Meter
import app.loopdo.look.Note
import app.loopdo.look.RoundKey
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Stepper
import app.loopdo.look.Txt
import app.loopdo.look.groove
import app.loopdo.look.type
import app.loopdo.shared.stats.Cell
import app.loopdo.shared.stats.FocusKind
import app.loopdo.shared.stats.HabitWeek
import app.loopdo.shared.stats.WeekReview
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

fun lamp(c: Cell, unproven: Boolean = false): Lamp = when (c) {
    Cell.DONE -> if (unproven) Lamp.ASK else Lamp.DONE
    Cell.MISSED -> Lamp.MISSED
    Cell.FROZEN -> Lamp.FROZEN
    Cell.NOT_DUE -> Lamp.NOT_DUE
    Cell.OPEN -> Lamp.OPEN
    Cell.FUTURE -> Lamp.NONE
}

private fun YearShow.light(b: DayBar) = if (key != null) (if (b.lit) Hue.of(color).from else Color(0xFF3A3E4B)) else MOOD_LIGHT[b.mood]
private fun YearShow.lines() = bars.map { b -> b?.let { YearBar(it.part, light(it), it.perfect, it.head, it.sub) } }

/** Between two mood lights: 2.5 lies halfway between Low and Okay. */
private fun moodLight(t: Float): Color { val i = t.toInt().coerceIn(1, 4); return MOOD_LIGHT[i].mix(MOOD_LIGHT[i + 1], t - i) }

/** The year as a dial (phone), whose year it is, and what the colours mean. */
@Composable
fun YearRound(s: StatsUi, show: (String?) -> Unit) = Column(Modifier.fillMaxWidth()) {
    YearDial(s.year, remember(s.show) { s.show.lines() }, s.show.head, s.show.sub)
    SideKeys(Modifier.padding(top = 12.dp)) { YearChips(s.show, show) }; if (s.show.key == null) MoodLegend()
}

/** The same year from left to right (laptop). */
@Composable
fun YearLong(s: StatsUi, show: (String?) -> Unit, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth()) {
    val y = s.show
    val wave = remember(y) { y.wave.map { it.part to if (y.key == null) moodLight(it.mood) else Hue.of(y.color).from } }
    YearWave(s.year, remember(y) { y.lines() }, wave, y.head, y.sub)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) { Keys(Modifier.weight(1f)) { YearChips(y, show) }; if (y.key == null) MoodLegend(Modifier.padding(bottom = 12.dp)) }
}

@Composable
private fun YearChips(y: YearShow, show: (String?) -> Unit) = y.chips.forEach { c -> Chip(c.label, c.color?.let(Hue::of), c.key == y.key) { show(c.key) } }

/** "9 of 12, 75%", and how that compares with the week before. */
@Composable
private fun DoneFact(w: WeekReview) = Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(vertical = 6.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
    Txt("Done", Modifier.weight(1f), type.small, Look.dim)
    Txt("${w.done} of ${w.total}, ${w.percent}%", style = type.small)
    w.deltaPoints?.takeIf { it != 0 }?.let { Txt((if (it > 0) "up " else "down ") + abs(it), style = type.small.copy(fontWeight = FontWeight.Bold), color = if (it > 0) Look.green else Look.hot) }
}

@Composable
fun WeekSummary(w: WeekReview) = Column(Modifier.fillMaxWidth()) {
    if (w.total == 0) return@Column Note("Nothing was due this week yet.", Modifier.padding(vertical = 6.dp))
    DoneFact(w)
    w.best?.takeIf { it.done > 0 }?.let { Fact("Best", "${it.title}, ${it.done} of ${it.due}") }
    if (w.slipped.isNotEmpty()) Fact("Slipped", w.slipped.joinToString(", "), color = Look.hot)
}

/** How the mood differs on the days a habit was done, over the last 90 days. */
@Composable
fun MoodAndHabits(s: StatsUi) = Column(Modifier.fillMaxWidth()) {
    val rows = s.moodRows
    if (rows == null) return@Column Note("This shows after 30 days with a mood.")
    if (rows.isEmpty()) return@Column Note("Not enough done and missed days to compare yet.")
    val max = rows.maxOf { abs(it.diff) }.coerceAtLeast(.1)
    rows.forEach { m -> Balance(if (m.label == "no journal") "No journal" else "${m.label} days", (m.diff / max).toFloat(), (if (m.diff < 0) "−" else "+") + "%.1f".format(Locale.ENGLISH, abs(m.diff))) }
}

@Composable
fun Completions(s: StatsUi) = Column(Modifier.fillMaxWidth()) {
    if (s.completion.isEmpty()) Note("No habits yet.")
    s.completion.forEach { Meter(it.title, it.percent, Hue.of(s.colors[it.id])) }
}

private val DAY = 21.dp
private val COUNT = 40.dp

/** The week's habits as lamps, Monday first; [focus] marks what was promised. */
@Composable
fun WeekGrid(w: WeekReview, focus: Set<String>, colors: Map<String, String>, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth()) {
    if (w.habits.isEmpty()) return@Column Note("No habits were due this week.")
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        Spacer(Modifier.weight(1f))
        "MTWTFSS".forEach { Txt(it.toString(), Modifier.width(DAY), type.tiny, align = TextAlign.Center) }
        Spacer(Modifier.width(COUNT))
    }
    w.habits.forEach { h -> HabitRow(h, w.start, h.id in focus, Hue.of(colors[h.id])) }
    Legend(Lamp.DONE, Lamp.MISSED, Lamp.FROZEN, Lamp.NOT_DUE, Lamp.ASK)
}

@Composable
private fun HabitRow(h: HabitWeek, start: LocalDate, focus: Boolean, hue: Hue) = Row(
    Modifier.fillMaxWidth().heightIn(min = 34.dp).clearAndSetSemantics { contentDescription = "${h.title}, ${h.done} of ${h.due} done" + if (focus) ", your focus" else "" }, verticalAlignment = Alignment.CenterVertically,
) {
    Row(Modifier.weight(1f).padding(end = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (focus) FocusLamp(); Txt(h.title, style = type.small, maxLines = 2) }
    h.cells.forEachIndexed { i, c -> Box(Modifier.width(DAY), Alignment.Center) { LampDot(lamp(c, start.plusDays(i.toLong()) in h.unverified), hue = hue) } }
    Txt("${h.done}/${h.due}", Modifier.width(COUNT), type.small, if (h.done < h.due) Look.hot else Look.ink, TextAlign.End, 1)
}

/** How the week went: the numbers, the lamps, and what was late. */
@Composable
fun HowItWent(r: ReviewUi) = Column(Modifier.fillMaxWidth()) {
    val w = r.review
    Label("How it went", first = true)
    if (w.total == 0) Note("Nothing was due this week.", Modifier.padding(bottom = 8.dp)) else DoneFact(w)
    Fact("Days", "${w.perfectDays} perfect, ${w.activeDays} of 7 active")
    Fact("Tasks", if (w.late.isEmpty()) "${w.tasksDone} done" else "${w.tasksDone} done, ${w.late.size} late", color = if (w.late.isEmpty()) Look.ink else Look.hot)
    WeekGrid(w, r.focusIds, r.colors, Modifier.padding(top = 14.dp))
    if (w.late.isNotEmpty()) Note("Late: " + w.late.joinToString("; ") { "${it.title}, ${days(it.daysLate)}" } + ".", Modifier.padding(top = 13.dp))
}

@Composable
fun LastWeekSaid(r: ReviewUi, first: Boolean = false) = Column(Modifier.fillMaxWidth()) {
    Label("Last week you said", if (r.said.isEmpty()) null else "${r.kept} of ${r.said.size} kept", first = first)
    if (r.said.isEmpty()) Note("No focus was set for this week.")
    r.said.forEachIndexed { i, s -> Fact(s.title, s.result, first = i == 0, color = when (s.kept) { true -> Look.green; false -> Look.hot; null -> Look.ink }) }
}

/** Next week's focus: at most two promises, set on Sunday or Monday. */
@Composable
fun NextWeek(r: ReviewUi, onRemove: (String) -> Unit, onAdd: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    Label("Next week", weekRange(r.nextWeek))
    r.next.forEachIndexed { i, f ->
        Row(Modifier.fillMaxWidth().groove(i > 0).heightIn(min = 52.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            FocusLamp()
            Txt(if (f.kind == FocusKind.HABIT) "${f.title}, ${f.goal} ${if (f.goal == 1) "time" else "times"}" else f.title + (f.deadline?.let { ", by ${it.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)}" } ?: ""), Modifier.weight(1f))
            if (r.canEdit) RoundKey(Icons.x, "Remove ${f.title}", flat = true) { onRemove(f.id) }
        }
    }
    if (r.canEdit && r.next.size < 2) Row(Modifier.fillMaxWidth().groove(r.next.isNotEmpty()).padding(top = if (r.next.isEmpty()) 0.dp else 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Key("Focus", icon = Icons.plus, say = "Add a focus", onClick = onAdd)
        Txt("Pick one or two", Modifier.weight(1f), type.meta, align = TextAlign.End)
    } else if (!r.canEdit) Note(if (r.nextNote == "Closed" && r.next.isNotEmpty()) "This week's focus is set." else "Set it on Sunday or Monday.", Modifier.padding(top = if (r.next.isEmpty()) 0.dp else 10.dp))
}

/** Picks one promise for next week: a habit so many times, or a task done on time. */
@Composable
fun FocusPicker(r: ReviewUi, onPick: (PickItem, Int?) -> Unit, onClose: () -> Unit) {
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var goal by rememberSaveable { mutableIntStateOf(1) }
    val taken = r.next.map { it.itemId }.toSet()
    val free = r.picker.filter { it.itemId !in taken }
    val item = free.firstOrNull { it.itemId == chosen }
    Sheet("Focus for next week", onClose) {
        SheetTitle("Focus for next week", if (r.next.isEmpty()) "First of 2" else "Second of 2")
        if (free.isEmpty()) Note("Nothing to pick yet. Add a habit or a task first.")
        val habits = free.filter { it.kind == FocusKind.HABIT }; val tasks = free.filter { it.kind == FocusKind.TASK }
        if (habits.isNotEmpty()) Label("Habits", "times next week", first = true)
        habits.forEachIndexed { i, p ->
            Choice(p.title, p == item, i == 0, { chosen = p.itemId; goal = p.goal ?: 1 }) {
                if (p == item) Stepper(goal.toString(), "One less", "One more", { goal = (goal - 1).coerceAtLeast(1) }, { goal = (goal + 1).coerceAtMost(7) }) else Txt(p.note, style = type.meta)
            }
        }
        if (tasks.isNotEmpty()) Label("Tasks", "done on time", first = habits.isEmpty())
        tasks.forEachIndexed { i, p -> Choice(p.title, p == item, i == 0, { chosen = p.itemId }) { Txt(p.note, style = type.meta, color = if (p.note.startsWith("Late")) Look.hot else Look.dim) } }
        Foot {
            Actions {
                Spacer(Modifier.weight(1f))
                Key("Cancel", kind = Kind.TEXT, onClick = onClose)
                Key("Save", kind = Kind.PALE, enabled = item != null) { item?.let { onPick(it, if (it.kind == FocusKind.HABIT) goal else null) } }
            }
        }
    }
}

@Composable
private fun Choice(title: String, on: Boolean, first: Boolean, onPick: () -> Unit, right: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth().groove(!first).heightIn(min = 52.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    Row(
        Modifier.weight(1f).combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton, onClick = onPick).semantics { selected = on }.heightIn(min = 52.dp),
        Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
    ) { if (on) FocusLamp(); Txt(title, style = type.body.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)) }
    right()
}
