package app.loopdo.connector

import app.loopdo.client.sync.HttpResult
import app.loopdo.client.sync.PowerSyncDraftStore
import app.loopdo.client.sync.PowerSyncTransaction
import app.loopdo.client.sync.PowerSyncUploadState
import app.loopdo.client.sync.UploadApi
import app.loopdo.client.sync.Uploader
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.Instant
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

    private suspend fun TestEngine.addList(name: String) =
        db.execute("INSERT INTO lists (id, user_id, name) VALUES (?, ?, ?)", listOf(UUID.randomUUID().toString(), user.toString(), name))

    /** The real uploader over the real queue; the server answers each transaction in turn from [answers]. */
    private suspend fun TestEngine.upload(confirmer: QueueConfirmer, vararg answers: HttpResult) {
        val queue = ArrayDeque(answers.toList())
        val api = object : UploadApi {
            override suspend fun upload(body: JsonObject) = queue.removeFirst()
        }
        val uploader = Uploader(api, PowerSyncDraftStore(db), PowerSyncUploadState(db), confirmer::add, Instant::now)
        while (true) uploader.upload(PowerSyncTransaction(db.getNextCrudTransaction() ?: break))
    }

    private val applied = HttpResult(200, "{}")
    private val refused = HttpResult(422, """{"code":"FOCUS_FULL","opIndex":0}""")

    private fun confirmerTest(block: suspend (TestEngine, QueueConfirmer) -> Unit) = runBlocking {
        TestEngine().use { t ->
            t.db.execute("DELETE FROM ps_crud")
            block(t, QueueConfirmer(t.db, timeout = 300.milliseconds))
        }
    }

    @Test
    fun `a queue that never drains is pending`() = confirmerTest { t, c ->
        val mark = c.mark()
        t.addList("work")
        assertEquals(Outcome.Pending, c.confirm(mark))
    }

    @Test
    fun `an earlier change that gets refused is not blamed on the next one`() = confirmerTest { t, c ->
        t.addList("old") // answered "not confirmed yet" earlier, or made by housekeeping
        val mark = c.mark()
        t.addList("new")
        t.upload(c, refused, applied)
        assertEquals(Outcome.Saved, c.confirm(mark))
        val late = c.takeLate()
        assertTrue(late.size == 1 && "focus" in late.single(), "$late")
        assertEquals(emptyList(), c.takeLate(), "heard once")
    }

    @Test
    fun `a change is refused when any of its own transactions is, and that is not heard twice`() = confirmerTest { t, c ->
        val mark = c.mark()
        t.addList("a")
        t.addList("b")
        t.upload(c, applied, refused)
        val outcome = c.confirm(mark)
        assertTrue(outcome is Outcome.Refused && "focus" in outcome.why, "$outcome")
        assertEquals(emptyList(), c.takeLate())
    }

    @Test
    fun `a late refusal is told with the next answer, read or write, once`() = runBlocking {
        TestEngine().use { t ->
            val all = tools(t.engine, write = true)
            t.late += "the server refused a change (X), so it was undone."
            val read = all.call("list_lists").jsonObject
            assertTrue("(X)" in read.getValue("refused_since_last_answer").toString(), "$read")
            assertTrue("refused_since_last_answer" !in all.call("list_lists").jsonObject)
            t.late += "the server refused a change (Y), so it was undone."
            val write = all.call("save_list", "name" to "home").jsonObject
            assertTrue("(Y)" in write.getValue("refused_since_last_answer").toString(), "$write")
            assertEquals("saved", write.getValue("status").jsonPrimitive.content)
            assertEquals(2, t.log.recent(10).count { it.getValue("tool").jsonPrimitive.content == "late_refusal" })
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
