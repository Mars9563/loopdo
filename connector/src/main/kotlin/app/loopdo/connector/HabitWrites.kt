package app.loopdo.connector

import app.loopdo.client.habits.HabitDraft
import app.loopdo.client.habits.currentPause
import app.loopdo.client.today.parseRecurrence
import app.loopdo.client.today.parseWeekdays
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.HabitSchedule
import app.loopdo.shared.habit.Recurrence
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

private val HABIT_COLUMNS = listOf("id", "title", "kind", "target", "unit", "step", "reminder_time", "archived_on", "deleted_at")

private class Habit(private val r: Map<String, String?>, val schedules: List<HabitSchedule>) {
    val id: UUID = UUID.fromString(r.getValue("id"))
    val title = r.getValue("title")!!
    val kind = if (r["kind"] == "count") HabitKind.COUNT else HabitKind.YES_NO
    val target = r["target"]?.toIntOrNull() ?: 1
    val unit = r["unit"]
    val step = r["step"]?.toIntOrNull() ?: 1
    val reminder = r["reminder_time"]?.let(LocalTime::parse)
    val archived = r["archived_on"] != null
}

private suspend fun Engine.schedules(id: UUID): List<HabitSchedule> =
    db.getAll("SELECT valid_from, recurrence, weekdays, target FROM habit_schedules WHERE habit_id = ?", listOf(id.toString())) {
        HabitSchedule(LocalDate.parse(it.getString(0)!!.take(10)), parseRecurrence(it.getString(1)), parseWeekdays(it.getString(2)), it.getLong(3)?.toInt())
    }.sortedBy { it.validFrom }

private suspend fun Engine.habit(id: UUID): Habit {
    val row = row("habits", id, HABIT_COLUMNS)?.takeIf { it["deleted_at"] == null } ?: throw Refusal("there is no habit with that id. list_habits gives the ids.")
    return Habit(row, schedules(id))
}

private suspend fun Engine.snapshot(id: UUID?) = id?.let { i ->
    row("habits", i, HABIT_COLUMNS)?.let { h ->
        obj("habit" to h, "schedules" to schedules(i).map { obj("from" to it.validFrom, "recurrence" to it.recurrence.name, "weekdays" to it.weekdays.map { d -> d.short() }, "target" to it.target) })
    }
}

/** "daily" or a list of weekdays. */
private fun days(a: Args): Pair<Recurrence, Set<DayOfWeek>>? {
    val v = a.raw["days"] ?: return null
    if (v is kotlinx.serialization.json.JsonPrimitive) {
        if (v.content == "daily") return Recurrence.DAILY to emptySet()
        throw Refusal("days is \"daily\" or a list like [\"mon\",\"thu\"].")
    }
    return Recurrence.WEEKDAYS to weekdays(a.array("days").orEmpty())
}

private fun kind(a: Args): HabitKind? = when (a.str("kind")) {
    null -> null
    "yes_no" -> HabitKind.YES_NO
    "count" -> HabitKind.COUNT
    else -> throw Refusal("kind is \"yes_no\" or \"count\".")
}

private val FIELDS = mapOf(
    "title" to string("the habit's name, 3 to 30 characters"),
    "kind" to obj("type" to "string", "enum" to listOf("yes_no", "count")),
    "target" to int("count habits: how many a day"),
    "unit" to string("count habits: what is counted, like pages"),
    "step" to int("count habits: how much one tap adds"),
    "days" to obj("description" to "\"daily\" or a list of weekdays like [\"mon\",\"thu\"]"),
    "reminder" to string("HH:MM (null = no reminder)"),
)

private val ID = mapOf("id" to string("the habit's id from list_habits"))

internal fun habitWrites(e: Engine): List<Tool> {
    fun change(name: String, description: String, params: Map<String, kotlinx.serialization.json.JsonObject> = emptyMap(), required: List<String> = emptyList(), destructive: Boolean = false, run: suspend (Args, Habit) -> Unit) =
        write(e, name, description, ID + params, listOf("id") + required, destructive, before = { a -> e.snapshot(a.uuid("id")) }) { a ->
            val habit = e.habit(a.needUuid("id"))
            run(a, habit)
            habit.id
        }
    return listOf(
        write(e, "add_habit", "Add a habit, due from today. Its ticks are the user's alone.", FIELDS, listOf("title")) { a ->
            val (recurrence, weekdays) = days(a) ?: (Recurrence.DAILY to emptySet())
            val kind = kind(a) ?: HabitKind.YES_NO
            e.habits.createHabit(
                HabitDraft(a.need("title"), kind, a.int("target") ?: 1, a.str("unit"), a.int("step") ?: 1, recurrence, weekdays, a.time("reminder")),
            )
        },
        change("edit_habit", "Change a habit; only the fields you give change. New days or target start tomorrow.", FIELDS) { a, h ->
            if (h.archived) throw Refusal("that habit is archived. restore it first.")
            // The days that will hold from here on: the newest version that isn't a pause.
            val last = h.schedules.lastOrNull { it.recurrence != Recurrence.PAUSED } ?: throw Refusal("that habit has no days set.")
            val (recurrence, weekdays) = days(a) ?: (last.recurrence to last.weekdays)
            e.habits.editHabit(
                h.id,
                HabitDraft(
                    a.str("title") ?: h.title, kind(a) ?: h.kind, a.int("target") ?: last.target ?: h.target,
                    if (a.has("unit")) a.str("unit") else h.unit, a.int("step") ?: h.step, recurrence, weekdays,
                    if (a.has("reminder")) a.time("reminder") else h.reminder,
                ),
            )
        },
        change(
            "pause_habit", "Pause a habit (not counted as missed) from a day, tomorrow at the earliest, through another.",
            mapOf("from" to string("first paused day (default tomorrow)"), "to" to string("last paused day")), listOf("to"),
        ) { a, h -> e.habits.pauseHabit(h.id, a.date("from") ?: e.date().plusDays(1), a.needDate("to")) },
        change("end_pause", "End a running pause (due again tomorrow), or cancel one that hasn't started.") { _, h ->
            if (currentPause(h.schedules, e.date()) { it } == null) throw Refusal("that habit isn't paused.")
            e.habits.endPause(h.id)
        },
        change("archive_habit", "Stop a habit from tomorrow and keep its history. This is what \"delete a habit\" means here. Ask the user first.", destructive = true) { _, h ->
            if (h.archived) throw Refusal("it's archived already.")
            e.habits.archiveHabit(h.id)
        },
        change("restore_habit", "Bring an archived habit back.") { _, h ->
            if (!h.archived) throw Refusal("it isn't archived.")
            e.habits.restoreHabit(h.id)
        },
    )
}
