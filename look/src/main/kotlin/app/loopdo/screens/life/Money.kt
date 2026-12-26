package app.loopdo.screens.life

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.loopdo.client.life.CURRENCIES
import app.loopdo.client.life.Spend
import app.loopdo.client.life.brief
import app.loopdo.client.life.hasCents
import app.loopdo.client.life.long
import app.loopdo.client.life.parseCash
import app.loopdo.client.life.percent
import app.loopdo.client.life.sign
import app.loopdo.client.tasks.contains
import app.loopdo.look.rememberStored
import app.loopdo.look.Actions
import app.loopdo.look.BigWell
import app.loopdo.look.Dot
import app.loopdo.look.Field
import app.loopdo.look.Foot
import app.loopdo.look.Glass
import app.loopdo.look.Graph
import app.loopdo.look.Hue
import app.loopdo.look.Icon
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Line
import app.loopdo.look.LocalDesk
import app.loopdo.look.Look
import app.loopdo.look.MixBar
import app.loopdo.look.Note
import app.loopdo.look.Progress
import app.loopdo.look.Receipt
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Slip
import app.loopdo.look.SlipDay
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.groove
import app.loopdo.look.opens
import app.loopdo.look.overUnder
import app.loopdo.look.pale
import app.loopdo.look.type
import app.loopdo.screens.name
import app.loopdo.shared.life.Tracker
import java.time.LocalDate
import kotlin.math.abs

internal fun LifeScope.moneyPage(): LifePage {
    val key = LifeKey("Spend", "spend", pale = true); val mark = sign(life.prefs.currency).trim()
    return LifePage(
        "Money", life.month.long(), Hue.TEAL, listOf(LifeKey("$mark and limit", "money"), key), add = key, shares = listOf(1.05f, 1f, 1.15f),
        columns = listOf({ Purse(); Friends(); Where() }, { Roll(5) }, { MoneyMonth(); SixMonths() }), phone = { Purse(); Friends(); Roll(3); Where(); MoneyMonth(); SixMonths() },
    )
}

/** What is left this month. */
@Composable
private fun LifeScope.Purse() {
    val left = life.left; val limit = life.limit(life.month); val spent = life.spent(life.month); val n = life.daysToGo; val m = life.month
    Glass(Modifier.fillMaxWidth().padding(6.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp, 11.dp, 16.dp, 13.dp)) {
            val say = type.small.copy(color = Look.say)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Txt("${if (left >= 0) "Left" else "Over"} in ${m.long()}", style = say); Txt(if (n == 0) "last day" else "$n ${if (n == 1) "day" else "days"} to go", style = say) }
            Txt(life.cash(abs(left)), Modifier.padding(vertical = 8.dp), type.date.copy(fontSize = 37.sp, lineHeight = 44.sp, letterSpacing = (-.05).em, color = if (left >= 0) Color(0xFFE3EDFF) else Hue.AMBER.from.pale(.35f)), maxLines = 1)
            Progress(spent / limit.toFloat().coerceAtLeast(1f), if (left >= 0) Hue.TEAL else Hue.AMBER, height = 8.dp, mark = today.dayOfMonth / m.lengthOfMonth().toFloat())
            Row(Modifier.fillMaxWidth().padding(top = 9.dp), Arrangement.SpaceBetween) { Txt("${life.cash(spent)} of ${life.cash(limit)}", style = say); Txt(if (left > 0) "${life.cash(life.fits)} a day fits" else "limit passed", style = say) }
        }
    }
}

@Composable
private fun LifeScope.Roll(days: Int) {
    val all = remember(life) { life.receipt(life.month) }; var more by rememberSaveable { mutableStateOf(false) }
    Spacer(Modifier.height(if (LocalDesk.current) 3.dp else 18.dp))
    if (all.isEmpty()) return Note("Nothing spent in ${life.month.long()} yet.")
    Receipt((if (more) all else all.take(days)).map { d -> SlipDay(d.label, life.cash(d.total), d.spends.map { Slip(it.id, it.what ?: life.nameOf(it.categoryId), life.nameOf(it.categoryId) + it.bill?.let { b -> ", your share of ${life.cash(b)}" }.orEmpty(), life.cash(it.amount)) }) }) { state.open("spent:$it") }
    if (all.size > days) Actions { Spacer(Modifier.weight(1f)); Key(if (more) "Only the last days" else "All of ${life.month.long()}", kind = Kind.TEXT) { more = !more }; Spacer(Modifier.weight(1f)) }
}

@Composable
private fun LifeScope.Where() {
    val list = remember(life) { life.shares(life.month) }; val lit = list.filter { it.amount > 0 }
    val shared = remember(life) { life.rows.spends.any { it.bill != null && java.time.YearMonth.from(it.date) == life.month } }
    Label("Where it went", life.month.long() + if (shared) ", your share" else "")
    if (lit.isEmpty()) return Note("Your first spend shows here.")
    MixBar(lit.map { Hue.of(it.color) to it.amount.toFloat() }, Modifier.padding(top = 6.dp, bottom = 9.dp))
    lit.forEachIndexed { i, c ->
        Row(Modifier.fillMaxWidth().groove(i > 0).heightIn(min = 43.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            Dot(Hue.of(c.color)); Txt(c.name, Modifier.weight(1f), type.small, maxLines = 1); Txt("${c.percent}%", style = type.tiny)
            Txt(life.cash(c.amount), Modifier.widthIn(min = 76.dp), type.small.copy(fontWeight = FontWeight.SemiBold), align = TextAlign.End)
        }
    }
}

@Composable
private fun LifeScope.MoneyMonth() {
    val g = remember(life) { life.moneyMonth(life.month) }
    Label("This month", first = LocalDesk.current); MonthLight(g, Hue.TEAL, over = true)
}

/** The last months against their limits. */
@Composable
fun LifeScope.SixMonths() {
    val ends = remember(life) { life.monthEnds() }; val shut = ends.filter { !it.open }
    if (shut.isEmpty()) return
    Label("Over or under", "last ${ends.size} months")
    Graph("${shut.count { it.over <= 0 }} of ${shut.size}", if (shut.size == 1) "month under the limit" else "months under the limit", height = 176.dp) { w, h ->
        overUnder(w, h, ends.map { it.over.toFloat() }, ends.map { it.month.brief() }, Hue.TEAL, ends.lastIndex.takeIf { ends.last().open }, "Up is over, down is under") { i ->
            val e = ends[i]; "${life.cash(abs(e.over))} ${if (e.over > 0) "over" else if (e.open) "left" else "under"}" to "${e.month.brief()}, ${life.cash(e.spent)} spent"
        }
    }
}

// ---- sheets ----

/** What was bought, what kind of thing it is, how much. Shared with the add sheet on Today. */
@Composable
fun LifeScope.SpendForm(day: LocalDate, spend: Spend? = null, onClose: () -> Unit) {
    val cents = hasCents(life.prefs.currency)
    var what by rememberStored(spend?.what.orEmpty()); var category by rememberStored(spend?.categoryId ?: life.categories.firstOrNull()?.id)
    var fresh by rememberSaveable { mutableStateOf(life.categories.isEmpty()) }; var name by rememberSaveable { mutableStateOf("") }; var on by rememberStored(day.toString())
    var typed by rememberStored(spend?.let { s -> typedCash(s.bill ?: s.amount) }.orEmpty())
    val split = rememberSplit(spend); val amount = parseCash(typed); val cut = if (split.shared) amount?.let { split.of(it, life.prefs.currency) } else null
    val ok = amount != null && (if (fresh) name.isNotBlank() else category != null) && (!split.shared || cut?.let { it.fine && (it.mine > 0 || spend == null) } == true)
    fun go() {
        val a = amount ?: return; if (!ok) return
        if (spend == null) hands.spend(cut?.mine ?: a, category.takeIf { !fresh }, name, what, LocalDate.parse(on), cut?.bill, onClose) else hands.editSpend(spend, cut?.mine ?: a, category!!, what, LocalDate.parse(on), cut?.bill, onClose)
    }
    Field("What") { Well(what, { what = it.take(200) }, if (split.shared) "Dinner, tickets, cab..." else "Vegetables, bus, shampoo...", field = rememberFirstField(always = spend == null)) }
    Field("Category") {
        KeyRow(side = split.shared) {
            // One that was taken off the list still shows on the spend that has it.
            life.rows.categories.filter { !it.deleted || it.id == spend?.categoryId }.forEach { c -> Key(c.name, on = !fresh && c.id == category, lamp = Hue.of(life.colorOf(c.id))) { category = c.id; fresh = false } }
            if (spend == null) Key("New", icon = Icons.plus, on = if (fresh) true else null) { fresh = !fresh || life.categories.isEmpty() }
        }
        if (fresh) Well(name, { name = it.take(60) }, "Name of the new category", Modifier.padding(top = 10.dp), field = if (life.categories.isEmpty()) Modifier else rememberFirstField())
    }
    val ask = if (split.shared) "The whole bill" else "How much"
    Field(ask) { BigWell(typed, { typed = it }, "", ask, before = sign(life.prefs.currency).trim(), decimals = cents, onDone = ::go) }
    SplitFields(split, cut, ::go)
    WhenLine(LocalDate.parse(on), first = true) { on = it.toString() }
    Foot { if (split.shared && split.there.isNotEmpty()) SplitSay(cut, spend != null); Actions { Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key(if (spend == null) "Add" else "Save", kind = Kind.PALE, enabled = ok, onClick = ::go) } }
}

@Composable
internal fun LifeScope.SpendSheet(onClose: () -> Unit) = Sheet("Add a spend", onClose) { SheetTitle("Add a spend"); SpendForm(today, onClose = onClose) }

@Composable
private fun LifeScope.spendOf(id: String, onClose: () -> Unit): Spend? {
    val s = life.rows.spends.firstOrNull { it.id == id }
    if (s == null) LaunchedEffect(Unit) { onClose() }
    return s
}

@Composable
internal fun LifeScope.SpentSheet(id: String, onClose: () -> Unit) {
    val s = spendOf(id, onClose) ?: return
    Sheet("Spend", onClose) {
        SheetTitle(s.what ?: life.nameOf(s.categoryId), life.cash(s.amount) + if (s.bill != null) " is your share" else "")
        Note("${life.nameOf(s.categoryId)}, ${life.dayName(s.date).let { if (s.date >= today.minusDays(1)) it.lowercase() else it }}")
        s.bill?.let { BillBox(s, it) }
        Actions { Key("Delete", kind = Kind.HOT_TEXT) { hands.removeSpend(s); onClose() }; Spacer(Modifier.weight(1f)); Key("Change", kind = Kind.TEXT) { state.open("editspend:$id") }; Key("Close", onClick = onClose) }
    }
}

@Composable
internal fun LifeScope.EditSpendSheet(id: String, onClose: () -> Unit) {
    val s = spendOf(id, onClose) ?: return
    Sheet("Change it", onClose) { SheetTitle("Change it"); SpendForm(s.date, s, onClose) }
}

@Composable
internal fun LifeScope.MoneySheet(onClose: () -> Unit) = Sheet("Money", onClose) {
    val now = life.prefs.currency
    SheetTitle("Money")
    Field("Currency") {
        Keys {
            (CURRENCIES + if (CURRENCIES.any { it.first == now }) emptyList() else listOf(now to sign(now).trim())).forEach { (c, s) -> Key(if (s == c) c else "$s $c", on = c == now) { hands.prefs { it.copy(currency = c) } } }
            Key("All others", kind = Kind.TEXT) { state.open("currencies") }
        }
    }
    Field("Limit for a month") { TargetStepper(life.target(Tracker.MONEY) / 100, "", 500, 500L..100_000_000L) { hands.target(Tracker.MONEY, it * 100) } }
    Note("Changing the currency changes the sign only. Old amounts are not converted.")
    if (life.categories.isNotEmpty()) {
        Label("Categories")
        life.categories.forEachIndexed { i, c -> Row(Modifier.fillMaxWidth().groove(i > 0).opens("Change ${c.name}") { state.open("category:${c.id}") }.heightIn(min = 46.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) { Dot(Hue.of(life.colorOf(c.id))); Txt(c.name, Modifier.weight(1f), type.small, maxLines = 1); Icon(Icons.fwd, Look.dim, size = 14.dp) } }
    }
    Done(onClose)
}

@Composable
internal fun LifeScope.CategorySheet(id: String, onClose: () -> Unit) {
    val c = life.categories.firstOrNull { it.id == id }
    if (c == null) { LaunchedEffect(Unit) { onClose() }; return }
    var name by rememberStored(c.name)
    fun go() { if (name.isNotBlank()) { if (name.trim() != c.name) hands.renameCategory(id, name); onClose() } }
    Sheet("Category", onClose) {
        SheetTitle("Category"); Well(name, { name = it.take(60) }, "Name", onDone = ::go)
        Note("Taking it off the list keeps everything you spent on it.", Modifier.padding(top = 10.dp))
        Foot { Actions { Key("Take it off", kind = Kind.HOT_TEXT) { hands.removeCategory(c); onClose() }; Spacer(Modifier.weight(1f)); Key("Save", kind = Kind.PALE, enabled = name.isNotBlank(), onClick = ::go) } }
    }
}

@Composable
internal fun LifeScope.CurrencySheet(onClose: () -> Unit) = Sheet("Currency", onClose) {
    var query by rememberSaveable { mutableStateOf("") }
    // Only money that is used somewhere today; Java also knows what was replaced long ago.
    val all = remember { java.util.Locale.getISOCountries().mapNotNull { c -> runCatching { java.util.Currency.getInstance(java.util.Locale.Builder().setRegion(c).build()) }.getOrNull() }.distinct().map { it.currencyCode to it.getDisplayName(java.util.Locale.ENGLISH) }.sortedBy { it.second } }
    val found = all.filter { (c, n) -> query.isBlank() || c.contains(query.trim(), true) || n.contains(query.trim(), true) }
    SheetTitle("Currency"); Well(query, { query = it }, "Search: krone, THB...", field = rememberFirstField(), keyboard = KeyboardOptions(imeAction = ImeAction.Done))
    Spacer(Modifier.height(8.dp))
    found.take(30).forEachIndexed { i, (c, n) -> Line(n, Modifier.opens("Use $n") { hands.prefs { it.copy(currency = c) }; onClose() }, first = i == 0) { Txt(c, style = type.meta) } }
    if (found.isEmpty()) Note("No currency is called that.") else if (found.size > 30) Note("${found.size - 30} more. Type to find yours.", Modifier.padding(top = 8.dp))
}
