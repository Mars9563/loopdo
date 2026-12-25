package app.loopdo.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.loopdo.client.life.LifeRows
import app.loopdo.desktop.ui.LifePane
import app.loopdo.desktop.ui.Place
import app.loopdo.desktop.ui.Saved
import app.loopdo.desktop.ui.Shell
import app.loopdo.look.LocalAccent
import app.loopdo.look.LocalDesk
import app.loopdo.look.pocket
import app.loopdo.screens.life.LifeScope
import app.loopdo.screens.life.LifeSheets
import app.loopdo.screens.life.LifeState
import app.loopdo.screens.life.page
import app.loopdo.shared.life.Tracker
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Draws the life pages as on the laptop and as wide as on the phone, to be laid next to the locked pictures. */
internal object LifeRender {
    fun scope(sheet: String? = null, rows: LifeRows = LifeSample.life) = LifeScope(LifeSample.ui(rows), LifeSample.hands, LifeState(null, sheet), {})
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
        listOf("pages:rk", "book:a3", "addbook", "editbook:kafka", "pagestarget").forEach { LifeRender.sheet(it, Tracker.READING) }; listOf("spend", "spent:s1", "editspend:s1", "money", "currencies", "category:c0").forEach { LifeRender.sheet(it, Tracker.MONEY) }
    }
}
