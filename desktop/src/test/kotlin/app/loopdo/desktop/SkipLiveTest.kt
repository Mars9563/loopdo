package app.loopdo.desktop

import app.loopdo.client.auth.AuthState
import app.loopdo.client.tasks.TaskDraft
import app.loopdo.shared.task.RepeatRule
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

/** M12 #1 (TEST USER, never the owner): the skip switch and stamps survive the real API and reach a second device; a wrong stamp is refused. */
class SkipLiveTest {
    private suspend fun start(dir: File): DesktopGraph {
        val g = DesktopGraph(dir)
        if (g.auth.session.first { it !is AuthState.Loading } !is AuthState.SignedIn) g.auth.signIn(LiveTestUser.email, LiveTestUser.password)
        withTimeout(20_000) { g.auth.session.first { it is AuthState.SignedIn } }
        withTimeout(60_000) { g.sync.db.currentStatus.asFlow().first { it.hasSynced == true } }
        withTimeout(30_000) { while (g.anchorStore.current() == null) delay(300) }
        return g
    }
    private suspend fun DesktopGraph.idle() = withTimeout(90_000) { while (sync.db.get("SELECT count(*) FROM ps_crud") { it.getLong(0)!! } > 0) delay(400) }
    private suspend fun DesktopGraph.stamps(title: String) =
        sync.db.getAll("SELECT occurrence_date, coalesce(skipped_on, '-') FROM tasks WHERE title = ? AND template_id IS NOT NULL ORDER BY occurrence_date", listOf(title)) { it.getString(0)!! to it.getString(1)!! }

    @Test
    fun `a skip series and its stamps reach the server and a second device, a wrong stamp is refused`() = runBlocking {
        LiveTestUser.assumeLive()
        val a = start(Files.createTempDirectory("loopdo-s1").toFile())
        val tag = UUID.randomUUID().toString().take(5)
        val title = "skip drops $tag"
        val today = a.today()
        val series = a.taskActions.saveTask(null, TaskDraft(title, null, today.minusDays(3), null, null, RepeatRule.Daily, skipIfMissed = true))
        a.idle()
        val expected = (3 downTo 0L).map { today.minusDays(it).toString() to (if (it == 0L) "-" else today.minusDays(it).toString()) }
        assertEquals(expected, a.stamps(title), "the first device stamped every finished day with its own day, not today")
        assertEquals(emptyList(), a.sync.db.getAll("SELECT reason FROM drafts") { it.getString(0)!! }, "the server refused nothing")

        val b = start(Files.createTempDirectory("loopdo-s2").toFile())
        withTimeout(45_000) { while (b.stamps(title) != expected) delay(300) }
        assertEquals(1L, b.sync.db.get("SELECT skip_if_missed FROM tasks WHERE id = ?", listOf(series.toString())) { it.getLong(0)!! }, "the switch reached the second device")

        // A stamp that is not the copy's own day is refused by the API (the local write is allowed, the upload is not).
        val open = a.sync.db.get("SELECT id FROM tasks WHERE title = ? AND occurrence_date = ?", listOf(title, today.toString())) { it.getString(0)!! }
        a.sync.db.execute("UPDATE tasks SET skipped_on = ? WHERE id = ?", listOf(today.minusDays(40).toString(), open))
        a.idle()
        withTimeout(30_000) { while (a.sync.db.get("SELECT count(*) FROM drafts") { it.getLong(0)!! } == 0L) delay(300) }
        assertEquals("-", b.sync.db.get("SELECT coalesce(skipped_on, '-') FROM tasks WHERE id = ?", listOf(open)) { it.getString(0)!! }, "the server kept no wrong stamp")

        // tidy: the test user's rows only
        a.taskActions.stopRepeating(series); a.idle()
        listOf(a, b).forEach { it.sync.db.disconnect(); it.sync.db.close(); it.scope.cancel() }
    }
}
