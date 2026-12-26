package app.loopdo.screens.life

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.loopdo.client.life.clock
import app.loopdo.client.life.hours
import app.loopdo.client.life.num
import app.loopdo.client.life.ounces
import app.loopdo.client.today.OffHabit
import app.loopdo.look.Hue
import app.loopdo.look.Icon
import app.loopdo.look.Icons
import app.loopdo.look.Lcd
import app.loopdo.look.LocalDesk
import app.loopdo.look.Look
import app.loopdo.look.PartHumps
import app.loopdo.look.PowerKey
import app.loopdo.look.Progress
import app.loopdo.look.Spark
import app.loopdo.look.Tile
import app.loopdo.look.Tumbler
import app.loopdo.look.Txt
import app.loopdo.look.cap
import app.loopdo.look.focusRing
import app.loopdo.look.keyFocus
import app.loopdo.look.metal
import app.loopdo.look.nights
import app.loopdo.look.opens
import app.loopdo.look.pale
import app.loopdo.look.plate
import app.loopdo.look.pressed
import app.loopdo.look.sinks
import app.loopdo.look.sunk
import app.loopdo.look.type
import app.loopdo.shared.life.Tracker
import java.util.Locale
import kotlin.math.abs

// Today's tiles: one for everything you track, each a small lit screen that opens its page, with the key that writes
// something down.

/** The phone's tiles: food, book and money in one row, the glass and the night below. */
@Composable
fun LifeScope.Tiles() {
    val three = tracked(Tracker.FOOD, Tracker.READING, Tracker.MONEY); val two = tracked(Tracker.WATER, Tracker.SLEEP)
    if (three.isEmpty() && two.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(bottom = 11.dp), Arrangement.spacedBy(11.dp)) {
        listOf(three, two).filter { it.isNotEmpty() }.forEach { row -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(11.dp)) { row.forEach { OneTile(it, Modifier.weight(1f).fillMaxHeight(), wide = false) } } }
    }
}

/** The laptop's tiles, all in one row on their own plate. In a small window the keys stand under the screens, as on the phone. */
@Composable
fun LifeScope.TileRow(modifier: Modifier = Modifier) {
    val all = tracked(Tracker.WATER, Tracker.SLEEP, Tracker.FOOD, Tracker.READING, Tracker.MONEY)
    if (all.isNotEmpty()) BoxWithConstraints(modifier.fillMaxWidth().height(172.dp).plate().padding(16.dp, 12.dp)) {
        val wide = maxWidth / all.size > 200.dp
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(12.dp)) {
            all.forEach { OneTile(it, Modifier.weight(if (it == Tracker.WATER || it == Tracker.SLEEP) 1.15f else 1f).fillMaxHeight(), wide) }
        }
    }
}

fun LifeScope.tracked(vararg t: Tracker): List<Tracker> = t.filter(life.prefs::on)

@Composable
private fun LifeScope.OneTile(t: Tracker, modifier: Modifier, wide: Boolean) = when (t) {
    Tracker.WATER -> WaterTile(modifier, wide)
    Tracker.SLEEP -> {
        val n = life.nights[today]; val week = remember(life) { (6L downTo 0).map { life.slept(today.minusDays(it))?.div(560f) } }
        Tile(modifier, PaddingValues(if (wide) 15.dp else 8.dp)) {
            val open = Modifier.fillMaxWidth().weight(1f).opens("Sleep") { ways.tracker(t) }
            if (n == null) Lcd(Hue.VIOLET, "Last night", "--", open, "not logged yet", size = if (wide) 21f else 19.2f)
            else Lcd(Hue.VIOLET, "Slept", hours(life.slept(today)!!), open, "${clock(n.sleptMin)} to ${clock(n.wokeMin)}", size = if (wide) 21f else 19.2f, between = { Spark(week, Hue.VIOLET, height = if (wide) 30.dp else 26.dp) })
        }
    }
    Tracker.FOOD -> Small(t, "Food", num(life.kcal(today).toLong()), "Log food", "meal:${life.partNow}", modifier, wide) { PartHumps(life.parts(today).map { (it ?: 0) / 800f }) }
    Tracker.READING -> life.desk.firstOrNull().let { b ->
        if (b != null) Small(t, "Page", "${b.at}", "Log pages", "pages:${b.read.id}", modifier, wide) { Progress(b.at / b.book.pages.toFloat(), Hue.PINK) }
        else Small(t, "Books", "${life.shelf.size}", "Add a book", "addbook", modifier, wide, null)
    }
    Tracker.MONEY -> {
        val left = life.left; val limit = life.limit(life.month).toFloat().coerceAtLeast(1f)
        Small(t, if (left < 0) "Over" else "Left", life.cash(abs(left)), "Add a spend", "spend", modifier, wide, if (left < 0) Hue.AMBER else Hue.TEAL) { Progress(life.spent(life.month) / limit, if (left < 0) Hue.AMBER else Hue.TEAL) }
    }
}

/** A lit screen and its plus: under each other on the phone, side by side on the laptop. */
@Composable
private fun LifeScope.Small(t: Tracker, label: String, value: String, add: String, sheet: String, modifier: Modifier, wide: Boolean, hue: Hue? = TRACKER_HUE.getValue(t), under: (@Composable ColumnScope.() -> Unit)? = null) {
    val c = hue ?: TRACKER_HUE.getValue(t)
    // A long amount gets smaller letters rather than losing its end.
    val size = (if (wide) 20f else 18f) * if (value.length > 8) .74f else if (value.length > 6) .88f else 1f
    val screen = @Composable { m: Modifier -> Lcd(c, label, value, m.opens(title(t)) { ways.tracker(t) }, size = size, tall = true, under = under ?: { Spacer(Modifier.height(1.dp)) }) }
    val key = @Composable { m: Modifier -> TileKey(add, null, c, m) { state.open(sheet) } }
    if (wide) Row(modifier.cap(19.dp, tall = true).padding(15.dp), Arrangement.spacedBy(8.dp)) { screen(Modifier.weight(1f).fillMaxHeight()); key(Modifier.width(46.dp).fillMaxHeight()) }
    else Tile(modifier) { screen(if (LocalDesk.current) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().height(92.dp)); key(Modifier.fillMaxWidth().height(44.dp)) }
}

private fun title(t: Tracker) = when (t) { Tracker.WATER -> "Water"; Tracker.SLEEP -> "Sleep"; Tracker.FOOD -> "Food"; Tracker.READING -> "Library"; Tracker.MONEY -> "Money" }

@Composable
private fun LifeScope.WaterTile(modifier: Modifier, wide: Boolean) {
    val ml = life.drunk[today] ?: 0; val target = life.target(Tracker.WATER); val cup = life.prefs.cups.first(); val cupWords = life.water(cup.ml.toLong())
    val said = life.water(ml, liters = true)
    val glass = @Composable { m: Modifier ->
        Row(m.opens("Water") { ways.tracker(Tracker.WATER) }.padding(if (wide) 1.dp else 4.dp, 2.dp, 0.dp, 0.dp), Arrangement.spacedBy(if (wide) 10.dp else if (LocalDesk.current) 7.dp else 10.dp), Alignment.CenterVertically) {
            Tumbler(ml.toFloat(), target.toFloat(), "$said of ${life.water(target)} today", if (wide) Modifier.size(70.dp, 108.dp) else if (LocalDesk.current) Modifier.size(48.dp, 68.dp) else Modifier.size(62.dp, 84.dp))
            Column {
                val n = said.substringBefore(' ') // "0.25" is four signs where "2" is one: smaller letters rather than a rounded number
                Txt(n, style = type.date.copy(fontSize = if (n.length > 3) 21.sp else 27.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.06).em, color = Color(0xFFCFE0FF)), maxLines = 1)
                Txt("of ${life.water(target)}", style = type.tiny, maxLines = 1)
            }
        }
    }
    val key = @Composable { m: Modifier -> TileKey("Add $cupWords", "+$cupWords", Hue.BLUE, m) { hands.pour(cup.ml, today) } }
    if (wide) Row(modifier.cap(19.dp, tall = true).padding(15.dp), Arrangement.spacedBy(8.dp)) { glass(Modifier.weight(1f).fillMaxHeight()); key(Modifier.width(76.dp).fillMaxHeight()) }
    else Tile(modifier) { glass(Modifier.fillMaxWidth().weight(1f)); key(Modifier.fillMaxWidth().height(44.dp)) }
}

/** A tile's key: a plus, or what one tap adds, in the tile's own light. */
@Composable
private fun TileKey(say: String, words: String?, hue: Hue, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }; val c = hue.from.pale(.55f)
    Box(
        modifier.sinks(pressed(source)).metal(if (LocalDesk.current) 19.dp else 22.dp).focusRing(keyFocus(source), 19.dp, pill = true)
            .combinedClickable(source, indication = null, role = Role.Button, onClick = onClick).semantics { contentDescription = say },
        contentAlignment = Alignment.Center,
    ) { if (words == null) Icon(Icons.plus, c, size = 20.dp) else Txt(words, Modifier.clearAndSetSemantics {}, type.key, c, TextAlign.Center, 2) }
}

/** A habit that rests: a quiet row with its power key, under the pads. */
@Composable
fun OffRow(h: OffHabit, onOpen: () -> Unit, onPower: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(top = 11.dp).sunk(16.dp, Color(0xFF0A0B10)).opens("Open", onClick = onOpen).padding(16.dp, 5.dp, 7.dp, 5.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
) {
    Txt(h.title, style = type.small, color = Look.dim, maxLines = 1)
    Txt(if (h.on) "on again from tomorrow" else "off, streak waits at ${h.streak}", Modifier.weight(1f), type.tiny, maxLines = 2)
    PowerKey(h.on, h.title, Hue.of(h.color), onClick = onPower)
}

/** What the round add key can write down: a task, a line, and what you track. */
enum class AddMode(val words: String, val tracks: Boolean = true) { TASK("Task", false), LINE("Line", false), FOOD("Food"), SPEND("Spend"), PAGES("Pages") }

fun LifeScope.addModes(): List<AddMode> = listOfNotNull(
    AddMode.TASK, AddMode.LINE, AddMode.FOOD.takeIf { life.prefs.on(Tracker.FOOD) }, AddMode.SPEND.takeIf { life.prefs.on(Tracker.MONEY) }, AddMode.PAGES.takeIf { life.prefs.on(Tracker.READING) && life.desk.isNotEmpty() },
)

/** The form of a tracker inside the add sheet, in the light of the page it is on. */
@Composable
fun LifeScope.AddForm(mode: AddMode, onClose: () -> Unit) = when (mode) {
    AddMode.FOOD -> MealForm(life.partNow, today, onClose = onClose)
    AddMode.SPEND -> SpendForm(today, onClose = onClose)
    AddMode.PAGES -> life.desk.firstOrNull()?.let { PagesForm(it, onClose) } ?: Unit
    else -> Unit
}
