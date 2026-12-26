package app.loopdo.android.today

import app.loopdo.client.today.OffHabit
import app.loopdo.screens.life.LifeScope
import app.loopdo.screens.life.Tiles
import app.loopdo.screens.life.OffRow
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.loopdo.screens.DayGraph
import app.loopdo.look.Steady
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.loopdo.android.BuildConfig
import app.loopdo.android.tasks.TaskEditorPage
import app.loopdo.android.ui.Fades
import app.loopdo.android.ui.Page
import app.loopdo.android.ui.Say
import app.loopdo.client.tasks.TasksViewModel
import app.loopdo.client.today.DayLine
import app.loopdo.client.today.Snack
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TodayModel
import app.loopdo.client.today.TodayUi
import app.loopdo.client.today.TodayViewModel
import app.loopdo.client.today.countdown
import app.loopdo.client.today.short
import app.loopdo.look.Glass
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Look
import app.loopdo.look.More
import app.loopdo.look.Note
import app.loopdo.look.PadGrid
import app.loopdo.look.RoundKey
import app.loopdo.look.Txt
import app.loopdo.look.sentence
import app.loopdo.look.type
import app.loopdo.screens.HabitPad
import app.loopdo.screens.HabitSheet
import app.loopdo.screens.TaskLine
import app.loopdo.screens.TaskMenu
import app.loopdo.screens.count
import app.loopdo.screens.isDone
import app.loopdo.screens.lateMeta
import app.loopdo.screens.todayMeta

/** A deep link to one task (the widget's task name); [nonce] makes the same link work twice. */
data class OpenTask(val id: String, val nonce: Long = System.nanoTime())

/** Where Today leads: other tabs, the settings, a task. */
class TodayLinks(
    val onHabit: (String) -> Unit = {}, val onTasks: () -> Unit = {}, val onSettings: () -> Unit = {}, val onTask: (String) -> Unit = {}, val onMenu: (TaskItem) -> Unit = {},
    /** The power key of a habit that rests. */
    val onPower: (OffHabit) -> Unit = {},
)

/** Today, plus the task editor and the held task's menu over it. [openTask] = a link from the widget or a reminder. */
@Composable
fun TodayScreen(vm: TodayViewModel, tasks: TasksViewModel, openTask: OpenTask?, onLinkHandled: () -> Unit, waiting: Int?, onHabit: (String) -> Unit, onTasks: () -> Unit, onSettings: () -> Unit, life: LifeScope? = null, onPower: (OffHabit) -> Unit = {}, other: Say? = null) {
    val model by vm.state.collectAsStateWithLifecycle()
    val line by vm.dayLine.collectAsStateWithLifecycle()
    val page by vm.page.collectAsStateWithLifecycle()
    val snack by vm.snack.collectAsStateWithLifecycle()
    val lists by tasks.lists.collectAsStateWithLifecycle()
    val taskSnack by tasks.message.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(openTask) { openTask?.let { editing = it.id; onLinkHandled() } }
    val m = model
    val said = taskSnack?.let { s -> Say(s.text, s.id, s.bad) { tasks.dismiss(s.id) } }
    val scroll = rememberScrollState()
    if (editing != null) {
        if (m != null) TaskEditorPage(editing!!, m.date, tasks, said) { editing = null }
        return
    }
    TodayContent(
        m, line, snack, vm, TodayLinks(onHabit, onTasks, onSettings, onTask = { editing = it }, onMenu = { menu = it.id }, onPower = onPower), waiting,
        elsewhere = page?.let { it.upcoming.size + it.noDate.size } ?: 0, onNewList = tasks::newList, said = said, scroll = scroll, life = life, other = other,
    )
    val held = menu?.let { id -> m?.run { late + dueToday }?.firstOrNull { it.id == id } }
    if (held != null) TaskMenu(held, m!!.date, lists, tasks, onEdit = { editing = held.id }) { menu = null }
}

@Composable
fun TodayContent(
    model: TodayModel?, line: DayLine?, snack: Snack?, ui: TodayUi, links: TodayLinks, waiting: Int? = null, elsewhere: Int = 0,
    onNewList: NewList = { _, _, _ -> }, said: Say? = null, scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    life: LifeScope? = null, /** What a tracker or a power key has to say. */ other: Say? = null,
) {
    // The add sheet's words live here, not in the sheet: closing it (Back, a stray tap) or a failed save never throws
    // typed text away. It is cleared only once the text is stored.
    var adding by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var journal by rememberSaveable { mutableStateOf(false) }
    var held by rememberSaveable { mutableStateOf<String?>(null) }
    val say = listOfNotNull(snack?.let { s -> Say(s.text, s.id, s.bad, s.undo?.let { { ui.undo(s) } }) { ui.dismissSnack(s.id) } }, other).maxByOrNull { it.id }
    // What fits lights up in the display, over the dots it moved; a longer message comes at the foot of the page.
    val lit = say?.takeIf { !it.bad && it.text.length <= 40 }
    if (lit != null) Fades(lit)
    Page(
        header = { if (model != null) Display(model, line, lit, links, waiting, ui) else Spacer(Modifier.heightIn(min = 178.dp)) },
        add = "Add".takeIf { model != null }, onAdd = { adding = true }, say = said ?: say.takeIf { lit == null }, scroll = scroll,
    ) { if (model != null) Sections(model, ui, links, elsewhere, life) { held = it } }

    val m = model ?: return
    if (adding) {
        val saved = { adding = false; draft = "" }
        AddSheet(
            today = m.date, lists = m.lists.map { it.id to it.name }, text = draft, onText = { draft = it }, journal = journal, onJournal = { journal = it },
            onDismiss = { adding = false },
            onAddTask = { title, due, time, listId, listName, repeat -> ui.addTask(title, due, time, listId, listName, m.date, repeat, saved) },
            onAddJournal = { ui.appendJournal(it, saved) }, onNewList = onNewList, life = life,
            error = refusedHere(draft, snack?.let { Say(it.text, it.id, it.bad) {} }, other),
        )
    }
    m.habits.firstOrNull { it.id == held }?.let { h -> HabitSheet(h, ui, { links.onHabit(h.id) }) { held = null } }
}

/** The lit display: the date, what is left of the day (or what was just done), and the day as dots; under it the four counters. */
@Composable
private fun ColumnScope.Display(m: TodayModel, line: DayLine?, say: Say?, links: TodayLinks, waiting: Int?, ui: TodayUi) = Column(Modifier.fillMaxWidth().padding(start = 13.dp, end = 13.dp, top = 6.dp, bottom = 10.dp)) {
    val left = m.endsIn.countdown() + " left"
    var read by remember { mutableStateOf<String?>(null) }
    Glass(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 17.dp, end = 17.dp, top = 9.dp, bottom = 8.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Txt(
                    m.date.short(),
                    Modifier.semantics { heading() }
                        // Debug builds only: holding the date sends a forged tick, which the server must refuse.
                        .then(if (BuildConfig.DEBUG) Modifier.combinedClickable(onLongClick = { ui.debugForgedTick() }, onClick = {}, indication = null, interactionSource = null) else Modifier),
                    type.date, maxLines = 1,
                )
                Txt(
                    say?.let { if (it.undo == null) it.text.sentence() else it.text } ?: read ?: left, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    type.meta, if (say == null) Look.say else Look.green, TextAlign.End, 2,
                )
                say?.undo?.let { Key("Undo", kind = Kind.TEXT, onClick = it) }
            }
            DayGraph(line, left, height = 104.dp) { read = it }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 3.dp, top = 11.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val s = m.streaks
        listOf("Journal" to s.journal, "Perfect" to s.perfect, "Active" to s.active, "Freezes" to s.freezes).forEach { (name, n) ->
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = if (name == "Freezes") "$n freezes held" else "$name: ${count(n, "day")} in a row" }) {
                Steady(1.2f) { Txt(n.toString(), style = type.pad.copy(letterSpacing = type.body.letterSpacing)); Txt(name, style = type.tiny) }
            }
        }
        RoundKey(Icons.gear, "Settings", onClick = links.onSettings)
    }
    if (waiting != null) Txt(
        "${count(waiting, "change")} ${if (waiting == 1) "is" else "are"} waiting for a connection",
        Modifier.fillMaxWidth().combinedClickable(role = Role.Button, onClick = links.onSettings, indication = null, interactionSource = null).padding(start = 8.dp, top = 10.dp, bottom = 6.dp),
        type.meta, Look.amber,
    )
}

@Composable
private fun Sections(m: TodayModel, ui: TodayUi, links: TodayLinks, elsewhere: Int, life: LifeScope?, onHold: (String) -> Unit) {
    @Composable
    fun line(t: TaskItem, meta: String, first: Boolean, late: Boolean = false) =
        TaskLine(t, meta, { ui.toggleTask(t) }, { links.onTask(t.id) }, onHold = { links.onMenu(t) }, late = late, first = first)

    m.late.forEachIndexed { i, t -> line(t, lateMeta(t, m.date), i == 0, late = true) }
    if (m.late.isNotEmpty()) Spacer(Modifier.padding(top = 16.dp))

    life?.Tiles()

    Label("Habits", if (m.habits.isEmpty()) null else "${m.habits.count { it.isDone }} of ${m.habits.size}", first = life == null)
    if (m.habits.isEmpty()) Note("No habits due today.", Modifier.padding(vertical = 6.dp))
    else PadGrid(m.habits) { h, mod -> HabitPad(h, ui, { onHold(h.id) }, mod) }
    m.off.forEach { o -> OffRow(o, { links.onHabit(o.id) }) { links.onPower(o) } }

    Label("Tasks", if (m.dueToday.isEmpty()) null else "${m.dueToday.count { !it.done }} left")
    if (m.dueToday.isEmpty()) Note("Nothing due today.", Modifier.padding(top = 6.dp, bottom = 14.dp))
    m.dueToday.forEachIndexed { i, t -> line(t, todayMeta(t), i == 0) }
    if (elsewhere > 0) More("$elsewhere more in your lists", links.onTasks)
}
