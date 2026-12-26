package app.loopdo.screens.life

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.loopdo.client.life.Bill
import app.loopdo.client.life.Friend
import app.loopdo.client.life.Spend
import app.loopdo.client.life.hasCents
import app.loopdo.client.life.parseCash
import app.loopdo.client.life.sign
import app.loopdo.client.life.splitUnit
import app.loopdo.look.Actions
import app.loopdo.look.BigWell
import app.loopdo.look.Face
import app.loopdo.look.Field
import app.loopdo.look.Foot
import app.loopdo.look.Hue
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Selector
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.SideKeys
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.groove
import app.loopdo.look.opens
import app.loopdo.look.rememberStored
import app.loopdo.look.sunk
import app.loopdo.look.type
import app.loopdo.shared.life.evenShare
import java.time.LocalDate
import kotlin.math.abs

// Money with friends: who owes whom, and the part of the spend form that shares a bill. Only my own share is spending.

private val TO_ME = Color(0xFF7FE3D2)
/** More than 0 comes to me, less than 0 goes to them. */
private fun way(a: Long) = if (a > 0) TO_ME else if (a < 0) Look.amber else Look.dim
/** An amount as it is typed: "180", "12.50". */
internal fun typedCash(a: Long): String = "${a / 100}" + if (a % 100 != 0L) ".%02d".format(a % 100) else ""
/** "yesterday" inside a sentence; a date keeps its capital. */
internal fun LifeScope.lowerDay(d: LocalDate) = life.dayName(d).let { if (d in today.minusDays(1)..today) it.lowercase() else it }

@Composable
internal fun LifeScope.Friends() {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Txt("With friends", Modifier.semantics { heading() }, type.label)
        Key("Friend", kind = Kind.TEXT, icon = Icons.plus, say = "Add a friend") { state.open("friendnew") }
    }
    val list = life.withFriends
    if (list.isEmpty()) return Note("Who do you eat out with? Add them, and a shared bill keeps count of who owes whom.")
    Row(Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 7.dp), Arrangement.spacedBy(11.dp)) {
        listOf(Triple("Owed to you", life.owedToMe, TO_ME), Triple("You owe", life.iOwe, Look.amber)).forEach { (words, a, c) ->
            Column(Modifier.weight(1f).sunk(13.dp, Color(0xFF08090C)).padding(14.dp, 10.dp)) {
                Txt(words, style = type.tiny); Txt(life.cash(a), style = type.h2.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-.045).em), color = if (a == 0L) Look.dim else c, maxLines = 1)
            }
        }
    }
    list.forEachIndexed { i, (f, b) ->
        val last = life.between(f.id).firstOrNull()
        Row(Modifier.fillMaxWidth().groove(i > 0).opens("Open ${f.name}") { state.open("friend:${f.id}") }.heightIn(min = 58.dp).padding(vertical = 7.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
            Face(f.name, Hue.of(life.friendColor(f.id)))
            Column(Modifier.weight(1f)) {
                Txt(f.name, style = type.small.copy(fontWeight = FontWeight.SemiBold), color = Look.ink, maxLines = 1)
                Txt(last?.let { "${it.words}, ${lowerDay(it.date)}" } ?: "Nothing yet", style = type.tiny, maxLines = 1)
            }
            if (b == 0L) Txt("Even", style = type.small, color = Look.dim)
            else Column(horizontalAlignment = Alignment.End) {
                Txt(life.cash(abs(b)), style = type.small.copy(fontWeight = FontWeight.Bold), color = way(b), maxLines = 1); Txt(if (b > 0) "owes you" else "you owe", style = type.tiny, color = way(b))
            }
        }
    }
}

// ---- sharing a bill ----

/** One row pushed sideways while the form is long, wrapping when it is short. */
@Composable
internal fun KeyRow(side: Boolean, keys: @Composable () -> Unit) = if (side) SideKeys(edge = 18.dp, content = keys) else Keys(content = keys)

/** A bill cut up. [fine] = the parts can be saved; [bill] is null when it was only mine after all. */
internal class Cut(val mine: Long, val theirs: Map<String, Long>, val paidBy: String?, val fine: Boolean, total: Long) {
    val bill: Bill? = theirs.filterValues { it > 0 }.let { s -> if (!fine || s.isEmpty() && paidBy == null) null else Bill(total, paidBy, s) }
}

/** What is chosen in the form about who was there. Friends stand in one text, "a,b", as it is saved over a rotation. */
@Stable
internal class SplitState(shared: MutableState<Boolean>, there: MutableState<String>, paidBy: MutableState<String>, exact: MutableState<Boolean>, typed: MutableState<String>) {
    var shared by shared
    private var ids by there
    private var payer by paidBy
    /** By amount: what each of them had is typed. */
    var exact by exact
    private var amounts by typed
    val there: List<String> get() = ids.split(',').filter { it.isNotEmpty() }
    /** Null = me, also when the one who paid has been taken out again. */
    var paidBy: String?
        get() = payer.takeIf { it in there }
        set(v) { payer = v.orEmpty() }
    fun flip(id: String) { ids = (if (id in there) there - id else there + id).joinToString(",") }
    fun typed(id: String): String = amounts.split(';').firstOrNull { it.startsWith("$id=") }?.substringAfter('=').orEmpty()
    fun type(id: String, text: String) { amounts = (amounts.split(';').filter { it.isNotEmpty() && !it.startsWith("$id=") } + "$id=$text").joinToString(";") }

    fun of(total: Long, currency: String): Cut {
        val each = evenShare(total, there.size, splitUnit(currency)); var read = true
        val theirs = there.associateWith { id -> if (!exact) each else typed(id).let { t -> parseCash(t) ?: 0L.also { if (t.any { c -> c in '1'..'9' }) read = false } } }
        val mine = total - theirs.values.sum()
        return Cut(mine, theirs, paidBy, read && there.isNotEmpty() && mine >= 0 && !(mine == 0L && paidBy != null), total)
    }
}

@Composable
internal fun LifeScope.rememberSplit(s: Spend?): SplitState {
    val had = s?.let(life::sharesOf).orEmpty().map { it.friendId to it.amount }
    val there = (had.map { it.first } + listOfNotNull(s?.paidBy)).distinct()
    val even = s?.bill?.let { b -> evenShare(b, there.size, splitUnit(life.prefs.currency)).let { e -> had.size == there.size && had.all { it.second == e } } } ?: true
    return SplitState(
        rememberStored(s?.bill != null), rememberStored(there.joinToString(",")), rememberStored(s?.paidBy.orEmpty()), rememberStored(!even), rememberStored(had.joinToString(";") { (f, a) -> "$f=${typedCash(a)}" }),
    )
}

@Composable
internal fun ColumnScope.FriendName(name: String, onName: (String) -> Unit, modifier: Modifier = Modifier, onDone: () -> Unit) = Well(name, { onName(it.take(60)) }, "Name", modifier, rememberFirstField(), label = "Friend's name", onDone = onDone)

/** "Just me" or "With friends": who was there, who paid, and what each one had. */
@Composable
internal fun LifeScope.SplitFields(split: SplitState, cut: Cut?, onDone: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    Selector(listOf(false to "Just me", true to "With friends"), split.shared, Modifier.padding(bottom = 18.dp)) { split.shared = it }
    if (!split.shared) return@Column
    var adding by rememberSaveable { mutableStateOf(false) }; var name by rememberSaveable { mutableStateOf("") }
    fun add() { if (name.isNotBlank()) hands.addFriend(name) { id -> if (id !in split.there) split.flip(id); name = ""; adding = false } }
    val list = life.rows.friends.filter { !it.deleted || it.id in split.there }
    Field("Who was there") {
        KeyRow(side = true) {
            list.forEach { f -> Key(f.name, on = f.id in split.there, face = { Face(f.name, Hue.of(life.friendColor(f.id)), 22.dp) }) { split.flip(f.id) } }
            Key("New", icon = Icons.plus, on = if (adding) true else null, say = "New friend") { adding = !adding }
        }
        if (adding || list.isEmpty()) Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { FriendName(name, { name = it }, onDone = ::add) }; Key("Add", say = "Add this friend", enabled = name.isNotBlank(), onClick = ::add)
        }
    }
    if (split.there.isEmpty()) return@Column
    Field("Who paid") { Keys { Key("I did", on = split.paidBy == null) { split.paidBy = null }; split.there.forEach { f -> Key(life.friendName(f), on = split.paidBy == f) { split.paidBy = f } } } }
    Field("Split") {
        Selector(listOf(false to "Same for all", true to "By amount"), split.exact) { split.exact = it }
        Column(Modifier.fillMaxWidth().padding(top = 11.dp).sunk(13.dp, Color(0xFF08090C)).padding(15.dp, 5.dp)) {
            Part("You", (cut?.mine ?: 0).coerceAtLeast(0), first = true)
            split.there.forEach { f ->
                if (!split.exact) Part(life.friendName(f), cut?.theirs?.get(f) ?: 0)
                else PartRow(life.friendName(f)) { Well(split.typed(f), { t -> split.type(f, t.filter { it.isDigit() || it == '.' && hasCents(life.prefs.currency) }.take(12)) }, "0", Modifier.width(118.dp).padding(vertical = 4.dp), label = "What ${life.friendName(f)} had", keyboard = AMOUNT_KEYS, onDone = onDone) }
            }
        }
    }
}

private val AMOUNT_KEYS = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Done)

@Composable
private fun PartRow(name: String, first: Boolean = false, right: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().groove(!first).heightIn(min = 42.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Txt(name, Modifier.weight(1f), type.small, maxLines = 1); right() }
@Composable
private fun LifeScope.Part(name: String, amount: Long, first: Boolean = false) = PartRow(name, first) { Txt(life.cash(amount), style = type.small.copy(fontWeight = FontWeight.SemiBold)) }

/** What saving it will mean, in one sentence. */
@Composable
internal fun LifeScope.SplitSay(cut: Cut?, old: Boolean) {
    val bad = SpanStyle(Look.amber, fontWeight = FontWeight.SemiBold); val good = SpanStyle(TO_ME, fontWeight = FontWeight.SemiBold)
    Txt(buildAnnotatedString {
        when {
            cut == null -> append("Type the whole bill above.")
            cut.mine < 0 -> withStyle(bad) { append("That is more than the bill.") }
            cut.mine == 0L && cut.paidBy != null -> withStyle(bad) { append("Nothing of that bill is yours.") }
            cut.mine == 0L && old -> withStyle(bad) { append("Nothing of it is yours. Delete it, and hand over the money instead.") }
            !cut.fine -> append("Type what each of them had.")
            cut.bill == null -> append("All of it counts as your spending.")
            else -> { if (cut.mine == 0L) append("Nothing") else withStyle(good) { append(life.cash(cut.mine)) }; append(" counts as your spending. ${life.owing(cut.bill, cut.mine)}.") }
        }
    }, Modifier.padding(top = 12.dp), type.small, Color(0xFFC4CDE0))
}

/** The bill behind a spend: all of it, who paid, and who had what. */
@Composable
internal fun LifeScope.BillBox(s: Spend, bill: Long) = Column(Modifier.fillMaxWidth().padding(top = 16.dp).sunk(13.dp, Color(0xFF08090C)).padding(15.dp, 5.dp)) {
    Part("The whole bill", bill, first = true); PartRow("Paid by") { Txt(s.paidBy?.let(life::friendName) ?: "You", style = type.small.copy(fontWeight = FontWeight.SemiBold)) }
    Part("You", s.amount); life.sharesOf(s).forEach { Part(life.friendName(it.friendId), it.amount) }
}

// ---- sheets ----

@Composable
private fun LifeScope.friendOf(id: String, onClose: () -> Unit): Friend? {
    val f = life.rows.friends.firstOrNull { it.id == id }
    if (f == null) LaunchedEffect(Unit) { onClose() }
    return f
}

@Composable
internal fun LifeScope.NewFriendSheet(onClose: () -> Unit) = Sheet("New friend", onClose) {
    var name by rememberSaveable { mutableStateOf("") }
    fun go() { if (name.isNotBlank()) hands.addFriend(name) { onClose() } }
    SheetTitle("New friend"); FriendName(name, { name = it }, onDone = ::go)
    Note("Only a name in your own app. Nobody is invited or told.", Modifier.padding(top = 14.dp))
    Foot { Actions { Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key("Add", kind = Kind.PALE, enabled = name.isNotBlank(), onClick = ::go) } }
}

@Composable
internal fun LifeScope.FriendSheet(id: String, onClose: () -> Unit) {
    val f = friendOf(id, onClose) ?: return; val b = life.balance(id); val all = life.between(id); var more by rememberSaveable { mutableStateOf(false) }
    Sheet(f.name, onClose) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
            Face(f.name, Hue.of(life.friendColor(id))); Txt(f.name, Modifier.weight(1f).semantics { heading() }, type.h2, maxLines = 2); Key("Rename", kind = Kind.TEXT) { state.open("editfriend:$id") }
        }
        Txt(if (b == 0L) "Even" else life.cash(abs(b)), style = type.date.copy(fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = (-.055).em), color = if (b == 0L) Look.ink else way(b), maxLines = 1)
        Note(if (b > 0) "${f.name} owes you" else if (b < 0) "You owe ${f.name}" else "Nobody owes anything")
        Label("Between you two", "${all.size}")
        if (all.isEmpty()) Note("Nothing yet.")
        (if (more) all else all.take(8)).forEachIndexed { i, x ->
            Row(Modifier.fillMaxWidth().groove(i > 0).opens("Open ${x.words}") { state.open(if (x.bill) "spent:${x.id}" else "paid:${x.id}") }.padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Txt(x.words, style = type.small, color = Look.ink, maxLines = 2); Txt("${life.dayName(x.date)}. ${x.note}", style = type.tiny, maxLines = 2) }
                Txt((if (x.amount > 0) "+" else "−") + life.cash(abs(x.amount)), style = type.small.copy(fontWeight = FontWeight.SemiBold), color = way(x.amount), align = TextAlign.End)
            }
        }
        if (all.size > 8) Key(if (more) "Only the last ones" else "All ${all.size}", kind = Kind.TEXT) { more = !more }
        Foot { Actions { Key("Close", kind = Kind.TEXT, onClick = onClose); Spacer(Modifier.weight(1f)); Key(if (b == 0L) "Hand over money" else "Settle up", kind = Kind.PALE) { state.open("settle:$id") } } }
    }
}

@Composable
internal fun LifeScope.EditFriendSheet(id: String, onClose: () -> Unit) {
    val f = friendOf(id, onClose) ?: return; val even = life.balance(id) == 0L; var name by rememberStored(f.name)
    fun go() { if (name.isNotBlank()) { if (name.trim() != f.name) hands.renameFriend(id, name); onClose() } }
    Sheet("Rename", onClose) {
        SheetTitle("Rename"); FriendName(name, { name = it }, onDone = ::go)
        Note(if (even) "Taking ${f.name} off the list keeps the old bills." else "Once you two are even, ${f.name} can go off the list.", Modifier.padding(top = 10.dp))
        Foot { Actions { if (!f.deleted) Key("Take off the list", kind = Kind.HOT_TEXT, enabled = even) { hands.removeFriend(f); state.close() }; Spacer(Modifier.weight(1f)); Key("Save", kind = Kind.PALE, enabled = name.isNotBlank(), onClick = ::go) } }
    }
}

/** Paying back, and lending: money that goes from one hand to the other. */
@Composable
internal fun LifeScope.SettleSheet(id: String, onClose: () -> Unit) {
    val f = friendOf(id, onClose) ?: return; val b = life.balance(id)
    // Both follow what stands between them, also when the other device changes it, until something is typed here.
    var mine by rememberStored(b < 0, id); var typed by rememberStored(if (b == 0L) "" else typedCash(abs(b)), id); var what by rememberSaveable { mutableStateOf("") }
    val amount = parseCash(typed)
    fun go() { val a = amount ?: return; hands.handOver(f, if (mine) a else -a, what, today, onClose) }
    val title = if (b == 0L) "Hand over money" else "Settle up"
    Sheet(title, onClose) {
        SheetTitle(title, "with ${f.name}")
        Field("Who paid") { Selector(listOf(false to "${f.name} paid me", true to "I paid ${f.name}"), mine) { mine = it } }
        Field("How much") { BigWell(typed, { typed = it }, "", "How much", field = rememberFirstField(always = false), before = sign(life.prefs.currency).trim(), decimals = hasCents(life.prefs.currency), onDone = ::go) }
        Well(what, { what = it.take(200) }, "What for? (optional)", onDone = ::go)
        Note("This is not spending. Your limit for the month stays as it is.", Modifier.padding(top = 14.dp))
        Foot { Actions { Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key("Save", kind = Kind.PALE, enabled = amount != null, onClick = ::go) } }
    }
}

@Composable
internal fun LifeScope.PaidSheet(id: String, onClose: () -> Unit) {
    val p = life.rows.payments.firstOrNull { it.id == id }
    if (p == null) { LaunchedEffect(Unit) { onClose() }; return }
    val x = life.between(p.friendId).firstOrNull { it.id == id } ?: return
    Sheet("Handed over", onClose) {
        SheetTitle(x.words, life.cash(abs(x.amount)))
        Note("${if (p.amount > 0) "You gave it to ${life.friendName(p.friendId)}" else "${life.friendName(p.friendId)} gave it to you"}, ${lowerDay(p.date)}. It is not spending.")
        Actions { Key("Delete", kind = Kind.HOT_TEXT) { hands.removePayment(x); state.open("friend:${p.friendId}") }; Spacer(Modifier.weight(1f)); Key("Close") { state.open("friend:${p.friendId}") } }
    }
}
