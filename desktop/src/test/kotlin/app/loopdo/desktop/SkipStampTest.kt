package app.loopdo.desktop

import app.loopdo.client.tasks.TaskActions
import app.loopdo.client.tasks.TaskDraft
import app.loopdo.client.time.AnchorStore
import app.loopdo.client.time.DeviceClocks
import app.loopdo.client.time.EvidenceFactory
import app.loopdo.client.time.SignedAnchor
import app.loopdo.client.time.TrustedClock
import app.loopdo.desktop.sync.openDatabase
import app.loopdo.shared.day.DaySettings
import app.loopdo.shared.day.loopDoDate
import app.loopdo.shared.task.RepeatRule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * M12 #1 "skip if missed": the switch lives on the series (skip_if_missed) and a day that ended untouched is stamped on its
 * copy (skipped_on = its due day), permanently. The real actions on a real local PowerSync database. LoopDo today = 12 dec 2026.
 */
class SkipStampTest {
    private val ist = DaySettings(ZoneId.of("Asia/Kolkata"), LocalTime.of(4, 0))
    private var now = Instant.parse("2026-12-12T09:00:00Z")
    private val clocks = object : DeviceClocks {
        override fun wallClock() = now
        private var e = 1L
        override fun elapsedRealtimeMs() = e++
        override fun bootCount() = 3
        override fun networkTime() = now
    }
    private val anchors = object : AnchorStore { override fun current(): SignedAnchor? = null; override fun save(a: SignedAnchor) = Unit }
    private val dir = Files.createTempDirectory("loopdo-skip").toFile()
    private val db = openDatabase(dir)
    private lateinit var tasks: TaskActions
    private val dec = { d: Int -> LocalDate.of(2026, 12, d) }

    @Before fun setUp() {
        val user = UUID.randomUUID()
        tasks = TaskActions(db, { user }, { loopDoDate(it, ist) }, TrustedClock(clocks, anchors), EvidenceFactory(clocks, anchors))
    }
    @After fun tearDown() = runBlocking { db.close(); dir.deleteRecursively(); Unit }

    private fun draft(title: String, due: LocalDate, repeat: RepeatRule? = RepeatRule.Daily, skip: Boolean = false) =
        TaskDraft(title, null, due, null, null, repeat, skipIfMissed = skip)

    /** Each copy's day -> its stamp (or null), for the series [t]. */
    private suspend fun stamps(t: UUID): Map<String, String?> =
        db.getAll("SELECT occurrence_date, skipped_on FROM tasks WHERE template_id = ? ORDER BY occurrence_date", listOf(t.toString())) { it.getString(0)!! to it.getString(1) }.toMap()
    private suspend fun flag(t: UUID): Long? = db.get("SELECT skip_if_missed FROM tasks WHERE id = ?", listOf(t.toString())) { it.getLong(0) ?: -1L }.takeIf { it >= 0 }

    @Test fun `past open days of a skip series are stamped with their own day, today is not`() = runBlocking {
        val t = tasks.saveTask(null, draft("lipoma drops", dec(9), skip = true))
        assertEquals(1L, flag(t))
        assertEquals(mapOf("2026-12-09" to "2026-12-09", "2026-12-10" to "2026-12-10", "2026-12-11" to "2026-12-11", "2026-12-12" to null), stamps(t))
    }

    @Test fun `a series without the switch is never stamped and its flag stays null`() = runBlocking {
        val t = tasks.saveTask(null, draft("water plants", dec(9)))
        assertNull(flag(t))
        assertEquals(setOf<String?>(null), stamps(t).values.toSet())
    }

    @Test fun `running the pass again changes nothing, and the next day stamps yesterday`() = runBlocking {
        val t = tasks.saveTask(null, draft("drops", dec(11), skip = true))
        tasks.ensureInstances(dec(12)); tasks.ensureInstances(dec(12))
        assertEquals(mapOf("2026-12-11" to "2026-12-11", "2026-12-12" to null), stamps(t))
        now = Instant.parse("2026-12-13T09:00:00Z")
        tasks.ensureInstances(dec(13))
        assertEquals(mapOf("2026-12-11" to "2026-12-11", "2026-12-12" to "2026-12-12", "2026-12-13" to null), stamps(t))
    }

    @Test fun `a ticked copy is never stamped`() = runBlocking {
        val t = tasks.saveTask(null, draft("drops", dec(12), skip = true))
        db.execute("UPDATE tasks SET completed_at = ?, completed_on = ? WHERE template_id = ? AND occurrence_date = ?", listOf("2026-12-12T09:00:00Z", "2026-12-12", t.toString(), "2026-12-12"))
        now = Instant.parse("2026-12-13T09:00:00Z")
        tasks.ensureInstances(dec(13))
        assertEquals(mapOf("2026-12-12" to null, "2026-12-13" to null), stamps(t))
    }

    @Test fun `turning the switch on stamps the existing pile at once, turning it off stamps nothing new`() = runBlocking {
        val t = tasks.saveTask(null, draft("drops", dec(9)))
        assertEquals(setOf<String?>(null), stamps(t).values.toSet())
        tasks.editSeries(t, draft("drops", dec(9), skip = true))
        assertEquals(mapOf("2026-12-09" to "2026-12-09", "2026-12-10" to "2026-12-10", "2026-12-11" to "2026-12-11", "2026-12-12" to null), stamps(t))
        tasks.editSeries(t, draft("drops", dec(9), skip = false))
        assertNull(flag(t))
        now = Instant.parse("2026-12-13T09:00:00Z")
        tasks.ensureInstances(dec(13))
        assertEquals(mapOf("2026-12-09" to "2026-12-09", "2026-12-10" to "2026-12-10", "2026-12-11" to "2026-12-11", "2026-12-12" to null, "2026-12-13" to null), stamps(t), "old stamps stay; new days are late as usual")
    }

    @Test fun `deleting the series leaves the stamps on its copies`() = runBlocking {
        val t = tasks.saveTask(null, draft("drops", dec(10), skip = true))
        tasks.deleteTask(t)
        val left = db.getAll("SELECT occurrence_date, skipped_on FROM tasks ORDER BY occurrence_date") { it.getString(0)!! to it.getString(1) }
        assertEquals(listOf("2026-12-10" to "2026-12-10", "2026-12-11" to "2026-12-11", "2026-12-12" to null), left)
    }

    @Test fun `a plain overdue task is never stamped`() = runBlocking {
        val id = tasks.saveTask(null, draft("pay rent", dec(8), repeat = null))
        tasks.ensureInstances(dec(12))
        assertEquals("none", db.getAll("SELECT skipped_on FROM tasks WHERE id = ?", listOf(id.toString())) { it.getString(0) ?: "none" }.single())
    }
}
