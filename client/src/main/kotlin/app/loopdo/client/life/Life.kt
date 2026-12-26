package app.loopdo.client.life

import app.loopdo.shared.life.DayPart
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.life.TrackerDay
import app.loopdo.shared.life.asleep
import app.loopdo.shared.life.averageLogged
import app.loopdo.shared.life.billMoves
import app.loopdo.shared.life.dayFits
import app.loopdo.shared.life.dayIsDone
import app.loopdo.shared.life.dayPartAt
import app.loopdo.shared.life.daysPerBook
import app.loopdo.shared.life.finishDay
import app.loopdo.shared.life.readingPace
import app.loopdo.shared.life.runningTotal
import app.loopdo.shared.life.usualTime
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// The life pages as plain data: every number and every word on them, so the phone, the laptop and the tests see the
// same. Judging (targets, averages, paces) is done by the shared rules.

/** Friends take these in order, then again from the start. */
val FRIEND_COLORS = listOf("blue", "pink", "yellow", "violet", "lime", "orange", "cyan", "magenta")
/** The names and colours of the four parts of a day. */
val PART_NAMES = listOf("Morning", "Midday", "Evening", "Night")
val PART_COLORS = listOf("yellow", "orange", "pink", "violet")
/** Money categories take these in order, then again from the start. */
val CATEGORY_COLORS = listOf("orange", "cyan", "violet", "yellow", "pink", "lime", "magenta", "blue")

private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
fun LocalDate.day(): String = format(DAY)
fun YearMonth.long(): String = month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
fun YearMonth.brief(): String = month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)

/** One month of a tracker. [values] run from the 1st to today; null = nothing written down. */
data class MonthGraph(
    val head: String, val sub: String, val values: List<Float?>, val tips: List<Pair<String, String>>, val max: Float, val days: Int,
    val before: List<Float?> = emptyList(), val target: Float? = null, val targetWords: String = "", val facts: List<Pair<String, String>> = emptyList(),
    /** "Gray behind is November." */
    val note: String? = null,
)

data class PartsGraph(val head: String, val sub: String, val values: List<List<Float>?>, val tips: List<Pair<String, String>>, val max: Float, val days: Int, val target: Float, val targetWords: String)
/** The nights of a month: falling asleep and waking up in minutes from midnight, before it negative. */
data class NightsGraph(val head: String, val sub: String, val values: List<Pair<Int, Int>?>, val tips: List<Pair<String, String>>, val usual: List<Int>, val days: Int, val near: Triple<String, Int, Int>?)

data class DrinkLine(val id: String, val time: String, val name: String, val amount: String)
data class PartLine(val part: Int, val kcal: Int, val words: String, val usual: Int?, val now: Boolean, val meals: List<Meal>)
/** How steadily a part is written down: each day's calories (null = not logged), and in how many of the days. */
data class PartHabit(val part: Int, val days: List<Int?>, val percent: Int)

data class DeskBook(val book: Book, val read: Reading, val at: Int, val finish: LocalDate?, val pace: Int, val before: Int)
/** A finished reading on the shelf. */
data class ShelfBook(val book: Book, val read: Reading, val on: LocalDate) {
    val days get() = (on.toEpochDay() - read.started.toEpochDay() + 1).toInt().coerceAtLeast(1)
    val when_: String get() = when {
        read.started == on -> on.day()
        read.started.year == on.year && read.started.month == on.month -> "${read.started.dayOfMonth} to ${on.day()}"
        else -> "${read.started.day()} to ${on.day()}"
    }
}

data class ReceiptDay(val date: LocalDate, val label: String, val total: Long, val spends: List<Spend>)
/** One thing between a friend and me: a bill or money handed over. [amount] more than 0 = they owe me that much more. */
data class Between(val id: String, val bill: Boolean, val date: LocalDate, val at: java.time.Instant, val words: String, val note: String, val amount: Long)
data class CategoryShare(val id: String, val name: String, val color: String, val amount: Long, val percent: Int)
data class MonthEnd(val month: YearMonth, val spent: Long, val limit: Long, val open: Boolean) { val over get() = spent - limit }

class Life(val rows: LifeRows, val today: LocalDate, val zone: ZoneId, val time: LocalTime) {
    val prefs get() = rows.prefs
    val month: YearMonth = YearMonth.from(today)
    private fun days(m: YearMonth): List<LocalDate> = (1..m.lengthOfMonth()).map(m::atDay).takeWhile { it <= today }
    private fun far(m: YearMonth) = "in ${m.long()}" + if (m == month) " so far" else ""
    private fun roof(high: Double, target: Long, share: Double) = maxOf(target * share, high * 1.06, 1.0).toFloat()
    fun target(t: Tracker, on: LocalDate = today) = rows.target(t, on)
    fun dayName(d: LocalDate) = when (d) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> if (d.year == today.year) d.day() else "${d.day()} ${d.year}" }
    fun timeOf(at: java.time.Instant): String = at.atZone(zone).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }

    // ---- water ----
    val drunk: Map<LocalDate, Long> by lazy { rows.drinks.groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.ml.toLong() } } }
    fun water(ml: Long, liters: Boolean = false) = water(ml, prefs.ounces, liters)
    fun drinks(d: LocalDate): List<DrinkLine> = rows.drinks.filter { it.date == d }.map { x -> DrinkLine(x.id, timeOf(x.at), prefs.cups.firstOrNull { it.ml == x.ml }?.name ?: "Water", water(x.ml.toLong())) }
    /** "6 more glasses to go"; null = the target is reached. */
    fun toGo(d: LocalDate): String? {
        val left = target(Tracker.WATER, d) - (drunk[d] ?: 0); val cup = prefs.cups.first()
        if (left <= 0) return null
        val n = Math.ceilDiv(left, cup.ml.toLong())
        return "$n more ${cup.name.lowercase()}" + if (n == 1L) "" else if (Regex("(s|x|z|ch|sh)$").containsMatchIn(cup.name.lowercase())) "es" else "s"
    }
    /** Today isn't over, so it doesn't pull a daily average down (owner, 2026-12-26); it counts only while it is all there is. */
    private fun usualDay(days: List<LocalDate>, v: List<Long?>): Long? = averageLogged(days.indices.filter { days[it] != today }.mapNotNull { v[it] }) ?: averageLogged(v.filterNotNull())
    fun waterMonth(m: YearMonth): MonthGraph {
        val t = target(Tracker.WATER, minOf(today, m.atEndOfMonth())); val d = days(m); val v = d.map { drunk[it] }; val seen = v.filterNotNull()
        return MonthGraph(
            water(seen.sum(), liters = true), far(m), v.map { it?.toFloat() }, d.mapIndexed { i, x -> v[i].let { if (it == null) "Not logged" to "${x.day()}, no harm done" else water(it) to x.day() } },
            roof(seen.maxOrNull()?.toDouble() ?: 0.0, t, 1.28), m.lengthOfMonth(), whole(m.minusMonths(1)) { drunk[it]?.toFloat() }, t.toFloat(), "Target ${water(t)}",
            listOf((usualDay(d, v)?.let { water((it / 10.0).roundToLong() * 10) } ?: "--") to "a day, when logged",
                "${d.indices.count { dayIsDone(Tracker.WATER, v[it]?.let(::TrackerDay), target(Tracker.WATER, d[it])) }}" to "days on target", "${seen.size} of ${d.size}" to "days logged"),
            grayNote(m) { it in drunk },
        )
    }
    private fun <T> whole(m: YearMonth, f: (LocalDate) -> T?): List<T?> = (1..m.lengthOfMonth()).map { f(m.atDay(it)) }.let { l -> if (l.all { it == null }) emptyList() else l }
    private fun grayNote(m: YearMonth, has: (LocalDate) -> Boolean) = m.minusMonths(1).let { p -> if ((1..p.lengthOfMonth()).any { has(p.atDay(it)) }) "Gray behind is ${p.long()}." else null }

    // ---- sleep ----
    val nights: Map<LocalDate, Night> by lazy { rows.nights.associateBy { it.morning } }
    private fun length(n: Night) = asleep(n.sleptMin, n.wokeMin)
    /** Falling asleep and waking up in minutes from the morning's midnight. */
    fun span(n: Night): Pair<Int, Int> { val bed = if (n.sleptMin > 720) n.sleptMin - 1440 else n.sleptMin; return bed to bed + length(n) }
    fun slept(d: LocalDate): Int? = nights[d]?.let(::length)
    /** What the dial opens with: that night, else the usual one, else 23:45 to 07:10. */
    fun dialFor(d: LocalDate): Pair<Int, Int> = nights[d]?.let { it.sleptMin to it.wokeMin } ?: usualNight() ?: (1425 to 430)
    private fun usualNight(): Pair<Int, Int>? {
        val n = rows.nights.filter { it.morning in today.minusDays(27)..today }
        return (usualTime(n.map { it.sleptMin }) ?: return null).let { round5(it) to round5(usualTime(n.map { x -> x.wokeMin }, WAKE_CUT)!!) }
    }
    private fun round5(m: Int) = Math.floorMod((m / 5.0).roundToInt() * 5, 1440)
    private fun nightTo(d: LocalDate) = "night to ${d.day()}"
    fun sleepMonth(m: YearMonth): MonthGraph {
        val t = target(Tracker.SLEEP, minOf(today, m.atEndOfMonth())); val d = days(m); val v = d.map(::slept); val seen = v.filterNotNull()
        return MonthGraph(
            averageLogged(seen.map { it.toLong() })?.let { hours(it.toInt()) } ?: "No nights yet", if (seen.isEmpty()) "" else "a night on average", v.map { it?.toFloat() },
            d.mapIndexed { i, x -> (v[i]?.let(::hours) ?: "Not logged") to nightTo(x) }, roof(seen.maxOrNull()?.toDouble() ?: 0.0, t, 1.333), m.lengthOfMonth(),
            target = t.toFloat(), targetWords = "You said ${hours(t.toInt())}",
            facts = if (seen.isEmpty()) emptyList() else listOf("${d.indices.count { v[it] != null && v[it]!! >= target(Tracker.SLEEP, d[it]) }} of ${seen.size}" to "nights as promised", hours(seen.max()) to "longest", hours(seen.min()) to "shortest"),
        )
    }
    fun sleepWhen(m: YearMonth): NightsGraph {
        val d = days(m); val n = d.map { nights[it] }; val seen = n.filterNotNull()
        val bed = usualTime(seen.map { it.sleptMin })?.let(::round5); val wake = usualTime(seen.map { it.wokeMin }, WAKE_CUT)?.let(::round5)
        val at = bed?.let { if (it > 720) it - 1440 else it }
        return NightsGraph(
            if (bed == null) "No nights yet" else "${clock(bed)} to ${clock(wake!!)}", if (bed == null) "" else "your usual night", n.map { it?.let(::span) },
            d.mapIndexed { i, x -> (n[i]?.let { "${clock(it.sleptMin)} to ${clock(it.wokeMin)}" } ?: "Not logged") to nightTo(x) }, listOfNotNull(at, at?.let { it + asleep(bed, wake!!) }), m.lengthOfMonth(),
            at?.let { a -> Triple(clock(a), seen.count { abs(span(it).first - a) <= 30 }, seen.size) },
        )
    }

    // ---- food ----
    private val eaten: Map<LocalDate, List<Meal>> by lazy { rows.meals.groupBy { it.date } }
    fun kcal(d: LocalDate): Int = eaten[d].orEmpty().sumOf { it.kcal }
    fun parts(d: LocalDate): List<Int?> = (0..3).map { p -> eaten[d].orEmpty().filter { it.part == p }.takeIf { it.isNotEmpty() }?.sumOf { it.kcal } }
    val partNow: Int get() = dayPartAt(time).ordinal
    /** What each part usually is, over the four weeks before [d]; only days on which it was written down. */
    fun usualParts(d: LocalDate): List<Int?> = (1L..28).map { parts(d.minusDays(it)) }.let { l -> (0..3).map { p -> averageLogged(l.mapNotNull { it[p]?.toLong() })?.toInt() } }
    fun partLines(d: LocalDate): List<PartLine> {
        val usual = usualParts(d); val now = d == today
        return DayPart.entries.map { p ->
            val meals = eaten[d].orEmpty().filter { it.part == p.ordinal }; val here = now && p.ordinal == partNow
            PartLine(p.ordinal, meals.sumOf { it.kcal }, meals.mapNotNull { it.what }.joinToString(", ").ifEmpty { if (here && meals.isEmpty()) "Now. What did you have?" else "%02d to %02d".format(p.from, p.to) }, usual[p.ordinal], here, meals)
        }
    }
    fun foodMonth(m: YearMonth): PartsGraph {
        val t = target(Tracker.FOOD, minOf(today, m.atEndOfMonth())); val d = days(m)
        val v = d.map { x -> if (eaten[x] == null) null else parts(x).map { (it ?: 0).toFloat() } }; val sums = v.map { it?.sum() }
        val mean = usualDay(d, sums.map { it?.toLong() })
        return PartsGraph(
            mean?.let { "${num(it)} kcal" } ?: "No food yet", if (mean == null) "" else "a day on average", v, d.mapIndexed { i, x -> (sums[i]?.let { "${num(it.toLong())} kcal" } ?: "Not logged") to x.day() },
            roof(sums.filterNotNull().maxOrNull()?.toDouble() ?: 0.0, t, 1.32), m.lengthOfMonth(), t.toFloat(), "Target ${num(t)}",
        )
    }
    fun foodHabits(m: YearMonth): List<PartHabit> {
        val d = days(m); val all = d.map(::parts); val closed = d.indices.filter { d[it] != today }
        return (0..3).map { p -> PartHabit(p, all.map { it[p] }, if (closed.isEmpty()) 0 else (closed.count { all[it][p] != null } * 100.0 / closed.size).roundToInt()) }
    }
    /** On how many of the days three or more parts were written down. */
    fun fullDays(m: YearMonth): Pair<Int, Int> = days(m).let { d -> d.count { x -> parts(x).count { it != null } >= 3 } to d.size }

    // ---- library ----
    private val byRead: Map<String, List<Pages>> by lazy { rows.pages.groupBy { it.readId } }
    private val books: Map<String, Book> by lazy { rows.books.associateBy { it.id } }
    val read: Map<LocalDate, Int> by lazy { rows.pages.filter { p -> rows.readings.any { it.id == p.readId && it.bookId in books } }.groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.pages } } }
    /** Pages a day over the last two weeks, over every book. */
    val pace: Double by lazy { readingPace(read, rows.readings.minOfOrNull { it.started } ?: today, today) }
    /** What is being read, the one in front first. */
    val desk: List<DeskBook> by lazy {
        rows.readings.filter { it.finished == null && it.bookId in books }.sortedByDescending { it.frontAt }.map { r ->
            val b = books.getValue(r.bookId); val at = byRead[r.id].orEmpty().sumOf { it.pages }.coerceIn(0, b.pages)
            DeskBook(b, r, at, finishDay(b.pages - at, pace, today), pace.roundToInt().coerceAtLeast(1), rows.readings.count { it.bookId == b.id && it.finished != null })
        }
    }
    val shelf: List<ShelfBook> by lazy { rows.readings.mapNotNull { r -> r.finished?.let { on -> books[r.bookId]?.let { ShelfBook(it, r, on) } } }.sortedWith(compareBy({ it.on }, { it.read.frontAt })) }
    val pile: List<Book> by lazy { val touched = rows.readings.map { it.bookId }.toSet(); rows.books.filter { it.id !in touched } }
    val years: List<Int> get() = (shelf.map { it.on.year } + today.year).distinct().sortedDescending()
    fun shelfOf(year: Int): List<ShelfBook> = shelf.filter { it.on.year == year }
    fun readTimes(bookId: String): Int = shelf.count { it.book.id == bookId }
    /** "A book every 9 days gets you there"; null = the goal is reached. */
    fun everyDays(goal: Int): Int? = daysPerBook(shelfOf(today.year).size, goal, today)
    fun pagesMonth(m: YearMonth): MonthGraph {
        val d = days(m); val v = d.map { read[it] ?: 0 }; val t = target(Tracker.READING, minOf(today, m.atEndOfMonth()))
        return MonthGraph(
            "${num(v.sum().toLong())} ${if (v.sum() == 1) "page" else "pages"}", far(m), v.map { it.toFloat() }, d.mapIndexed { i, x -> (if (v[i] == 0) "No reading" else if (v[i] == 1) "1 page" else "${v[i]} pages") to x.day() },
            roof(v.maxOrNull()?.toDouble() ?: 0.0, t, 1.5), m.lengthOfMonth(), whole(m.minusMonths(1)) { read[it]?.toFloat() }, note = grayNote(m) { it in read },
        )
    }

    // ---- money ----
    fun cash(a: Long) = cash(a, prefs.currency)
    val paid: Map<LocalDate, Long> by lazy { rows.spends.groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.amount } } }
    fun spent(m: YearMonth): Long = paid.filterKeys { YearMonth.from(it) == m }.values.sum()
    fun limit(m: YearMonth): Long = target(Tracker.MONEY, minOf(today, m.atEndOfMonth()))
    val left: Long get() = limit(month) - spent(month)
    val daysToGo: Int get() = month.lengthOfMonth() - today.dayOfMonth
    /** What a day may still cost, in whole rupees (dollars, euros) when it is at least one. */
    val fits: Long get() = dayFits(limit(month), spent(month), today).let { if (it >= 100) it / 100 * 100 else it }
    val categories: List<Category> get() = rows.categories.filter { !it.deleted }
    /** A category keeps its colour when others are added or taken away. */
    fun colorOf(categoryId: String): String = CATEGORY_COLORS[rows.categories.indexOfFirst { it.id == categoryId }.coerceAtLeast(0) % CATEGORY_COLORS.size]
    fun nameOf(categoryId: String): String = rows.categories.firstOrNull { it.id == categoryId }?.name ?: "Other"
    fun receipt(m: YearMonth): List<ReceiptDay> = rows.spends.filter { YearMonth.from(it.date) == m }.groupBy { it.date }.toSortedMap(reverseOrder())
        .map { (d, l) -> ReceiptDay(d, dayName(d), l.sumOf { it.amount }, l.sortedByDescending { it.at }) }
    fun shares(m: YearMonth): List<CategoryShare> {
        val by = rows.spends.filter { YearMonth.from(it.date) == m }.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amount } }; val all = by.values.sum().coerceAtLeast(1)
        return rows.categories.filter { !it.deleted || it.id in by }.map { c -> CategoryShare(c.id, c.name, colorOf(c.id), by[c.id] ?: 0, ((by[c.id] ?: 0) * 100.0 / all).roundToInt()) }.sortedByDescending { it.amount }
    }
    fun moneyMonth(m: YearMonth): MonthGraph {
        val lim = limit(m); val sums = runningTotal(paid, m, today); val d = days(m); val p = m.minusMonths(1); val before = if (spent(p) == 0L) emptyList() else runningTotal(paid, p, today)
        return MonthGraph(
            cash(sums.lastOrNull() ?: 0), "adding up, day by day", sums.map { it.toFloat() }, d.mapIndexed { i, x -> "${cash(sums[i])}${if (m == month) " so far" else ""}" to "${x.day()}, ${cash(paid[x] ?: 0)} that day" },
            maxOf(lim * 1.15f, (sums.lastOrNull() ?: 0) * 1.05f, (before.lastOrNull() ?: 0) * 1.02f, 1f), m.lengthOfMonth(), before.map { it.toFloat() }, lim.toFloat(), "Limit ${cash(lim)}", note = grayNote(m) { it in paid },
        )
    }
    /** The last six months against their limits, this one open; only months since the first spend. */
    fun monthEnds(): List<MonthEnd> {
        val first = rows.spends.minOfOrNull { YearMonth.from(it.date) } ?: month
        return (5L downTo 0).map(month::minusMonths).filter { it >= first }.map { MonthEnd(it, spent(it), limit(it), it == month) }
    }

    // ---- friends ----
    val friends: List<Friend> get() = rows.friends.filter { !it.deleted }
    fun friendColor(id: String): String = FRIEND_COLORS[rows.friends.indexOfFirst { it.id == id }.coerceAtLeast(0) % FRIEND_COLORS.size]
    fun friendName(id: String): String = rows.friends.firstOrNull { it.id == id }?.name ?: "A friend"
    private val sharesBy: Map<String, List<Share>> by lazy { rows.shares.groupBy { it.spendId } }
    /** What each friend had of this bill. */
    fun sharesOf(s: Spend): List<Share> = sharesBy[s.id].orEmpty()
    /** Everything between each friend and me, the newest first. */
    private val between: Map<String, List<Between>> by lazy {
        val bills = rows.spends.filter { it.bill != null }.flatMap { s ->
            val had = sharesOf(s).associate { it.friendId to it.amount }
            (had.keys + listOfNotNull(s.paidBy)).mapNotNull { f ->
                val moves = billMoves(s.paidBy, f, s.amount, had[f] ?: 0)
                if (moves == 0L) null else f to Between(s.id, true, s.date, s.at, s.what ?: nameOf(s.categoryId), "${s.paidBy?.let(::friendName) ?: "You"} paid ${cash(s.bill!!)}", moves)
            }
        }
        val paid = rows.payments.map { p -> p.friendId to Between(p.id, false, p.date, p.at, p.what ?: if (p.amount > 0) "You paid ${friendName(p.friendId)}" else "${friendName(p.friendId)} paid you", "Handed over, not spending", p.amount) }
        (bills + paid).groupBy({ it.first }, { it.second }).mapValues { (_, l) -> l.sortedWith(compareByDescending<Between> { it.date }.thenByDescending { it.at }) }
    }
    fun between(friend: String): List<Between> = between[friend].orEmpty()
    /** More than 0 = they owe me, less than 0 = I owe them. */
    fun balance(friend: String): Long = between(friend).sumOf { it.amount }
    /** The friends on the list, and whoever still owes or is owed; the biggest first. */
    val withFriends: List<Pair<Friend, Long>> by lazy { rows.friends.map { it to balance(it.id) }.filter { (f, b) -> !f.deleted || b != 0L }.sortedByDescending { abs(it.second) } }
    /** "You owe Aman ₹300", "Aman and Riya owe you ₹300 each", "Aman owes you ₹250. Kabir owes you ₹400". */
    fun owing(b: Bill, mine: Long): String {
        if (b.paidBy != null) return "You owe ${friendName(b.paidBy)} ${cash(mine)}"
        val same = b.shares.values.distinct().singleOrNull(); val names = b.shares.keys.map(::friendName)
        return if (same != null) "${andList(names)} ${if (names.size > 1) "owe" else "owes"} you ${cash(same)}${if (names.size > 1) " each" else ""}"
        else b.shares.entries.joinToString(". ") { (f, a) -> "${friendName(f)} owes you ${cash(a)}" }
    }
    val owedToMe: Long get() = withFriends.sumOf { it.second.coerceAtLeast(0) }
    val iOwe: Long get() = -withFriends.sumOf { it.second.coerceAtMost(0) }

    private companion object { const val WAKE_CUT = 180 }
}
