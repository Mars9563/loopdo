package app.loopdo.client.today

import app.loopdo.client.tasks.tasksPage
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * M12 #1 "skip if missed" (owner, 2026-12-11): a copy of a skip series whose day ended untouched is skipped: kept in the
 * data, but never late and never shown (Today, lists, ~/tasks, widget). A completed copy is done whatever else holds.
 */
class SkippedRowsTest {
    private val today = LocalDate.of(2026, 12, 12)
    private val now = Instant.parse("2026-12-12T10:00:00Z")
    private var n = 0
    private fun copy(
        id: String, daysAgo: Long, series: String? = "S", flag: Boolean = false, stamp: Boolean = false,
        done: LocalDate? = null, list: String? = null, time: LocalTime? = null,
    ): TaskRow {
        val due = today.minusDays(daysAgo)
        return TaskRow(id, list, id, due, time, done, n++, series, due, null, skippedOn = if (stamp) due else null, skipIfMissed = flag)
    }

    private fun model(tasks: List<TaskRow>, lists: List<ListRow> = emptyList()) = buildToday(
        now, { today }, now.plus(Duration.ofHours(10)), today.minusDays(60), emptyList(), emptyList(), emptyList(), tasks, lists, emptySet(), emptySet(),
    )
    private fun page(tasks: List<TaskRow>) = tasksPage(TodayRows(emptyList(), null, emptyList(), emptyList(), emptyList(), tasks, emptyList(), emptySet(), emptySet()), emptyList(), today)

    @Test
    fun aSkippedCopyIsNotLateAndNotShownAnywhere() {
        val lists = listOf(ListRow("M", "medicine", 0))
        val tasks = listOf(copy("drops-yesterday", 1, flag = true, list = "M"), copy("drops-3d", 3, flag = true, list = "M"))
        val m = model(tasks, lists)
        assertEquals(emptyList<String>(), m.late.map { it.id })
        assertEquals(emptyList<String>(), m.dueToday.map { it.id })
        assertEquals(emptyList<String>(), m.inbox.map { it.id })
        assertEquals(emptyList<String>(), m.lists.single().items.map { it.id })
        val p = page(tasks)
        assertEquals(emptyList<String>(), p.late.map { it.id } + p.dueToday.map { it.id } + p.upcoming.map { it.item.id } + p.noDate.map { it.id })
        assertEquals(0, p.open)
    }

    @Test
    fun withoutTheSwitchTheSameCopyIsLate() {
        val m = model(listOf(copy("drops", 1, flag = false)))
        assertEquals(listOf("drops"), m.late.map { it.id })
    }

    @Test
    fun aStoredSkipOutlivesTheSwitchAndTheSeries() {
        // Switch off now (flag false) and the series gone (templateId null): the stamp alone keeps it skipped.
        val orphan = TaskRow("orphan", null, "orphan", today.minusDays(2), null, null, n++, null, null, null, skippedOn = today.minusDays(2), skipIfMissed = false)
        assertEquals(emptyList<String>(), model(listOf(orphan)).late.map { it.id })
        assertEquals(emptyList<String>(), page(listOf(orphan)).late.map { it.id })
    }

    @Test
    fun todaysCopyStillShowsAndATickedCopyIsStillDone() {
        val todays = copy("today", 0, flag = true)
        val ticked = copy("ticked", 1, flag = true, stamp = true, done = today.minusDays(1))
        assertEquals(listOf("today"), model(listOf(todays, ticked)).dueToday.map { it.id })
        assertEquals(listOf("ticked"), page(listOf(todays, ticked)).done.map { it.id })
    }

    @Test
    fun anotherSeriesKeepsItsMissedCount() {
        val skip = (1L..3L).map { copy("a$it", it, series = "A", flag = true) }
        val plain = (1L..3L).map { copy("b$it", it, series = "B") }
        val late = model(skip + plain).late
        assertEquals(listOf("b1"), late.map { it.id })
        assertEquals(2, late.single().missed)
    }
}
