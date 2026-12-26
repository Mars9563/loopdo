package app.loopdo.screens.life

import app.loopdo.shared.life.KCAL_IN_A_MEAL
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.loopdo.client.life.Meal
import app.loopdo.client.life.PART_NAMES
import app.loopdo.client.life.PartsGraph
import app.loopdo.client.life.long
import app.loopdo.client.life.num
import app.loopdo.client.life.percent
import app.loopdo.look.rememberStored
import app.loopdo.look.Actions
import app.loopdo.look.BigWell
import app.loopdo.look.Dot
import app.loopdo.look.Field
import app.loopdo.look.Foot
import app.loopdo.look.Graph
import app.loopdo.look.Hue
import app.loopdo.look.HueLegend
import app.loopdo.look.Hump
import app.loopdo.look.Icon
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Lcd
import app.loopdo.look.LocalAccent
import app.loopdo.look.LocalDesk
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.RoundKey
import app.loopdo.look.Selector
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Strip
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.bars
import app.loopdo.look.groove
import app.loopdo.look.humps
import app.loopdo.look.opens
import app.loopdo.look.type
import app.loopdo.look.weeks
import app.loopdo.screens.days
import app.loopdo.screens.words
import app.loopdo.shared.life.Tracker
import java.time.LocalDate

internal fun LifeScope.foodPage() = LifePage(
    "Food", "The day in four parts", Hue.ORANGE, listOf(LifeKey("Target", "foodtarget")), shares = listOf(1.05f, 1f, 1.1f),
    columns = listOf({ DayParts() }, { Steadiness() }, { FoodMonth(); Feeds(Tracker.FOOD) }),
)

/** Where the four parts stand in a day that starts at 04, and how wide they are. */
private val AT = listOf(4.6f, 9.2f, 14.6f, 18.4f).map { it / 24 }
private val SPREAD = listOf(.040f, .044f, .042f, .036f)

@Composable
private fun LifeScope.DayParts() {
    val lines = remember(life, day) { life.partLines(day) }; val all = lines.sumOf { it.kcal }; val done = lines.count { it.meals.isNotEmpty() }
    val usual = lines.any { it.usual != null }
    DayRow(first = true)
    Graph("${num(all.toLong())} kcal", "$done of 4 logged", height = 158.dp) { w, h ->
        val most = maxOf(400f, lines.maxOf { maxOf(it.kcal, it.usual ?: 0) }.toFloat()) * 1.42f
        humps(w, h, lines.map { Hump(AT[it.part], SPREAD[it.part], it.kcal.toFloat(), Hue.PARTS[it.part], "${num(it.kcal.toLong())} kcal", "${PART_NAMES[it.part]}${it.usual?.let { u -> ", usually ${num(u.toLong())}" }.orEmpty()}") },
            lines.map { Hump(AT[it.part], SPREAD[it.part], (it.usual ?: 0).toFloat(), Hue.ICE) }, most, listOf(8, 12, 16, 20, 24).map { (it - 4) / 24f to "%02d".format(it % 24) })
    }
    if (usual) Note("Gray is your usual day.", Modifier.padding(top = 4.dp))
    Spacer(Modifier.height(10.dp))
    lines.forEachIndexed { i, p ->
        Row(Modifier.fillMaxWidth().groove(i > 0).heightIn(min = 74.dp).padding(vertical = 7.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f).opens(PART_NAMES[p.part]) { state.open("meal:${p.part}") }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) { Dot(Hue.PARTS[p.part]); Txt(PART_NAMES[p.part], style = type.body.copy(fontWeight = FontWeight.SemiBold)) }
                Txt(p.words, style = type.meta.copy(lineHeight = 20.sp), maxLines = 2)
            }
            Lcd(Hue.PARTS[p.part], null, if (p.meals.isEmpty()) "--" else num(p.kcal.toLong()), Modifier.width(74.dp), size = 17f, align = Alignment.End, pad = PaddingValues(9.dp, 6.dp))
            RoundKey(Icons.plus, "Add to ${PART_NAMES[p.part]}") { state.open("meal:${p.part}") }
        }
    }
}

@Composable
private fun LifeScope.Steadiness() {
    val list = remember(life) { life.foodHabits(life.month) }; val (full, all) = remember(life) { life.fullDays(life.month) }; val most = list.maxOf { p -> p.days.maxOfOrNull { it ?: 0 } ?: 0 }.coerceAtLeast(1)
    Label("How steady", "each time of day", first = LocalDesk.current)
    Column(Modifier.padding(top = 5.dp), Arrangement.spacedBy(12.dp)) {
        list.forEach { p ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
                Txt(PART_NAMES[p.part], Modifier.width(68.dp), type.small, maxLines = 1)
                Strip(p.days.map { it?.toFloat() }, most * 1.05f, life.month.lengthOfMonth(), Hue.PARTS[p.part], "${PART_NAMES[p.part]}, written down on ${p.percent} percent of the days", Modifier.weight(1f))
                Txt("${p.percent}%", Modifier.width(44.dp), type.small.copy(fontWeight = FontWeight.SemiBold), align = TextAlign.End)
            }
        }
    }
    Txt(buildAnnotatedString { append("You logged 3 or more of the 4 on "); withStyle(SpanStyle(Look.ink, fontWeight = FontWeight.SemiBold)) { append("$full of $all") }; append(if (all == 1) " day." else " days."); append(" Taller means more calories.") }, Modifier.padding(top = 12.dp), type.meta.copy(lineHeight = type.small.lineHeight))
}

@Composable
private fun LifeScope.FoodMonth() {
    Label("Calories a day", life.month.long(), first = LocalDesk.current)
    FoodGraph(remember(life) { life.foodMonth(life.month) })
}

@Composable
internal fun FoodGraph(g: PartsGraph) {
    Graph(g.head, g.sub, words = "${g.head} ${g.sub}. ${g.targetWords}") { w, h -> bars(w, h, g.values, Hue.PARTS, g.max, g.target, g.targetWords, g.days, weeks(g.days)) { g.tips[it] } }
    HueLegend(*Hue.PARTS.mapIndexed { i, h -> h to PART_NAMES[i] }.toTypedArray())
}

/** What was eaten, in which part of the day. Shared with the add sheet on Today. */
@Composable
fun LifeScope.MealForm(start: Int, day: LocalDate, meal: Meal? = null, onClose: () -> Unit) {
    var part by rememberStored(meal?.part ?: start); var typed by rememberStored(meal?.kcal?.toString().orEmpty())
    var what by rememberStored(meal?.what.orEmpty()); var on by rememberStored(day.toString())
    val kcal = typed.toIntOrNull()?.takeIf { it in KCAL_IN_A_MEAL }
    fun go() { val k = kcal ?: return; if (meal == null) hands.eat(part, k, what, LocalDate.parse(on), onClose) else hands.editMeal(meal, part, k, what, onClose) }
    Field("When") {
        CompositionLocalProvider(LocalAccent provides Hue.PARTS[part]) { Selector(PART_NAMES.mapIndexed { i, n -> i to n }, part) { part = it } }
    }
    BigWell(typed, { typed = it }, "kcal", "Calories", field = rememberFirstField(), onDone = ::go)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 18.dp), Arrangement.spacedBy(8.dp)) {
        listOf(50, 100, 250, 500).forEach { n -> Key("+$n", Modifier.weight(1f)) { typed = "${(typed.toIntOrNull() ?: 0) + n}" } }
    }
    Well(what, { what = it.take(200) }, "What was it? (optional)", onDone = ::go)
    if (meal == null) WhenLine(LocalDate.parse(on), first = true) { on = it.toString() }
    Foot {
        Actions {
            meal?.let { m -> Key("Delete", kind = Kind.HOT_TEXT) { hands.removeMeal(m); onClose() } }
            Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key(if (meal == null) "Log it" else "Save", kind = Kind.PALE, enabled = kcal != null, onClick = ::go)
        }
    }
}

@Composable
internal fun LifeScope.MealSheet(part: Int, onClose: () -> Unit) = Sheet("Food", onClose) {
    val now = remember(life, part, day) { life.partLines(day)[part] }
    SheetTitle("Food", if (now.meals.isEmpty()) null else "${num(now.kcal.toLong())} kcal so far")
    if (now.meals.isNotEmpty()) Field("${PART_NAMES[part]}, ${onDay()}") {
        now.meals.forEachIndexed { i, m ->
            Row(Modifier.fillMaxWidth().groove(i > 0).opens("Change it") { state.open("editmeal:${m.id}") }.heightIn(min = 46.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Txt(m.what ?: life.timeOf(m.at), Modifier.weight(1f), type.small, maxLines = 1); Txt("${num(m.kcal.toLong())} kcal", style = type.small.copy(fontWeight = FontWeight.SemiBold)); Icon(Icons.fwd, Look.dim, size = 14.dp)
            }
        }
    }
    MealForm(part, day, onClose = onClose)
}

@Composable
internal fun LifeScope.EditMealSheet(id: String, onClose: () -> Unit) {
    val meal = remember(id) { life.rows.meals.firstOrNull { it.id == id } }
    if (meal == null) { LaunchedEffect(Unit) { onClose() }; return }
    Sheet("Change it", onClose) { SheetTitle("Change it", "${life.dayName(meal.date)}, ${life.timeOf(meal.at)}"); MealForm(meal.part, meal.date, meal, onClose) }
}

@Composable
internal fun LifeScope.FoodTargetSheet(onClose: () -> Unit) = Sheet("Target for a day", onClose) {
    SheetTitle("Target for a day")
    TargetStepper(life.target(Tracker.FOOD), "kcal", 100, 800L..8000L) { hands.target(Tracker.FOOD, it) }
    Note("Only a line on the graph. Going past it is never shown in red.", Modifier.padding(top = 16.dp))
    Done(onClose)
}
