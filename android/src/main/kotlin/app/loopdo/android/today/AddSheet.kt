package app.loopdo.android.today

import app.loopdo.android.ui.Say
import androidx.compose.runtime.key
import app.loopdo.screens.life.AddMode
import app.loopdo.screens.life.AddForm
import app.loopdo.screens.life.addModes
import app.loopdo.screens.life.LifeScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.loopdo.android.ui.Gap
import app.loopdo.client.tasks.repeatChipCycle
import app.loopdo.client.tasks.repeatChipLabel
import app.loopdo.client.tasks.repeatLine
import app.loopdo.client.today.short
import app.loopdo.look.Actions
import app.loopdo.look.Field
import app.loopdo.look.Foot
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Selector
import app.loopdo.look.Sheet
import app.loopdo.look.Well
import app.loopdo.look.sentence
import app.loopdo.screens.DateSheet
import app.loopdo.screens.ListKeys
import app.loopdo.screens.RepeatDetails
import app.loopdo.screens.TimeSheet
import app.loopdo.shared.task.RepeatRule
import app.loopdo.shared.task.parseRepeatRule
import app.loopdo.shared.task.toJson
import java.time.LocalDate
import java.time.LocalTime

/** Makes a list and answers with its id, or with what went wrong. */
typealias NewList = (name: String, onMade: (String) -> Unit, onError: (String) -> Unit) -> Unit

/**
 * What was refused since the sheet opened, until its text changes, for [AddSheet]'s error. Said on the page it lay under
 * the sheet, so a task of more than 300 characters seemed to do nothing (review of 2026-12).
 */
@Composable
fun refusedHere(text: String, vararg said: Say?): String? {
    val opened = remember { System.nanoTime() }
    var words by remember(text) { mutableStateOf<String?>(null) }
    val last = said.filterNotNull().filter { it.bad && it.id > opened }.maxByOrNull { it.id }
    LaunchedEffect(last?.id) { if (last != null) words = last.text }
    return words
}

private enum class When { TODAY, TOMORROW, PICKED, NONE }

/** Add a task or a line for today's journal: from the round key in the app, and from the widget as a pop-up. */
@Composable
fun AddSheet(
    today: LocalDate, lists: List<Pair<String, String>>, text: String, onText: (String) -> Unit, journal: Boolean, onJournal: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onAddTask: (title: String, due: LocalDate?, time: LocalTime?, listId: String?, listName: String?, repeat: RepeatRule?) -> Unit,
    onAddJournal: (String) -> Unit, onNewList: NewList,
    /** A refusal, in plain words; the text stays. */
    error: String? = null,
    /** The list it opens with (from a list's page); the task then starts without a date. */
    startList: String? = null,
    /** What you track can be written down here too. */
    life: LifeScope? = null,
) = Sheet("Add", onDismiss) {
    var track by rememberSaveable { mutableStateOf<AddMode?>(null) }
    val modes = life?.addModes() ?: listOf(AddMode.TASK, AddMode.LINE)
    val mode = track?.takeIf { it in modes } ?: if (journal) AddMode.LINE else AddMode.TASK
    Selector(modes.map { it to if (it == AddMode.LINE && modes.size < 4) "Journal line" else it.words }, mode) { m -> track = m.takeIf { it.tracks }; if (!m.tracks) onJournal(m == AddMode.LINE) }
    Gap(if (mode.tracks) 20.dp else 12.dp)
    if (mode.tracks) {
        error?.let { Note(it.sentence(), Modifier.padding(bottom = 12.dp), Look.hot) }
        key(mode) { life!!.AddForm(mode, onDismiss) }
    }
    else TaskOrLine(today, lists, text, onText, journal, onDismiss, onAddTask, onAddJournal, onNewList, error, startList)
}

@Composable
private fun TaskOrLine(
    today: LocalDate, lists: List<Pair<String, String>>, text: String, onText: (String) -> Unit, journal: Boolean, onDismiss: () -> Unit,
    onAddTask: (title: String, due: LocalDate?, time: LocalTime?, listId: String?, listName: String?, repeat: RepeatRule?) -> Unit,
    onAddJournal: (String) -> Unit, onNewList: NewList, error: String?, startList: String?,
) {
    var day by rememberSaveable { mutableStateOf(if (startList == null) When.TODAY else When.NONE) }
    var picked by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var time by rememberSaveable { mutableStateOf<LocalTime?>(null) }
    var listId by rememberSaveable { mutableStateOf(startList) }
    /** A list made here, until [lists] has it: "id\nname". */
    var made by rememberSaveable { mutableStateOf<String?>(null) }
    val all = lists + listOfNotNull(made?.split('\n', limit = 2)?.let { it[0] to it[1] }).filter { m -> lists.none { it.first == m.first } }
    var newList by rememberSaveable { mutableStateOf<String?>(null) }
    var listError by rememberSaveable { mutableStateOf<String?>(null) }
    var making by remember { mutableStateOf(false) }
    var pickList by rememberSaveable { mutableStateOf(false) }
    /** The repeat as its JSON (rotation-safe), or null = once. */
    var rule by rememberSaveable { mutableStateOf<String?>(null) }
    val repeat = rule?.let(::parseRepeatRule)
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val due = when (day) { When.TODAY -> today; When.TOMORROW -> today.plusDays(1); When.PICKED -> picked; When.NONE -> null }
    fun make(then: (String, String) -> Unit = { _, _ -> }) {
        val name = newList?.trim().orEmpty()
        if (name.isEmpty() || making) return
        making = true
        onNewList(name, { id -> making = false; made = "$id\n$name"; listId = id; newList = null; listError = null; pickList = false; then(id, name) }) { making = false; listError = it }
    }
    fun submit() {
        if (text.isBlank()) return
        fun add(list: String?, name: String?) = onAddTask(text, due, time.takeIf { due != null }, list, name, repeat)
        when {
            journal -> onAddJournal(text)
            !newList.isNullOrBlank() -> make { id, name -> add(id, name) } // a list name typed but not made yet: make it first
            else -> add(listId, all.firstOrNull { it.first == listId }?.second)
        }
    }

    Well(
        text, onText, if (journal) "A line for today" else "What needs doing?", field = Modifier.focusRequester(focus), label = if (journal) "A line for today" else "Task",
        keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), onDone = ::submit,
    )
    error?.let { Note(it.sentence(), Modifier.padding(top = 8.dp), Look.hot) }
    if (!journal) Column(Modifier.padding(top = 12.dp)) {
        Field("When") {
            Keys {
                Key("Today", on = day == When.TODAY) { day = When.TODAY }
                Key("Tomorrow", on = day == When.TOMORROW) { day = When.TOMORROW }
                Key(picked?.takeIf { day == When.PICKED }?.short() ?: "Pick a date", on = day == When.PICKED) { pickDate = true }
                Key("No date", on = day == When.NONE) { day = When.NONE; time = null }
            }
        }
        Keys {
            Key(time?.toString() ?: "Time", on = time != null, enabled = due != null) { pickTime = true }
            Key(all.firstOrNull { it.first == listId }?.second ?: "Inbox", on = listId != null || pickList, say = "List: " + (all.firstOrNull { it.first == listId }?.second ?: "Inbox")) { pickList = !pickList }
            Key(repeatChipLabel(repeat), on = repeat != null) { rule = repeatChipCycle(repeat, due ?: today)?.toJson() }
        }
        if (pickList) {
            Gap(13.dp)
            ListKeys(all, listId, { listId = it; pickList = false; newList = null }, newList, { newList = it; listError = null }, { make() })
            listError?.let { Note(it.sentence(), Modifier.padding(top = 8.dp), Look.hot) }
        }
        repeat?.let { r ->
            if (r is RepeatRule.Weekly) RepeatDetails(r) { rule = it.toJson() }
            Note(repeatLine(r, due ?: today).sentence() + ".", Modifier.padding(top = 10.dp))
        }
    }
    Foot {
        Actions {
            Spacer(Modifier.weight(1f))
            Key("Cancel", kind = Kind.TEXT, onClick = onDismiss)
            Key(if (journal) "Save" else "Add", kind = Kind.PALE, enabled = text.isNotBlank(), onClick = ::submit)
        }
    }

    if (pickDate) DateSheet("When", picked, today, today, { picked = it; day = When.PICKED }, { pickDate = false })
    if (pickTime) TimeSheet("Time", time, { time = it }, { pickTime = false }, onNone = { time = null })
}
