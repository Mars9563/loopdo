package app.loopdo.desktop.ui

import app.loopdo.screens.life.TileRow
import app.loopdo.screens.count
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.loopdo.client.journal.DayView
import app.loopdo.client.journal.LogItem
import app.loopdo.client.today.DayLine
import app.loopdo.client.today.OffHabit
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TodayModel
import app.loopdo.client.today.TodayUi
import app.loopdo.client.today.countdown
import app.loopdo.client.today.short
import app.loopdo.look.Glass
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Look
import app.loopdo.look.MoodKeys
import app.loopdo.look.More
import app.loopdo.look.Note
import app.loopdo.look.PadGrid
import app.loopdo.look.Txt
import app.loopdo.look.plate
import app.loopdo.look.type
import app.loopdo.screens.DayGraph
import app.loopdo.screens.DayLogView
import app.loopdo.screens.HabitPad
import app.loopdo.screens.HabitSheet
import app.loopdo.screens.LogHands
import app.loopdo.screens.TaskLine
import app.loopdo.screens.isDone
import app.loopdo.screens.lateMeta
import app.loopdo.screens.life.LifeScope
import app.loopdo.screens.life.OffRow
import app.loopdo.screens.todayMeta

/** Where Today leads: a habit's page, a task, its menu, the lists, a new task. */
class TodayLinks(val onHabit: (String) -> Unit = {}, val onTask: (String) -> Unit = {}, val onMenu: (TaskItem) -> Unit = {}, val onTasks: () -> Unit = {}, val onAdd: () -> Unit = {}, val onPower: (OffHabit) -> Unit = {})

/** The day on one screen: the lit display, then habits, tasks and today's journal side by side, and the writer below. */
@Composable
fun TodayPane(
    m: TodayModel, line: DayLine?, ui: TodayUi, links: TodayLinks, elsewhere: Int = 0,
    journal: DayView? = null, hands: LogHands? = null, onMood: (Int?) -> Unit = {}, life: LifeScope? = null, writer: @Composable () -> Unit = {},
) {
    var held by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(2.dp)) {
        Box(Modifier.fillMaxWidth().height(176.dp).plate().padding(19.dp, 16.dp)) { Display(m, line) }
        life?.TileRow()
        Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(2.dp)) {
            BoxWithConstraints(Modifier.weight(1.15f).fillMaxHeight()) {
                val rows = ((m.habits.size + 1) / 2).coerceAtLeast(1)
                val roomy = maxWidth > 380.dp // the slider and the knob fit beside the words
                // The pads share the height that is there; from about a hand's width on they only grow empty.
                val tall = ((maxHeight - 12.dp - 41.dp - 40.dp - 65.dp * m.off.size - 11.dp * (rows - 1)) / rows).coerceIn(if (roomy) 92.dp else 102.dp, 176.dp)
                PocketBox(Modifier.fillMaxSize()) {
                    Label("Habits", if (m.habits.isEmpty()) null else "${m.habits.count { it.isDone }} of ${m.habits.size}", first = true)
                    if (m.habits.isEmpty()) Note("No habits due today.", Modifier.padding(vertical = 6.dp))
                    else PadGrid(m.habits) { h, mod -> HabitPad(h, ui, { held = h.id }, mod, tall, aside = roomy) }
                    m.off.forEach { o -> OffRow(o, { links.onHabit(o.id) }) { links.onPower(o) } }
                }
            }
            Pocket(1f) { Tasks(m, ui, links, elsewhere) }
            Pocket(1f) {
                val lines = journal?.blocks?.flatMap { it.items }?.count { it is LogItem.Line } ?: 0
                Label("Journal", if (lines == 0) null else count(lines, "line"), first = true)
                if (journal != null) {
                    MoodKeys(journal.mood, Modifier.padding(bottom = 14.dp), size = 44.dp, onMood = onMood)
                    if (journal.blocks.isEmpty()) Note("Nothing yet today. Your first line goes below.") else DayLogView(journal, hands)
                }
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 83.dp).plate().padding(19.dp, 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { writer() }
            Key("Add task", kind = Kind.PALE, icon = Icons.plus, onClick = links.onAdd)
        }
    }
    m.habits.firstOrNull { it.id == held }?.let { h -> HabitSheet(h, ui, { links.onHabit(h.id) }) { held = null } }
}

@Composable
private fun Display(m: TodayModel, line: DayLine?) = Glass(Modifier.fillMaxSize()) {
    val left = m.endsIn.countdown() + " left"
    var read by remember { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxSize().padding(start = 26.dp, end = 22.dp), Arrangement.spacedBy(22.dp), Alignment.CenterVertically) {
        Column(Modifier.width(326.dp)) {
            Txt(m.date.short(), Modifier.semantics { heading() }, type.date.copy(fontSize = type.date.fontSize * 1.42f, lineHeight = type.date.lineHeight * 1.36f), maxLines = 1)
            Txt(read ?: left, style = type.body, color = Look.say, maxLines = 1)
            Row(Modifier.padding(top = 11.dp), Arrangement.spacedBy(26.dp)) {
                val s = m.streaks
                listOf("Journal" to s.journal, "Perfect" to s.perfect, "Active" to s.active, "Freezes" to s.freezes).forEach { (name, n) ->
                    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = if (name == "Freezes") "$n freezes held" else "$name: ${count(n, "day")} in a row" }) {
                        Txt(n.toString(), style = type.pad.copy(letterSpacing = type.body.letterSpacing)); Txt(name, style = type.tiny)
                    }
                }
            }
        }
        DayGraph(line, left, Modifier.weight(1f), 112.dp) { read = it }
    }
}

@Composable
private fun Tasks(m: TodayModel, ui: TodayUi, links: TodayLinks, elsewhere: Int) {
    @Composable
    fun line(t: TaskItem, meta: String, first: Boolean, late: Boolean = false) =
        TaskLine(t, meta, { ui.toggleTask(t) }, { links.onTask(t.id) }, onHold = { links.onMenu(t) }, late = late, first = first)
    if (m.late.isNotEmpty()) { Label("Late", "${m.late.size}", hot = true, first = true); m.late.forEachIndexed { i, t -> line(t, lateMeta(t, m.date), i == 0, late = true) } }
    Label("Tasks", if (m.dueToday.isEmpty()) null else "${m.dueToday.count { !it.done }} left", first = m.late.isEmpty())
    if (m.dueToday.isEmpty()) Note("Nothing due today.", Modifier.padding(top = 6.dp, bottom = 14.dp))
    m.dueToday.forEachIndexed { i, t -> line(t, todayMeta(t), i == 0) }
    if (elsewhere > 0) More("$elsewhere more in your lists", links.onTasks)
}
