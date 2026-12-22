package app.loopdo.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.loopdo.client.tasks.ListInfo
import app.loopdo.client.tasks.TasksViewModel
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.short
import app.loopdo.look.Actions
import app.loopdo.look.Confirm
import app.loopdo.look.Field
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The next Saturday after today, as the menu offers it. */
fun weekendAfter(today: LocalDate): LocalDate = today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))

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
