package app.loopdo.screens

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.loopdo.shared.remind.ReminderPrefs
import app.loopdo.client.settings.SettingsUi
import app.loopdo.client.settings.leadLabel
import app.loopdo.client.settings.nextLead
import app.loopdo.look.Actions
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Line
import app.loopdo.look.Look
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Stepper
import app.loopdo.look.Switch
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.focusRing
import app.loopdo.look.groove
import app.loopdo.look.sunk
import app.loopdo.look.type
import java.time.LocalTime

/** "Kolkata" from Asia/Kolkata: how a zone is named on a key. */
fun zoneCity(id: String): String = id.substringAfterLast('/').replace('_', ' ')

/** Whether everything is on the server, with the key that makes a copy of it all. */
@Composable
fun DataRow(ui: SettingsUi, onExport: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Txt(ui.data.first, color = if (ui.waitingNow) Look.amber else Look.green)
        ui.data.second?.let { Txt(it, style = type.meta) }
    }
    Key("Export", say = "Export journal, photos and data", onClick = onExport)
}

/** The five reminders with their switches and times. */
@Composable
fun ReminderRows(p: ReminderPrefs, onChange: (ReminderPrefs) -> Unit) = Column(Modifier.fillMaxWidth()) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Line("Habits", first = true) { Switch(p.habits, "Habit reminders") { onChange(p.copy(habits = it)) } }
    Line("Tasks") { Switch(p.tasks, "Task reminders") { onChange(p.copy(tasks = it)) } }
    Line("Journal") {
        Key(p.journalAt.toString(), on = open == "journal", say = "Journal reminder at ${p.journalAt}") { open = if (open == "journal") null else "journal" }
        Switch(p.journal, "Journal reminder") { onChange(p.copy(journal = it)) }
    }
    if (open == "journal") Quarter(p.journalAt) { onChange(p.copy(journalAt = it)) }
    Line("Before the day ends") {
        Key(leadLabel(p.dayEndLead), say = "Reminds ${leadLabel(p.dayEndLead)} before the day ends. Changes it.") { onChange(p.copy(dayEndLead = nextLead(p.dayEndLead))) }
        Switch(p.dayEnd, "Day end reminder") { onChange(p.copy(dayEnd = it)) }
    }
    Line("Weekly review", note = "Sunday") {
        Key(p.weekReviewAt.toString(), on = open == "week", say = "Weekly review at ${p.weekReviewAt}") { open = if (open == "week") null else "week" }
        Switch(p.weekReview, "Weekly review reminder") { onChange(p.copy(weekReview = it)) }
    }
    if (open == "week") Quarter(p.weekReviewAt) { onChange(p.copy(weekReviewAt = it)) }
}

/** A time in steps of 15 minutes. */
@Composable
private fun Quarter(at: LocalTime, onChange: (LocalTime) -> Unit) = Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp), Alignment.CenterEnd) {
    Stepper(at.toString(), "15 minutes earlier", "15 minutes later", { onChange(at.minusMinutes(15)) }, { onChange(at.plusMinutes(15)) })
}

/** The nine whole hours a day can end at. */
@Composable
fun HourKeys(hour: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) = Keys(modifier) { (0..8).forEach { h -> Key("%02d:00".format(h), on = h == hour) { onPick(h) } } }

@Composable
fun NameSheet(name: String, onSave: (String) -> Unit, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(name) }
    val save = { if (text.isNotBlank()) { onSave(text); onClose() } }
    Sheet("Name", onClose) {
        SheetTitle("Name")
        Well(text, { text = it.take(60) }, "Your name", onDone = save, keyboard = KeyboardOptions(imeAction = ImeAction.Done))
        Actions { Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key("Save", kind = Kind.PALE, enabled = text.isNotBlank(), onClick = save) }
    }
}

/** Only the admin sees this: whether new people can make an account. [state] = the client's words for it. */
@Composable
fun AdminRow(state: String, onChange: (Boolean) -> Unit) {
    Label("Admin", "only you see this")
    Line("New sign-ups", first = true) { if (state == "[…]") Txt("Asking the server", style = type.meta) else Switch(state == "[open]", "New sign-ups", onChange = onChange) }
}

/** One time zone to pick. */
@Composable
fun ZoneRow(id: String, first: Boolean, onPick: () -> Unit) = Txt(
    id.replace('_', ' '), Modifier.fillMaxWidth().groove(!first).combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onPick).heightIn(min = 50.dp).padding(vertical = 13.dp),
)

/** The six digits of an emailed code: one field drawn as six wells. */
@Composable
fun CodeWells(code: String, onCode: (String) -> Unit, modifier: Modifier = Modifier) = BasicTextField(
    code, { v -> onCode(v.filter(Char::isDigit).take(6)) }, modifier.semantics { contentDescription = "The six digits" },
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    decorationBox = {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            repeat(6) { i -> Box(Modifier.weight(1f).widthIn(max = 52.dp).heightIn(min = 58.dp).sunk(10.dp).focusRing(i == code.length, 10.dp), Alignment.Center) { Txt(code.getOrNull(i)?.toString().orEmpty(), style = type.h2) } }
        }
    },
)
