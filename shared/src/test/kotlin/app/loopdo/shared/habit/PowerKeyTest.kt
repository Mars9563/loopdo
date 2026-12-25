package app.loopdo.shared.habit

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PowerKeyTest {
    private val today = LocalDate.parse("2026-12-25")
    private val daily = HabitSchedule(LocalDate.parse("2026-12-01"), Recurrence.DAILY)

    @Test fun offRestsFromTomorrowAndTodayStillCounts() {
        val off = listOf(daily) + pauseVersions(daily, nextVersionValidFrom(today), PAUSE_WITHOUT_END)
        assertTrue(isSwitchedOff(off, today)); assertTrue(isDue(off, today)); assertFalse(isDue(off, today.plusYears(50)))
        assertFalse(isSwitchedOff(listOf(daily), today)); assertFalse(isSwitchedOff(emptyList(), today))
        val h = Habit("h", HabitKind.YES_NO, 1, off)
        assertEquals(DayOutcome.MISS, habitOutcomes(h, emptyList(), today.plusDays(3)).toMap()[today])
        assertEquals(DayOutcome.NEUTRAL, habitOutcomes(h, emptyList(), today.plusDays(3)).toMap()[today.plusDays(2)])
    }

    @Test fun onAgainOnTheLastDayOfAPause() {
        val v = listOf(daily) + pauseVersions(daily, today, today.plusDays(2))
        assertTrue(isSwitchedOff(v, today)); assertFalse(isSwitchedOff(v, today.plusDays(2))) // due again tomorrow
    }

    @Test fun coloursAreSpreadAndKept() {
        assertEquals(mapOf("a" to "cyan", "b" to "yellow", "c" to "magenta"), habitColors(listOf("a" to null, "b" to "yellow", "c" to null)))
        val ten = habitColors((1..10).map { "$it" to null }); assertEquals(9, ten.values.toSet().size); assertEquals("cyan", ten["10"])
    }
}
