package app.loopdo.connector

import app.loopdo.client.tasks.STOPPED
import app.loopdo.client.tasks.TaskDraft
import app.loopdo.shared.task.RepeatRule
import app.loopdo.shared.task.parseRepeatRule
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

private const val MAX_TITLE = 300 // the database's own limit on task and step titles

private val TASK_COLUMNS = listOf("id", "title", "notes", "due_date", "due_time", "list_id", "repeat_rule", "template_id", "skip_if_missed", "generated_through", "completed_on")

private class Task(private val r: Map<String, String?>) {
    val id: UUID = UUID.fromString(r.getValue("id"))
    val title = r.getValue("title")!!
    val notes = r["notes"]
    val due = r["due_date"]?.let { LocalDate.parse(it.take(10)) }
    val time = r["due_time"]?.let(LocalTime::parse)
    val listId = r["list_id"]?.let(UUID::fromString)
    val rule: RepeatRule? = r["repeat_rule"]?.let(::parseRepeatRule)
    val isSeries = r["repeat_rule"] != null
    val seriesId = r["template_id"]?.let(UUID::fromString)
    val skip = r["skip_if_missed"]?.toIntOrNull() == 1
    val stopped = r["generated_through"]?.take(10) == STOPPED.toString()
}

private suspend fun Engine.task(id: UUID): Task = row("tasks", id, TASK_COLUMNS)?.let(::Task) ?: throw Refusal("there is no task with that id. list_tasks gives the ids.")

private suspend fun Engine.needList(id: UUID?): UUID? {
    if (id != null) row("lists", id, listOf("id")) ?: throw Refusal("there is no list with that id. list_lists gives the ids.")
    return id
}

private fun stepTitle(raw: String): String {
    val t = raw.trim()
    if (t.isEmpty() || t.length > MAX_TITLE) throw Refusal("a step needs a title of 1 to $MAX_TITLE characters.")
    return t
}

/** A task and its checklist, as they are now (for the log). */
private suspend fun Engine.snapshot(id: UUID?) = id?.let { i ->
    row("tasks", i, TASK_COLUMNS)?.let { task ->
        obj("task" to task, "steps" to db.getAll("SELECT title, done FROM subtasks WHERE task_id = ?", listOf(i.toString())) { obj("title" to it.getString(0), "done" to it.getLong(1)) })
    }
}

private val TITLE = string("the task's title")
private val NOTES = string("a note (null clears it)")
private val DATE = string("YYYY-MM-DD (null = no date, the inbox)")
private val TIME = string("HH:MM, needs a date (null clears it)")
private val LIST = string("a list's id from list_lists (null = no list)")
private val SKIP = bool("repeating tasks only: a missed day is skipped instead of becoming late")

internal fun taskWrites(e: Engine): List<Tool> = listOf(
    write(
        e, "add_task", "Add a task. No date = the inbox. With repeat it becomes a repeating task. It is never added as done.",
        mapOf("title" to TITLE, "notes" to NOTES, "date" to DATE, "time" to TIME, "list_id" to LIST, "repeat" to REPEAT_PARAM, "skip_if_missed" to SKIP,
            "steps" to obj("type" to "array", "items" to obj("type" to "string"), "description" to "checklist steps")),
        required = listOf("title"),
    ) { a ->
        val today = e.date()
        val date = a.date("date")
        if (date != null && date < today) throw Refusal("pick today or a later day.")
        val repeat = a.raw["repeat"]?.takeIf { it !is JsonNull }?.let { parseRepeat(it, date ?: today) }
        if (a.bool("skip_if_missed") == true && repeat == null) throw Refusal("skip_if_missed only fits a repeating task.")
        // Checked before anything is written, so a bad step can't leave half a task behind.
        val steps = a.array("steps").orEmpty().map { stepTitle((it as? JsonPrimitive)?.content.orEmpty()) }
        val id = e.tasks.saveTask(null, TaskDraft(a.need("title"), a.str("notes"), date, a.time("time"), e.needList(a.uuid("list_id")), repeat, a.bool("skip_if_missed") == true))
        steps.forEach { e.tasks.addSubtask(id, it) }
        if (repeat != null && steps.isNotEmpty()) {
            // The first copies were made before the steps existed: give them the steps too.
            val copies = e.db.getAll("SELECT id FROM tasks WHERE template_id = ?", listOf(id.toString())) { UUID.fromString(it.getString(0)!!) }
            copies.forEach { copy -> steps.forEach { e.tasks.addSubtask(copy, it) } }
        }
        id
    },
    write(
        e, "edit_task",
        "Change a task; only the fields you give change. scope \"series\" changes a repeating task from now on (also what a series id means); \"one\" changes just this one.",
        mapOf("id" to string("the task's or series' id"), "scope" to obj("type" to "string", "enum" to listOf("one", "series")),
            "title" to TITLE, "notes" to NOTES, "date" to DATE, "time" to TIME, "list_id" to LIST, "repeat" to REPEAT_PARAM, "skip_if_missed" to SKIP),
        required = listOf("id"),
        before = { a -> e.snapshot(a.uuid("id")) },
    ) { a ->
        val opened = e.task(a.needUuid("id"))
        val scope = a.str("scope") ?: "one"
        if (scope != "one" && scope != "series") throw Refusal("scope is \"one\" or \"series\".")
        val wholeSeries = opened.isSeries || scope == "series"
        val series = when {
            opened.isSeries -> opened
            opened.seriesId != null -> e.task(opened.seriesId).takeIf { !it.stopped }
            else -> null
        }
        if (wholeSeries && series == null) throw Refusal("that task doesn't repeat.")
        // The app would keep the old start date and say nothing.
        if (wholeSeries && a.has("date") && a.date("date") == null) throw Refusal("a repeating task keeps a start date. give a day, or stop it with stop_repeating.")
        val today = e.date()
        val date = if (a.has("date")) a.date("date") else opened.due
        if (date != null && date != opened.due && date < today) throw Refusal("pick today or a later day.")
        val repeat = when {
            !a.has("repeat") -> series?.rule
            a.raw["repeat"] is JsonNull -> null
            else -> parseRepeat(a.raw.getValue("repeat"), series?.due ?: date ?: today)
        }
        val draft = TaskDraft(
            title = a.str("title") ?: opened.title,
            notes = if (a.has("notes")) a.str("notes") else opened.notes,
            due = date,
            time = if (a.has("time")) a.time("time") else opened.time,
            listId = if (a.has("list_id")) e.needList(a.uuid("list_id")) else opened.listId,
            repeat = repeat,
            skipIfMissed = a.bool("skip_if_missed") ?: series?.skip ?: false,
        )
        if (wholeSeries) e.tasks.editSeries(series!!.id, draft, openedId = opened.id.takeIf { !opened.isSeries })
        else e.tasks.saveTask(opened.id, draft)
    },
    write(
        e, "move_task", "Move an open task to another day (today or later), keeping its time. date null = back to the inbox.",
        mapOf("id" to string("the task's id"), "date" to DATE), required = listOf("id"),
        before = { a -> e.snapshot(a.uuid("id")) },
    ) { a ->
        val task = e.task(a.needUuid("id"))
        if (task.isSeries) throw Refusal("that is a repeating series. use edit_task to change it.")
        if (!a.has("date")) throw Refusal("date is needed (null for the inbox).")
        e.tasks.moveTask(task.id, a.date("date"))
        task.id
    },
    write(
        e, "delete_task", "Delete one open task and its steps. Ask the user before calling this. A repeating series is stopped with stop_repeating.",
        mapOf("id" to string("the task's id")), required = listOf("id"), destructive = true,
        before = { a -> e.snapshot(a.uuid("id")) },
    ) { a ->
        val task = e.task(a.needUuid("id"))
        if (task.isSeries) throw Refusal("that is a repeating series. use stop_repeating, then delete the open copies you don't want.")
        e.tasks.deleteTask(task.id)
        task.id
    },
    write(
        e, "stop_repeating", "Stop a repeating task: no new copies. The ones that exist stay. Ask the user before calling this.",
        mapOf("series_id" to string("the series id from list_tasks")), required = listOf("series_id"), destructive = true,
        before = { a -> e.snapshot(a.uuid("series_id")) },
    ) { a ->
        val series = e.task(a.needUuid("series_id"))
        if (!series.isSeries || series.stopped) throw Refusal("that isn't a repeating series that is still running.")
        e.tasks.stopRepeating(series.id)
        series.id
    },
    write(
        e, "add_step", "Add a checklist step to a task (unticked).",
        mapOf("task_id" to string("the task's id"), "title" to string("the step")), required = listOf("task_id", "title"),
    ) { a ->
        e.tasks.addSubtask(e.task(a.needUuid("task_id")).id, stepTitle(a.need("title")))
    },
    write(
        e, "delete_step", "Remove a checklist step that isn't ticked. Ask the user before calling this.",
        mapOf("step_id" to string("the step's id from list_tasks")), required = listOf("step_id"), destructive = true,
        before = { a -> a.uuid("step_id")?.let { id -> e.row("subtasks", id, listOf("task_id", "title", "done"))?.let { obj("step" to it) } } },
    ) { a ->
        val id = a.needUuid("step_id")
        val step = e.row("subtasks", id, listOf("done")) ?: throw Refusal("there is no step with that id.")
        if (step["done"]?.toIntOrNull() == 1) throw Refusal("that step is ticked, so it stays.")
        e.tasks.deleteSubtask(id)
        id
    },
    write(
        e, "save_list", "Make a new list, or rename one when id is given.",
        mapOf("name" to string("the list's name"), "id" to string("only to rename: the list's id")), required = listOf("name"),
        before = { a -> a.uuid("id")?.let { e.row("lists", it, listOf("id", "name"))?.let { l -> obj("list" to l) } } },
    ) { a ->
        e.tasks.saveList(e.needList(a.uuid("id")), a.need("name"))
    },
    write(
        e, "delete_list", "Delete a list. Its tasks move to the inbox; no task is deleted. Ask the user before calling this.",
        mapOf("id" to string("the list's id")), required = listOf("id"), destructive = true,
        before = { a ->
            a.uuid("id")?.let { id ->
                e.row("lists", id, listOf("id", "name"))?.let { l ->
                    obj("list" to l, "task_ids" to e.db.getAll("SELECT id FROM tasks WHERE list_id = ?", listOf(id.toString())) { it.getString(0)!! })
                }
            }
        },
    ) { a ->
        val id = e.needList(a.needUuid("id"))!!
        e.tasks.deleteList(id)
        id
    },
)
