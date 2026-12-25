package app.loopdo.android.life

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.loopdo.android.ui.Heading
import app.loopdo.android.ui.Lit
import app.loopdo.android.ui.Page
import app.loopdo.android.ui.Say
import app.loopdo.look.Hue
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.screens.life.GoalBar
import app.loopdo.screens.life.GoalGraph
import app.loopdo.screens.life.GoalNew
import app.loopdo.screens.life.LifeScope
import app.loopdo.screens.life.page
import app.loopdo.screens.life.rememberGraph
import app.loopdo.screens.life.yearPage
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Tracker
import kotlinx.coroutines.delay

/** The pages that open over a tab: what you track, a goal, one of the four goals of the year, and a new goal. */
object LifePlaces {
    const val NEW = "newgoal"
    fun of(t: Tracker) = "tracker:${t.key}"
    /** [id] = a goal's id, or "year:books". */
    fun goal(id: String) = if (id.startsWith("year:")) id else "goal:$id"
}

@Composable
fun LifePlace(life: LifeScope, place: String, say: Say?, onBack: () -> Unit) {
    val id = place.substringAfter(':', "")
    when (place.substringBefore(':')) {
        "tracker" -> Tracker.entries.firstOrNull { it.key == id }?.let { TrackerPage(life, it, say, onBack) } ?: Gone(onBack)
        "year" -> GoalKind.of(id)?.takeIf { it.ofYear }?.let { YearGoalPage(life, it, say, onBack) } ?: Gone(onBack)
        "goal" -> GoalPage(life, id, say, onBack)
        else -> Lit(Hue.YELLOW) { Page({ Heading("New goal", onBack = onBack) }, onBack = onBack, say = say) { life.GoalNew(onBack) } }
    }
}

/** What stood here is no longer there. */
@Composable
private fun Gone(onBack: () -> Unit) = LaunchedEffect(Unit) { onBack() }

@Composable
private fun TrackerPage(life: LifeScope, t: Tracker, say: Say?, onBack: () -> Unit) {
    val p = life.page(t)
    Lit(p.hue) {
        Page(
            { Heading(p.title, onBack = onBack, right = { p.right.filter { it.sheet != p.add?.sheet }.forEach { k -> Key(k.short, say = k.label, icon = if (k.pale) Icons.plus else null) { life.state.open(k.sheet) } } }) },
            onBack = onBack, add = p.add?.label, onAdd = { p.add?.let { life.state.open(it.sheet) } }, say = say,
        ) { p.phone?.invoke(this) ?: p.columns.forEach { it() } }
    }
}

@Composable
private fun YearGoalPage(life: LifeScope, kind: GoalKind, say: Say?, onBack: () -> Unit) {
    val p = life.yearPage(kind)
    Lit(p.hue) { Page({ Heading(p.title, onBack = onBack) }, onBack = onBack, say = say) { p.main(this); p.more(this) } }
}

/** A goal and the ones after it, as a graph from edge to edge; what is picked in it stands in the plate below. */
@Composable
private fun GoalPage(life: LifeScope, id: String, say: Say?, onBack: () -> Unit) {
    val chain = life.ui.goals.chainOf(id)
    // One that was just made is there a moment later; one that is gone never comes.
    if (chain == null) { LaunchedEffect(id) { delay(2_000); onBack() }; return Lit(Hue.YELLOW) { Page({ Heading("Goal", onBack = onBack) }, onBack = onBack, say = say) {} } }
    val graph = rememberGraph(chain); val step = graph.step(chain)
    Lit(Hue.YELLOW) {
        Page(
            {
                val many = chain.steps.size > 1
                Heading(
                    if (many) "To ${chain.last.goal.title}" else chain.now.goal.title,
                    if (many) "${chain.steps.size} steps, " + (if (chain.finished) "all behind you" else "you are on ${chain.now.short ?: chain.now.goal.title}") else "Tap a node. Drag to move it.",
                    onBack = onBack, right = { Key("Edit", say = "Edit ${step.goal.title}") { life.state.open("editgoal:${step.goal.id}") } },
                )
            },
            onBack = onBack, say = say, scroll = null, edge = true, foot = { life.GoalBar(chain, graph) },
        ) { life.GoalGraph(chain, graph, false) }
    }
}
