package app.loopdo.connector

import app.loopdo.client.habits.HabitDraft
import app.loopdo.client.tasks.TaskDraft
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.Recurrence
import app.loopdo.shared.task.RepeatRule
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

// The app's own query keeps ticked tasks for a few REAL days, so these tests run on today's date.
private val TODAY: LocalDate = LocalDate.now(java.time.ZoneOffset.UTC)
private fun engine() = TestEngine(now = "${TODAY}T12:00:00Z")

suspend fun List<Tool>.call(name: String, vararg args: Pair<String, Any?>): JsonElement =
    first { it.name == name }.call(JsonObject(args.associate { it.first to json(it.second) }))

fun JsonElement.data(): JsonElement = jsonObject.getValue("data")
fun JsonElement.titles(key: String): List<String> = jsonObject.getValue(key).jsonArray.map { it.jsonObject.getValue("title").jsonPrimitive.content }

private fun JsonElement.keys(): List<String> = when (this) {
    is JsonObject -> flatMap { listOf(it.key) + it.value.keys() }
    is JsonArray -> flatMap { it.keys() }
    else -> emptyList()
}

class ReadsTest {
    private fun task(title: String, due: LocalDate?, repeat: RepeatRule? = null, time: LocalTime? = null, skip: Boolean = false) =
        TaskDraft(title, null, due, time, null, repeat, skip)

    private suspend fun TestEngine.tick(title: String, on: LocalDate = TODAY) =
        db.execute("UPDATE tasks SET completed_at = ?, completed_on = ? WHERE title = ? AND repeat_rule IS NULL", listOf("${on}T09:00:00Z", on.toString(), title))

    private suspend fun TestEngine.habit(title: String, count: Int? = null): UUID {
        val id = engine.habits.createHabit(HabitDraft(title, HabitKind.YES_NO, 1, null, 1, Recurrence.DAILY, emptySet(), null))
        if (count != null) db.execute(
            "INSERT INTO habit_logs (id, user_id, habit_id, loopdo_date, count, verified) VALUES (?, ?, ?, ?, ?, 1)",
            listOf(UUID.randomUUID().toString(), user.toString(), id.toString(), TODAY.toString(), count),
        )
        return id
    }

    @Test
    fun `no read answer contains journal text or journal numbers`() = runBlocking {
        engine().use { t ->
            val entry = UUID.randomUUID().toString()
            t.db.execute("INSERT INTO journal_entries (id, user_id, loopdo_date, text, mood) VALUES (?, ?, ?, 'MARKER-XYZ', 5)", listOf(entry, t.user.toString(), TODAY.toString()))
            t.db.execute("INSERT INTO journal_lines (id, user_id, entry_id, stamped_at, text) VALUES (?, ?, ?, ?, 'MARKER-XYZ')", listOf(UUID.randomUUID().toString(), t.user.toString(), entry, "2026-03-10T10:00:00Z"))
            t.engine.tasks.saveTask(null, task("pay rent", TODAY))
            t.habit("stretch", count = 1)
            val tools = readTools(t.engine)
            for (tool in tools) {
                val out = tool.call(JsonObject(emptyMap()))
                assertTrue("MARKER-XYZ" !in out.toString(), "${tool.name}: $out")
                val bad = out.keys().filter { k -> listOf("journal", "mood", "active", "freeze").any { it in k } }
                assertEquals(emptyList(), bad, tool.name)
            }
        }
    }

    @Test
    fun `get_today lists late, due and done, and makes today's repeating copies`() = runBlocking {
        engine().use { t ->
            t.engine.tasks.saveTask(null, task("old bill", TODAY.minusDays(2)))
            t.engine.tasks.saveTask(null, task("call bank", TODAY, time = LocalTime.of(15, 0)))
            t.engine.tasks.saveTask(null, task("kanji deck", TODAY.minusDays(0), repeat = RepeatRule.Daily))
            t.tick("kanji deck")
            val d = readTools(t.engine).call("get_today").data()
            assertEquals(listOf("old bill"), d.titles("late"))
            assertEquals(listOf("call bank", "kanji deck"), d.titles("today"), "open first, ticked after")
            assertEquals("true", d.jsonObject.getValue("today").jsonArray[1].jsonObject.getValue("done").jsonPrimitive.content)
        }
    }

    @Test
    fun `get_done gives ticked tasks and habit counts per day`() = runBlocking {
        engine().use { t ->
            t.engine.tasks.saveTask(null, task("vocab deck", TODAY))
            t.engine.tasks.saveTask(null, task("not done", TODAY))
            t.tick("vocab deck")
            t.habit("stretch", count = 1)
            val day = readTools(t.engine).call("get_done", "from" to TODAY.toString(), "to" to TODAY.toString()).data().jsonArray.single().jsonObject
            assertEquals(TODAY.toString(), day.getValue("date").jsonPrimitive.content)
            assertEquals(listOf("vocab deck"), day.titles("tasks"))
            val h = day.getValue("habits").jsonArray.single().jsonObject
            assertEquals("stretch" to "true", h.getValue("title").jsonPrimitive.content to h.getValue("done").jsonPrimitive.content)
        }
    }

    @Test
    fun `list_tasks gives ids, steps and series, and leaves a skipped copy out`() = runBlocking {
        engine().use { t ->
            val plain = t.engine.tasks.saveTask(null, task("pack bag", TODAY.plusDays(1)))
            t.engine.tasks.addSubtask(plain, "charger")
            val series = t.engine.tasks.saveTask(null, task("eye drops", TODAY.minusDays(2), repeat = RepeatRule.Daily, skip = true))
            val d = readTools(t.engine).call("list_tasks").data().jsonObject
            val tasks = d.getValue("tasks").jsonArray.map { it.jsonObject }
            assertEquals(listOf(TODAY.toString()), tasks.filter { it.getValue("title").jsonPrimitive.content == "eye drops" }.map { it.getValue("date").jsonPrimitive.content }, "past skipped copies are gone")
            val bag = tasks.single { it.getValue("title").jsonPrimitive.content == "pack bag" }
            assertEquals(plain.toString(), bag.getValue("id").jsonPrimitive.content)
            assertEquals("charger", bag.getValue("steps").jsonArray.single().jsonObject.getValue("title").jsonPrimitive.content)
            assertEquals(series.toString(), d.getValue("series").jsonArray.single().jsonObject.getValue("id").jsonPrimitive.content)

            val tomorrow = readTools(t.engine).call("list_tasks", "date" to TODAY.plusDays(1).toString()).data().jsonObject
            assertEquals(listOf("pack bag"), tomorrow.titles("tasks"))
            assertEquals(listOf("eye drops"), tomorrow.titles("series_on_date"))
        }
    }

    @Test
    fun `a date in words and an unknown argument are refused`() = runBlocking {
        engine().use { t ->
            val tools = readTools(t.engine)
            val words = assertFailsWith<Refusal> { tools.call("list_tasks", "date" to "tomorrow") }
            assertTrue("2026-" in words.message!! || "YYYY-MM-DD" in words.message!!, words.message!!)
            val unknown = assertFailsWith<Refusal> { tools.call("list_tasks", "due" to "2026-03-11") }
            assertTrue("due" in unknown.message!!, unknown.message!!)
        }
    }

    @Test
    fun `before the first sync every read says so`() = runBlocking {
        engine().use { t ->
            t.syncedAt = null
            for (tool in readTools(t.engine)) {
                if (tool.name == "recent_changes") continue
                assertFailsWith<Refusal>(tool.name) { tool.call(JsonObject(emptyMap())) }
            }
        }
    }

    @Test
    fun `a list's open count is what get_today shows for it, a missed series counted once`() = runBlocking {
        engine().use { t ->
            val home = t.engine.tasks.saveList(null, "home")
            t.engine.tasks.saveTask(null, TaskDraft("call bank", null, TODAY.minusDays(4), null, home, RepeatRule.Daily, false))
            t.engine.tasks.saveTask(null, TaskDraft("fix tap", null, null, null, home, null, false))
            val tools = readTools(t.engine)
            val shown = tools.call("get_today").data().jsonObject.getValue("lists").jsonArray.single().jsonObject.getValue("tasks").jsonArray
            val count = tools.call("list_lists").data().jsonArray.single().jsonObject.getValue("open").jsonPrimitive.content.toInt()
            assertEquals(shown.size, count)
            assertEquals(3, count, "the late copy (missed 3), today's copy and the plain task")
        }
    }
}
