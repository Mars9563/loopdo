package app.loopdo.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.loopdo.client.today.HabitItem
import app.loopdo.client.today.TodayUi
import app.loopdo.look.Actions
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Odometer
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Well
import app.loopdo.shared.habit.HabitKind

/** Holding a habit's pad: any correction, the exact number, all of it at once, and the way to its history. */
@Composable
fun HabitSheet(h: HabitItem, ui: TodayUi, onHistory: () -> Unit, onClose: () -> Unit) = Sheet(h.title, onClose) {
    if (h.kind != HabitKind.COUNT) {
        SheetTitle(h.title, if (h.streak > 0) "${days(h.streak)} in a row" else null)
        Actions {
            Key("History and settings", kind = Kind.TEXT) { onClose(); onHistory() }
            Spacer(Modifier.weight(1f))
            Key(if (h.isDone) "Not done" else "Done", kind = Kind.PALE) { tapHabit(h, ui); onClose() }
        }
        return@Sheet
    }
    var typed by rememberSaveable { mutableStateOf("") }
    val set = { typed.toIntOrNull()?.let { ui.setCount(h, it); typed = "" }; Unit }
    SheetTitle(h.title, "of ${h.target}" + h.unit?.let { " $it" }.orEmpty())
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(19.dp), Alignment.CenterHorizontally) {
        Odometer(h.count.toString(), 2)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (h.step > 1) Key("−${h.step}", enabled = h.count > 0) { ui.add(h, -h.step) }
            Key("−1", enabled = h.count > 0) { ui.add(h, -1) }
            Key("+1") { ui.add(h, 1) }
            if (h.step > 1) Key("+${h.step}") { ui.add(h, h.step) }
        }
    }
    Spacer(Modifier.height(18.dp))
    Well(
        typed, { typed = it.filter(Char::isDigit).take(5) }, "Or type the exact number", label = "Exact number",
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), onDone = set,
        after = { Key("Set", Modifier.padding(end = 4.dp), Kind.TEXT, enabled = typed.isNotEmpty(), onClick = set) },
    )
    Actions {
        Key("History and settings", kind = Kind.TEXT) { onClose(); onHistory() }
        Spacer(Modifier.weight(1f))
        Key("All ${h.target} done", kind = Kind.PALE, enabled = !h.isDone) { ui.complete(h); onClose() }
    }
}
