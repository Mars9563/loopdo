package app.loopdo.android.tasks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.loopdo.android.habits.Fab
import app.loopdo.android.today.AddSheet
import app.loopdo.android.today.Hint
import app.loopdo.android.today.Label
import app.loopdo.android.today.TaskRow
import app.loopdo.android.today.TaskTag
import app.loopdo.android.today.TodayExtras
import app.loopdo.android.today.TodaySnack
import app.loopdo.android.ui.theme.Bracket
import app.loopdo.android.ui.theme.DashedRule
import app.loopdo.android.ui.theme.LoopDoColors
import app.loopdo.android.ui.theme.LoopDoType
import app.loopdo.client.tasks.TaskView
import app.loopdo.client.tasks.TasksPage
import app.loopdo.client.tasks.TasksViewModel
import app.loopdo.client.tasks.dueLabel
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TodayViewModel
import kotlinx.coroutines.delay

/**
 * The [tasks] tab (locked lists-tasks-v1, M11): every task, whichever day or list it is on, and the lists. Its routes:
 * "tasks", "task:<id>" (the editor) and "lists" (manage lists); kept across rotation.
 */
@Composable
fun TasksTab(today: TodayViewModel, tasks: TasksViewModel) {
    val page by today.page.collectAsStateWithLifecycle()
    val snack by today.snack.collectAsStateWithLifecycle()
    val taskSnack by tasks.message.collectAsStateWithLifecycle()
    val menuLists by tasks.lists.collectAsStateWithLifecycle()
    var route by rememberSaveable { mutableStateOf("tasks") }
    /** "all", "inbox", "done" or "list:<id>". */
    var viewKey by rememberSaveable { mutableStateOf("all") }
    var menu by remember { mutableStateOf<TaskItem?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var draftText by rememberSaveable { mutableStateOf("") }
    var draftJournal by rememberSaveable { mutableStateOf(false) }
    var lineText by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = route != "tasks" || viewKey != "all") { if (route != "tasks") route = "tasks" else viewKey = "all" }
    val p = page ?: return
    val view = p.valid(viewOf(viewKey))
    Box(Modifier.fillMaxSize()) {
        when {
            route.startsWith("task:") -> TaskEditorScreen(route.removePrefix("task:"), p.today, tasks, onClose = { route = "tasks" })
            route == "lists" -> ListsScreen(tasks, { id -> p.only(if (id == null) TaskView.Inbox else TaskView.OneList(id)).open }) { route = "tasks" }
            else -> {
                val extras = TodayExtras(emptyList(), onOpenTask = { route = "task:$it" }, onTaskMenu = { menu = it }, onOpenLists = { route = "lists" })
                TasksList(
                    p, view, today, extras, onView = { viewKey = keyOf(it) }, onLists = { route = "lists" },
                    line = lineText, onLine = { lineText = it },
                    onAddLine = { list -> if (lineText.isNotBlank()) tasks.addTo(list, lineText.trim(), { lineText = "" }, { today.showMessage(it) }) },
                )
                Fab("+ task", Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = if (snack != null) 70.dp else 14.dp)) { adding = true }
            }
        }
        snack?.let { TodaySnack(it, today, Modifier.align(Alignment.BottomCenter)) }
        taskSnack?.let { s ->
            LaunchedEffect(s.id) { delay(3_500); tasks.dismiss(s.id) }
            Text(
                s.text, style = LoopDoType.small,
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp, vertical = 12.dp).fillMaxWidth()
                    .shadow(10.dp, RoundedCornerShape(12.dp)).background(Color(0xF51E283A), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 14.dp),
            )
        }
        if (adding) {
            val saved = { adding = false; draftText = "" }
            AddSheet(
                today = p.today, lists = p.lists.map { it.id to it.name }, text = draftText, onText = { draftText = it },
                journal = draftJournal, onJournal = { draftJournal = it }, onDismiss = { adding = false },
                onAddTask = { title, due, time, listId, listName, repeat -> today.addTask(title, due, time, listId, listName, p.today, repeat, saved) },
                onAddJournal = { today.appendJournal(it, saved) },
                onNewList = tasks::newList, startList = (view as? TaskView.OneList)?.id,
            )
        }
    }
    menu?.let { t -> TaskMenuSheet(t, p.today, menuLists, tasks, onEdit = { route = "task:${t.id}" }, onClose = { menu = null }) }
}

private fun viewOf(key: String): TaskView = when {
    key == "inbox" -> TaskView.Inbox
    key == "done" -> TaskView.Done
    key.startsWith("list:") -> TaskView.OneList(key.removePrefix("list:"))
    else -> TaskView.All
}

private fun keyOf(v: TaskView): String = when (v) {
    TaskView.Inbox -> "inbox"
    TaskView.Done -> "done"
    is TaskView.OneList -> "list:${v.id}"
    else -> "all"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasksList(
    all: TasksPage, view: TaskView, vm: TodayViewModel, extras: TodayExtras, onView: (TaskView) -> Unit, onLists: () -> Unit,
    line: String, onLine: (String) -> Unit, onAddLine: (String?) -> Unit,
) {
    val p = all.only(view)
    val list = (view as? TaskView.OneList)?.let { v -> all.lists.first { it.id == v.id } }
    val one = list != null || view == TaskView.Inbox
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = LoopDoColors.accent)) { append("~/tasks") }
                    if (list != null) { withStyle(SpanStyle(color = LoopDoColors.dim)) { append(" > ") }; append("# ${list.name}") }
                    else withStyle(SpanStyle(color = LoopDoColors.dim)) { append(" ${all.open} open") }
                },
                style = LoopDoType.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (list != null) Bracket("⋮", idle = true, onClick = onLists) else Bracket("+ list", primary = true, onClick = onLists)
        }
        FlowRow {
            ListChip("[all ${all.open}]", view == TaskView.All) { onView(TaskView.All) }
            ListChip("[inbox ${all.only(TaskView.Inbox).open}]", view == TaskView.Inbox) { onView(TaskView.Inbox) }
            all.lists.forEach { l -> ListChip("# ${l.name} ${all.only(TaskView.OneList(l.id)).open}", l.id == list?.id) { onView(TaskView.OneList(l.id)) } }
            ListChip("[done]", view == TaskView.Done) { onView(TaskView.Done) }
        }
        /** Right side: the day (and time), and the list when the page isn't one list. */
        fun tag(t: TaskItem, day: Boolean, listName: Boolean = !one): String = listOfNotNull(
            (if (day) dueLabel(t, all.today) else null), t.dueTime?.let { "@$it" },
            if (listName) "· " + (t.listName?.let { "# $it" } ?: "inbox") else null,
        ).joinToString(" ").removePrefix("· ")
        if (p.late.isNotEmpty()) {
            Label("LATE ${p.late.size}", color = LoopDoColors.warn)
            p.late.forEach { t -> TaskRow(t, vm, extras) { TaskTag(tag(t, day = true), warn = true) } }
        }
        if (p.dueToday.isNotEmpty()) {
            Label("TODAY ${p.dueToday.count { !it.done }}")
            p.dueToday.forEach { t -> TaskRow(t, vm, extras) { if (!t.done) TaskTag(tag(t, day = one)) } }
        }
        if (p.upcoming.isNotEmpty()) {
            var open by rememberSaveable { mutableStateOf(true) }
            Label("UPCOMING ${p.upcoming.size}", right = if (open) "[v]" else "[>]", rightColor = LoopDoColors.accent, onClick = { open = !open })
            if (open) p.upcoming.forEach { u ->
                val tag = @Composable { TaskTag(tag(u.item, day = true)) }
                if (u.series) SeriesRow(u.item.title, { extras.onOpenTask(u.item.id) }, tag) else TaskRow(u.item, vm, extras) { tag() }
            }
        }
        if (p.noDate.isNotEmpty()) {
            Label("NO DATE ${p.noDate.size}")
            p.noDate.forEach { t -> TaskRow(t, vm, extras) { TaskTag(tag(t, day = false)) } }
        }
        val doneRows = @Composable { p.done.forEach { t -> TaskRow(t, vm, extras) { TaskTag(doneTag(t, all)) } } }
        if (view == TaskView.Done) {
            Label("DONE · LAST 3 DAYS")
            if (p.done.isEmpty()) Hint("nothing ticked in the last days.") else doneRows()
        } else if (one && p.done.isNotEmpty()) {
            var open by rememberSaveable { mutableStateOf(false) }
            Label("DONE · LAST 3 DAYS", right = if (open) "[v]" else "[>]", rightColor = LoopDoColors.accent, onClick = { open = !open })
            if (open) doneRows()
        }
        if (view != TaskView.Done && p.open == 0 && p.dueToday.isEmpty()) Hint(if (list != null) "nothing in # ${list.name}. type a task below." else if (one) "inbox is empty." else "no tasks. [+ task] adds one.")
        if (one) {
            DashedRule(Modifier.padding(vertical = 8.dp))
            LineInput(line, onLine, "+ task in " + (list?.let { "# ${it.name}" } ?: "inbox")) { onAddLine(list?.id) }
        }
        Spacer(Modifier.height(88.dp))
    }
}

private fun doneTag(t: TaskItem, all: TasksPage): String = listOfNotNull(
    t.doneOn?.let { d -> if (d == all.today) "today" else dueLabel(t.copy(due = d), all.today) }, t.listName?.let { "· # $it" },
).joinToString(" ")

/** `↻ gym   tomorrow`: a repeating task's next day. It isn't a task yet, so it can't be ticked; a tap opens the series. */
@Composable
private fun SeriesRow(title: String, onOpen: () -> Unit, trailing: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = "edit", onClick = onOpen),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    // As wide as a [ ], so the titles line up.
    Box(contentAlignment = Alignment.Center) { Text("[ ]", style = LoopDoType.body.copy(color = Color.Transparent), modifier = Modifier.clearAndSetSemantics {}); Text("↻", style = LoopDoType.body.copy(color = LoopDoColors.dim)) }
    Text(title, style = LoopDoType.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    trailing()
}
