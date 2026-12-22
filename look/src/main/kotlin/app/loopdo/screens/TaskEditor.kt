package app.loopdo.screens

import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.loopdo.client.tasks.ListInfo
import app.loopdo.client.tasks.STOPPED
import app.loopdo.client.tasks.SaveScope
import app.loopdo.client.tasks.Subtask
import app.loopdo.client.tasks.TaskDetail
import app.loopdo.client.tasks.TaskDraft
import app.loopdo.client.tasks.TasksViewModel
import app.loopdo.client.tasks.nextLine
import app.loopdo.client.tasks.saveScope
import app.loopdo.client.today.short
import app.loopdo.look.Actions
import app.loopdo.look.Confirm
import app.loopdo.look.DayKeys
import app.loopdo.look.Field
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.RoundKey
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Socket
import app.loopdo.look.Stepper
import app.loopdo.look.Switch
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.groove
import app.loopdo.look.sentence
import app.loopdo.look.type
import app.loopdo.shared.task.RepeatRule
import app.loopdo.shared.task.parseRepeatRule
import app.loopdo.shared.task.toJson
import kotlinx.coroutines.flow.onEach
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** What the task editor asks for: saving (new or existing, with the series scope), steps and lists. */
interface TaskEditorUi {
    fun saveNew(draft: TaskDraft, onSaved: () -> Unit, onError: (String) -> Unit)
    fun save(id: String, seriesId: String?, draft: TaskDraft, scope: SaveScope, onSaved: () -> Unit, onError: (String) -> Unit)
    fun delete(id: String, onDone: () -> Unit)
    fun stopRepeating(templateId: String, onDone: () -> Unit)
    fun addStep(taskId: String, title: String, onDone: () -> Unit, onError: (String) -> Unit)
    fun toggleStep(id: String)
    fun deleteStep(id: String)
    /** [onDone] gets the new list's id: it is picked at once. */
    fun newList(name: String, onDone: (String) -> Unit, onError: (String) -> Unit)
}

/** The view model behind the editor; a new task is made with [create], so its notes, list and repeat are all kept. */
class TaskBinding(
    private val tasks: TasksViewModel? = null,
    private val create: (TaskDraft, () -> Unit, (String) -> Unit) -> Unit = { _, _, e -> e("a new task can't be made here.") },
) : TaskEditorUi {
    private val vm get() = tasks!!
    override fun saveNew(draft: TaskDraft, onSaved: () -> Unit, onError: (String) -> Unit) = create(draft, onSaved, onError)
    override fun save(id: String, seriesId: String?, draft: TaskDraft, scope: SaveScope, onSaved: () -> Unit, onError: (String) -> Unit) { vm.save(id, seriesId, draft, scope, onSaved, onError) }
    override fun delete(id: String, onDone: () -> Unit) { vm.delete(id, onDone) }
    override fun stopRepeating(templateId: String, onDone: () -> Unit) { vm.stopRepeating(templateId, onDone) }
    override fun addStep(taskId: String, title: String, onDone: () -> Unit, onError: (String) -> Unit) { vm.addSubtask(taskId, title, onDone, onError) }
    override fun toggleStep(id: String) { vm.toggleSubtask(id) }
    override fun deleteStep(id: String) { vm.deleteSubtask(id) }
    override fun newList(name: String, onDone: (String) -> Unit, onError: (String) -> Unit) { vm.newList(name, onDone, onError) }
}

/** A stored task with what the editor needs to know about its series. */
class StoredTask(val detail: TaskDetail, val rule: RepeatRule?, val stopped: Boolean, val skip: Boolean, val steps: List<Subtask>) {
    /** The day it has been late since: the server's record once it was moved, else its own day while it is late now. */
    fun lateSince(today: LocalDate): LocalDate? = (detail.lateSince ?: detail.due?.takeIf { it < today && detail.completedOn == null })?.takeIf { !detail.isTemplate }
}

/** Task [id] as it is stored now; null while it loads. [onGone] = it was deleted meanwhile (another device). */
@Composable
fun storedTask(vm: TasksViewModel, id: String, onGone: () -> Unit): StoredTask? {
    var seen by remember(id) { mutableStateOf(false) }
    val gone by rememberUpdatedState(onGone)
    val detail by remember(id) { vm.task(id).onEach { if (it != null) seen = true else if (seen) gone() } }.collectAsState(null)
    val steps by remember(id) { vm.subtasks(id) }.collectAsState(emptyList())
    val templates by vm.templates.collectAsState()
    val d = detail ?: return null
    val series = templates.firstOrNull { it.id == d.templateId }
    val stopped = series?.generatedThrough == STOPPED
    return StoredTask(d, series?.rule?.takeIf { !stopped }, stopped, series?.skipIfMissed == true && !stopped, steps)
}

/**
 * Everything about one task ([detail] null = a new one): name, when, list, repeat, checklist and notes. A copy of a
 * repeating task asks "only this one" or "this and the next ones" on Save. Typed text survives rotation and refusals.
 */
@Composable
fun TaskEditor(
    detail: TaskDetail?, seriesRule: RepeatRule?, steps: List<Subtask>, lists: List<ListInfo>, today: LocalDate, ui: TaskEditorUi,
    /** The copy's series was stopped: it is a plain task again (M11). */
    stopped: Boolean = false,
    /** A new task's list. */
    startList: String? = null,
    /** True while something typed isn't saved yet. */
    onDirty: (Boolean) -> Unit = {},
    /** M12: the copy's series has "skip if missed" on (the series itself shows its own, [TaskDetail.skipIfMissed]). */
    seriesSkip: Boolean = false,
    onClose: () -> Unit,
) = Column(Modifier.fillMaxWidth()) {
    val id = detail?.id
    val firstRule = detail?.repeat ?: seriesRule
    val firstList = if (detail == null) startList else detail.listId
    var title by rememberSaveable(id) { mutableStateOf(detail?.title.orEmpty()) }
    var notes by rememberSaveable(id) { mutableStateOf(detail?.notes.orEmpty()) }
    var dueText by rememberSaveable(id) { mutableStateOf((if (detail == null) today.takeIf { startList == null } else detail.due)?.toString()) }
    var timeText by rememberSaveable(id) { mutableStateOf(detail?.time?.toString()) }
    var listId by rememberSaveable(id) { mutableStateOf(firstList) }
    var ruleText by rememberSaveable(id) { mutableStateOf(firstRule?.toJson()) }
    /** null = untouched: the stored switch shows until it is flipped (the series can arrive after its copy). */
    var skipEdit by rememberSaveable(id) { mutableStateOf<Boolean?>(null) }
    var step by rememberSaveable(id) { mutableStateOf("") }
    var newList by rememberSaveable(id) { mutableStateOf<String?>(null) }
    var error by rememberSaveable(id) { mutableStateOf<String?>(null) }
    /** Saved without a title: said right under it, where it is missing. */
    var untitled by rememberSaveable(id) { mutableIntStateOf(0) }
    var asking by rememberSaveable(id) { mutableStateOf(false) }
    var deleting by rememberSaveable(id) { mutableStateOf(false) }
    var pickDate by rememberSaveable(id) { mutableStateOf(false) }
    var pickTime by rememberSaveable(id) { mutableStateOf(false) }
    // A copy's series can arrive after the copy: adopt its rule, so "this and the next ones" never ends the series.
    LaunchedEffect(seriesRule) { if (ruleText == null && detail?.repeat == null && seriesRule != null) ruleText = seriesRule.toJson() }
    val due = dueText?.let(LocalDate::parse); val time = timeText?.let(LocalTime::parse); val rule = ruleText?.let(::parseRepeatRule)
    val skip = skipEdit ?: (detail?.skipIfMissed == true || seriesSkip)
    val scope = detail?.let { saveScope(it.isTemplate, it.isInstance && !stopped) } ?: SaveScope.ONE
    /** A done task keeps its date (re-dating a late one would make it on time) and can't be deleted. */
    val done = detail?.completedOn != null
    val firstDue = if (detail == null) today.takeIf { startList == null } else detail.due
    val dirty = title != detail?.title.orEmpty() || due != firstDue || time != detail?.time || rule != firstRule || skipEdit != null || listId != firstList || notes != detail?.notes.orEmpty() || step.isNotBlank() || !newList.isNullOrBlank()
    LaunchedEffect(dirty) { onDirty(dirty) }
    DisposableEffect(Unit) { onDispose { onDirty(false) } }

    // One write at a time per action: Enter again (or held) while it ran made a second task, list or step (ultrareview).
    var saving by remember { mutableStateOf(false) }
    var listBusy by remember { mutableStateOf(false) }
    var stepBusy by remember { mutableStateOf(false) }
    fun save(s: SaveScope) {
        if (saving) return
        // "Every few days" counts from the task's own day unless nothing about it was touched.
        val r = if (rule is RepeatRule.EveryNDays && (rule != firstRule || due != firstDue)) rule.copy(anchor = due ?: today) else rule
        val d = TaskDraft(title.trim(), notes.trim().ifEmpty { null }, due, time, listId?.let(UUID::fromString), r, skipIfMissed = skip && r != null)
        saving = true
        val failed = { e: String -> saving = false; error = e }
        if (detail == null) ui.saveNew(d, onClose, failed) else ui.save(detail.id, detail.templateId ?: detail.id.takeIf { detail.isTemplate }, d, s, onClose, failed)
    }
    fun makeList() {
        val name = newList?.trim().orEmpty()
        if (name.isEmpty() || listBusy) return
        listBusy = true
        ui.newList(name, { made -> listBusy = false; newList = null; listId = made; error = null }) { listBusy = false; error = it }
    }
    val focus = remember { FocusRequester() }
    var adding by remember { mutableStateOf(false) }
    /** Saves; a list name or checklist item that was typed but not added yet goes in first, so nothing typed is dropped. */
    fun submit() {
        if (saving || adding || listBusy || stepBusy) return
        if (title.isBlank()) { untitled++; runCatching { focus.requestFocus() }; return }
        val failed = { e: String -> adding = false; error = e }
        val list = newList?.trim().orEmpty()
        when {
            list.isNotEmpty() -> { adding = true; ui.newList(list, { made -> adding = false; newList = null; listId = made; submit() }, failed) }
            detail != null && step.isNotBlank() -> { adding = true; ui.addStep(detail.id, step.trim(), { adding = false; step = ""; submit() }, failed) }
            scope == SaveScope.ASK -> asking = true
            else -> save(scope)
        }
    }
    if (detail == null) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Field("Task") {
        Well(title, { title = it; error = null; untitled = 0 }, "What needs doing?", field = Modifier.focusRequester(focus), lines = 1, label = "Task",
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), onDone = ::submit)
        if (untitled > 0) {
            // Each try brings it into sight: Save is at the other end of the editor.
            val sight = remember { BringIntoViewRequester() }
            LaunchedEffect(untitled) { withFrameNanos { }; sight.bringIntoView() }
            Note("Why don't you give the task a title.", Modifier.bringIntoViewRequester(sight).padding(top = 8.dp), Look.hot)
        }
    }
    Field("When") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val near = listOf(today, today.plusDays(1))
            Keys {
                Key("Today", on = due == today, enabled = !done) { dueText = today.toString() }
                Key("Tomorrow", on = due == near[1], enabled = !done) { dueText = near[1].toString() }
                Key(due?.takeIf { it !in near }?.short() ?: "Pick a date", on = due != null && due !in near, enabled = !done) { pickDate = true }
                if (detail?.isTemplate != true) Key("No date", on = due == null, enabled = !done) { dueText = null; timeText = null }
            }
            Keys { Key(time?.toString() ?: "Add a time", on = time != null, enabled = due != null && !done) { pickTime = true } }
        }
    }
    Field("List") {
        ListKeys(lists.mapNotNull { l -> l.id?.let { it to l.name } }, listId, { listId = it }, newList, { newList = it; error = null }, ::makeList)
    }
    Field("Repeat") {
        val from = due ?: today
        Keys {
            Key("Never", on = rule == null) { ruleText = null }
            Key("Daily", on = rule == RepeatRule.Daily) { ruleText = RepeatRule.Daily.toJson() }
            Key("Weekly", on = rule is RepeatRule.Weekly) { ruleText = RepeatRule.Weekly(setOf(from.dayOfWeek)).toJson() }
            Key("Monthly", on = rule is RepeatRule.MonthlyOnDay) { ruleText = RepeatRule.MonthlyOnDay(from.dayOfMonth).toJson() }
            Key("Every few days", on = rule is RepeatRule.EveryNDays) { ruleText = RepeatRule.EveryNDays(2, from).toJson() }
        }
        rule?.let { r ->
            RepeatDetails(r) { ruleText = it.toJson() }
            Note(nextLine(r, maxOf(from, today)) + ".", Modifier.padding(top = 9.dp))
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 54.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Txt("Skip if missed", style = type.small); Note("It never turns late") }
                Switch(skip, "Skip if missed") { skipEdit = it }
            }
        }
    }
    if (detail != null) Field(if (detail.isTemplate) "Checklist, each new one gets it" else "Checklist", if (steps.isEmpty() || detail.isTemplate) null else "${steps.count { it.done }} of ${steps.size}") {
        steps.forEachIndexed { i, s ->
            Row(Modifier.fillMaxWidth().groove(i > 0).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Socket(s.done, false, s.title) { ui.toggleStep(s.id) }
                Txt(s.title, Modifier.weight(1f).padding(vertical = 6.dp), color = if (s.done) Look.dim else Look.ink)
                RoundKey(Icons.x, "Remove ${s.title}", flat = true) { ui.deleteStep(s.id) }
            }
        }
        val add = { if (step.isNotBlank() && !stepBusy) { stepBusy = true; ui.addStep(detail.id, step.trim(), { stepBusy = false; step = "" }) { stepBusy = false; error = it } } }
        Well(step, { step = it }, "Add an item", Modifier.padding(top = if (steps.isEmpty()) 0.dp else 8.dp),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), onDone = add,
            after = if (step.isBlank()) null else ({ Key("Add", Modifier.padding(end = 4.dp), Kind.TEXT, onClick = add) }))
    }
    Field("Notes") { Well(notes, { notes = it; error = null }, "", lines = 3, label = "Notes", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)) }
    error?.let { Note(it.sentence(), Modifier.padding(bottom = 4.dp), Look.hot) }
    Actions(Modifier.padding(bottom = 6.dp)) {
        val series = detail?.templateId?.takeIf { !stopped } ?: detail?.id?.takeIf { detail.isTemplate }
        when {
            detail == null -> Unit
            detail.isTemplate -> Key("Stop repeating", kind = Kind.HOT_TEXT) { ui.stopRepeating(series!!, onClose) }
            !done -> Key("Delete", kind = Kind.HOT_TEXT) { deleting = true }
        }
        Spacer(Modifier.weight(1f))
        if (series != null && detail?.isTemplate == false) Key("Stop repeating", kind = Kind.TEXT) { ui.stopRepeating(series, onClose) }
        Key(if (detail == null) "Add" else "Save", kind = Kind.PALE, enabled = !saving && !adding, onClick = ::submit)
    }

    if (asking) Sheet("Change which ones?", { asking = false }) {
        SheetTitle("Change which ones?")
        Note("Done and past ones stay as they were.")
        Actions {
            Spacer(Modifier.weight(1f))
            Key("Only this one") { asking = false; save(SaveScope.ONE) }
            Key("This and the next ones", kind = Kind.PALE) { asking = false; save(SaveScope.SERIES) }
        }
    }
    if (deleting && detail != null) Confirm("Delete \"${detail.title}\"?", "It can't be brought back.", "Delete", { deleting = false; ui.delete(detail.id, onClose) }, { deleting = false })
    if (pickDate) DateSheet("When", due?.takeIf { it >= today }, today, today, { dueText = it.toString() }, { pickDate = false })
    if (pickTime) TimeSheet("Time", time, { timeText = it.toString() }, { pickTime = false }, onNone = { timeText = null })
}

/** Under a repeat choice: the weekdays, the day of the month, or how many days. */
@Composable
fun RepeatDetails(rule: RepeatRule, onRule: (RepeatRule) -> Unit) {
    val row: @Composable (@Composable () -> Unit) -> Unit = { c -> Row(Modifier.padding(top = 11.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) { c() } }
    when (rule) {
        is RepeatRule.Weekly -> Column(Modifier.padding(top = 11.dp)) { DayKeys(rule.days) { if (it.isNotEmpty()) onRule(RepeatRule.Weekly(it)) } }
        is RepeatRule.MonthlyOnDay -> row {
            Note("On day")
            Stepper(rule.day.toString(), "One day earlier", "One day later", { if (rule.day > 1) onRule(RepeatRule.MonthlyOnDay(rule.day - 1)) }, { if (rule.day < 31) onRule(RepeatRule.MonthlyOnDay(rule.day + 1)) })
        }
        is RepeatRule.EveryNDays -> row {
            Note("Every")
            Stepper(rule.n.toString(), "Fewer days", "More days", { if (rule.n > 2) onRule(rule.copy(n = rule.n - 1)) }, { if (rule.n < 365) onRule(rule.copy(n = rule.n + 1)) })
            Note("days")
        }
        RepeatRule.Daily -> Unit
    }
}

/** Every list as a key, with a way to make one right here: what was typed elsewhere stays. [newName] null = closed. */
@Composable
fun ListKeys(lists: List<Pair<String, String>>, chosen: String?, onPick: (String?) -> Unit, newName: String?, onNewName: (String?) -> Unit, onMake: () -> Unit) = Column {
    Keys {
        Key("Inbox", on = chosen == null) { onPick(null) }
        lists.forEach { (id, name) -> Key(name, on = chosen == id) { onPick(id) } }
        Key("List", icon = Icons.plus, say = "New list") { onNewName(if (newName == null) "" else null) }
    }
    if (newName != null) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        Well(newName, { onNewName(it) }, "Name of the new list", Modifier.padding(top = 10.dp), Modifier.focusRequester(focus),
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), onDone = onMake,
            after = { Key("Make", Modifier.padding(end = 4.dp), Kind.TEXT, enabled = newName.isNotBlank(), onClick = onMake) })
    }
}
