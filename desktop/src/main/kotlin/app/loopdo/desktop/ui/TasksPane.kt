package app.loopdo.desktop.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.loopdo.client.tasks.RepeatingRow
import app.loopdo.client.tasks.TaskView
import app.loopdo.client.tasks.TasksPage
import app.loopdo.client.tasks.dueLabel
import app.loopdo.client.tasks.taskTag
import app.loopdo.client.tasks.upcomingGroup
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TodayUi
import app.loopdo.look.Actions
import app.loopdo.look.Confirm
import app.loopdo.look.Fold
import app.loopdo.look.Icon
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.cap
import app.loopdo.look.focusRing
import app.loopdo.look.groove
import app.loopdo.look.keyFocus
import app.loopdo.look.sentence
import app.loopdo.look.type
import app.loopdo.screens.TaskLine
import app.loopdo.screens.count

/** What the page asks for besides ticking: lists, and a line typed into one. */
interface TasksPaneUi {
    fun addTo(listId: String?, title: String, onDone: () -> Unit, onError: () -> Unit)
    fun newList(name: String, onMade: (String) -> Unit, onError: (String) -> Unit)
    fun rename(id: String, name: String, onDone: () -> Unit, onError: (String) -> Unit)
    fun delete(id: String)
}

/** The keyboard's part of the page: `r` renames the picked list, Backspace asks to delete it. */
class TasksKeys {
    var renaming by mutableStateOf<String?>(null)
    var deleting by mutableStateOf<String?>(null)
    fun rename(view: TaskView) { if (view is TaskView.OneList) renaming = view.id }
    fun delete(view: TaskView) { if (view is TaskView.OneList) deleting = view.id }
}

/** The views and lists, the picked one's tasks grouped by when, and the task editor beside them ([editor]; null = nothing open). */
@Composable
fun TasksPane(
    all: TasksPage, view: TaskView, onView: (TaskView) -> Unit, today: TodayUi, ui: TasksPaneUi, keys: TasksKeys,
    repeating: List<RepeatingRow>, openTask: String?, onOpen: (String) -> Unit, onMenu: (TaskItem) -> Unit, onAdd: () -> Unit, editor: (@Composable () -> Unit)?,
) {
    Page({ PageTop("Tasks", "${all.open} open") { Key("Task", kind = Kind.PALE, icon = Icons.plus, say = "New task", onClick = onAdd) } }) {
        PocketBox(Modifier.width(240.dp).fillMaxHeight()) { Views(all, view, repeating.size, onView, ui, keys) }
        Pocket(1.25f) { Tasks(all, view, repeating, today, ui, openTask, onOpen, onMenu) }
        Pocket(1f) { if (editor != null) editor() else Note("Pick a task to change it here.") }
    }
    keys.renaming?.let { id -> all.lists.firstOrNull { it.id == id }?.let { l -> ListSheet(l.name, all.only(TaskView.OneList(id)).open, { name, err -> ui.rename(id, name, { keys.renaming = null }, err) }, { keys.renaming = null; keys.deleting = id }) { keys.renaming = null } } }
    keys.deleting?.let { id -> all.lists.firstOrNull { it.id == id }?.let { l ->
        Confirm("Delete ${l.name}?", all.only(TaskView.OneList(id)).open.let { if (it == 0) "It has no open tasks." else "Its ${count(it, "open task")} ${if (it == 1) "goes" else "go"} to the inbox." }, "Delete list", { keys.deleting = null; ui.delete(id) }) { keys.deleting = null }
    } }
}

@Composable
private fun Views(all: TasksPage, view: TaskView, repeating: Int, onView: (TaskView) -> Unit, ui: TasksPaneUi, keys: TasksKeys) {
    Label("Views", first = true)
    listOf("All" to TaskView.All, "Today" to TaskView.Today, "Upcoming" to TaskView.Upcoming, "Inbox" to TaskView.Inbox).forEach { (l, v) ->
        ViewKey(l, if (v == TaskView.Upcoming) all.upcoming.size else all.only(v).open, v == view) { onView(v) }
    }
    ViewKey("Repeating", repeating, view == TaskView.Repeating) { onView(TaskView.Repeating) }
    ViewKey("Done", null, view == TaskView.Done) { onView(TaskView.Done) }
    Label("Lists")
    all.lists.forEach { l -> val v = TaskView.OneList(l.id); ViewKey(l.name, all.only(v).open, v == view) { onView(v) } }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val make = { if (name.isNotBlank() && !busy) { busy = true; ui.newList(name.trim(), { id -> busy = false; name = ""; onView(TaskView.OneList(id)) }) { busy = false; error = it } } }
    Well(name, { name = it; error = null }, "New list", Modifier.padding(top = 12.dp), onDone = make)
    error?.let { Note(it.sentence(), Modifier.padding(top = 8.dp), Look.hot) }
    if (view is TaskView.OneList) Key("Rename or delete", Modifier.padding(top = 16.dp)) { keys.rename(view) }
}

@Composable
private fun ViewKey(label: String, n: Int?, on: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val color = if (on) Look.lit else Look.dim
    Row(
        Modifier.fillMaxWidth().then(if (on) Modifier.cap(10.dp, lift = .6f) else Modifier).focusRing(keyFocus(source), 10.dp)
            .combinedClickable(source, indication = null, role = Role.Tab, onClick = onClick).semantics { selected = on }.heightIn(min = 46.dp).padding(horizontal = 13.dp, vertical = 6.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Txt(label, Modifier.weight(1f), type.body.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal), color, maxLines = 2)
        n?.let { Txt("$it", style = type.meta, color = color) }
    }
}

/** A list's name, and the way to delete it. */
@Composable
private fun ListSheet(name: String, open: Int, onSave: (String, (String) -> Unit) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) = Sheet("Rename list", onClose) {
    var text by remember { mutableStateOf(name) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val save = { if (text.isNotBlank()) onSave(text.trim()) { error = it } }
    LaunchedEffect(Unit) { focus.requestFocus() }
    SheetTitle("Rename list", "$open open")
    Well(text, { text = it; error = null }, "Name", field = Modifier.focusRequester(focus), onDone = save)
    error?.let { Note(it.sentence(), Modifier.padding(top = 8.dp), Look.hot) }
    Actions {
        Key("Delete list", kind = Kind.HOT_TEXT, onClick = onDelete)
        Spacer(Modifier.weight(1f))
        Key("Cancel", kind = Kind.TEXT, onClick = onClose)
        Key("Save", kind = Kind.PALE, enabled = text.isNotBlank(), onClick = save)
    }
}

@Composable
private fun Tasks(all: TasksPage, view: TaskView, repeating: List<RepeatingRow>, today: TodayUi, ui: TasksPaneUi, openTask: String?, onOpen: (String) -> Unit, onMenu: (TaskItem) -> Unit) {
    val p = all.only(view)
    val list = (view as? TaskView.OneList)?.let { v -> all.lists.firstOrNull { it.id == v.id } }
    val one = list != null || view == TaskView.Inbox
    if (view != TaskView.Repeating && view != TaskView.Done) {
        var line by remember(view) { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        val add = { if (line.isNotBlank() && !busy) { busy = true; ui.addTo(list?.id, line.trim(), { busy = false; line = "" }) { busy = false } } }
        Well(line, { line = it }, "Add to ${list?.name ?: "Inbox"}", Modifier.padding(bottom = 14.dp), onDone = add,
            after = if (line.isBlank()) null else ({ Key("Add", Modifier.padding(end = 4.dp), Kind.TEXT, onClick = add) }))
    }
    if (view == TaskView.Repeating) return Repeating(repeating, openTask, onOpen)

    var first = true
    @Composable
    fun head(text: String, n: Int?, hot: Boolean = false) { Label(text, n?.toString(), hot = hot, first = first); first = false }
    @Composable
    fun row(t: TaskItem, meta: String, top: Boolean, late: Boolean = false, series: Boolean = false) =
        TaskLine(t, meta, { today.toggleTask(t) }, { onOpen(t.id) }, onHold = if (series) null else ({ onMenu(t) }), late = late, series = series, first = top, open = t.id == openTask)
    fun tag(t: TaskItem, day: Boolean) = taskTag(t, all.today, day, list = !one)

    if (p.late.isNotEmpty()) { head("Late", p.late.size, hot = true); p.late.forEachIndexed { i, t -> row(t, tag(t, true), i == 0, late = true) } }
    if (p.dueToday.isNotEmpty()) { head("Today", p.dueToday.count { !it.done }); p.dueToday.forEachIndexed { i, t -> row(t, tag(t, one && t.due != all.today), i == 0) } }
    if (view == TaskView.Upcoming) p.upcoming.groupBy { upcomingGroup(it.date, all.today) }.forEach { (group, rows) ->
        head(group.sentence(), rows.size); rows.forEachIndexed { i, u -> row(u.item, tag(u.item, true), i == 0, series = u.series) }
    } else if (p.upcoming.isNotEmpty()) { head("Upcoming", p.upcoming.size); p.upcoming.forEachIndexed { i, u -> row(u.item, tag(u.item, true), i == 0, series = u.series) } }
    if (p.noDate.isNotEmpty()) { head("No date", p.noDate.size); p.noDate.forEachIndexed { i, t -> row(t, tag(t, false), i == 0) } }
    val done = @Composable { p.done.forEachIndexed { i, t -> row(t, listOfNotNull(t.doneOn?.let { dueLabel(t.copy(due = it), all.today) }, t.listName.takeIf { !one }).joinToString(", "), i == 0) } }
    if (view == TaskView.Done) { head("Last 3 days", p.done.size); done() }
    else if (one && p.done.isNotEmpty()) { var open by remember(view) { mutableStateOf(false) }; Fold("Done in the last 3 days", open, { open = !open }) { done() } }
    if (if (view == TaskView.Done) p.done.isEmpty() else p.open == 0 && p.dueToday.isEmpty()) Note(when (view) {
        TaskView.Done -> "Nothing ticked in the last days."
        TaskView.Upcoming -> "Nothing planned for a later day."
        TaskView.Today -> "Nothing due today."
        else -> "Nothing here yet. Type a task above."
    }, Modifier.padding(vertical = 6.dp))
}

/** The repeating tasks themselves: each makes its next task by itself. */
@Composable
private fun Repeating(rows: List<RepeatingRow>, openTask: String?, onOpen: (String) -> Unit) = Column {
    Note(if (rows.isEmpty()) "Nothing repeats yet. Give a task a repeat and it shows here." else "Each one makes its next task by itself. Click to change or stop it.", Modifier.padding(bottom = 10.dp))
    rows.forEachIndexed { i, r ->
        Row(
            Modifier.fillMaxWidth().groove(i > 0).combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClickLabel = "Edit", onClick = { onOpen(r.id) }).heightIn(min = 58.dp),
            Arrangement.spacedBy(13.dp), Alignment.CenterVertically,
        ) {
            Icon(Icons.repeat, Look.dim, Modifier.size(20.dp))
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) { Txt(r.title, color = if (r.id == openTask) Look.lit else Look.ink); Txt(r.line.sentence(), style = type.meta) }
        }
    }
}
