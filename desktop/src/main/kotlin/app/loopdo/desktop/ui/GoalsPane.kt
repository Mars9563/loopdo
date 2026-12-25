package app.loopdo.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.loopdo.client.today.short
import app.loopdo.look.Hue
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.LocalAccent
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.cap
import app.loopdo.look.dotted
import app.loopdo.look.plate
import app.loopdo.screens.life.GoalBar
import app.loopdo.screens.life.GoalGraph
import app.loopdo.screens.life.GoalList
import app.loopdo.screens.life.LifeScope
import app.loopdo.screens.life.LifeSheets
import app.loopdo.screens.life.rememberGraph
import app.loopdo.screens.life.yearPage
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.chains

/** Goals: the list, and beside it the graph of one chain ([open] = a goal's id) or a year goal's own page ("year:books"). */
@Composable
fun GoalsPane(scope: LifeScope, open: String?, onBack: () -> Unit) {
    val goals = scope.ui.goals; val year = open?.takeIf { it.startsWith("year:") }?.let { GoalKind.of(it.drop(5)) }?.takeIf { it.ofYear }
    if (year != null) {
        val p = scope.yearPage(year)
        CompositionLocalProvider(LocalAccent provides p.hue) {
            Page({ PageTop(p.title, onBack = onBack) }) {
                PocketBox(Modifier.width(400.dp).fillMaxHeight()) { CompositionLocalProvider(LocalAccent provides Hue.YELLOW) { scope.GoalList() } }
                key(year) { Pocket(1.2f, content = p.main); Pocket(1f, content = p.more) }
            }
            scope.LifeSheets()
        }
        return
    }
    val chain = open?.let(goals::chainOf) ?: goals.chains.firstOrNull { !it.finished } ?: goals.chains.firstOrNull()
    val graph = chain?.let { rememberGraph(it) }
    CompositionLocalProvider(LocalAccent provides Hue.YELLOW) {
        Page({
            PageTop("Goals", chain?.let { if (it.steps.size > 1) "To ${it.last.goal.title}, ${it.steps.size} steps" else it.now.goal.title } ?: "What it is all for") {
                if (chain != null && graph != null) Key("Edit ${graph.step(chain).short?.takeIf { !graph.step(chain).place } ?: "goal"}") { scope.state.open("editgoal:${graph.step(chain).goal.id}") }
                Key("Goal", kind = Kind.PALE, icon = Icons.plus) { scope.state.open("newgoal") }
            }
        }) {
            PocketBox(Modifier.width(400.dp).fillMaxHeight()) { scope.GoalList() }
            Box(Modifier.weight(1f).fillMaxHeight().plate().padding(6.dp)) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))) {
                    if (chain != null && graph != null) key(chain.steps.first().goal.id) {
                        var bar by remember { mutableIntStateOf(0) }
                        scope.GoalGraph(chain, graph, true, Modifier.padding(bottom = with(LocalDensity.current) { bar.toDp() }))
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { bar = it.height }.padding(12.dp).cap(20.dp, Look.plate0, Look.plate1, tall = true).padding(20.dp, 16.dp)) { scope.GoalBar(chain, graph) }
                    } else Box(Modifier.fillMaxSize().dotted(), Alignment.Center) { Note("Your first goal stands here.") }
                }
            }
        }
        scope.LifeSheets()
    }
}
