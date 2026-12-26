package app.loopdo.screens.life

import app.loopdo.shared.life.PAGES_IN_A_BOOK
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.loopdo.client.life.Book
import app.loopdo.client.life.DeskBook
import app.loopdo.client.life.ShelfBook
import app.loopdo.client.life.day
import app.loopdo.client.life.long
import app.loopdo.client.life.num
import app.loopdo.client.tasks.contains
import app.loopdo.look.rememberStored
import app.loopdo.look.Actions
import app.loopdo.look.BigWell
import app.loopdo.look.Board
import app.loopdo.look.Bound
import app.loopdo.look.CASE_SIDES
import app.loopdo.look.Case
import app.loopdo.look.Cloth
import app.loopdo.look.ClothKeys
import app.loopdo.look.Confirm
import app.loopdo.look.Cover
import app.loopdo.look.Field
import app.loopdo.look.Fold
import app.loopdo.look.Foot
import app.loopdo.look.Hue
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Line
import app.loopdo.look.LocalDesk
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Pile
import app.loopdo.look.RoundKey
import app.loopdo.look.Selector
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Shelf
import app.loopdo.look.SmallShelf
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.boards
import app.loopdo.look.groove
import app.loopdo.look.lcd
import app.loopdo.look.opens
import app.loopdo.look.pale
import app.loopdo.look.plate
import app.loopdo.look.type
import app.loopdo.screens.days
import app.loopdo.screens.words
import app.loopdo.shared.life.Tracker
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

internal fun Book.bound(id: String = this.id) = Bound(id, title, author, pages, Cloth.of(cloth), this.id)
private fun ShelfBook.bound() = book.bound(read.id)

internal fun LifeScope.libraryPage(): LifePage {
    val key = LifeKey("Book", "addbook", pale = true)
    return LifePage(
        "Library", "${life.desk.size} open, ${num(life.shelf.size.toLong())} on the shelves", Hue.PINK, listOf(key), shares = listOf(.4f, .92f),
        columns = listOf({ Desk(); NextUp(); PagesMonth(); Feeds(Tracker.READING) }, { Bookcase() }), phone = { Desk(); Bookcase(); NextUp(); PagesMonth(); Feeds(Tracker.READING) },
    )
}

@Composable
private fun LifeScope.Desk() {
    if (LocalDesk.current) Label("On the desk", first = true)
    val front = life.desk.firstOrNull() ?: return Note("Nothing on the desk. Start one from the pile, or add a book.")
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Cover(front.book.bound(), Modifier.opens("Open ${front.book.title}") { state.open("book:${front.book.id}") }, part = front.at / front.book.pages.toFloat())
        Column(Modifier.weight(1f)) {
            Txt("${front.at}", style = type.date.copy(fontSize = 30.sp, lineHeight = 36.sp), color = Look.lit)
            Txt("of ${front.book.pages} pages", style = type.meta)
            Txt(buildAnnotatedString {
                val f = front.finish
                if (f == null) append("Write down what you read, and the day you finish shows here.")
                else { append("At your ${front.pace} ${if (front.pace == 1) "page" else "pages"} a day you finish around "); withStyle(SpanStyle(Look.ink, fontWeight = FontWeight.SemiBold)) { append(f.day()) }; append(".") }
            }, Modifier.padding(top = 9.dp), type.meta.copy(lineHeight = 20.sp))
            Key("Pages", Modifier.padding(top = 13.dp), Kind.PALE, icon = Icons.plus) { state.open("pages:${front.read.id}") }
        }
    }
    life.desk.drop(1).forEach { b ->
        Row(Modifier.fillMaxWidth().padding(top = 20.dp).groove().padding(top = 16.dp), Arrangement.spacedBy(15.dp), Alignment.CenterVertically) {
            Cover(b.book.bound(), Modifier.opens("Open ${b.book.title}") { state.open("book:${b.book.id}") }, small = true, part = b.at / b.book.pages.toFloat())
            Column(Modifier.weight(1f).opens("Put it in front") { hands.bringToFront(b) }) { Txt(b.book.title, style = type.body.copy(fontWeight = FontWeight.SemiBold), maxLines = 2); Txt("Page ${b.at} of ${b.book.pages}", style = type.meta) }
            RoundKey(Icons.plus, "Pages for ${b.book.title}") { state.open("pages:${b.read.id}") }
        }
    }
}

@Composable
private fun LifeScope.NextUp() {
    Label("Next up", "${life.pile.size}")
    if (life.pile.isEmpty()) Note("The pile is empty.") else Pile(life.pile.map { it.bound() }) { state.open("book:${it.book}") }
}

@Composable
private fun LifeScope.PagesMonth() {
    val g = remember(life) { life.pagesMonth(life.month) }
    Label("Pages a day", life.month.long()); MonthLight(g, Hue.PINK)
}

private enum class Order(val words: String) { YEAR("Year"), AUTHOR("Author"), COLOUR("Colour") }

/** The shelf of a year up close, or every book there is. */
@Composable
private fun LifeScope.Bookcase() {
    var year by rememberSaveable { mutableIntStateOf(today.year) }; var all by rememberSaveable { mutableStateOf(false) }
    var order by rememberSaveable { mutableStateOf(Order.YEAR) }; var query by rememberSaveable { mutableStateOf("") }; var over by remember { mutableStateOf<ShelfBook?>(null) }
    val view = remember { BringIntoViewRequester() }; val arrived = state.arrived
    // The finished book is seen going to its place.
    LaunchedEffect(arrived) { if (arrived != null) { all = false; year = life.shelf.firstOrNull { it.read.id == arrived }?.on?.year ?: today.year; delay(60); runCatching { view.bringIntoView() }; delay(2500); state.arrived = null } }
    val years = life.years; val here = if (all) life.shelf else life.shelfOf(year)
    fun open(b: Bound) = state.open("book:${b.book}")
    Label(if (all) "Every book" else "Shelf of $year", "${num(here.size.toLong())} ${if (here.size == 1) "book" else "books"}, ${num(here.sumOf { it.book.pages.toLong() })} pages", first = LocalDesk.current)
    Selector(listOf(false to "$year", true to "Every book"), all, Modifier.widthIn(max = if (LocalDesk.current) 340.dp else 640.dp).padding(bottom = 13.dp)) { all = it }
    if (all) Loupe(over)
    BoxWithConstraints(Modifier.fillMaxWidth().bringIntoViewRequester(view)) {
        val room = maxWidth.value - CASE_SIDES; val wide = room > 560
        if (!all) Case {
            // The laptop also shows the year before, and zooms each until it fills its board.
            listOfNotNull(year, years.getOrNull(years.indexOf(year) + 1)?.takeIf { wide && year in years }).forEach { y ->
                val b = life.shelfOf(y).map { it.bound() }; val k = if (wide) ((room - 12) / b.sumOf { it.thick + 1 }.coerceAtLeast(1)).coerceIn(1f, 1.45f) else 1f
                boards(b, room / k, plate = "$y" to if (b.isEmpty()) "your first finished book stands here" else "${b.size} ${if (b.size == 1) "book" else "books"}").forEach { Shelf(it, k, arrived, ::open) }
            }
        } else {
            val list = remember(life, query) { life.shelf.filter { s -> query.isBlank() || "${s.book.title} ${s.book.author.orEmpty()}".contains(query.trim(), ignoreCase = true) } }
            val s = if (wide) .78f else .44f
            fun last(b: Bound) = b.author.orEmpty().trim().substringAfterLast(' ')
            val rows: List<Triple<Board, Float, Int?>> = remember(list, order, room) {
                when {
                    list.isEmpty() -> listOf(Triple(Board(emptyList(), "" to if (query.isBlank()) "Your first finished book stands here" else "Nothing here matches"), s, null))
                    order == Order.YEAR -> list.groupBy { it.on.year }.toSortedMap(reverseOrder()).flatMap { (y, l) ->
                        val b = l.map { it.bound() }; val fit = minOf(s, maxOf(s * .6f, (room - 2) / b.sumOf { it.thick + 1 } - .02f))
                        boards(b, room, fit, "$y" to "${b.size} ${if (b.size == 1) "book" else "books"}").map { Triple(it, fit, y.takeIf { _ -> it.plate != null }) }
                    }
                    order == Order.COLOUR -> boards(list.map { it.bound() }.sortedWith(compareBy<Bound> { Cloth.RAINBOW.indexOf(it.cloth) }.thenByDescending { it.tall }), room, s).map { Triple(it, s, null) }
                    else -> boards(list.map { it.bound() }.sortedWith(compareBy<Bound, String>(String.CASE_INSENSITIVE_ORDER) { last(it) }.thenBy { it.title }), room, s).map { b ->
                        val a = last(b.books.first()); val z = last(b.books.last()); Triple(Board(b.books, "" to if (a == z) a else "$a to $z"), s, null)
                    }
                }
            }
            Case { rows.forEach { (b, k, y) -> SmallShelf(b, k, over?.read?.id, y?.let { { year = it; all = false } }, { o -> over = o?.let { x -> life.shelf.firstOrNull { it.read.id == x.id } } }, ::open) } }
        }
    }
    if (all) {
        FlowRow(Modifier.fillMaxWidth().padding(top = 15.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) { Txt("Sort by", style = type.meta); Order.entries.forEach { o -> Key(o.words, on = o == order) { order = o } } }
        Well(query, { query = it }, "Find a book or an author", Modifier.padding(top = 12.dp), keyboard = KeyboardOptions(imeAction = ImeAction.Done))
    } else Actions {
        years.filter { it < year }.maxOrNull()?.let { y -> Key("$y", kind = Kind.TEXT, icon = Icons.back) { year = y } }
        Spacer(Modifier.weight(1f)); (years + today.year).filter { it > year }.minOrNull()?.let { y -> Key("$y", kind = Kind.TEXT, after = Icons.fwd) { year = y } }
    }
}

/** Says which book the finger is on. */
@Composable
private fun Loupe(b: ShelfBook?) = Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).lcd(Hue.PINK, 14.dp).padding(13.dp, 9.dp, 13.dp, 10.dp)) {
    Txt(b?.book?.title ?: "Slide over the spines", style = type.body.copy(fontWeight = FontWeight.SemiBold), color = Hue.PINK.from.pale(.75f), maxLines = 1)
    Txt(b?.let { listOfNotNull(it.book.author, "${it.on.day()} ${it.on.year}").joinToString(", ") } ?: "and the name shows here", style = type.meta, maxLines = 1)
}

// ---- sheets ----

/** Pages read, or the page one is on. Shared with the add sheet on Today. */
@Composable
fun LifeScope.PagesForm(b: DeskBook, onClose: () -> Unit) {
    var at by rememberSaveable { mutableStateOf(false) }; var typed by rememberSaveable { mutableStateOf("") }; var on by rememberSaveable { mutableStateOf(day.toString()) }
    val n = typed.toIntOrNull() ?: 0; val to = (if (at) n.takeIf { typed.isNotEmpty() } ?: b.at else b.at + n).coerceAtMost(b.book.pages); val more = to - b.at
    fun done() { onClose(); if (to >= b.book.pages) state.arrived = b.read.id }
    fun go() { if (more > 0) hands.read(b, more, LocalDate.parse(on), ::done) }
    Selector(listOf(false to "Pages I read", true to "Page I'm on"), at) { at = it; typed = "" }
    BigWell(typed, { typed = it }, if (at) "of ${b.book.pages}" else "pages", if (at) "Page I'm on" else "Pages I read", Modifier.padding(top = 16.dp), rememberFirstField(), onDone = ::go)
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
        (if (at) listOf(1, 10) else listOf(1, 5, 10, 20)).forEach { x -> Key("+$x", Modifier.weight(1f)) { typed = "${((typed.toIntOrNull() ?: if (at) b.at else 0) + x).coerceAtMost(if (at) b.book.pages else b.book.pages - b.at)}" } }
    }
    Txt(buildAnnotatedString {
        val bold = SpanStyle(Look.ink, fontWeight = FontWeight.SemiBold)
        append("You are on page "); withStyle(bold) { append("${b.at}") }
        if (more > 0) { append(", this takes you to "); withStyle(bold) { append("$to") } } else if (more < 0) append(". That page is behind you")
        append(".")
    }, style = type.meta)
    val days = life.rows.pages.filter { it.readId == b.read.id }.sortedByDescending { it.at }
    var show by rememberSaveable { mutableStateOf(false) }
    WhenLine(LocalDate.parse(on), first = true) { on = it.toString() }
    if (days.isNotEmpty()) Fold("Written down so far", show, { show = !show }) {
        days.take(12).forEachIndexed { i, p -> Line("${life.dayName(p.date)}, ${p.pages} ${if (p.pages == 1) "page" else "pages"}", first = i == 0) { Key("Take it out", kind = Kind.TEXT) { hands.removePages(p) } } }
    }
    Foot {
        Actions {
            if (to < b.book.pages) Key("Finished it", kind = Kind.TEXT) { hands.finish(b) { onClose(); state.arrived = b.read.id } }
            Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key(if (to >= b.book.pages) "Finish the book" else "Save", kind = Kind.PALE, enabled = more > 0, onClick = ::go)
        }
    }
}

@Composable
internal fun LifeScope.PagesSheet(readId: String, onClose: () -> Unit) {
    val b = life.desk.firstOrNull { it.read.id == readId }
    if (b == null) { LaunchedEffect(Unit) { onClose() }; return }
    Sheet("Pages", onClose) { SheetTitle(b.book.title); PagesForm(b, onClose) }
}

@Composable
internal fun LifeScope.BookSheet(id: String, onClose: () -> Unit) {
    val book = life.rows.books.firstOrNull { it.id == id }
    if (book == null) { LaunchedEffect(Unit) { onClose() }; return }
    val open = life.desk.firstOrNull { it.book.id == id }; val reads = life.shelf.filter { it.book.id == id }; var sure by rememberSaveable { mutableStateOf(false) }
    val times = when (reads.size) { 0 -> null; 1 -> "Read once"; else -> "Read ${reads.size} times" }
    Sheet(book.title, onClose) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
            Cover(book.bound(), part = open?.let { it.at / book.pages.toFloat() })
            Column(Modifier.weight(1f)) {
                Txt(book.title, Modifier.semantics { heading() }, type.h2, maxLines = 4)
                book.author?.let { Txt(it, Modifier.padding(top = 4.dp), type.meta) }; Txt("${book.pages} pages", style = type.meta)
                Spacer(Modifier.height(11.dp))
                val last = reads.lastOrNull()
                when {
                    open != null -> { Txt("Started ${life.dayName(open.read.started).let { if (it == "Today" || it == "Yesterday") it.lowercase() else it }}", style = type.meta); Txt("Page ${open.at}", style = type.meta, color = Look.ink); times?.let { Txt("$it before", style = type.meta) } }
                    last != null -> {
                        Txt("${last.when_}${if (last.on.year == today.year) "" else " ${last.on.year}"}", style = type.meta.copy(fontWeight = FontWeight.SemiBold), color = Look.ink)
                        Txt("${last.days} ${if (last.days == 1) "day" else "days"}, ${(book.pages / last.days.toFloat()).roundToInt()} pages a day", style = type.meta); Txt(times!!, style = type.meta)
                    }
                    else -> Txt("Waiting in the pile", style = type.meta)
                }
                Key("Edit", Modifier.padding(top = 6.dp), Kind.TEXT, icon = Icons.journal) { state.open("editbook:$id") }
            }
        }
        Foot {
            Actions {
                Key("Remove", kind = Kind.HOT_TEXT) { sure = true }
                Spacer(Modifier.weight(1f))
                when {
                    open != null -> Key("Finished it", kind = Kind.PALE) { hands.finish(open) { onClose(); state.arrived = open.read.id } }
                    else -> Key(if (reads.isNotEmpty()) "Read again" else "Start reading", kind = Kind.PALE) { hands.startBook(book); onClose() }
                }
            }
        }
        if (sure) Confirm("Remove ${book.title}?", "It leaves the shelf, and the pages you read in it no longer count. You can undo it right after.", "Remove", { hands.removeBook(book); sure = false; onClose() }) { sure = false }
    }
}

/** A new book, or [id]'s name, author, pages and cloth. */
@Composable
internal fun LifeScope.BookEditor(id: String?, onClose: () -> Unit) {
    val old = id?.let { i -> life.rows.books.firstOrNull { it.id == i } }
    var title by rememberStored(old?.title.orEmpty()); var author by rememberStored(old?.author.orEmpty()); var pages by rememberStored(old?.pages?.toString().orEmpty())
    // A new one gets a cloth that the last few books don't have.
    var cloth by rememberStored(old?.cloth ?: Cloth.entries.map { it.key }.let { l -> l.firstOrNull { c -> life.rows.books.takeLast(l.size - 1).none { it.cloth == c } } ?: "teal" }); var now by rememberSaveable { mutableStateOf(true) }
    val n = pages.toIntOrNull()?.takeIf { it in PAGES_IN_A_BOOK }; val ok = title.isNotBlank() && n != null
    fun go() { if (ok) { if (old == null) hands.addBook(title, author, n!!, cloth, now, onClose) else hands.editBook(old, title, author, n!!, cloth, onClose) } }
    Sheet(if (old == null) "Add a book" else "Edit the book", onClose) {
        SheetTitle(if (old == null) "Add a book" else "Edit the book")
        Field("Name") { Well(title, { title = it.take(200) }, "Name of the book", field = rememberFirstField()) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Field("Pages", modifier = Modifier.weight(1f)) { Well(pages, { t -> pages = t.filter(Char::isDigit).take(5) }, "320", label = "Pages", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next), onDone = ::go) }
            Field("Author", modifier = Modifier.weight(1f)) { Well(author, { author = it.take(200) }, "Optional", label = "Author", onDone = ::go) }
        }
        Field("Cloth") { ClothKeys(Cloth.of(cloth)) { cloth = it.key } }
        if (old == null) Selector(listOf(true to "Start now", false to "On the pile"), now) { now = it }
        Foot { Actions { Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key(if (old == null) "Add" else "Save", kind = Kind.PALE, enabled = ok, onClick = ::go) } }
    }
}

/** The pages that make a reading day. */
@Composable
internal fun LifeScope.PagesTargetSheet(onClose: () -> Unit) = Sheet("Pages for a day", onClose) {
    SheetTitle("Pages for a day")
    TargetStepper(life.target(Tracker.READING), "pages", 5, 5L..500L) { hands.target(Tracker.READING, it) }
    Note("A day with this many pages counts as a reading day for your goals.", Modifier.padding(top = 16.dp))
    Done(onClose)
}
