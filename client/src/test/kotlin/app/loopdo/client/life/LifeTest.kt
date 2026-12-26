package app.loopdo.client.life

import app.loopdo.shared.life.Target
import app.loopdo.shared.life.Tracker
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What the life pages say, worked out from sample rows (Tue 22 Dec 2026, 20:40). */
class LifeTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val dec = YearMonth.of(2026, 12)
    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(ZoneId.of("Asia/Kolkata")).toInstant()
    private fun life(rows: LifeRows) = Life(rows, today, ZoneId.of("Asia/Kolkata"), LocalTime.of(20, 40))
    private fun drink(d: LocalDate, ml: Int, h: Int = 8) = Drink("$d$h$ml", d, at(d, h, 10), ml)

    @Test fun waterLeavesBlankDaysOutOfTheAverage() {
        val l = life(LifeRows(drinks = listOf(drink(today, 250), drink(today, 350, 13), drink(today.minusDays(2), 2_600))))
        val g = l.waterMonth(dec)
        assertEquals("3.2 L" to "in December so far", g.head to g.sub)
        assertEquals(22, g.values.size); assertNull(g.values[20])
        assertEquals("Not logged" to "21 Dec, no harm done", g.tips[20])
        assertEquals(listOf("2.6 L" to "a day, when logged", "1" to "days on target", "2 of 22" to "days logged"), g.facts)
        assertNull(g.note) // nothing in November
        assertEquals("250 ml", life(LifeRows(drinks = listOf(drink(today, 250)))).waterMonth(dec).facts[0].first) // today alone still says something
        assertEquals("8 more glasses", l.toGo(today))
        assertNull(l.toGo(today.minusDays(2)))
        assertEquals(listOf("Glass" to "250 ml", "Mug" to "350 ml"), l.drinks(today).map { it.name to it.amount })
        assertEquals("08:10", l.drinks(today)[0].time)
    }

    @Test fun aNewWaterTargetLeavesOldDaysAsTheyWere() {
        val l = life(LifeRows(targets = mapOf(Tracker.WATER to listOf(Target(LocalDate.of(2026, 1, 1), 2_000), Target(today, 3_000))), drinks = listOf(drink(today, 2_100), drink(today.minusDays(1), 2_100))))
        assertEquals("1", l.waterMonth(dec).facts[1].first)
        assertEquals("Target 3 L", l.waterMonth(dec).targetWords)
    }

    @Test fun nightsAroundMidnight() {
        val l = life(LifeRows(nights = listOf(Night("a", today, 1_425, 430), Night("b", today.minusDays(1), 15, 440), Night("c", today.minusDays(3), 80, 540))))
        assertEquals(-15 to 430, l.span(l.nights.getValue(today)))
        assertEquals(445, l.slept(today))
        val w = l.sleepWhen(dec)
        assertEquals("00:25 to 07:50" to "your usual night", w.head to w.sub)
        assertEquals(Triple("00:25", 1, 3), w.near)
        val m = l.sleepMonth(dec)
        assertEquals("7h 23m", m.head)
        assertEquals(listOf("1 of 3" to "nights as promised", "7h 40m" to "longest", "7h 05m" to "shortest"), m.facts)
        assertEquals(1_425 to 430, l.dialFor(today))
        assertEquals(25 to 470, l.dialFor(today.minusDays(2))) // nothing written down: the usual night
        assertEquals("No nights yet", life(LifeRows()).sleepWhen(dec).head)
    }

    @Test fun foodByPartOfTheDay() {
        fun meal(d: LocalDate, part: Int, kcal: Int, what: String? = null) = Meal("$d$part$kcal", d, part, at(d, 9), kcal, what)
        val l = life(LifeRows(meals = listOf(meal(today, 0, 420, "Poha"), meal(today, 1, 640), meal(today.minusDays(1), 0, 400), meal(today.minusDays(1), 1, 600), meal(today.minusDays(1), 3, 900), meal(today.minusDays(2), 0, 300))))
        assertEquals(1_060, l.kcal(today)); assertEquals(2, l.partNow)
        val p = l.partLines(today)
        assertEquals(listOf("Poha", "11 to 16", "Now. What did you have?", "21 to 04"), p.map { it.words })
        assertEquals(listOf(350, 600, null, 900), p.map { it.usual })
        assertEquals("1,100 kcal", l.foodMonth(dec).head) // today isn't over yet
        assertEquals(listOf(10, 5, 0, 5), l.foodHabits(dec).map { it.percent })
        assertEquals(1 to 22, l.fullDays(dec))
    }

    @Test fun theDeskTheShelfAndThePile() {
        fun book(id: String, pages: Int) = Book(id, id, null, pages, "teal", 0)
        val l = life(LifeRows(
            books = listOf(book("now", 300), book("done", 100), book("next", 50)),
            readings = listOf(Reading("r1", "now", today.minusDays(9), null, Instant.EPOCH), Reading("r2", "done", LocalDate.of(2025, 11, 28), LocalDate.of(2025, 12, 4), Instant.EPOCH), Reading("r3", "done", today.minusDays(5), today.minusDays(1), Instant.EPOCH)),
            pages = listOf(Pages("p", "r1", today.minusDays(1), Instant.EPOCH, 100), Pages("q", "r3", today.minusDays(2), Instant.EPOCH, 40)),
        ))
        val d = l.desk.single()
        assertEquals(100, d.at); assertEquals(10, d.pace) // 140 pages in the last 14 days
        assertEquals(today.plusDays(20), d.finish)
        assertEquals(listOf("next"), l.pile.map { it.id })
        assertEquals(listOf(2026, 2025), l.years)
        assertEquals("28 Nov to 4 Dec", l.shelfOf(2025).single().when_)
        assertEquals("17 to 21 Dec", l.shelfOf(2026).single().when_)
        assertEquals(2, l.readTimes("done")) // read again: on both shelves
        assertEquals("140 pages", l.pagesMonth(dec).head)
    }

    @Test fun whoOwesWhomIsAddedUp() {
        val friends = listOf("Aman", "Riya", "Kabir", "Sara").mapIndexed { i, n -> Friend(n, n, i, n == "Sara") }
        fun bill(n: Int, total: Long, by: String?, mine: Long, vararg sh: Pair<String, Long>) = Spend("b$n", today.minusDays(n.toLong()), at(today.minusDays(n.toLong()), 9), "f", "Bill $n", mine * 100, total * 100, by) to sh.map { (f, a) -> Share("b$n", f, a * 100) }
        val bills = listOf(bill(1, 1000, "Aman", 334, "Aman" to 333, "Riya" to 333), bill(2, 600, null, 200, "Aman" to 200, "Riya" to 200), bill(3, 100, "Kabir", 100))
        val l = life(LifeRows(categories = listOf(Category("f", "Food", 0, false)), spends = bills.map { it.first } + Spend("p", today, at(today, 9), "f", null, 50_00), friends = friends, shares = bills.flatMap { it.second },
            payments = listOf(Payment("p1", "Kabir", today, at(today, 10), 250_00, null), Payment("p2", "Riya", today, at(today, 11), -200_00, "Back"))))
        assertEquals(mapOf("Aman" to -134_00L, "Riya" to 0L, "Kabir" to 150_00L), l.withFriends.associate { it.first.name to it.second }) // Sara is off the list and even
        assertEquals(listOf("Kabir", "Aman", "Riya"), l.withFriends.map { it.first.name }); assertEquals(150_00L to 134_00L, l.owedToMe to l.iOwe)
        assertEquals(listOf("You paid Kabir", "Bill 3"), l.between("Kabir").map { it.words }); assertEquals("Kabir paid ₹100", l.between("Kabir")[1].note); assertEquals("You paid ₹600", l.between("Aman")[1].note)
        // Only my own share is spending, and handing money over never is.
        assertEquals((334 + 200 + 100 + 50) * 100L, l.spent(dec))
        assertEquals("Aman and Riya owe you ₹200 each", l.owing(Bill(600_00, null, mapOf("Aman" to 200_00, "Riya" to 200_00)), 200_00)); assertEquals("You owe Aman ₹334", l.owing(Bill(1000_00, "Aman", emptyMap()), 334_00))
        assertEquals("Aman owes you ₹10. Riya owes you ₹20", l.owing(Bill(60_00, null, mapOf("Aman" to 10_00, "Riya" to 20_00)), 30_00))
    }

    @Test fun moneyAgainstTheMonthsLimit() {
        val cats = listOf(Category("f", "Food", 0, false), Category("t", "Travel", 1, true), Category("s", "Study", 2, false))
        fun spend(d: LocalDate, c: String, a: Long) = Spend("$d$c$a", d, at(d, 9), c, null, a * 100)
        val l = life(LifeRows(targets = mapOf(Tracker.MONEY to listOf(Target(LocalDate.of(2026, 10, 1), 10_000_00))), categories = cats,
            spends = listOf(spend(today, "f", 180), spend(today, "t", 60), spend(today.minusDays(1), "f", 760), spend(LocalDate.of(2026, 11, 3), "f", 12_000))))
        assertEquals("₹9,000", l.cash(l.left)); assertEquals(9, l.daysToGo); assertEquals("₹900", l.cash(l.fits))
        assertEquals(listOf("Today", "Yesterday"), l.receipt(dec).map { it.label }); assertEquals("₹240", l.cash(l.receipt(dec)[0].total))
        // A deleted category stays for what was spent on it, and nobody's colour moves.
        assertEquals(listOf("Food" to 94, "Travel" to 6, "Study" to 0), l.shares(dec).map { it.name to it.percent })
        assertEquals(listOf("orange", "cyan", "violet"), l.shares(dec).map { it.color })
        assertEquals("₹1,000", l.moneyMonth(dec).head); assertEquals("₹760 so far" to "21 Dec, ₹760 that day", l.moneyMonth(dec).tips[20])
        assertEquals(listOf(2_000_00L, -9_000_00L), l.monthEnds().map { it.over })
        assertEquals("Gray behind is November.", l.moneyMonth(dec).note)
    }
}
