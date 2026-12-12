package app.loopdo.connector

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import app.loopdo.client.files.FileAnchorStore
import app.loopdo.client.tasks.STOPPED
import app.loopdo.client.files.LinuxDeviceClocks
import app.loopdo.client.journal.JournalActions
import app.loopdo.client.sync.KtorUploadApi
import app.loopdo.client.sync.LoopDoConnector
import app.loopdo.client.sync.LoopDoSchema
import app.loopdo.client.sync.PowerSyncDraftStore
import app.loopdo.client.sync.PowerSyncUploadState
import app.loopdo.client.sync.Uploader
import app.loopdo.client.time.TrustedClock
import app.loopdo.client.today.TodayData
import app.loopdo.shared.day.dateResolver
import app.loopdo.shared.day.settingsAt
import com.powersync.DatabaseDriverFactory
import com.powersync.PowerSyncDatabase
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.time.Instant
import java.io.File
import java.nio.file.Files
import java.time.DayOfWeek
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The real API and sync, with the TEST USER only (never the owner). Run with -Ploopdo.live=1. */
class LiveTest {
    private suspend fun start(dir: File): Live {
        val live = Live(dir, UUID.fromString(LiveTestUser.userId))
        if (!live.restore()) live.auth.signIn(LiveTestUser.email, LiveTestUser.password).getOrThrow()
        live.start()
        withTimeout(90_000) { while (!live.sync.ready()) delay(300) }
        return live
    }

    private fun JsonElement.field(k: String) = jsonObject[k]?.jsonPrimitive?.content

    @Test
    fun `changes reach the server and a second copy, a restart syncs again, a server refusal is reported`() = runBlocking {
        LiveTestUser.assumeLive()
        val dirA = Files.createTempDirectory("loopdo-c1").toFile()
        val dirB = Files.createTempDirectory("loopdo-c2").toFile()
        // They hold the test account's session: never left behind, pass or fail.
        Runtime.getRuntime().addShutdownHook(Thread { dirA.deleteRecursively(); dirB.deleteRecursively() })
        val tag = UUID.randomUUID().toString().take(5)
        var a = start(dirA)
        val tools = tools(a.engine, write = true)
        suspend fun saved(name: String, vararg args: Pair<String, Any?>): JsonElement =
            tools.call(name, *args).also { assertEquals("saved", it.field("status"), "$name: $it") }

        // Leftovers of an earlier run that stopped half way (the test user's rows only, by their test names).
        suspend fun ids(sql: String) = a.engine.db.getAll(sql) { it.getString(0)!! }
        ids("SELECT id FROM tasks WHERE title LIKE 'drops %' AND repeat_rule IS NOT NULL AND generated_through IS NOT '$STOPPED'").forEach { saved("stop_repeating", "series_id" to it) }
        ids("SELECT id FROM tasks WHERE title LIKE 'drops %' AND repeat_rule IS NULL AND completed_at IS NULL").forEach { saved("delete_task", "id" to it) }
        ids("SELECT id FROM lists WHERE name LIKE 'conn %'").forEach { saved("delete_list", "id" to it) }
        ids("SELECT id FROM habits WHERE title LIKE 'conn %' AND archived_on IS NULL AND deleted_at IS NULL").forEach { saved("archive_habit", "id" to it) }

        val list = saved("save_list", "name" to "conn $tag").field("id")!!
        val series = saved("add_task", "title" to "drops $tag", "list_id" to list, "repeat" to mapOf("type" to "daily"), "steps" to listOf("left eye"), "skip_if_missed" to true).field("id")!!
        val habit = saved("add_habit", "title" to "conn $tag").field("id")!!

        val b = start(dirB)
        withTimeout(60_000) {
            while ("drops $tag" !in tools(b.engine, false).call("list_tasks", "list_id" to list).toString()) delay(500)
        }
        assertTrue("left eye" in tools(b.engine, false).call("list_tasks", "list_id" to list).toString())
        b.close()

        // A stamp that is not the copy's own day: the app allows the local write, the server refuses it.
        val open = a.engine.db.get("SELECT id FROM tasks WHERE template_id = ? ORDER BY occurrence_date DESC", listOf(series)) { it.getString(0)!! }
        val (_, outcome) = a.engine.write { a.engine.db.execute("UPDATE tasks SET skipped_on = '2000-01-01' WHERE id = ?", listOf(open)) }
        assertTrue(outcome is Outcome.Refused, "$outcome")

        // The same data folder again: the saved session and local copy come back and count as synced.
        a.close()
        // The same saved session, but a connector told to serve someone else: it must not sync at all.
        val other = Live(dirA, UUID.randomUUID())
        assertFailsWith<IllegalStateException> { other.start() }
        assertFalse(other.sync.ready())
        assertTrue("signed out" in other.sync.notReady())
        other.close()
        a = start(dirA)
        val again = tools(a.engine, write = true)
        assertTrue("drops $tag" in again.call("list_tasks", "list_id" to list).toString())
        if (a.engine.date().dayOfWeek !in setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY)) {
            assertFailsWith<Refusal> { again.call("set_focus", "action" to "add", "item_id" to habit) }
        }

        // tidy: the test user's rows only
        suspend fun tidy(name: String, vararg args: Pair<String, Any?>) = assertEquals("saved", again.call(name, *args).field("status"), name)
        tidy("stop_repeating", "series_id" to series)
        a.engine.db.getAll("SELECT id FROM tasks WHERE title = ? AND repeat_rule IS NULL AND completed_at IS NULL", listOf("drops $tag")) { it.getString(0)!! }
            .forEach { tidy("delete_task", "id" to it) }
        tidy("delete_list", "id" to list)
        tidy("archive_habit", "id" to habit)
        a.engine.write { a.engine.habits.hideHabit(UUID.fromString(habit)) }
        a.close()
    }

    @Test
    fun `the journal is never sent to the connector, not even to its disk`() = runBlocking {
        LiveTestUser.assumeLive()
        val dirs = listOf("app", "conn").map { Files.createTempDirectory("loopdo-c-$it").toFile() }
        Runtime.getRuntime().addShutdownHook(Thread { dirs.forEach { it.deleteRecursively() } })
        val (appDir, connDir) = dirs
        val marker = "journal-marker-" + UUID.randomUUID()

        // A normal app (everything syncs) writes a journal line. It needs a signed-in session: borrow a connector's.
        val signIn = start(Files.createTempDirectory(appDir.toPath(), "s").toFile())
        val app = PowerSyncDatabase(DatabaseDriverFactory(), LoopDoSchema.schema, dbFilename = "app.db", dbDirectory = appDir.path)
        val http = HttpClient(OkHttp)
        val uploader = Uploader(KtorUploadApi(http) { signIn.auth.freshToken() }, PowerSyncDraftStore(app), PowerSyncUploadState(app), { error("refused: ${it.code}") }, Instant::now)
        app.connect(LoopDoConnector(signIn.auth, uploader))
        val today = TodayData(app)
        withTimeout(90_000) { while (app.currentStatus.lastSyncedAt == null || today.versionsNow().isEmpty()) delay(300) }
        val clocks = LinuxDeviceClocks()
        val journal = JournalActions(
            app, TrustedClock(clocks, FileAnchorStore(File(appDir, "anchor.json"))),
            dateAt = { t -> dateResolver(today.versionsNow())(t) },
            settingsAt = { t -> settingsAt(today.versionsNow(), t) },
            userId = { UUID.fromString(LiveTestUser.userId) },
        )
        val date = dateResolver(today.versionsNow())(Instant.now())
        journal.addLines(date, marker)
        withTimeout(60_000) { while (app.get("SELECT count(*) FROM ps_crud") { it.getLong(0)!! } > 0) delay(300) }

        val connector = start(connDir)
        for (table in listOf("journal_entries", "journal_lines", "journal_photos")) {
            assertEquals(0L, connector.engine.db.get("SELECT count(*) FROM $table") { it.getLong(0)!! }, table)
        }
        // The rest did arrive.
        assertTrue(connector.engine.db.get("SELECT count(*) FROM day_settings_versions") { it.getLong(0)!! } > 0)
        connector.close()
        val onDisk = connDir.walk().filter { it.isFile }.any { marker in it.readBytes().toString(Charsets.ISO_8859_1) }
        assertFalse(onDisk, "the journal text is in the connector's files")

        // tidy: the test user's line
        app.getAll("SELECT id FROM journal_lines WHERE text LIKE 'journal-marker-%' AND deleted_at IS NULL") { it.getString(0)!! }
            .forEach { journal.deleteLine(date, it) }
        withTimeout(60_000) { while (app.get("SELECT count(*) FROM ps_crud") { it.getLong(0)!! } > 0) delay(300) }
        app.disconnect(); app.close(); http.close(); signIn.close()
    }
}
