package app.loopdo.desktop

import app.loopdo.desktop.ui.*
import app.loopdo.screens.life.GoalList
import app.loopdo.screens.life.GoalGraph
import app.loopdo.screens.life.GoalBar
import app.loopdo.screens.life.GoalNew
import app.loopdo.screens.life.LifeSheets
import app.loopdo.screens.life.page
import app.loopdo.desktop.ui.GoalsPane
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.loopdo.client.life.LifeRows
import app.loopdo.look.Hue
import app.loopdo.look.LocalAccent
import app.loopdo.look.LocalDesk
import app.loopdo.look.plate
import app.loopdo.look.pocket
import app.loopdo.screens.life.GraphState
import app.loopdo.screens.life.LifeScope
import app.loopdo.screens.life.LifeState
import app.loopdo.screens.life.rememberGraph
import app.loopdo.screens.life.yearPage
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Tracker
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Draws the life pages as on the laptop and as wide as on the phone, to be laid next to the locked pictures. */
internal object LifeRender {
    val HUES = mapOf(GoalKind.BOOKS to Hue.PINK, GoalKind.WATER to Hue.BLUE, GoalKind.SLEEP to Hue.VIOLET, GoalKind.WEIGHT to Hue.ORANGE)
    /** On the phone: what [body] shows between the header and the tabs. */
    fun small(name: String, h: Int, hue: Hue, pad: Int = 16, body: @androidx.compose.runtime.Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) = check("goal-phone-$name", 384, h) {
        CompositionLocalProvider(LocalDesk provides false, LocalAccent provides hue) { Column(Modifier.fillMaxSize().pocket().padding(pad.dp), content = body) }
    }
    fun scope(sheet: String? = null, rows: LifeRows = LifeSample.life) = LifeScope(LifeSample.ui(rows), LifeSample.hands, LifeState(null, sheet))
    fun check(name: String, w: Int, h: Int, content: @androidx.compose.runtime.Composable () -> Unit) { val out = File("build/renders/$name.png"); selfCheck(out, w, h, content); assertTrue(out.length() > 10_000) }
    fun laptop(t: Tracker, sheet: String? = null) = check("life-${t.key}${sheet?.substringBefore(':')?.let { "-$it" }.orEmpty()}", 1520, 860) { val s = scope(sheet); Shell(Place.TODAY, {}, Saved("All saved", "just now")) { LifePane(s, t) } }
    fun phone(t: Tracker, h: Int, rows: LifeRows = LifeSample.life, name: String = "phone") = check("life-$name-${t.key}", 384, h) {
        CompositionLocalProvider(LocalDesk provides false) {
            val s = scope(rows = rows); val p = s.page(t)
            CompositionLocalProvider(LocalAccent provides p.hue) { Column(Modifier.fillMaxSize().pocket().padding(16.dp)) { p.phone?.invoke(this) ?: p.columns.forEach { it() } } }
        }
    }
    fun sheet(name: String, t: Tracker, h: Int = 760) = check("life-sheet-${name.substringBefore(':')}", 384, h) {
        CompositionLocalProvider(LocalDesk provides false) { val s = scope(name); CompositionLocalProvider(LocalAccent provides s.page(t).hue) { s.LifeSheets() } }
    }
}

class LifeLaptopRenderTest {
    @Test fun `the laptop shows every page`() = Tracker.entries.forEach { LifeRender.laptop(it) }
}

class LifePhoneRenderTest {
    @Test fun `the phone shows every page`() { LifeRender.phone(Tracker.WATER, 1160); LifeRender.phone(Tracker.SLEEP, 1300); LifeRender.phone(Tracker.FOOD, 1330); LifeRender.phone(Tracker.READING, 1800); LifeRender.phone(Tracker.MONEY, 1900) }
}

class LifeEmptyRenderTest {
    @Test fun `an empty account shows every page`() = Tracker.entries.forEach { LifeRender.phone(it, 1300, LifeRows(), "empty") }
}

class LifeSheetRenderTest {
    @Test fun `every sheet opens`() {
        listOf("other", "cups", "drink:w1").forEach { LifeRender.sheet(it, Tracker.WATER) }; LifeRender.sheet("promise", Tracker.SLEEP); listOf("meal:1", "editmeal:m1", "foodtarget").forEach { LifeRender.sheet(it, Tracker.FOOD) }
        listOf("pages:rk", "book:a3", "addbook", "editbook:kafka", "pagestarget").forEach { LifeRender.sheet(it, Tracker.READING) }; listOf("spend", "spent:s2", "editspend:s2", "money", "currencies", "category:c0", "friendnew", "friend:f0", "editfriend:f0", "settle:f0", "paid:h2").forEach { LifeRender.sheet(it, Tracker.MONEY) }
    }
}

class GoalLaptopRenderTest {
    @Test fun `the laptop shows the chain, a goal alone and the year goals`() {
        listOf(null, LifeSample.id(5), "year:books", "year:water", "year:sleep", "year:weight").forEach { open ->
            LifeRender.check("goal-${open?.substringAfter(':')?.takeLast(6) ?: "chain"}", 1520, 860) { val s = LifeRender.scope(); Shell(Place.TODAY, {}, Saved("All saved", "just now")) { GoalsPane(s, open) {} } }
        }
        LifeRender.check("goal-empty", 1520, 860) { val s = LifeRender.scope(rows = LifeRows()); Shell(Place.TODAY, {}, Saved("All saved", "just now")) { GoalsPane(s, null) {} } }
    }
}

class GoalPhoneRenderTest {
    @Test fun `the phone shows the list, the graph and the year goals`() {
        val s = LifeRender.scope(); LifeRender.small("list", 760, Hue.YELLOW) { s.GoalList() }; LifeRender.small("new", 1100, Hue.YELLOW) { s.GoalNew {} }
        listOf(1, 5).forEach { n ->
            val c = s.ui.goals.chainOf(LifeSample.id(n))!!
            LifeRender.small("graph$n", 760, Hue.YELLOW, 0) { val g = rememberGraph(c); Box(Modifier.weight(1f)) { s.GoalGraph(c, g, false) }; Box(Modifier.fillMaxWidth().plate().padding(13.dp, 11.dp)) { s.GoalBar(c, g) } }
        }
        val c = s.ui.goals.chainOf(LifeSample.id(1))!!
        LifeRender.small("slip", 760, Hue.YELLOW, 0) { val g = remember { GraphState().apply { retry = c.now.retry } }; Box(Modifier.weight(1f)) { s.GoalGraph(c, g, false) }; Box(Modifier.fillMaxWidth().plate().padding(13.dp, 11.dp)) { s.GoalBar(c, g) } }
        LifeRender.small("picked", 760, Hue.YELLOW, 0) { val g = remember { GraphState().apply { picked = "${c.now.goal.id}/h:vocab" } }; Box(Modifier.weight(1f)) { s.GoalGraph(c, g, false) }; Box(Modifier.fillMaxWidth().plate().padding(13.dp, 11.dp)) { s.GoalBar(c, g) } }
        GoalKind.entries.filter { it.ofYear }.forEach { k -> LifeRender.small(k.key, 1250, LifeRender.HUES.getValue(k)) { val p = s.yearPage(k); p.main(this); p.more(this) } }
    }
}

class GoalSheetRenderTest {
    @Test fun `every goal sheet opens`() = listOf("attach:${LifeSample.id(1)}", "after:${LifeSample.id(4)}", "editgoal:${LifeSample.id(1)}").forEach { LifeRender.sheet(it, Tracker.FOOD) }
}
