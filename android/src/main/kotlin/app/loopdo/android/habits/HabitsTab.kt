package app.loopdo.android.habits

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.loopdo.android.ui.Heading
import app.loopdo.android.ui.Page
import app.loopdo.android.ui.Say
import app.loopdo.client.habits.HabitsViewModel
import app.loopdo.client.habits.editorStart
import app.loopdo.client.habits.habitDetail
import app.loopdo.look.Key
import app.loopdo.screens.HabitBinding
import app.loopdo.screens.HabitDetailView
import app.loopdo.screens.HabitEditor
import app.loopdo.screens.HabitsOverview
import app.loopdo.screens.habitListUi
import java.time.YearMonth
import java.util.UUID

/** The habits tab: the list, one habit, its editor, or a new one. [openHabit] (a link) opens that habit. */
@Composable
fun HabitsTab(vm: HabitsViewModel, openHabit: String?, linkNonce: Long, onLinkHandled: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    /** "list", "new", "detail:<id>" or "edit:<id>"; kept across rotation. */
    var route by rememberSaveable { mutableStateOf(openHabit?.let { "detail:$it" } ?: "list") }
    LaunchedEffect(openHabit, linkNonce) { openHabit?.let { route = "detail:$it"; onLinkHandled() } }
    val say = message?.let { s -> Say(s.text, s.id, s.bad) { vm.dismiss(s.id) } }
    val scroll = rememberScrollState()
    val d = data ?: return Page({ Heading("Habits", " ") }) {}
    val id = route.substringAfter(':', "")
    val row = d.habit(id)
    if (id.isNotEmpty() && row == null) { LaunchedEffect(Unit) { route = "list" }; return }
    val list = { route = "list" }
    when {
        route.startsWith("detail:") -> {
            var month by rememberSaveable(id) { mutableStateOf(YearMonth.from(d.today).toString()) }
            val detail = remember(d, id, month) { habitDetail(row!!, d.schedules, d.logs, d.today, YearMonth.parse(month)) }
            Page({ Heading(row!!.title, onBack = list, right = { if (row.archivedOn == null) Key("Edit") { route = "edit:$id" } }) }, onBack = list, say = say) {
                if (detail != null) HabitDetailView(detail, d.today) { month = it.toString() }
            }
        }
        route.startsWith("edit:") -> {
            val back = { route = "detail:$id" }
            // What it opened with stays while typing; the pause shows as it is now.
            val live = editorStart(row!!, d.schedules, d.logs, d.today)
            val start = remember(id) { live }
            Page({ Heading("Edit habit", row.title, onBack = back) }, onBack = back, say = say) {
                HabitEditor(start, live.pause, d.today, remember(id) { HabitBinding(vm, UUID.fromString(id), onArchived = list) }, back)
            }
        }
        route == "new" -> Page({ Heading("New habit", onBack = list) }, onBack = list, say = say) {
            HabitEditor(null, null, d.today, remember { HabitBinding(vm, null, onArchived = list) }, list)
        }
        else -> Page({ Heading("Habits", "${d.list.active.size} active") }, add = "New habit", onAdd = { route = "new" }, say = say, scroll = scroll) {
            HabitsOverview(d.list, remember(vm) { habitListUi(vm) }) { route = "detail:$it" }
        }
    }
}
