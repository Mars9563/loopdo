package app.loopdo.client.today

import app.loopdo.client.tasks.TasksPage
import app.loopdo.client.tasks.tasksPage
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * M12 #1 (owner, 2026-12-11): tasks were not in time order. They came out in the order they were created (`sort_order`
 * is only a counter). The rule: with a time first, earliest first; without a time after, in the order they were added.
 * Habits are NOT reordered: the locked mockup lists water before gym @18:00, and the owner hasn't reported a problem.
 */
class ClockOrderTest {
    private val today = LocalDate.of(2026, 12, 11)
    private val now = Instant.parse("2026-12-11T10:00:00Z")
    private fun at(h: Int, m: Int = 0) = LocalTime.of(h, m)
    private var n = 0
    private fun t(id: String, due: LocalDate? = today, time: LocalTime? = null, list: String? = null, done: LocalDate? = null) =
        TaskRow(id, list, id, due, time, done, n++)

    private fun today(tasks: List<TaskRow>, lists: List<ListRow> = emptyList()) = buildToday(
        now, { today }, now.plus(Duration.ofHours(10)), today.minusDays(30), emptyList(), emptyList(), emptyList(), tasks, lists, emptySet(), emptySet(),
    )

    @Test
    fun todayRunsInClockOrderUntimedAfterTickedInPlace() {
        val m = today(listOf(
            t("evening", time = at(21)), t("loose-1"), t("morning", time = at(8)), t("loose-2"), t("noon", time = at(12, 30)),
            t("ticked-early", time = at(7), done = today),
        ))
        assertEquals(listOf("ticked-early", "morning", "noon", "evening", "loose-1", "loose-2"), m.dueToday.map { it.id })
    }

    @Test
    fun lateTasksRunOldestDayFirstThenByTime() {
        val m = today(listOf(
            t("c", today.minusDays(1), at(9)), t("a", today.minusDays(3), at(18)), t("b", today.minusDays(3), at(8)), t("d", today.minusDays(1)),
        ))
        assertEquals(listOf("b", "a", "c", "d"), m.late.map { it.id })
    }

    @Test
    fun aListRunsByDayThenByTimeUndatedLast() {
        val lists = listOf(ListRow("E", "errands", 0))
        val m = today(listOf(
            t("undated", null, list = "E"), t("later-pm", today.plusDays(2), at(16), "E"), t("pm", today, at(15), "E"),
            t("later-am", today.plusDays(2), at(9), "E"), t("am", today, at(7), "E"),
        ), lists = lists)
        assertEquals(listOf("am", "pm", "later-am", "later-pm", "undated"), m.lists.single().items.map { it.id })
    }

    @Test
    fun theTasksPageKeepsTheSameOrder() {
        val rows = TodayRows(emptyList(), null, emptyList(), emptyList(), emptyList(), listOf(
            t("pm", time = at(15)), t("loose"), t("am", time = at(7)),
            t("next-loose", today.plusDays(1)), t("next-am", today.plusDays(1), at(8)),
            t("late-pm", today.minusDays(2), at(17)), t("late-am", today.minusDays(2), at(6)),
        ), emptyList(), emptySet(), emptySet())
        val p: TasksPage = tasksPage(rows, emptyList(), today)
        assertEquals(listOf("am", "pm", "loose"), p.dueToday.map { it.id })
        assertEquals(listOf("late-am", "late-pm"), p.late.map { it.id })
        assertEquals("a timed task comes before an untimed one on the same day", listOf("next-am", "next-loose"), p.upcoming.map { it.item.id })
    }
}
