package app.loopdo.client.tasks

import app.loopdo.client.today.ListRow
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.isSkipped
import app.loopdo.client.today.TodayRows
import app.loopdo.client.today.lateTasks
import app.loopdo.client.today.lateName
import app.loopdo.client.today.short
import app.loopdo.client.today.taskItems
import java.time.LocalDate

// The ~/tasks page (locked lists-tasks-v1, M11): every task, whichever day or list it is on. The phone's tab and the
// laptop's page show the same model; which day a task belongs to comes from the shared rules, as on Today.

/** Which tasks the page shows. Today and upcoming are the laptop's extra views. */
sealed interface TaskView {
    data object All : TaskView
    data object Today : TaskView
    data object Upcoming : TaskView
    /** Tasks without a list, dated or not. */
    data object Inbox : TaskView
    data object Done : TaskView
    /** The repeating ones themselves, not their tasks. */
    data object Repeating : TaskView
    data class OneList(val id: String) : TaskView
}

/** A future task, or a repeating one's next day ([series]: it can't be ticked yet; tapping opens the series). */
data class UpcomingRow(val item: TaskItem, val date: LocalDate, val series: Boolean = false)

data class TasksPage(
    val today: LocalDate,
    val late: List<TaskItem>,
    /** Due today, those ticked today in their place. */
    val dueToday: List<TaskItem>,
    val upcoming: List<UpcomingRow>,
    val noDate: List<TaskItem>,
    /** Ticked in the last days, newest first. */
    val done: List<TaskItem>,
    val lists: List<ListRow>,
) {
    /** The rows shown as open: late, today, upcoming (a series counts once) and without a date. */
    val open: Int get() = late.size + dueToday.count { !it.done } + upcoming.size + noDate.size

    fun only(view: TaskView): TasksPage {
        fun keep(match: (TaskItem) -> Boolean) = copy(
            late = late.filter(match), dueToday = dueToday.filter(match), upcoming = upcoming.filter { match(it.item) }, noDate = noDate.filter(match), done = done.filter(match),
        )
        return when (view) {
            TaskView.All -> this
            TaskView.Inbox -> keep { it.listId == null }
            is TaskView.OneList -> keep { it.listId == view.id }
            TaskView.Today -> copy(upcoming = emptyList(), noDate = emptyList(), done = emptyList())
            TaskView.Upcoming -> copy(late = emptyList(), dueToday = emptyList(), noDate = emptyList(), done = emptyList())
            TaskView.Repeating -> TasksPage(today, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), lists)
            TaskView.Done -> copy(late = emptyList(), dueToday = emptyList(), upcoming = emptyList(), noDate = emptyList())
        }
    }

    /** A list that was deleted meanwhile (another device) falls back to everything. */
    fun valid(view: TaskView): TaskView = if (view is TaskView.OneList && lists.none { it.id == view.id }) TaskView.All else view
}

fun tasksPage(rows: TodayRows, templates: List<TemplateRow>, today: LocalDate): TasksPage {
    val item = taskItems(rows.lists, rows.focus, today)
    val ordered = rows.tasks.sortedWith(app.loopdo.client.today.taskClockOrder)
    val open = ordered.filter { it.completedOn == null && !it.isSkipped(today) }
    val future = open.filter { it.dueDate != null && it.dueDate > today }
    val listNames = rows.lists.associate { it.id to it.name }
    // Owner, 2026-11-25: one row per series, with its next day. A future copy that is a row already stands for it.
    val series = templates.filter { it.generatedThrough != STOPPED }.mapNotNull { t ->
        if (future.any { it.templateId == t.id && it.occurrence != null && it.occurrence > today }) return@mapNotNull null
        val from = maxOf(t.start, today.plusDays(1), t.generatedThrough?.plusDays(1) ?: LocalDate.MIN)
        val next = nextDates(t.rule, from, 1).firstOrNull() ?: return@mapNotNull null
        UpcomingRow(TaskItem(t.id, t.title, null, t.listId?.let(listNames::get), t.time, done = false, listId = t.listId, due = next), next, series = true)
    }
    return TasksPage(
        today = today,
        late = lateTasks(open.filter { it.dueDate != null && it.dueDate < today }, item),
        dueToday = ordered.filter { it.dueDate != null && (it.completedOn == today || (it.completedOn == null && it.dueDate == today)) }.map(item),
        upcoming = (future.map { UpcomingRow(item(it), it.dueDate!!) } + series).sortedWith(compareBy<UpcomingRow> { it.date }.then(app.loopdo.client.today.clockOrder({ it.item.dueTime }, { 0 }, { it.item.title }))),
        noDate = open.filter { it.dueDate == null }.map(item),
        // The query reads by the device's own clock and a day wider; the three days are the app's.
        done = ordered.filter { t -> t.completedOn?.let { it >= today.minusDays(3) } == true }.sortedByDescending { it.completedOn }.map(item),
        lists = rows.lists.sortedWith(compareBy({ it.sortOrder }, { it.name })),
    )
}

/** When a task is due, in few words: `since Sat`, `since 18 Nov, missed 2`, `Today`, `Tomorrow`, `Thu 26 Nov`, or null without a date. */
fun dueLabel(item: TaskItem, today: LocalDate): String? {
    val due = item.due ?: return null
    return when {
        !item.done && due < today -> "since " + due.lateName(today) + if (item.missed > 0) ", missed ${item.missed}" else ""
        due == today -> "Today"
        due == today.plusDays(1) -> "Tomorrow"
        else -> due.short()
    }
}

/** The laptop's upcoming groups: `Tomorrow, Sun 22 Nov`, `This week, …`, `Next week, …`, `Later, …`. */
fun upcomingGroup(date: LocalDate, today: LocalDate): String = when {
    date == today.plusDays(1) -> "Tomorrow"
    date < today.plusDays(7) -> "This week"
    date < today.plusDays(14) -> "Next week"
    else -> "Later"
} + ", " + date.short()

/** A row's right side: its day, its time, and its list when the page isn't one list (`Tomorrow, 18:00, Home`; the inbox goes without saying). */
fun taskTag(t: TaskItem, today: LocalDate, day: Boolean, list: Boolean): String = listOfNotNull(
    if (day) dueLabel(t, today) else null, t.dueTime?.toString(), if (list) t.listName else null,
).joinToString(", ")
