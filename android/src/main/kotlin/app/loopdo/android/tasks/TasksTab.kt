package app.loopdo.android.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.loopdo.android.today.AddSheet
import app.loopdo.android.today.refusedHere
import app.loopdo.android.ui.Heading
import app.loopdo.android.ui.Page
import app.loopdo.android.ui.Say
import app.loopdo.client.tasks.RepeatingRow
import app.loopdo.client.tasks.TaskView
import app.loopdo.client.tasks.TasksPage
import app.loopdo.client.tasks.TasksViewModel
import app.loopdo.client.tasks.dueLabel
import app.loopdo.client.tasks.repeatingRows
import app.loopdo.client.tasks.taskTag
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TodayViewModel
import app.loopdo.look.Fold
import app.loopdo.look.Icon
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.groove
import app.loopdo.look.sentence
import app.loopdo.look.type
import app.loopdo.screens.TaskLine
import app.loopdo.screens.TaskMenu

/** Every task, whichever day or list it is on, with the editor and the lists screen. [view] and what is typed survive rotation. */
@Composable
fun TasksTab(today: TodayViewModel, tasks: TasksViewModel) {
    val page by today.page.collectAsStateWithLifecycle()
    val snack by today.snack.collectAsStateWithLifecycle()
    val taskSnack by tasks.message.collectAsStateWithLifecycle()
    val lists by tasks.lists.collectAsStateWithLifecycle()
    val templates by tasks.templates.collectAsStateWithLifecycle()
    /** "tasks", "lists" or "task:<id>". */
    var route by rememberSaveable { mutableStateOf("tasks") }
    var viewKey by rememberSaveable { mutableStateOf("all") }
    var menu by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var journal by rememberSaveable { mutableStateOf(false) }
    var line by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val strip = rememberScrollState()
    BackHandler(enabled = route == "tasks" && viewKey != "all") { viewKey = "all" }
    val p = page
    if (p == null) { Page({ Heading("Tasks", " ") }) {}; return }
    val say = taskSnack?.let { s -> Say(s.text, s.id, s.bad) { tasks.dismiss(s.id) } }
        ?: snack?.let { s -> Say(s.text, s.id, s.bad, s.undo?.let { { today.undo(s) } }) { today.dismissSnack(s.id) } }
    val view = p.valid(viewOf(viewKey))
    val list = (view as? TaskView.OneList)?.let { v -> p.lists.first { it.id == v.id } }
    val one = list != null || view == TaskView.Inbox
    when {
        route.startsWith("task:") -> return TaskEditorPage(route.removePrefix("task:"), p.today, tasks, say) { route = "tasks" }
        route == "lists" -> return ListsPage(tasks, { id -> p.only(if (id == null) TaskView.Inbox else TaskView.OneList(id)).open }, say) { route = "tasks" }
    }
    val repeating = repeatingRows(templates, p.today)
    Page(
        header = {
            Heading("Tasks", "${p.open} open", right = { Key("Lists") { route = "lists" } })
            Row(Modifier.fillMaxWidth().horizontalScroll(strip).padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 16.dp), Arrangement.spacedBy(9.dp)) {
                @Composable
                fun key(label: String, n: Int?, v: TaskView) = Key(label, on = v == view, count = n?.toString()) { viewKey = keyOf(v) }
                key("All", p.open, TaskView.All)
                key("Inbox", p.only(TaskView.Inbox).open, TaskView.Inbox)
                p.lists.forEach { l -> key(l.name, p.only(TaskView.OneList(l.id)).open, TaskView.OneList(l.id)) }
                key("Repeating", repeating.size, TaskView.Repeating)
                key("Done", null, TaskView.Done)
            }
        },
        add = "Add a task", onAdd = { adding = true }, say = say, scroll = scroll,
    ) {
        if (view == TaskView.Repeating) Repeating(repeating) { route = "task:$it" }
        else Rows(p, view, one, today, onOpen = { route = "task:$it" }, onHold = { menu = it })
        if (one) {
            val add = {
                if (line.isNotBlank() && !sending) { sending = true; tasks.addTo(list?.id, line.trim(), { sending = false; line = "" }) { sending = false; today.showMessage(it) } }
            }
            Well(line, { line = it }, "Add to ${list?.name ?: "Inbox"}", Modifier.padding(top = 20.dp),
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), onDone = add,
                after = if (line.isBlank()) null else ({ Key("Add", Modifier.padding(end = 4.dp), Kind.TEXT, onClick = add) }))
        }
    }
    if (adding) {
        val saved = { adding = false; draft = "" }
        AddSheet(
            today = p.today, lists = p.lists.map { it.id to it.name }, text = draft, onText = { draft = it }, journal = journal, onJournal = { journal = it },
            onDismiss = { adding = false },
            onAddTask = { title, due, time, listId, listName, repeat -> today.addTask(title, due, time, listId, listName, p.today, repeat, saved) },
            onAddJournal = { today.appendJournal(it, saved) }, onNewList = tasks::newList, startList = list?.id,
            error = refusedHere(draft, say),
        )
    }
    menu?.let { id -> (p.late + p.dueToday + p.upcoming.filter { !it.series }.map { it.item } + p.noDate + p.done).firstOrNull { it.id == id } }
        ?.let { t -> TaskMenu(t, p.today, lists, tasks, onEdit = { route = "task:${t.id}" }) { menu = null } }
}

private fun viewOf(key: String): TaskView = when {
    key == "inbox" -> TaskView.Inbox
    key == "done" -> TaskView.Done
    key == "repeating" -> TaskView.Repeating
    key.startsWith("list:") -> TaskView.OneList(key.removePrefix("list:"))
    else -> TaskView.All
}

private fun keyOf(v: TaskView): String = when (v) {
    TaskView.Inbox -> "inbox"
    TaskView.Done -> "done"
    TaskView.Repeating -> "repeating"
    is TaskView.OneList -> "list:${v.id}"
    else -> "all"
}

@Composable
private fun Rows(all: TasksPage, view: TaskView, one: Boolean, ui: TodayViewModel, onOpen: (String) -> Unit, onHold: (String) -> Unit) {
    val p = all.only(view)
    @Composable
    fun row(t: TaskItem, meta: String, first: Boolean, late: Boolean = false, series: Boolean = false) =
        TaskLine(t, meta, { ui.toggleTask(t) }, { onOpen(t.id) }, onHold = if (series) null else ({ onHold(t.id) }), late = late, series = series, first = first)
    fun tag(t: TaskItem, day: Boolean) = taskTag(t, all.today, day, list = !one)

    if (p.late.isNotEmpty()) { Label("Late", "${p.late.size}", hot = true, first = true); p.late.forEachIndexed { i, t -> row(t, tag(t, true), i == 0, late = true) } }
    if (p.dueToday.isNotEmpty()) { Label("Today", "${p.dueToday.count { !it.done }}", first = p.late.isEmpty()); p.dueToday.forEachIndexed { i, t -> row(t, tag(t, one && t.due != all.today), i == 0) } }
    if (p.upcoming.isNotEmpty()) {
        var open by rememberSaveable { mutableStateOf(true) }
        Fold("Upcoming ${p.upcoming.size}", open, { open = !open }) { p.upcoming.forEachIndexed { i, u -> row(u.item, tag(u.item, true), i == 0, series = u.series) } }
    }
    if (p.noDate.isNotEmpty()) { Label("No date", "${p.noDate.size}", first = p.late.isEmpty() && p.dueToday.isEmpty() && p.upcoming.isEmpty()); p.noDate.forEachIndexed { i, t -> row(t, tag(t, false), i == 0) } }
    val done = @Composable {
        p.done.forEachIndexed { i, t -> row(t, listOfNotNull(t.doneOn?.let { dueLabel(t.copy(due = it), all.today) }, t.listName.takeIf { !one }).joinToString(", "), i == 0) }
    }
    when {
        view == TaskView.Done -> { Label("Last 3 days", "${p.done.size}", first = true); if (p.done.isEmpty()) Note("Nothing ticked in the last days.", Modifier.padding(vertical = 6.dp)) else done() }
        one && p.done.isNotEmpty() -> { var open by rememberSaveable { mutableStateOf(false) }; Fold("Done in the last 3 days", open, { open = !open }) { done() } }
    }
    if (view != TaskView.Done && p.open == 0 && p.dueToday.isEmpty()) Note(if (one) "Nothing here yet. Type a task below." else "No open tasks. The round key adds one.", Modifier.padding(vertical = 6.dp))
}

/** The repeating tasks themselves: each makes its next task by itself; a tap changes or stops it. */
@Composable
private fun Repeating(rows: List<RepeatingRow>, onOpen: (String) -> Unit) {
    Note(if (rows.isEmpty()) "Nothing repeats yet. Give a task a repeat and it shows here." else "Each one makes its next task by itself. Tap to change or stop it.", Modifier.padding(bottom = 10.dp))
    rows.forEachIndexed { i, r ->
        Row(
            Modifier.fillMaxWidth().groove(i > 0).combinedClickable(role = Role.Button, onClickLabel = "Edit", onClick = { onOpen(r.id) }, indication = null, interactionSource = null).heightIn(min = 58.dp),
            Arrangement.spacedBy(13.dp), Alignment.CenterVertically,
        ) {
            Icon(Icons.repeat, Look.dim, Modifier.size(20.dp))
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) { Txt(r.title); Txt(r.line.sentence(), style = type.meta) }
        }
    }
}
