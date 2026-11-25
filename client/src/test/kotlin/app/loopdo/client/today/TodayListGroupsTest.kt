package app.loopdo.client.today

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** M11 #2 (owner, 2026-11-25): a list on Today shows all its open tasks, dated or not. */
class TodayListGroupsTest {
    private val today = LocalDate.of(2026, 11, 21)
    private val now = Instant.parse("2026-11-21T10:00:00Z")

    @Test
    fun aListHoldsItsDatedTasksToo() {
        fun t(id: String, due: LocalDate?, n: Int, done: LocalDate? = null, template: String? = null) = TaskRow(id, "L1", id, due, null, done, n, template, due)
        val m = buildToday(
            now, { today }, now.plus(Duration.ofHours(10)), today.minusDays(10), emptyList(), emptyList(), emptyList(),
            tasks = listOf(
                t("milk", null, 1), t("passport", today.plusDays(5), 2), t("bank", today, 3), t("rent", today.minusDays(3), 4), t("parcel", today, 5, done = today),
                t("gym1", today.minusDays(2), 6, template = "S"), t("gym2", today.minusDays(1), 7, template = "S"),
            ),
            lists = listOf(ListRow("L1", "errands", 0)), journalDays = emptySet(), activeDays = emptySet(),
        )
        // Late first (a missed series once), then by date, then without one; ticked ones aren't open.
        assertEquals(listOf("rent", "gym2", "bank", "passport", "milk"), m.lists.single().items.map { it.id })
        assertEquals(listOf("bank"), m.dueToday.filter { !it.done }.map { it.id })
    }
}
