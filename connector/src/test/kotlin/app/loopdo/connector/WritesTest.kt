package app.loopdo.connector

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

// A Monday, so the weekly focus window is open.
private val MONDAY: LocalDate = LocalDate.now(ZoneOffset.UTC).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
private fun monday() = TestEngine(now = "${MONDAY}T12:00:00Z")

private fun JsonElement.field(k: String) = jsonObject[k]?.jsonPrimitive?.content

class WritesTest {
    private suspend fun TestEngine.idOf(table: String, title: String, extra: String = ""): String {
        val column = if (table == "lists") "name" else "title"
        return db.get("SELECT id FROM $table WHERE $column = ? $extra", listOf(title)) { it.getString(0)!! }
    }
    private val copy = "AND repeat_rule IS NULL"
    private val template = "AND repeat_rule IS NOT NULL"

    private suspend fun TestEngine.done() = listOf(
        rows("SELECT id, completed_at, completed_on FROM tasks WHERE completed_at IS NOT NULL OR completed_on IS NOT NULL ORDER BY id"),
        rows("SELECT id FROM subtasks WHERE done = 1 ORDER BY id"),
        rows("SELECT habit_id, loopdo_date, count, completed_at FROM habit_logs ORDER BY id"),
    )

    @Test
    fun `writes never tick anything`() = runBlocking {
        monday().use { t ->
            val tools = writeTools(t.engine)
            val used = mutableSetOf<String>()
            suspend fun run(name: String, vararg args: Pair<String, Any?>): JsonElement {
                used += name
                return tools.call(name, *args).also { assertEquals("saved", it.field("status"), "$name: $it") }
            }
            // Things the owner has ticked: they must come through every change exactly as they are.
            run("add_task", "title" to "done already", "date" to MONDAY.toString(), "steps" to listOf("first", "second"))
            val doneId = t.idOf("tasks", "done already")
            t.db.execute("UPDATE tasks SET completed_at = ?, completed_on = ? WHERE id = ?", listOf("${MONDAY}T09:00:00Z", MONDAY.toString(), doneId))
            t.db.execute("UPDATE subtasks SET done = 1 WHERE title = 'first'")
            run("add_habit", "title" to "stretch")
            val habit = t.idOf("habits", "stretch")
            t.db.execute("INSERT INTO habit_logs (id, user_id, habit_id, loopdo_date, count, completed_at) VALUES (?, ?, ?, ?, 1, ?)", listOf(UUID.randomUUID().toString(), t.user.toString(), habit, MONDAY.toString(), "${MONDAY}T09:00:00Z"))
            val before = t.done()

            run("edit_task", "id" to doneId, "title" to "done already, renamed")
            run("save_list", "name" to "work")
            val work = t.idOf("lists", "work")
            run("save_list", "id" to work, "name" to "office")
            run("add_task", "title" to "report", "date" to MONDAY.toString(), "list_id" to work)
            val report = t.idOf("tasks", "report")
            run("move_task", "id" to report, "date" to MONDAY.plusDays(2).toString())
            run("add_step", "task_id" to report, "title" to "draft")
            run("delete_step", "step_id" to t.idOf("subtasks", "draft"))
            run("add_task", "title" to "water plants", "repeat" to mapOf("type" to "daily"))
            run("edit_task", "id" to t.idOf("tasks", "water plants", copy), "time" to "08:00", "scope" to "series")
            run("stop_repeating", "series_id" to t.idOf("tasks", "water plants", template))
            run("delete_task", "id" to report)
            run("delete_list", "id" to work)
            run("edit_habit", "id" to habit, "title" to "stretch more")
            run("pause_habit", "id" to habit, "to" to MONDAY.plusDays(5).toString())
            run("end_pause", "id" to habit)
            run("set_focus", "action" to "add", "item_id" to habit)
            val focus = t.db.get("SELECT id FROM weekly_focus WHERE deleted_at IS NULL") { it.getString(0)!! }
            run("set_focus", "action" to "set_goal", "focus_id" to focus, "goal" to 3)
            run("set_focus", "action" to "remove", "focus_id" to focus)
            run("archive_habit", "id" to habit)
            run("restore_habit", "id" to habit)

            assertEquals(tools.map { it.name }.toSet(), used, "every write tool ran here")
            assertEquals(before, t.done())
        }
    }

    @Test
    fun `editing only the title keeps notes, time, list, repeat and skip`() = runBlocking {
        monday().use { t ->
            val tools = writeTools(t.engine)
            tools.call("save_list", "name" to "health")
            val list = t.idOf("lists", "health")
            tools.call("add_task", "title" to "eye drops", "notes" to "left eye", "time" to "21:00", "list_id" to list, "repeat" to mapOf("type" to "daily"), "skip_if_missed" to true)
            val kept = "SELECT notes, due_time, list_id, repeat_rule, skip_if_missed FROM tasks WHERE title = 'eye drops' ORDER BY repeat_rule IS NULL"
            val before = t.rows(kept)
            tools.call("edit_task", "id" to t.idOf("tasks", "eye drops", copy), "title" to "eye drops 2")
            tools.call("edit_task", "id" to t.idOf("tasks", "eye drops", template), "title" to "eye drops 2")
            assertEquals(before, t.rows(kept.replace("'eye drops'", "'eye drops 2'")))
        }
    }

    @Test
    fun `the wrong kind of id and unknown ids are refused with nothing queued`() = runBlocking {
        monday().use { t ->
            val tools = writeTools(t.engine)
            tools.call("add_task", "title" to "plain")
            tools.call("add_task", "title" to "daily thing", "repeat" to mapOf("type" to "daily"))
            val plain = t.idOf("tasks", "plain")
            val series = t.idOf("tasks", "daily thing", template)
            val queued = t.rows("SELECT count(*) FROM ps_crud")
            val nobody = UUID.randomUUID().toString()
            val cases = listOf(
                "delete_task" to arrayOf<Pair<String, Any?>>("id" to series),
                "stop_repeating" to arrayOf<Pair<String, Any?>>("series_id" to plain),
                "move_task" to arrayOf<Pair<String, Any?>>("id" to series, "date" to MONDAY.toString()),
                "delete_task" to arrayOf<Pair<String, Any?>>("id" to nobody),
                "edit_task" to arrayOf<Pair<String, Any?>>("id" to nobody, "title" to "x"),
                "delete_list" to arrayOf<Pair<String, Any?>>("id" to nobody),
                "delete_step" to arrayOf<Pair<String, Any?>>("step_id" to nobody),
                "edit_habit" to arrayOf<Pair<String, Any?>>("id" to nobody, "title" to "read"),
                "set_focus" to arrayOf<Pair<String, Any?>>("action" to "remove", "focus_id" to nobody),
                "add_task" to arrayOf<Pair<String, Any?>>("title" to "x", "list_id" to nobody),
                "add_task" to arrayOf<Pair<String, Any?>>("title" to "x", "date" to MONDAY.minusDays(1).toString()),
                "add_task" to arrayOf<Pair<String, Any?>>("title" to "x", "steps" to listOf("ok", " ")),
            )
            for ((name, args) in cases) assertFailsWith<Refusal>("$name ${args.toList()}") { tools.call(name, *args) }
            assertEquals(queued, t.rows("SELECT count(*) FROM ps_crud"))
        }
    }

    @Test
    fun `a ticked step and a done task cannot be deleted`() = runBlocking {
        monday().use { t ->
            val tools = writeTools(t.engine)
            tools.call("add_task", "title" to "pack", "date" to MONDAY.toString(), "steps" to listOf("socks"))
            val pack = t.idOf("tasks", "pack")
            t.db.execute("UPDATE subtasks SET done = 1")
            t.db.execute("UPDATE tasks SET completed_at = ?, completed_on = ? WHERE id = ?", listOf("${MONDAY}T09:00:00Z", MONDAY.toString(), pack))
            assertFailsWith<Refusal> { tools.call("delete_step", "step_id" to t.idOf("subtasks", "socks")) }
            assertFailsWith<Refusal> { tools.call("delete_task", "id" to pack) }
            assertEquals(listOf("pack"), t.rows("SELECT title FROM tasks"))
            assertEquals(listOf("socks"), t.rows("SELECT title FROM subtasks"))
        }
    }

    @Test
    fun `an unconfirmed write never says saved, and every call is logged with what was there`() = runBlocking {
        monday().use { t ->
            val tools = writeTools(t.engine)
            tools.call("add_task", "title" to "old title")
            val id = t.idOf("tasks", "old title")
            t.outcome = Outcome.Pending
            val pending = tools.call("delete_task", "id" to id)
            assertEquals("not confirmed yet" to "false", pending.field("status") to pending.field("saved"))
            t.outcome = Outcome.Refused("the server refused it.")
            val refused = tools.call("add_task", "title" to "another")
            assertEquals("refused" to "false", refused.field("status") to refused.field("saved"))
            val log = t.log.recent(10).toString()
            assertTrue("old title" in log && "delete_task" in log && "not confirmed yet" in log, log)
        }
    }

    @Test
    fun `a habit edit keeps its kind, target and days when only the title changes`() = runBlocking {
        monday().use { t ->
            val tools = writeTools(t.engine)
            tools.call("add_habit", "title" to "read", "kind" to "count", "target" to 20, "unit" to "pages", "days" to listOf("mon", "fri"))
            val id = t.idOf("habits", "read")
            tools.call("edit_habit", "id" to id, "title" to "read books")
            assertEquals(listOf("read books|count|20|pages"), t.rows("SELECT title, kind, target, unit FROM habits"))
            assertEquals(1, t.rows("SELECT id FROM habit_schedules").size, "no new schedule version")
        }
    }

    @Test
    fun `a new repeating task's steps are on the series and on today's copy, once each`() = runBlocking {
        monday().use { t ->
            writeTools(t.engine).call("add_task", "title" to "morning", "repeat" to mapOf("type" to "daily"), "steps" to listOf("kanji", "vocab"))
            assertEquals(
                listOf("0|kanji|0", "0|vocab|0", "1|kanji|0", "1|vocab|0"),
                t.rows("SELECT t.repeat_rule IS NOT NULL, s.title, s.done FROM subtasks s JOIN tasks t ON t.id = s.task_id ORDER BY 1, 2"),
            )
        }
    }

    @Test
    fun `a series cannot be left without a start date while the answer says saved`() = runBlocking {
        monday().use { t ->
            val all = writeTools(t.engine)
            val series = all.call("add_task", "title" to "drops", "repeat" to mapOf("type" to "daily")).jsonObject.getValue("id").jsonPrimitive.content
            val before = t.rows("SELECT count(*) FROM ps_crud")
            assertFailsWith<Refusal> { all.call("edit_task", "id" to series, "date" to null) }
            assertEquals(before, t.rows("SELECT count(*) FROM ps_crud"))
        }
    }
}
