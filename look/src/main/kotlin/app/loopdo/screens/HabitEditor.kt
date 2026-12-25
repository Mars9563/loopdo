package app.loopdo.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.loopdo.client.habits.EditorStart
import app.loopdo.client.habits.HabitDraft
import app.loopdo.client.habits.checkDraft
import app.loopdo.client.habits.targetChangeNote
import app.loopdo.client.sync.message
import app.loopdo.client.today.short
import app.loopdo.look.Actions
import app.loopdo.look.DayKeys
import app.loopdo.look.Field
import app.loopdo.look.Hue
import app.loopdo.look.HueKeys
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.LocalAccent
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Selector
import app.loopdo.look.Well
import app.loopdo.look.accent
import app.loopdo.look.sentence
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.Recurrence
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** What the habit editor asks for. */
interface HabitEditorUi {
    fun save(draft: HabitDraft, onSaved: () -> Unit, onError: (String) -> Unit)
    fun archive()
}

/**
 * A habit's settings. [start] = what the editor opened with (null = a new habit), kept while typing; [color] = the
 * colour it has, or the one a new habit would get. The type stays once there is history; a change of days or target starts
 * tomorrow; `checkDraft`'s messages show here and a refused save keeps everything.
 */
@Composable
fun HabitEditor(start: EditorStart?, today: LocalDate, ui: HabitEditorUi, color: String? = null, onClose: () -> Unit) {
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val hue = (picked ?: start?.draft?.color ?: color)?.let(Hue::of) ?: accent
    CompositionLocalProvider(LocalAccent provides hue) { EditorFields(start, today, ui, hue, picked, { picked = it }, onClose) }
}

@Composable
private fun EditorFields(start: EditorStart?, today: LocalDate, ui: HabitEditorUi, hue: Hue, picked: String?, onHue: (String) -> Unit, onClose: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    val s = start?.draft
    val isNew = start == null
    var title by rememberSaveable { mutableStateOf(s?.title ?: "") }
    var count by rememberSaveable { mutableStateOf(s?.kind == HabitKind.COUNT) }
    var target by rememberSaveable { mutableStateOf(s?.target?.takeIf { s.kind == HabitKind.COUNT }?.toString() ?: "") }
    var unit by rememberSaveable { mutableStateOf(s?.unit ?: "") }
    var step by rememberSaveable { mutableStateOf(s?.step ?: 1) }
    var stepText by rememberSaveable { mutableStateOf<String?>(null) }
    var weekly by rememberSaveable { mutableStateOf(s?.recurrence == Recurrence.WEEKDAYS) }
    var days by rememberSaveable { mutableStateOf(s?.weekdays?.map { it.value } ?: emptyList()) }
    var reminder by rememberSaveable { mutableStateOf(s?.reminderTime?.toString()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    // One save at a time: Enter again (or held) while it ran created the habit twice (ultrareview).
    var saving by remember { mutableStateOf(false) }
    val tomorrow = today.plusDays(1)
    val weekdays = days.map(DayOfWeek::of).toSet()

    fun save() {
        if (saving) return
        if (count && target.isBlank()) { error = "type a target first."; return }
        val by = stepText?.let { it.toIntOrNull() ?: 0 } ?: step
        val draft = runCatching {
            checkDraft(HabitDraft(title, if (count) HabitKind.COUNT else HabitKind.YES_NO, if (count) target.toIntOrNull() ?: 0 else 1, unit, by, if (weekly) Recurrence.WEEKDAYS else Recurrence.DAILY, weekdays, reminder?.let(LocalTime::parse), picked ?: s?.color))
        }.getOrElse { error = it.message; return }
        saving = true
        ui.save(draft, { saving = false; onClose() }) { saving = false; error = it }
    }
    val focus = remember { FocusRequester() }
    if (isNew) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val done = KeyboardOptions(imeAction = ImeAction.Done)
    val number = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done)

    Field("Name") {
        Well(title, { title = it; error = null }, if (isNew) "Like Meditate, or Water" else "", field = Modifier.focusRequester(focus), label = "Name",
            keyboard = done.copy(capitalization = KeyboardCapitalization.Sentences), onDone = ::save)
    }
    Field("Type") {
        if (start?.hasHistory == true) {
            Selector(listOf(count to if (count) "Count" else "Yes or no"), count) {}
            Note("The type stays once a habit has history. Make a new habit for a different type.", Modifier.padding(top = 9.dp))
        } else Selector(listOf(false to "Yes or no", true to "Count"), count) { count = it; error = null }
    }
    if (count) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field("Target", modifier = Modifier.weight(1f)) { Well(target, { target = it.filter(Char::isDigit).take(5); error = null }, "8", label = "Target", keyboard = number, onDone = ::save) }
            Field("Unit", modifier = Modifier.weight(1f)) { Well(unit, { unit = it.take(16); error = null }, "words", label = "Unit", keyboard = done, onDone = ::save) }
        }
        if (start != null) target.toIntOrNull()?.let { targetChangeNote(start.todayTarget, it, today) }?.let { Note(it, Modifier.padding(bottom = 18.dp)) }
        Field("One tap adds") {
            Keys {
                (listOf(1, 5, 10) + step).distinct().sorted().forEach { n -> Key("$n", on = stepText == null && step == n, say = "One tap adds $n") { step = n; stepText = null } }
                Key("Other", on = stepText != null) { stepText = if (stepText == null) "" else null }
            }
            stepText?.let { t -> Well(t, { stepText = it.filter(Char::isDigit).take(4); error = null }, "How many", Modifier.padding(top = 10.dp), label = "One tap adds", keyboard = number, onDone = ::save) }
        }
    }
    Field("Days") {
        Selector(listOf(false to "Every day", true to "Pick days"), weekly) { weekly = it; error = null }
        if (weekly) Column(Modifier.padding(top = 11.dp)) { DayKeys(weekdays) { d -> days = d.map { it.value }; error = null } }
        if (s != null && (weekly != (s.recurrence == Recurrence.WEEKDAYS) || (weekly && weekdays != s.weekdays)))
            Note("New days apply from tomorrow, ${tomorrow.short()}. Past days keep the days they had.", Modifier.padding(top = 9.dp))
    }
    Field("Reminder") {
        Keys {
            Key(reminder ?: "Pick a time", on = reminder != null) { pickTime = true }
            Key("No reminder", on = reminder == null) { reminder = null }
        }
    }
    Field("Colour", "it follows this habit everywhere") { HueKeys(hue) { onHue(it.key) } }
    Note(if (isNew) "Starts today. Every 7 done days earn a freeze, up to 2." else "To rest it for a while, use the power key on its page.")
    error?.let { Note(it.sentence(), Modifier.padding(top = 10.dp), Look.hot) }
    Actions(Modifier.padding(bottom = 6.dp)) {
        if (!isNew) Key("Archive", kind = Kind.HOT_TEXT, enabled = !saving, onClick = ui::archive)
        Spacer(Modifier.weight(1f))
        Key("Cancel", kind = Kind.TEXT, onClick = onClose)
        Key(if (isNew) "Create" else "Save", kind = Kind.PALE, enabled = !saving, onClick = ::save)
    }
    if (pickTime) TimeSheet("Reminder", reminder?.let(LocalTime::parse), { reminder = it.toString() }, { pickTime = false }, fallback = LocalTime.of(20, 0))
}
