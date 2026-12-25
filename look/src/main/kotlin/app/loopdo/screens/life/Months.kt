package app.loopdo.screens.life

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import app.loopdo.client.life.TrackerPing
import app.loopdo.client.life.brief
import app.loopdo.client.life.long
import app.loopdo.client.life.num
import app.loopdo.client.life.ounces
import app.loopdo.client.stats.worthKnowing
import app.loopdo.look.Hue
import app.loopdo.look.HueLine
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Label
import app.loopdo.look.Look
import app.loopdo.look.Line
import app.loopdo.look.Note
import app.loopdo.look.PowerKey
import app.loopdo.look.RoundKey
import app.loopdo.look.Switch
import app.loopdo.look.Txt
import app.loopdo.look.type
import app.loopdo.screens.Quarter
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.stats.WeekInput
import java.time.YearMonth

// The trackers' months in Stats, and what is worth knowing about them.

/** One month of everything that is tracked, a block each. */
fun LifeScope.monthBlocks(m: YearMonth): List<@Composable (first: Boolean) -> Unit> = listOfNotNull(
    block(Tracker.WATER) { f -> Label("Water", if (life.prefs.ounces) "ounces a day" else "liters a day", first = f); MonthLight(remember(life, m) { life.waterMonth(m) }, Hue.BLUE) },
    block(Tracker.SLEEP) { f -> Label("Sleep", "hours a night", first = f); MonthBars(remember(life, m) { life.sleepMonth(m) }, Hue.VIOLET) },
    block(Tracker.FOOD) { f -> Label("Calories", "a day", first = f); FoodGraph(remember(life, m) { life.foodMonth(m) }) },
    block(Tracker.READING) { f -> Label("Reading", "pages a day", first = f); MonthLight(remember(life, m) { life.pagesMonth(m) }, Hue.PINK) },
    block(Tracker.MONEY) { f -> Label("Spending", if (m == life.month) "this month" else "adding up", first = f); MonthLight(remember(life, m) { life.moneyMonth(m) }, Hue.TEAL, over = true) },
)
private fun LifeScope.block(t: Tracker, b: @Composable (Boolean) -> Unit): (@Composable (Boolean) -> Unit)? = b.takeIf { life.prefs.on(t) }

@Composable
fun LifeScope.WorthKnowing(input: WeekInput, m: YearMonth, first: Boolean = false) {
    val rows = remember(life, input, m) { worthKnowing(life, input, m) }
    Label("Worth knowing", first = first)
    if (rows.isEmpty()) Note("This shows once there are a few days to compare.")
    rows.forEach { w -> HueLine(Hue.of(w.color), w.label, color = Look.dim) { Txt(w.value, style = type.small, align = TextAlign.End) } }
}

/** The month whose graphs are shown, with the ones before it. */
@Composable
fun LifeScope.MonthSteps(m: YearMonth, onMonth: (YearMonth) -> Unit) {
    RoundKey(Icons.back, m.minusMonths(1).long()) { onMonth(m.minusMonths(1)) }
    Txt(if (m.year == today.year) m.brief() else "${m.brief()} ${m.year}", style = type.key)
    RoundKey(Icons.fwd, m.plusMonths(1).long(), enabled = m < life.month) { onMonth(m.plusMonths(1)) }
}

/** Every tracker with its power key and what can be set about it. */
@Composable
fun LifeScope.WhatYouTrack(first: Boolean = false) {
    Label("What you track", "off only hides it", first = first)
    Tracker.entries.forEachIndexed { i, t ->
        val on = life.prefs.on(t)
        Line(TRACKER_NAME.getValue(t), first = i == 0) {
            when (t) {
                Tracker.WATER -> Key(life.water(life.target(t)), say = "Water, ${life.water(life.target(t))} a day. Cups and target") { state.open("cups") }
                Tracker.SLEEP, Tracker.READING -> Unit
                Tracker.FOOD -> Key("${num(life.target(t))} kcal", say = "Food, ${num(life.target(t))} calories a day") { state.open("foodtarget") }
                Tracker.MONEY -> Key(life.cash(life.target(t)), say = "Money, ${life.cash(life.target(t))} a month. Currency and limit") { state.open("money") }
            }
            PowerKey(on, TRACKER_NAME.getValue(t), TRACKER_HUE.getValue(t)) { hands.prefs { p -> p.copy(off = if (on) p.off + t else p.off - t) } }
        }
    }
}

val TRACKER_NAME = mapOf(Tracker.WATER to "Water", Tracker.SLEEP to "Sleep", Tracker.FOOD to "Food", Tracker.READING to "Library", Tracker.MONEY to "Money")

/** A reminder for each tracker that is on: all off at first, each with its own time. */
@Composable
fun LifeScope.TrackerReminders() {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Tracker.entries.filter(life.prefs::on).forEach { t ->
        val p = life.prefs.ping(t); val name = TRACKER_NAME.getValue(t); val set = { n: TrackerPing -> hands.prefs { it.copy(pings = it.pings + (t to n)) } }
        Line(name) {
            Key(p.at.toString(), on = open == t.key, say = "$name reminder at ${p.at}") { open = if (open == t.key) null else t.key }
            Switch(p.on, "$name reminder") { set(p.copy(on = it)) }
        }
        if (open == t.key) Quarter(p.at) { set(p.copy(at = it)) }
    }
}
