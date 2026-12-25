package app.loopdo.client.stats

import app.loopdo.client.life.Book
import app.loopdo.client.life.Category
import app.loopdo.client.life.Drink
import app.loopdo.client.life.Life
import app.loopdo.client.life.LifeRows
import app.loopdo.client.life.Meal
import app.loopdo.client.life.Night
import app.loopdo.client.life.Pages
import app.loopdo.client.life.Reading
import app.loopdo.client.life.Spend
import app.loopdo.shared.habit.Habit
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.HabitLog
import app.loopdo.shared.habit.HabitSchedule
import app.loopdo.shared.habit.Recurrence
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.stats.StatHabit
import app.loopdo.shared.stats.WeekInput
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class WorthTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 22)
    private val dec = YearMonth.of(2026, 12)
    private fun at(d: LocalDate) = d.atTime(12, 0).atZone(zone).toInstant()
    private fun back(n: Int) = today.minusDays(n.toLong())
    /** Gym on every even day back. */
    private fun input(n: Int = 20, title: String = "Gym") = Habit("g", HabitKind.YES_NO, 1, listOf(HabitSchedule(back(200), Recurrence.DAILY, emptySet()))).let { h ->
        WeekInput(listOf(StatHabit(h, title, 0)), mapOf("g" to (1..n).filter { it % 2 == 0 }.map { HabitLog(back(it), 1) }), emptyList(), emptySet())
    }
    private fun worth(rows: LifeRows, input: WeekInput = input(), month: YearMonth = dec) = worthKnowing(Life(rows, today, zone, LocalTime.of(20, 40)), input, month).map { "${it.label}: ${it.value}" }
    private fun water(n: Int) = (1..n).map { Drink("$it", back(it), at(back(it)), if (it % 2 == 0) 2_600 else 2_100) }

    @Test fun `water on the days of a habit against the other days`() {
        assertEquals(listOf("Water on gym days: 2.6 L, 500 ml more"), worth(LifeRows(drinks = water(20))))
        assertEquals(listOf("Water on JLPT days: 2.6 L, 500 ml more"), worth(LifeRows(drinks = water(20)), input(title = "JLPT")))
    }

    @Test fun `too few days, or only today, say nothing`() {
        assertEquals(emptyList(), worth(LifeRows(drinks = water(8)))) // four gym days
        assertEquals(emptyList(), worth(LifeRows()))
        assertEquals(emptyList(), worth(LifeRows(drinks = water(20)), month = YearMonth.of(2026, 7)))
    }

    @Test fun `sleep before a reading day`() {
        val nights = (1..20).map { Night("$it", back(it), 0, if (it % 2 == 0) 450 else 480) }
        val pages = (1..20).filter { it % 2 == 0 }.map { Pages("$it", "r", back(it), at(back(it)), 20 + it) }
        val rows = LifeRows(nights = nights, books = listOf(Book("b", "Dune", null, 612, "navy", 0)), readings = listOf(Reading("r", "b", back(30), null, at(today))), pages = pages)
        assertEquals(listOf("Sleep before a 20 page day: 30 min less", "Best reading day: Wednesday 2, 40 pages"), worth(rows))
    }

    @Test fun `the month's own lines, and nothing about what isn't tracked`() {
        val rows = LifeRows(
            meals = listOf(Meal("a", today, 0, at(today), 300, null), Meal("b", today, 1, at(today), 700, null), Meal("c", back(40), 3, at(back(40)), 9_000, null)),
            categories = listOf(Category("f", "Food", 0, false), Category("t", "Travel", 1, false)),
            spends = listOf(Spend("1", today, at(today), "f", null, 300_00), Spend("2", today, at(today), "t", null, 100_00)),
        )
        assertEquals(listOf("Biggest part of the day: Midday, 70%", "Most spent on: Food, 75%"), worth(rows))
        assertEquals(listOf("Most spent on: Food, 75%"), worth(rows.copy(prefs = rows.prefs.copy(off = setOf(Tracker.FOOD)))))
    }
}
