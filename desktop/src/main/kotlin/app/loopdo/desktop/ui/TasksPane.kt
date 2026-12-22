package app.loopdo.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.loopdo.client.tasks.TaskView
import app.loopdo.client.tasks.TasksPage
import app.loopdo.client.tasks.dueLabel
import app.loopdo.client.tasks.taskTag
import app.loopdo.client.tasks.upcomingGroup
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TodayUi

/** What the page asks for besides ticking: lists, and a line typed into one. */
interface TasksPaneUi {
    fun addTo(listId: String?, title: String, onDone: () -> Unit)
    fun newList(name: String, onMade: (String) -> Unit, onError: (String) -> Unit)
    fun rename(id: String, name: String, onDone: () -> Unit, onError: (String) -> Unit)
    fun delete(id: String)
}

/** The keyboard's part of the page: `r` renames the selected list, `⌫` deletes it (twice: the first asks). */
class TasksKeys {
    var renaming by mutableStateOf<String?>(null)
    var deleting by mutableStateOf<String?>(null)
    fun rename(view: TaskView) { if (view is TaskView.OneList) { renaming = view.id; deleting = null } }
    /** True = confirmed, delete it now. */
    fun delete(view: TaskView): Boolean {
        if (view !is TaskView.OneList) return false
        if (deleting == view.id) { deleting = null; return true }
        deleting = view.id; renaming = null
        return false
    }
}

/**
 * ~/tasks on the laptop (locked lists-tasks-v1, M11): the views and lists, the chosen one's tasks grouped by when, and
 * the task editor beside them ([editor]; null = nothing open).
 */
@Composable
fun TasksPane(
    all: TasksPage, view: TaskView, onView: (TaskView) -> Unit, today: TodayUi, ui: TasksPaneUi, keys: TasksKeys,
    openTask: String?, onOpen: (String) -> Unit, onAdd: () -> Unit, editor: (@Composable () -> Unit)?,
) {
    val t = LocalType.current
    val list = (view as? TaskView.OneList)?.let { v -> all.lists.firstOrNull { it.id == v.id } }
    val title = when (view) {
        TaskView.All -> "all"; TaskView.Today -> "today"; TaskView.Upcoming -> "upcoming"; TaskView.Inbox -> "inbox"; TaskView.Done -> "done"; TaskView.Repeating -> "repeating"
        is TaskView.OneList -> "# ${list?.name.orEmpty()}"
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("~/tasks", style = t.title.copy(color = Fern.mint))
            Spacer(Modifier.width(14.dp))
            BasicText(title, style = t.title.copy(color = Fern.hi), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            BasicText("[+ task] ", style = t.small.copy(color = Fern.mint), modifier = Modifier.clickable(onClick = onAdd))
            BasicText("n", style = t.small)
        }
        Row(Modifier.fillMaxSize().padding(top = 4.dp)) {
            Column(Modifier.width(230.dp).fillMaxHeight().dashedRight().padding(end = 18.dp).verticalScroll(rememberScrollState())) {
                Views(all, view, onView, ui, keys)
            }
            Column(Modifier.weight(1f).fillMaxHeight().then(if (editor != null) Modifier.dashedRight() else Modifier).padding(horizontal = 18.dp).verticalScroll(rememberScrollState())) {
                Tasks(all, view, list?.name, today, ui, openTask, onOpen)
            }
            if (editor != null) Column(Modifier.width(370.dp).fillMaxHeight().padding(start = 18.dp).verticalScroll(rememberScrollState())) { editor() }
        }
    }
}

@Composable
private fun Views(all: TasksPage, view: TaskView, onView: (TaskView) -> Unit, ui: TasksPaneUi, keys: TasksKeys) {
    val t = LocalType.current
    var newList by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    @Composable
    fun line(label: String, count: Int, v: TaskView) {
        val on = v == view
        Row(
            Modifier.fillMaxWidth().height(32.dp).background(if (on) Fern.mint.copy(alpha = .10f) else Color.Transparent, RoundedCornerShape(8.dp)).clickable { keys.deleting = null; onView(v) }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(label, style = t.body.copy(color = if (on) Fern.mint else Fern.ink), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            BasicText("$count", style = t.small)
        }
    }
    Label("views")
    line("all", all.open, TaskView.All)
    line("today", all.only(TaskView.Today).open, TaskView.Today)
    line("upcoming", all.upcoming.size, TaskView.Upcoming)
    line("inbox", all.only(TaskView.Inbox).open, TaskView.Inbox)
    line("done", all.done.size, TaskView.Done)
    Spacer(Modifier.height(12.dp))
    Label("lists", rightContent = { BasicText("[+ list]", style = t.label.copy(color = Fern.mint), modifier = Modifier.clickable { newList = if (newList == null) "" else null; error = null }) })
    all.lists.forEach { l ->
        if (keys.renaming == l.id) NameField(l.name, { keys.renaming = null; error = null }) { name -> ui.rename(l.id, name, { keys.renaming = null; error = null }) { error = it } }
        else line("# ${l.name}", all.only(TaskView.OneList(l.id)).open, TaskView.OneList(l.id))
    }
    if (newList != null) {
        NameField("", { newList = null; error = null }) { name -> ui.newList(name, { id -> newList = null; error = null; onView(TaskView.OneList(id)) }) { error = it } }
        BasicText("enter makes the list · esc cancels", style = t.label, modifier = Modifier.padding(top = 4.dp))
    }
    error?.let { BasicText(it, style = t.small.copy(color = Fern.ember), modifier = Modifier.padding(top = 6.dp)) }
    if (view is TaskView.OneList && keys.deleting == view.id) {
        BasicText("delete this list? its tasks go to the inbox.", style = t.small.copy(color = Fern.ember), modifier = Modifier.padding(top = 10.dp))
        Row(Modifier.padding(top = 4.dp)) {
            BasicText("[delete ⌫]", style = t.small.copy(color = Fern.ember), modifier = Modifier.clickable { keys.deleting = null; ui.delete(view.id) })
            Spacer(Modifier.width(14.dp))
            BasicText("[keep]", style = t.small, modifier = Modifier.clickable { keys.deleting = null })
        }
    } else BasicText(buildAnnotatedString {
        append("click a list to see all its tasks · "); withStyle(SpanStyle(color = Fern.mint)) { append("r") }; append(" renames the selected list · ")
        withStyle(SpanStyle(color = Fern.mint)) { append("⌫") }; append(" deletes it (tasks go to the inbox)")
    }, style = t.label, modifier = Modifier.padding(top = 10.dp))
}

/** A name typed in place: enter saves it once, esc cancels. */
@Composable
private fun NameField(start: String, onCancel: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(start) }
    val focus = remember { FocusRequester() }
    Box(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        TermField(name, { name = it }, Modifier.focusRequester(focus).onPreviewKeyEvent { if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) { onCancel(); true } else false }, onEnter = { if (name.isNotBlank()) onSave(name.trim()) })
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun Tasks(all: TasksPage, view: TaskView, listName: String?, today: TodayUi, ui: TasksPaneUi, openTask: String?, onOpen: (String) -> Unit) {
    val t = LocalType.current
    val p = all.only(view)
    val one = view is TaskView.OneList || view == TaskView.Inbox
    @Composable
    fun row(task: TaskItem, meta: String, series: Boolean = false, warn: Boolean = false) =
        Box(Modifier.fillMaxWidth().background(if (task.id == openTask) Fern.mint.copy(alpha = .10f) else Color.Transparent, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp)) {
            ItemRow(if (series) " ↻ " else if (task.done) "[x]" else "[ ]", AnnotatedString(task.title), task.done, onBox = if (series) null else ({ today.toggleTask(task) }), onTitle = { onOpen(task.id) }) {
                BasicText(meta, style = t.small.copy(color = if (warn) Fern.ember else Fern.lichen), maxLines = 1)
            }
        }
    if (one || view == TaskView.All) {
        var line by remember(view) { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        val where = (view as? TaskView.OneList)?.let { "# ${listName.orEmpty()}" } ?: "inbox"
        Box(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp), contentAlignment = Alignment.CenterStart) {
            TermField(line, { line = it }, onEnter = {
                if (line.isNotBlank() && !busy) { busy = true; ui.addTo((view as? TaskView.OneList)?.id, line.trim()) { busy = false; line = "" } }
            })
            if (line.isEmpty()) BasicText("+ add to $where (enter)", style = t.small, modifier = Modifier.padding(start = 12.dp))
        }
    }
    if (p.late.isNotEmpty()) { Label("late", "${p.late.size}", leftColor = Fern.ember); p.late.forEach { row(it, taskTag(it, all.today, day = true, list = !one), warn = true) } }
    if (p.dueToday.isNotEmpty()) { Label("today ${p.dueToday.count { !it.done }}"); p.dueToday.forEach { row(it, if (it.done) "" else taskTag(it, all.today, day = one, list = !one)) } }
    if (view == TaskView.Upcoming) p.upcoming.groupBy { upcomingGroup(it.date, all.today) }.forEach { (group, rows) ->
        Label(group); rows.forEach { row(it.item, taskTag(it.item, all.today, day = false, list = true), it.series) }
    } else if (p.upcoming.isNotEmpty()) { Label("upcoming ${p.upcoming.size}"); p.upcoming.forEach { row(it.item, taskTag(it.item, all.today, day = true, list = !one), it.series) } }
    if (p.noDate.isNotEmpty()) { Label("no date ${p.noDate.size}"); p.noDate.forEach { row(it, taskTag(it, all.today, day = false, list = !one)) } }
    val doneMeta = { task: TaskItem -> task.doneOn?.let { d -> dueLabel(task.copy(due = d), all.today) }.orEmpty() }
    if (view == TaskView.Done) { Label("done · last 3 days"); p.done.forEach { row(it, doneMeta(it)) } }
    else if (one && p.done.isNotEmpty()) {
        var open by remember(view) { mutableStateOf(false) }
        Label("done · last 3 days ${p.done.size}", rightContent = { BasicText(if (open) "[v]" else "[>]", style = t.label, modifier = Modifier.clickable { open = !open }) })
        if (open) p.done.forEach { row(it, doneMeta(it)) }
    }
    val empty = if (view == TaskView.Done) p.done.isEmpty() else p.open == 0 && p.dueToday.isEmpty()
    if (empty) BasicText(when (view) {
        TaskView.Done -> "nothing ticked in the last days."
        TaskView.Upcoming -> "nothing planned for a later day."
        TaskView.Today -> "nothing due today."
        else -> "nothing here. type a task above."
    }, style = t.small, modifier = Modifier.padding(top = 6.dp))
}
