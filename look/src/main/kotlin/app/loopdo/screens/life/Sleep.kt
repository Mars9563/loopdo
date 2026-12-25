package app.loopdo.screens.life

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.loopdo.client.life.Night
import app.loopdo.client.life.clock
import app.loopdo.client.life.day
import app.loopdo.client.life.hours
import app.loopdo.client.life.long
import app.loopdo.look.Actions
import app.loopdo.look.Graph
import app.loopdo.look.Hue
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.LocalDesk
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.RoundKey
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.SleepDial
import app.loopdo.look.TimeKeys
import app.loopdo.look.Txt
import app.loopdo.look.nights
import app.loopdo.look.type
import app.loopdo.screens.days
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.life.asleep
import app.loopdo.shared.life.nightIsValid

internal fun LifeScope.sleepPage() = LifePage(
    "Sleep", "You put in both times yourself", Hue.VIOLET, listOf(LifeKey("Target", "promise")), shares = listOf(1f, 1.1f, 1.1f),
    columns = listOf({ Night() }, { SleepHours() }, { SleepTimes(); Feeds(Tracker.SLEEP) }),
)

@Composable
internal fun LifeScope.Night() {
    val logged = life.nights[day]; val start = remember(day, logged) { life.dialFor(day) }
    var bed by rememberSaveable(day, logged) { mutableIntStateOf(start.first) }; var wake by rememberSaveable(day, logged) { mutableIntStateOf(start.second) }
    fun fits(b: Int, w: Int) = nightIsValid(b, w)
    fun turn(b: Int, w: Int) { val nb = b.mod(1440); val nw = w.mod(1440); if (fits(nb, nw)) { bed = nb; wake = nw } }
    val name = if (day == today) "Last night" else "Night to ${day.day()}"; val changed = logged == null || logged.sleptMin != bed || logged.wokeMin != wake
    DayRow(if (logged != null) "saved" else null, first = true, name = name)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SleepDial(bed, wake, hours(asleep(bed, wake)), if (day == today) "last night" else "to ${day.day()}", ::fits, Modifier.padding(top = 4.dp)) { b, w -> bed = b; wake = w }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceEvenly) {
            TimeKeys("Slept at", clock(bed), onLess = { turn(bed - 5, wake) }, onMore = { turn(bed + 5, wake) })
            TimeKeys("Woke at", clock(wake), onLess = { turn(bed, wake - 5) }, onMore = { turn(bed, wake + 5) })
        }
    }
    Actions {
        if (logged != null && !changed) Key("Take it out", kind = Kind.TEXT) { hands.forgetNight(logged) } else Note("Drag the moon and the sun")
        Spacer(Modifier.weight(1f)); Key("Save", kind = Kind.PALE, enabled = changed) { hands.sleep(bed, wake, day) }
    }
}

@Composable
private fun LifeScope.SleepHours() {
    val g = remember(life) { life.sleepMonth(life.month) }
    Label("Hours a night", life.month.long(), first = LocalDesk.current); MonthBars(g, Hue.VIOLET)
}

@Composable
private fun LifeScope.SleepTimes() {
    val g = remember(life) { life.sleepWhen(life.month) }
    Label("When you slept", "bedtime to waking up", first = LocalDesk.current)
    Graph(g.head, g.sub, height = 210.dp) { w, h -> nights(w, h, g.values, Hue.VIOLET, g.usual, g.days) { g.tips[it] } }
    g.near?.let { (time, near, all) ->
        Txt(buildAnnotatedString {
            append("To bed within half an hour of $time on "); withStyle(SpanStyle(Look.ink, fontWeight = FontWeight.SemiBold)) { append("$near of $all") }; append(if (all == 1) " night." else " nights."); append(" Straight tops mean a steady bedtime.")
        }, Modifier.padding(top = 8.dp), type.meta.copy(lineHeight = type.small.lineHeight))
    }
}

/** The hours promised for a night. */
@Composable
internal fun LifeScope.PromiseSheet(onClose: () -> Unit) = Sheet("Hours a night", onClose) {
    SheetTitle("Hours a night")
    var t by remember(life.target(Tracker.SLEEP)) { mutableIntStateOf(life.target(Tracker.SLEEP).toInt()) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        RoundKey(Icons.minus, "Less", enabled = t > 240) { t -= 15; hands.target(Tracker.SLEEP, t.toLong()) }
        Txt(hours(t), style = type.date); RoundKey(Icons.plus, "More", enabled = t < 660) { t += 15; hands.target(Tracker.SLEEP, t.toLong()) }
    }
    Note("What you promise yourself. A shorter night just stays under the line.", Modifier.padding(top = 16.dp))
    Done(onClose)
}
