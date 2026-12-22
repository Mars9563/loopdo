package app.loopdo.android.tasks

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.loopdo.android.ui.Heading
import app.loopdo.android.ui.Page
import app.loopdo.android.ui.Say
import app.loopdo.client.tasks.ListInfo
import app.loopdo.client.tasks.TasksViewModel
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.lateName
import app.loopdo.client.today.short
import app.loopdo.look.Actions
import app.loopdo.look.Confirm
import app.loopdo.look.Field
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Line
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Well
import app.loopdo.look.sentence
import app.loopdo.screens.DateSheet
import app.loopdo.screens.TaskBinding
import app.loopdo.screens.TaskEditor
import app.loopdo.screens.count
import app.loopdo.screens.lateMeta
import app.loopdo.screens.storedTask
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The next Saturday after today, as the menu offers it. */
fun weekendAfter(today: LocalDate): LocalDate = today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))

/** One stored task (or a repeating one) in the shared editor. Going back with something typed asks first. */
@Composable
fun TaskEditorPage(id: String, today: LocalDate, vm: TasksViewModel, say: Say?, onClose: () -> Unit) {
    val lists by vm.lists.collectAsStateWithLifecycle()
    val task = storedTask(vm, id, onClose)
    val ui = remember(vm) { TaskBinding(vm) }
    var dirty by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val back = { if (dirty) leaving = true else onClose() }
    val late = task?.lateSince(today)
    Page({ Heading(if (task?.detail?.isTemplate == true) "Repeating task" else "Edit task", late?.let { "Late since ${it.lateName(today)}" }, hot = true, onBack = back) }, onBack = back, say = say) {
        if (task != null) TaskEditor(task.detail, task.rule, task.steps, lists, today, ui, task.stopped, onDirty = { dirty = it }, seriesSkip = task.skip, onClose = onClose)
    }
    if (leaving) Confirm("Leave without saving?", "What you changed here isn't saved yet.", "Leave", { leaving = false; onClose() }) { leaving = false }
}

/** Holding a task: another day or list, the editor, or delete (asks first: a deleted task can't come back). */
@Composable
fun TaskMenu(t: TaskItem, today: LocalDate, lists: List<ListInfo>, vm: TasksViewModel, onEdit: () -> Unit, onClose: () -> Unit) {
    var picking by rememberSaveable(t.id) { mutableStateOf(false) }
    var deleting by rememberSaveable(t.id) { mutableStateOf(false) }
    fun act(block: () -> Unit) { onClose(); block() }
    Sheet(t.title, onClose) {
        SheetTitle(t.title, if (t.lateSince != null && !t.done) "Late " + lateMeta(t, today) else null, hot = true)
        if (!t.done) Field("Move to") {
            val weekend = weekendAfter(today)
            val days = listOf("Today" to today, "Tomorrow" to today.plusDays(1), weekend.short() to weekend).distinctBy { it.second }
            Keys {
                days.forEach { (label, date) -> Key(label, on = t.due == date) { act { vm.move(t.id, date) } } }
                val other = t.due?.takeIf { d -> d > today && days.none { it.second == d } }
                Key(other?.short() ?: "Pick a date", on = other != null) { picking = true }
                Key("No date", on = t.due == null) { act { vm.move(t.id, null) } }
            }
        }
        Field("List") {
            Keys { lists.forEach { l -> Key(if (l.id == null) "Inbox" else l.name, on = l.id == t.listId) { act { vm.moveToList(t.id, l.id, if (l.id == null) "the inbox" else l.name) } } } }
        }
        Actions {
            // A done task stays in the history: no delete.
            if (!t.done) Key("Delete", kind = Kind.HOT_TEXT) { deleting = true }
            Spacer(Modifier.weight(1f))
            Key("Edit") { act(onEdit) }
            Key("Close", kind = Kind.TEXT, onClick = onClose)
        }
        if (picking) DateSheet("Move to", t.due?.takeIf { it >= today }, today, today, { d -> act { vm.move(t.id, d) } }, { picking = false })
        if (deleting) Confirm("Delete \"${t.title}\"?", "It can't be brought back.", "Delete", { act { vm.delete(t.id) } }) { deleting = false }
    }
}

/** The lists: how much is open in each, a new one, and rename or delete (its tasks go to the inbox). */
@Composable
fun ListsPage(vm: TasksViewModel, open: (String?) -> Int, say: Say?, onBack: () -> Unit) {
    val lists by vm.lists.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var fresh by rememberSaveable { mutableStateOf("") }
    var freshError by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done)
    fun make() {
        if (fresh.isBlank() || busy) return
        busy = true
        vm.saveList(null, fresh, { busy = false; fresh = ""; freshError = null }) { busy = false; freshError = it }
    }
    Page({ Heading("Lists", onBack = onBack) }, onBack = onBack, say = say) {
        lists.forEachIndexed { i, l ->
            Line(if (l.id == null) "Inbox" else l.name, first = i == 0) {
                Note("${open(l.id)} open" + if (l.id == null) ", always here" else "")
                l.id?.let { id -> Key("Rename", say = "Rename ${l.name}") { editing = id; name = l.name; error = null } }
            }
        }
        Label("New list")
        Well(fresh, { fresh = it; freshError = null }, "Name", keyboard = words, onDone = ::make)
        freshError?.let { Note(it.sentence(), Modifier.padding(top = 8.dp), Look.hot) }
        Actions { Spacer(Modifier.weight(1f)); Key("Save", kind = Kind.PALE, enabled = fresh.isNotBlank(), onClick = ::make) }
    }
    val list = lists.firstOrNull { it.id != null && it.id == editing } ?: return
    val close = { editing = null }
    val save = { vm.saveList(list.id, name, close) { error = it } }
    Sheet("Rename list", close) {
        SheetTitle("Rename list")
        Well(name, { name = it; error = null }, "Name", keyboard = words, onDone = { save() })
        error?.let { Note(it.sentence(), Modifier.padding(top = 8.dp), Look.hot) }
        val n = open(list.id)
        Note(if (n == 0) "Deleting it deletes no tasks." else "Deleting it moves its ${count(n, "open task")} to the inbox.", Modifier.padding(top = 12.dp))
        Actions {
            Key("Delete list", kind = Kind.HOT_TEXT) { vm.deleteList(list.id!!, close) }
            Spacer(Modifier.weight(1f))
            Key("Save", kind = Kind.PALE, enabled = name.isNotBlank()) { save() }
        }
    }
}
