package app.loopdo.shared.task

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** M12 #1: a copy of a "skip if missed" series whose day ended untouched is SKIPPED (never LATE); completion always wins. */
class TaskSkipTest {
    private val today = LocalDate.of(2026, 12, 12)
    private val yesterday = today.minusDays(1)

    @Test
    fun anUntouchedPastDayOfASkipSeriesIsSkippedNotLate() {
        assertEquals(TaskState.SKIPPED, taskState(yesterday, null, today, skipIfMissed = true))
        assertNull(lateSince(yesterday, null, today, skipIfMissed = true))
    }

    @Test
    fun withoutTheSwitchItIsLateAsBefore() {
        assertEquals(TaskState.LATE, taskState(yesterday, null, today))
        assertEquals(yesterday, lateSince(yesterday, null, today))
    }

    @Test
    fun aStoredSkipOutlivesTheSwitchAndTheSeries() {
        // Switch turned off later, or the series deleted (the copy lost its template): the stamp still says skipped.
        assertEquals(TaskState.SKIPPED, taskState(yesterday, null, today, skippedOn = yesterday, skipIfMissed = false))
        assertNull(lateSince(yesterday, null, today, skippedOn = yesterday))
    }

    @Test
    fun completionWinsOverASkip() {
        assertEquals(TaskState.DONE_ON_TIME, taskState(yesterday, yesterday, today, skippedOn = yesterday, skipIfMissed = true))
        assertEquals(TaskState.DONE_LATE, taskState(yesterday, today, today, skippedOn = yesterday, skipIfMissed = true))
    }

    @Test
    fun todayAndLaterAreNeverSkippedByTheSwitchAlone() {
        assertEquals(TaskState.DUE_TODAY, taskState(today, null, today, skipIfMissed = true))
        assertEquals(TaskState.UPCOMING, taskState(today.plusDays(1), null, today, skipIfMissed = true))
        assertEquals(TaskState.INBOX, taskState(null, null, today, skipIfMissed = true))
    }
}
