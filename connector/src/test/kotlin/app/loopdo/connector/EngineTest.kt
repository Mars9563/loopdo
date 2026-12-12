package app.loopdo.connector

import app.loopdo.client.sync.SetAside
import app.loopdo.client.sync.SetAsideNotices
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class EngineTest {
    @Test
    fun `the database opens and takes a row`() = runBlocking {
        TestEngine().use { t ->
            t.db.execute("INSERT INTO lists (id, user_id, name) VALUES (?, ?, ?)", listOf(UUID.randomUUID().toString(), t.user.toString(), "work"))
            assertEquals(listOf("work"), t.rows("SELECT name FROM lists"))
        }
    }

    @Test
    fun `before the day end the date is still the previous day`() = runBlocking {
        TestEngine(now = "2026-03-10T02:00:00Z", dayEnd = "04:00").use { t ->
            assertEquals(LocalDate.of(2026, 3, 9), t.engine.date())
        }
    }

    @Test
    fun `a queue that never drains is pending`() = runBlocking {
        TestEngine().use { t ->
            t.db.execute("INSERT INTO lists (id, user_id, name) VALUES (?, ?, ?)", listOf(UUID.randomUUID().toString(), t.user.toString(), "work"))
            assertEquals(Outcome.Pending, QueueConfirmer(t.db, SetAsideNotices(), timeout = 300.milliseconds).confirm())
        }
    }

    @Test
    fun `an empty queue is saved, a set aside notice is refused in the app's words`() = runBlocking {
        TestEngine().use { t ->
            t.db.execute("DELETE FROM ps_crud")
            val notices = SetAsideNotices()
            val c = QueueConfirmer(t.db, notices, timeout = 300.milliseconds)
            assertEquals(Outcome.Saved, c.confirm())
            notices.add(SetAside("FOCUS_FULL", false))
            val refused = c.confirm()
            assertTrue(refused is Outcome.Refused && "focus" in refused.why, "$refused")
            assertEquals(Outcome.Saved, c.confirm(), "a notice is reported once")
        }
    }

    @Test
    fun `an app rule becomes a refusal and nothing is written`() = runBlocking {
        TestEngine().use { t ->
            val e = assertFailsWith<Refusal> { t.engine.write { t.engine.tasks.saveList(null, "  ") } }
            assertEquals("type a name first.", e.message)
            assertEquals(emptyList(), t.rows("SELECT name FROM lists"))
        }
    }

    @Test
    fun `the change log is newest first, survives reopening and skips a broken line`() {
        TestEngine().use { t ->
            val file = File(t.dir, "log.jsonl")
            ChangeLog(file).add("add_task", JsonObject(mapOf("title" to JsonPrimitive("a"))), "saved", null)
            file.appendText("{broken\n")
            ChangeLog(file).add("delete_task", JsonObject(emptyMap()), "saved", JsonPrimitive("row"))
            assertEquals(listOf("delete_task", "add_task"), ChangeLog(file).recent(10).map { it.getValue("tool").jsonPrimitive.content })
            assertEquals(1, ChangeLog(file).recent(1).size)
        }
    }

    @Test
    fun `when it cannot act it says why, not always that it is syncing`() = kotlinx.coroutines.runBlocking {
        TestEngine().use { t ->
            t.syncedAt = null
            t.notReady = "signed out. sign it in again."
            for ((tool, args) in listOf("get_today" to emptyArray<Pair<String, Any?>>(), "add_task" to arrayOf<Pair<String, Any?>>("title" to "x"))) {
                val r = kotlin.test.assertFailsWith<Refusal> { tools(t.engine, write = true).call(tool, *args) }
                kotlin.test.assertEquals("signed out. sign it in again.", r.message, tool)
            }
        }
    }
}
