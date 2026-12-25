package app.loopdo.android.habits

import app.loopdo.android.ui.Lit
import app.loopdo.client.life.Feed
import app.loopdo.look.Hue
import app.loopdo.look.Selector
import app.loopdo.screens.HabitPower
import app.loopdo.screens.HabitWays
import app.loopdo.screens.onAndOff
import app.loopdo.shared.habit.nextHabitColor
import app.loopdo.screens.life.GoalList
import app.loopdo.screens.life.LifeScope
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
fun HabitsTab(vm: HabitsViewModel, openHabit: String?, linkNonce: Long, life: LifeScope?, other: Say?, onNewGoal: () -> Unit, onLinkHandled: () -> Unit) {
    val data by vm.data.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    /** "list", "new", "detail:<id>" or "edit:<id>"; kept across rotation. */
    var route by rememberSaveable { mutableStateOf(openHabit?.let { "detail:$it" } ?: "list") }
    var goals by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openHabit, linkNonce) { openHabit?.let { route = "detail:$it"; onLinkHandled() } }
    val say = listOfNotNull(message?.let(vm::say), other).maxByOrNull { it.id }
    val scroll = rememberScrollState(); val goalScroll = rememberScrollState()
    val d = data ?: return Page({ Heading("Habits", " ") }) {}
    val id = route.substringAfter(':', "")
    val row = d.habit(id)
    if (id.isNotEmpty() && row == null) { LaunchedEffect(Unit) { route = "list" }; return }
    val list = { route = "list" }
    when {
        route.startsWith("detail:") -> {
            var month by rememberSaveable(id) { mutableStateOf(YearMonth.from(d.today).toString()) }
            val detail = remember(d, id, month) { habitDetail(row!!, d.schedules, d.logs, d.today, YearMonth.parse(month), d.colors[id] ?: "cyan") }
            val line = d.list.all.firstOrNull { it.id == id }
            val ways = HabitWays(life?.ui?.goals?.fedBy(Feed.OfHabit(id)).orEmpty().map { it.id to it.title }, { life?.ways?.goal?.invoke(it) }) { until -> vm.offUntil(UUID.fromString(id), until) }
            Lit(Hue.of(d.colors[id] ?: "cyan")) {
                Page({ Heading(row!!.title, onBack = list, right = { if (detail != null && line != null) HabitPower(detail) { vm.power(line) }; if (row.archivedOn == null) Key("Edit") { route = "edit:$id" } }) }, onBack = list, say = say) {
                    if (detail != null) HabitDetailView(detail, d.today, ways) { month = it.toString() }
                }
            }
        }
        route.startsWith("edit:") -> {
            val back = { route = "detail:$id" }
            // What it opened with stays while typing.
            val start = remember(id) { editorStart(row!!, d.schedules, d.logs, d.today) }
            Lit(Hue.of(d.colors[id] ?: "cyan")) {
                Page({ Heading("Edit habit", row!!.title, onBack = back) }, onBack = back, say = say) {
                    HabitEditor(start, d.today, remember(id) { HabitBinding(vm, UUID.fromString(id), onArchived = list) }, d.colors[id], back)
                }
            }
        }
        route == "new" -> Page({ Heading("New habit", onBack = list) }, onBack = list, say = say) {
            HabitEditor(null, d.today, remember { HabitBinding(vm, null, onArchived = list) }, nextHabitColor(d.colors.values.toList()), list)
        }
        goals && life != null -> Lit(Hue.YELLOW) {
            Page({ Heading("Goals", under = { HabitsOrGoals(true) { goals = it } }) }, add = "New goal", onAdd = onNewGoal, say = say, scroll = goalScroll) { life.GoalList() }
        }
        else -> Page({ Heading("Habits", d.list.onAndOff(), under = life?.let { { HabitsOrGoals(false) { goals = it } } }) }, add = "New habit", onAdd = { route = "new" }, say = say, scroll = scroll) {
            HabitsOverview(d.list, remember(vm) { habitListUi(vm) }) { route = "detail:$it" }
        }
    }
}

@Composable
private fun HabitsOrGoals(goals: Boolean, onGoals: (Boolean) -> Unit) = Selector(listOf(false to "Habits", true to "Goals"), goals, onChoose = onGoals)

/** What the habits have to say, with the way back when there is one. */
fun HabitsViewModel.say(s: HabitsViewModel.Snack): Say = Say(s.text, s.id, s.bad, s.undo?.let { { undo(s) } }) { dismiss(s.id) }
