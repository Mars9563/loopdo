package app.loopdo.connector

import app.loopdo.client.habits.buildHabitsList
import app.loopdo.client.stats.StatsData
import app.loopdo.client.stats.StatsRows
import app.loopdo.client.stats.buildReview
import app.loopdo.client.tasks.STOPPED
import app.loopdo.client.tasks.contains
import app.loopdo.client.today.HabitItem
import app.loopdo.client.today.HabitRow
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TodayRows
import app.loopdo.client.today.toModel
import app.loopdo.shared.habit.Habit
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.HabitSchedule
import app.loopdo.shared.habit.Recurrence
import app.loopdo.shared.habit.isDue
import app.loopdo.shared.habit.scheduleOn
import app.loopdo.shared.habit.targetOn
import app.loopdo.shared.stats.WeekReview
import app.loopdo.shared.stats.completion
import app.loopdo.shared.stats.weekReview
import app.loopdo.shared.stats.weekStart
import app.loopdo.shared.task.TaskState
import app.loopdo.shared.task.parseRepeatRule
import app.loopdo.shared.task.taskState
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonElement
import java.time.LocalDate

// What Claude can read. The same builders as the screens; journal days, moods and "active days" (which count the
// journal) are emptied BEFORE anything is built, so nothing made from the journal can come out.

fun readTools(e: Engine): List<Tool> = listOf(
    read(e, "get_today", "Today in loopdo_: late tasks, today's tasks (done = ticked), habits with their counts, the inbox and lists.") { today(e) },
    read(
        e, "get_done", "What was ticked on one day or a range of days (tasks and habit counts). Use it to write the vault log.",
        mapOf("from" to string("first day, YYYY-MM-DD (default: today)"), "to" to string("last day (default: from)")),
    ) { a -> done(e, a) },
    read(
        e, "list_tasks", "Open tasks with their ids and steps, and every repeating task (series). With a date: that day's tasks, done or not.",
        mapOf("list_id" to string("only this list"), "inbox" to bool("only tasks without a list"), "date" to string("only this day, YYYY-MM-DD")),
    ) { a -> tasks(e, a) },
    read(e, "list_habits", "Every habit with its id, days, target, streak and last 7 days.") { habits(e) },
    read(e, "list_lists", "The task lists with their ids.") {
        json(
            e.db.getAll(
                """SELECT l.id, l.name, (SELECT count(*) FROM tasks t WHERE t.list_id = l.id AND t.completed_at IS NULL AND t.repeat_rule IS NULL AND t.skipped_on IS NULL)
                   FROM lists l ORDER BY l.sort_order, l.name""",
            ) { obj("id" to it.getString(0), "name" to it.getString(1), "open" to it.getLong(2)) },
        )
    },
    read(e, "get_stats", "This week's numbers and how often each habit is done.") { stats(e) },
    read(
        e, "get_review", "The weekly review: how the week went, last week's focus, next week's focus and what can be picked.",
        mapOf("week_start" to string("any day of the week to review (default: the one the app would open)")),
    ) { a -> review(e, a.date("week_start")) },
    Tool(
        "recent_changes", "What this connector changed, newest first.",
        mapOf("limit" to int("how many (default 20, at most 100)")), emptyList(), readOnly = true, destructive = false,
    ) { a -> json(e.log.recent((a.int("limit") ?: 20).coerceIn(1, 100))) },
)

private fun read(e: Engine, name: String, description: String, params: Map<String, kotlinx.serialization.json.JsonObject> = emptyMap(), body: suspend (Args) -> JsonElement) =
    Tool(name, description, params, emptyList(), readOnly = true, destructive = false) { a ->
        if (!e.sync.ready()) throw Refusal("loopdo_ hasn't finished syncing yet. try again in a moment.")
        e.versions()
        e.housekeeping()
        e.envelope(body(a))
    }

private suspend fun todayRows(e: Engine): TodayRows = e.today.rows().first().copy(journalDays = emptySet(), activeDays = emptySet())

private fun task(t: TaskItem) = obj(
    "id" to t.id, "title" to t.title, "done" to t.done, "date" to t.due, "time" to t.dueTime, "list" to t.listName,
    "late_since" to t.lateSince, "missed" to t.missed.takeIf { it > 0 }, "focus" to t.focus.takeIf { it },
)

private fun habit(h: HabitItem) = obj(
    "id" to h.id, "title" to h.title, "done" to (h.count >= h.target), "count" to h.count, "target" to h.target, "unit" to h.unit,
    "streak" to h.streak, "reminder" to h.reminderTime, "focus" to h.focus?.let { "${it.done}/${it.goal}" },
)

private suspend fun today(e: Engine): JsonElement {
    val model = todayRows(e).toModel(e.clock.now().instant)!!.first
    return obj(
        "day_ends_in_minutes" to model.endsIn.toMinutes(),
        "late" to model.late.map(::task),
        "today" to model.dueToday.map(::task),
        "habits" to (model.habitsOpen + model.habitsDone).map(::habit),
        "inbox" to model.inbox.map(::task),
        "lists" to model.lists.map { obj("id" to it.id, "name" to it.name, "tasks" to it.items.map(::task)) },
        "perfect_day_streak" to model.streaks.perfect,
    )
}

private fun HabitRow.shared(rows: TodayRows) = Habit(
    id, kind, target, rows.schedules.filter { it.habitId == id }.map { HabitSchedule(it.validFrom, it.recurrence, it.weekdays, it.target) }, archivedOn,
)

private suspend fun done(e: Engine, a: Args): JsonElement {
    val from = a.date("from") ?: e.date()
    val to = a.date("to") ?: from
    if (to < from) throw Refusal("to must not be before from.")
    if (to > from.plusDays(30)) throw Refusal("ask for 31 days at most.")
    val rows = todayRows(e)
    val lists = rows.lists.associate { it.id to it.name }
    val ticked = e.db.getAll(
        "SELECT completed_on, id, title, due_time, list_id FROM tasks WHERE repeat_rule IS NULL AND completed_on BETWEEN ? AND ? ORDER BY completed_at, sort_order",
        listOf(from.toString(), to.toString()),
    ) { it.getString(0)!!.take(10) to obj("id" to it.getString(1), "title" to it.getString(2), "time" to it.getString(3), "list" to it.getString(4)?.let(lists::get)) }
    val habits = rows.habits.filter { it.deletedAt == null }.sortedWith(compareBy({ it.sortOrder }, { it.title }))
    return json(
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map { day ->
            obj(
                "date" to day,
                "tasks" to ticked.filter { it.first == day.toString() }.map { it.second },
                "habits" to habits.mapNotNull { row ->
                    val h = row.shared(rows)
                    val count = rows.logs.filter { it.habitId == row.id && it.date == day }.maxOfOrNull { it.count } ?: 0
                    val due = (row.archivedOn == null || day < row.archivedOn) && isDue(h.schedules, day)
                    if (!due && count == 0) return@mapNotNull null
                    val target = targetOn(h, day)
                    obj("id" to row.id, "title" to row.title, "due" to due, "count" to count, "target" to target, "done" to (count >= target))
                },
            )
        }.toList(),
    )
}

private class Row(
    val id: String, val title: String, val notes: String?, val due: LocalDate?, val time: String?, val listId: String?,
    val templateId: String?, val lateSince: String?, val completedOn: LocalDate?, val skippedOn: LocalDate?, val skip: Boolean,
)

private fun day(s: String?) = s?.let { LocalDate.parse(it.take(10)) }

private suspend fun tasks(e: Engine, a: Args): JsonElement {
    val today = e.date()
    val date = a.date("date")
    val listId = a.uuid("list_id")?.toString()
    val inbox = a.bool("inbox") == true
    fun inList(id: String?) = (listId == null || id == listId) && (!inbox || id == null)
    val lists = e.db.getAll("SELECT id, name FROM lists") { it.getString(0)!! to it.getString(1)!! }.toMap()
    val steps = e.db.getAll("SELECT task_id, id, title, done FROM subtasks ORDER BY sort_order, title") {
        it.getString(0)!! to obj("id" to it.getString(1), "title" to it.getString(2), "done" to ((it.getLong(3) ?: 0L) != 0L))
    }.groupBy({ it.first }, { it.second })
    val rows = e.db.getAll(
        """SELECT t.id, t.title, t.notes, t.due_date, t.due_time, t.list_id, t.template_id, t.late_since, t.completed_on, t.skipped_on,
                  (SELECT p.skip_if_missed FROM tasks p WHERE p.id = t.template_id)
           FROM tasks t WHERE t.repeat_rule IS NULL ORDER BY t.due_date, t.due_time, t.sort_order""",
    ) {
        Row(
            it.getString(0)!!, it.getString(1)!!, it.getString(2), day(it.getString(3)), it.getString(4), it.getString(5), it.getString(6),
            it.getString(7), day(it.getString(8)), day(it.getString(9)), (it.getLong(10) ?: 0L) != 0L,
        )
    }.filter { r ->
        inList(r.listId) && taskState(r.due, r.completedOn, today, r.skippedOn, r.skip) != TaskState.SKIPPED &&
            if (date == null) r.completedOn == null else r.due == date || r.completedOn == date
    }
    class Series(val id: String, val listId: String?, val start: LocalDate?, val due: Boolean, val json: JsonElement)
    val series = e.db.getAll(
        "SELECT id, title, notes, repeat_rule, due_date, due_time, list_id, generated_through, skip_if_missed FROM tasks WHERE repeat_rule IS NOT NULL ORDER BY due_time, title",
    ) {
        val rule = it.getString(3)?.let(::parseRepeatRule)
        val start = day(it.getString(4))
        val stopped = day(it.getString(7)) == STOPPED
        val list = it.getString(6)
        listOfNotNull(if (rule == null || stopped) null else Series(
            it.getString(0)!!, list, start, date != null && start != null && date >= start && date in rule,
            obj(
                "id" to it.getString(0), "title" to it.getString(1), "notes" to it.getString(2), "repeat" to repeatJson(rule),
                "from" to start, "time" to it.getString(5), "list" to list?.let(lists::get), "skip_if_missed" to ((it.getLong(8) ?: 0L) != 0L),
            ),
        ))
    }.flatten().filter { inList(it.listId) }
    return obj(
        "tasks" to rows.map { r ->
            obj(
                "id" to r.id, "title" to r.title, "notes" to r.notes, "date" to r.due, "time" to r.time, "list" to r.listId?.let(lists::get),
                "done" to (r.completedOn != null), "late_since" to r.lateSince?.take(10), "series_id" to r.templateId, "steps" to steps[r.id],
            )
        },
        "series" to series.map { it.json }.takeIf { date == null },
        // A day ahead has no copies yet: these series will make one on it.
        "series_on_date" to date?.takeIf { it > today }?.let { series.filter { s -> s.due }.map { s -> s.json } },
    )
}

private fun days(s: HabitSchedule?): Any? = when (s?.recurrence) {
    Recurrence.DAILY -> "daily"
    Recurrence.WEEKDAYS -> s.weekdays.sorted().map { it.short() }
    Recurrence.PAUSED -> "paused"
    null -> null
}

private suspend fun habits(e: Engine): JsonElement {
    val rows = todayRows(e)
    val today = e.date()
    val list = buildHabitsList(rows.habits, rows.schedules, rows.logs, today)
    val byId = rows.habits.associateBy { it.id }
    val lines = list.active.map { it to "active" } + list.paused.map { it to "paused" } + list.archived.map { it to "archived" }
    return json(
        lines.map { (line, status) ->
            val row = byId.getValue(line.id)
            val h = row.shared(rows)
            val now = scheduleOn(h.schedules, today)
            val next = scheduleOn(h.schedules, today.plusDays(1))
            val changed = next != null && (days(next) != days(now) || targetOn(h, today.plusDays(1)) != targetOn(h, today))
            obj(
                "id" to line.id, "title" to line.title, "status" to status, "note" to line.note,
                "kind" to if (row.kind == HabitKind.COUNT) "count" else "yes_no",
                "target" to targetOn(h, today), "unit" to row.unit, "step" to row.step.takeIf { row.kind == HabitKind.COUNT },
                "days" to days(now), "reminder" to row.reminderTime,
                "from_tomorrow" to if (changed) obj("days" to days(next), "target" to targetOn(h, today.plusDays(1))) else null,
                "streak" to line.streak, "last_7_days" to line.strip.map { it.name.lowercase() },
            )
        },
    )
}

private suspend fun statsRows(e: Engine): StatsRows {
    val r = StatsData(e.db).rows().first()
    return StatsRows(r.versions, r.input.copy(activeDays = emptySet()), emptyMap(), emptySet(), r.focus)
}

private fun week(w: WeekReview) = obj(
    "week_start" to w.start, "week_number" to w.number, "done" to w.done, "total" to w.total, "percent" to w.percent,
    "change_from_last_week" to w.deltaPoints, "perfect_days" to w.perfectDays,
    "habits" to w.habits.map { obj("title" to it.title, "done" to it.done, "due" to it.due) },
    "best" to w.best?.title, "slipped" to w.slipped, "tasks_done" to w.tasksDone,
    "late" to w.late.map { obj("title" to it.title, "days_late" to it.daysLate) },
)

private suspend fun stats(e: Engine): JsonElement {
    val rows = statsRows(e)
    val today = e.date()
    fun rates(last30: Boolean) = completion(rows.input, today, last30).map { obj("title" to it.title, "percent" to it.percent) }
    return obj("this_week" to week(weekReview(rows.input, weekStart(today), today)), "habits_last_30_days" to rates(true), "habits_all_time" to rates(false))
}

private suspend fun review(e: Engine, day: LocalDate?): JsonElement {
    val ui = buildReview(statsRows(e), e.date(), day?.let(::weekStart))
    return obj(
        "week" to week(ui.review), "last_week_you_said" to ui.lastWeekSaid, "kept" to ui.kept,
        "next_week" to ui.nextWeek,
        "next_focus" to ui.next.map { obj("focus_id" to it.id, "kind" to it.kind.name.lowercase(), "item_id" to it.itemId, "title" to it.title, "goal" to it.goal, "deadline" to it.deadline) },
        "can_set_focus_now" to ui.canEdit, "focus_note" to ui.nextNote,
        "can_pick" to ui.picker.map { obj("kind" to it.kind.name.lowercase(), "item_id" to it.itemId, "title" to it.title, "goal" to it.goal, "note" to it.note) },
    )
}
