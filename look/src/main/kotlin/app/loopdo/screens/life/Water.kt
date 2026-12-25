package app.loopdo.screens.life

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.loopdo.client.life.ML_PER_OUNCE
import app.loopdo.client.life.TrackerPrefs
import app.loopdo.client.life.long
import app.loopdo.client.life.ounces
import app.loopdo.look.Actions
import app.loopdo.look.BigWell
import app.loopdo.look.CupKey
import app.loopdo.look.Field
import app.loopdo.look.Foot
import app.loopdo.look.Hue
import app.loopdo.look.Icon
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.LocalDesk
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.RoundKey
import app.loopdo.look.Selector
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Tumbler
import app.loopdo.look.Txt
import app.loopdo.look.groove
import app.loopdo.look.opens
import app.loopdo.look.type
import app.loopdo.screens.name
import app.loopdo.shared.life.Tracker
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal fun LifeScope.waterPage() = LifePage(
    "Water", "A blank day is just blank", Hue.BLUE, listOf(LifeKey("Cups and target", "cups", short = "Cups")), shares = listOf(1.1f, .9f, 1.25f),
    columns = listOf({ Tank(); Cups() }, { Drinks(); Feeds(Tracker.WATER) }, { WaterMonth() }), phone = { Tank(); Cups(); Drinks(); WaterMonth(); Feeds(Tracker.WATER) },
)

@Composable
private fun LifeScope.Tank() {
    val target = life.target(Tracker.WATER, day); val ml = life.drunk[day] ?: 0; val desk = LocalDesk.current
    val marks = remember(target, life.prefs.ounces) {
        // Every 250 ml, with words at every half liter; a very big target has room for half as many.
        val step = (if (life.prefs.ounces) 20 * ML_PER_OUNCE else 500.0) * if (target > 4000) 2 else 1
        generateSequence(1) { it + 1 }.map { it * step / 2 }.takeWhile { it <= target + 1 }.mapIndexed { i, m -> m.toFloat() to if (i % 2 == 0) null else if (life.prefs.ounces) "${ounces(m.toLong())}" else "%.1f".format(java.util.Locale.ENGLISH, m / 1000) }.toList()
    }
    val (n, unit) = life.water(ml, liters = true).let { it.substringBefore(' ') to it.substringAfter(' ') }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.Bottom) {
        Tumbler(ml.toFloat(), target.toFloat(), "$n $unit of ${life.water(target)} ${onDay()}", Modifier.weight(1.12f).height(if (desk) 330.dp else 268.dp), marks)
        Column(Modifier.weight(1f).padding(bottom = 10.dp)) {
            val big = type.date.copy(fontSize = 34.sp, lineHeight = 42.sp, letterSpacing = (-.05).em, color = Color(0xFFD5E4FF))
            Txt(buildAnnotatedString { append(n); withStyle(SpanStyle(fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)) { append(" $unit") } }, style = big, maxLines = 1)
            Txt("of ${life.water(target)} ${onDay()}", style = type.meta)
            Spacer(Modifier.height(13.dp))
            val more = life.toGo(day)
            Txt(buildAnnotatedString {
                withStyle(SpanStyle(Look.ink, fontWeight = FontWeight.SemiBold)) { append(more ?: "Target reached.") }
                append(if (more != null) " to go" else " The rest is extra.")
            }, style = type.meta.copy(lineHeight = 21.sp))
        }
    }
}

@Composable
internal fun LifeScope.Cups() {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(9.dp)) {
        life.prefs.cups.forEach { c -> CupKey(Icons.cup(c.name, c.ml), c.name, life.water(c.ml.toLong()), Modifier.weight(1f)) { hands.pour(c.ml, day) } }
    }
    Actions { Spacer(Modifier.weight(1f)); Key("Other amount", kind = Kind.TEXT) { state.open("other") } }
}

@Composable
private fun LifeScope.Drinks() {
    val list = remember(life, day) { life.drinks(day) }
    DayRow(if (list.isEmpty()) null else "${list.size} ${if (list.size == 1) "drink" else "drinks"}", first = LocalDesk.current)
    if (list.isEmpty()) Note(if (day == today) "Nothing yet today. Pour the first one above." else "Nothing written down. Pour what you remember.", Modifier.padding(top = 6.dp))
    list.forEachIndexed { i, d ->
        Row(Modifier.fillMaxWidth().groove(i > 0).opens("Open") { state.open("drink:${d.id}") }.heightIn(min = 46.dp).padding(vertical = 8.dp), Arrangement.spacedBy(17.dp), Alignment.CenterVertically) {
            Txt(d.time, style = type.meta); Txt(d.name, Modifier.weight(1f), type.small, maxLines = 1); Txt(d.amount, style = type.small.copy(fontWeight = FontWeight.SemiBold))
        }
    }
}

@Composable
private fun LifeScope.WaterMonth() {
    val g = remember(life) { life.waterMonth(life.month) }
    Label(life.month.long(), first = LocalDesk.current); MonthLight(g, Hue.BLUE)
}

@Composable
internal fun LifeScope.OtherAmount(onClose: () -> Unit) = Sheet("Other amount", onClose) {
    var typed by rememberSaveable { mutableStateOf("") }
    val oz = life.prefs.ounces; val ml = typed.toDoubleOrNull()?.let { if (oz) it * ML_PER_OUNCE else it }?.roundToInt()?.takeIf { it in 1..5000 }
    fun go() { ml?.let { hands.pour(it, day); onClose() } }
    SheetTitle("Other amount", if (day == today) null else life.dayName(day))
    BigWell(typed, { typed = it }, if (oz) "fl oz" else "ml", "How much", field = rememberFirstField(), decimals = oz, onDone = ::go)
    if (typed.isNotBlank() && ml == null) Note(if (oz) "Up to 169 fl oz at once." else "Up to 5 L at once.", Modifier.padding(top = 8.dp))
    Foot { Actions { Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key("Pour", kind = Kind.PALE, enabled = ml != null, onClick = ::go) } }
}

@Composable
internal fun LifeScope.DrinkSheet(id: String, onClose: () -> Unit) {
    val d = remember(id) { life.rows.drinks.firstOrNull { it.id == id }?.let { x -> life.drinks(x.date).firstOrNull { it.id == id } } }
    if (d == null) { LaunchedEffect(Unit) { onClose() }; return }
    Sheet("Drink", onClose) {
        SheetTitle("${d.name}, ${d.amount}", d.time)
        Actions { Key("Take it out", kind = Kind.HOT_TEXT) { hands.unpour(d); onClose() }; Spacer(Modifier.weight(1f)); Key("Keep it", onClick = onClose) }
    }
}

@Composable
internal fun LifeScope.CupsSheet(onClose: () -> Unit) = Sheet("Cups and target", onClose) {
    val oz = life.prefs.ounces
    SheetTitle("Cups and target")
    Field("Units") { Selector(listOf(false to "ml and L", true to "fl oz"), oz) { v -> hands.prefs { it.copy(ounces = v) } } }
    Field("Target for a day") {
        val target = life.target(Tracker.WATER)
        // In ounces the steps are 8 fl oz; what is kept is always ml.
        if (oz) TargetStepper(ounces(target), "fl oz", 8, 16L..200L) { hands.target(Tracker.WATER, (it * ML_PER_OUNCE).roundToLong()) }
        else TargetStepper(target, "ml", 250, 500L..6000L) { hands.target(Tracker.WATER, it) }
    }
    Field("Your cups", "the first is the quick one") {
        life.prefs.cups.forEachIndexed { i, c ->
            Row(Modifier.fillMaxWidth().groove(i > 0).heightIn(min = 54.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(Icons.cup(c.name, c.ml), Hue.BLUE.from, size = 22.dp); Txt(c.name, Modifier.weight(1f), type.small, maxLines = 1)
                fun go(by: Int) = hands.prefs { p -> p.copy(cups = p.cups.mapIndexed { k, x -> if (k == i) x.copy(ml = (x.ml + by).coerceIn(TrackerPrefs.CUP_MIN, 2000)) else x }) }
                RoundKey(Icons.minus, "${c.name}, smaller", enabled = c.ml > TrackerPrefs.CUP_MIN) { go(-TrackerPrefs.CUP_STEP) }
                Txt(life.water(c.ml.toLong()), Modifier.widthIn(min = 72.dp), type.key, align = TextAlign.Center, maxLines = 1)
                RoundKey(Icons.plus, "${c.name}, bigger", enabled = c.ml < 2000) { go(TrackerPrefs.CUP_STEP) }
            }
        }
    }
    Done(onClose)
}
