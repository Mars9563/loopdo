package app.loopdo.client.tasks

import app.loopdo.client.today.ListRow
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TaskRow
import app.loopdo.client.today.TodayRows
import app.loopdo.shared.task.RepeatRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** The ~/tasks page (M11, locked lists-tasks-v1). Today = sat 21 nov 2026. */
class TasksPageTest {
    private val today = LocalDate.of(2026, 11, 21)
    private fun nov(d: Int) = LocalDate.of(2026, 11, d)
    private val lists = listOf(ListRow("E", "errands", 0), ListRow("H", "home", 1))
    private var n = 0
    private fun t(id: String, due: LocalDate? = null, list: String? = null, done: LocalDate? = null, template: String? = null, occ: LocalDate? = null, time: LocalTime? = null) =
        TaskRow(id, list, id, due, time, done, n++, template, occ)
    private fun page(tasks: List<TaskRow>, templates: List<TemplateRow> = emptyList()) =
        tasksPage(TodayRows(emptyList(), null, emptyList(), emptyList(), emptyList(), tasks, lists, emptySet(), emptySet()), templates, today)
    private fun ids(l: List<TaskItem>) = l.map { it.id }

    @Test
    fun everyOpenTaskIsInExactlyOneSection() {
        val due = listOf(null, nov(18), today, nov(22), LocalDate.of(2027, 3, 1))
        val tasks = due.flatMapIndexed { i, d -> listOf(null, "E").map { l -> t("$i-${l ?: "inbox"}", d, l) } }
        val p = page(tasks)
        val shown = ids(p.late) + ids(p.dueToday) + p.upcoming.map { it.item.id } + ids(p.noDate)
        assertEquals(tasks.map { it.id }.sorted(), shown.sorted())
        assertEquals(10, p.open)
    }

    @Test
    fun aListShowsAllItsTasks() {
        val p = page(listOf(t("milk", null, "E"), t("bank", today, "E"), t("rent", nov(18), "H"), t("passport", nov(26), "E"), t("parcel", nov(19), "E", done = nov(19)), t("docs")))
        val e = p.only(TaskView.OneList("E"))
        assertEquals(listOf("bank"), ids(e.dueToday)); assertEquals(listOf("passport"), e.upcoming.map { it.item.id })
        assertEquals(listOf("milk"), ids(e.noDate)); assertEquals(listOf("parcel"), ids(e.done)); assertEquals(3, e.open)
        assertEquals(listOf("docs"), ids(p.only(TaskView.Inbox).noDate))
        assertEquals(listOf("rent"), ids(p.only(TaskView.Today).late))
        assertEquals(0, p.only(TaskView.Upcoming).late.size)
        assertEquals(TaskView.All, p.valid(TaskView.OneList("gone")))
    }

    @Test
    fun aSeriesIsOneUpcomingRowWithItsNextDay() {
        val p = page(
            listOf(t("g21", today, template = "gym", occ = today)),
            listOf(
                TemplateRow("gym", "gym", RepeatRule.Daily, nov(19), today, "H", LocalTime.of(18, 0)),
                TemplateRow("rent", "rent", RepeatRule.MonthlyOnDay(1), LocalDate.of(2026, 12, 1), null),
                TemplateRow("old", "old", RepeatRule.Daily, nov(1), STOPPED),
            ),
        )
        assertEquals(listOf("gym" to nov(22), "rent" to LocalDate.of(2026, 12, 1)), p.upcoming.map { it.item.id to it.date })
        assertTrue(p.upcoming.all { it.series })
        assertEquals("home", p.upcoming.first().item.listName)
        assertEquals(listOf("gym"), p.only(TaskView.OneList("H")).upcoming.map { it.item.id })
    }

    @Test
    fun aFutureFirstCopyStandsForItsSeries() {
        val weekly = TemplateRow("rev", "review", RepeatRule.Weekly(setOf(DayOfWeek.SATURDAY)), nov(28), nov(28))
        assertEquals(listOf("first" to false), page(listOf(t("first", nov(28), template = "rev", occ = nov(28))), listOf(weekly)).upcoming.map { it.item.id to it.series })
        // Today's copy moved to tomorrow is its own row; the series still shows its next day.
        val daily = TemplateRow("gym", "gym", RepeatRule.Daily, nov(1), today)
        assertEquals(listOf("moved" to false, "gym" to true), page(listOf(t("moved", nov(22), template = "gym", occ = today, time = LocalTime.of(9, 0))), listOf(daily)).upcoming.sortedBy { it.series }.map { it.item.id to it.series })
        // A deleted occurrence (made, then removed) is not promised again.
        assertEquals(listOf(nov(24)), page(emptyList(), listOf(TemplateRow("gym", "gym", RepeatRule.Daily, nov(1), nov(23)))).upcoming.map { it.date })
    }

    @Test
    fun tickedTasksStayFindable() {
        val p = page(listOf(t("inbox thing", done = today), t("dated", today, done = today), t("early", nov(30), done = today), t("old", nov(19), done = nov(20))))
        assertEquals(listOf("dated", "early"), ids(p.dueToday)) // as on Today: ticked today, still there to untick
        assertEquals(listOf("inbox thing", "dated", "early", "old"), ids(p.done))
        assertEquals(0, p.open)
    }

    @Test
    fun labels() {
        fun item(due: LocalDate?, done: Boolean = false, missed: Int = 0) = TaskItem("x", "x", null, null, null, done, due = due, missed = missed)
        assertEquals(
            listOf(null, "since Wed", "since Wed, missed 2", "since 14 Nov", "Today", "Tomorrow", "Thu 26 Nov", "Wed 18 Nov"),
            listOf(item(null), item(nov(18)), item(nov(18), missed = 2), item(nov(14)), item(today), item(nov(22)), item(nov(26)), item(nov(18), done = true)).map { dueLabel(it, today) },
        )
        assertEquals(
            listOf("Tomorrow, Sun 22 Nov", "This week, Thu 26 Nov", "Next week, Mon 30 Nov", "Later, Tue 15 Dec"),
            listOf(nov(22), nov(26), nov(30), LocalDate.of(2026, 12, 15)).map { upcomingGroup(it, today) },
        )
    }
}
