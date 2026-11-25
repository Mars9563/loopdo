package app.loopdo.desktop

import app.loopdo.client.tasks.STOPPED
import app.loopdo.client.tasks.TaskActions
import app.loopdo.client.tasks.TaskDraft
import app.loopdo.client.time.AnchorStore
import app.loopdo.client.time.DeviceClocks
import app.loopdo.client.time.EvidenceFactory
import app.loopdo.client.time.SignedAnchor
import app.loopdo.client.time.TrustedClock
import app.loopdo.client.today.Actions
import app.loopdo.desktop.sync.openDatabase
import app.loopdo.shared.day.DaySettings
import app.loopdo.shared.day.loopDoDate
import app.loopdo.shared.task.RepeatRule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import java.nio.file.Files
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * M11: editing changes the row you opened and never makes a twin (owner, 2026-11-25). The real actions on a real local
 * PowerSync database; nothing syncs, so every queued upload can be read. LoopDo today = sat 21 nov 2026.
 */
class TaskEditRulesTest {
    private val ist = DaySettings(ZoneId.of("Asia/Kolkata"), LocalTime.of(4, 0))
    private var now = Instant.parse("2026-11-21T09:00:00Z")
    private val clocks = object : DeviceClocks {
        override fun wallClock() = now
        private var e = 1L
        override fun elapsedRealtimeMs() = e++
        override fun bootCount() = 3
        override fun networkTime() = now
    }
    private val anchors = object : AnchorStore { override fun current(): SignedAnchor? = null; override fun save(a: SignedAnchor) = Unit }
    private val dir = Files.createTempDirectory("loopdo-edit").toFile()
    private val db = openDatabase(dir)
    private lateinit var tasks: TaskActions
    private lateinit var actions: Actions
    private val today = LocalDate.of(2026, 11, 21)
    private fun nov(d: Int) = LocalDate.of(2026, 11, d)

    @Before fun setUp() {
        val user = UUID.randomUUID()
        val clock = TrustedClock(clocks, anchors); val ev = EvidenceFactory(clocks, anchors)
        tasks = TaskActions(db, { user }, { loopDoDate(it, ist) }, clock, ev)
        actions = Actions(db, clock, ev, { loopDoDate(it, ist) }, { user })
    }
    @After fun tearDown() = runBlocking { db.close(); dir.deleteRecursively(); Unit }

    private data class Row(val id: UUID, val title: String, val due: String?, val time: String?, val repeat: String?, val template: UUID?, val occurrence: String?, val done: Boolean, val through: String?, val list: String?)
    private suspend fun rows() = db.getAll("SELECT id, title, due_date, due_time, repeat_rule, template_id, occurrence_date, completed_at IS NOT NULL, generated_through, list_id FROM tasks ORDER BY sort_order") {
        Row(UUID.fromString(it.getString(0)!!), it.getString(1)!!, it.getString(2), it.getString(3), it.getString(4), it.getString(5)?.let(UUID::fromString), it.getString(6), it.getLong(7) == 1L, it.getString(8), it.getString(9))
    }
    private suspend fun row(id: UUID) = rows().single { it.id == id }
    private suspend fun series() = rows().filter { it.repeat != null }
    private suspend fun copies(t: UUID) = rows().filter { it.template == t }.sortedBy { it.occurrence }
    private suspend fun copyOn(t: UUID, d: LocalDate) = copies(t).single { it.occurrence == d.toString() }
    private suspend fun refusal(block: suspend () -> Unit) = runCatching { block() }.exceptionOrNull()?.message
    private fun draft(title: String, due: LocalDate? = today, repeat: RepeatRule? = null, time: LocalTime? = null, list: UUID? = null, notes: String? = null) = TaskDraft(title, notes, due, time, list, repeat)
    private val weekly = RepeatRule.Weekly(setOf(DayOfWeek.SATURDAY))

    // --- Q2: a repeat on a plain task makes it the first copy --------------------------------------------------

    @Test fun `a plain task set to repeat becomes the first copy of one series`() = runBlocking {
        val id = tasks.saveTask(null, draft("gym"))
        tasks.addSubtask(id, "bag")
        tasks.saveTask(id, draft("gym", repeat = RepeatRule.Daily))
        assertEquals(2, rows().size, "the task and its series")
        val s = series().single()
        assertEquals(s.id, row(id).template, "the editor finds the repeat again")
        assertEquals("2026-11-21", row(id).occurrence)
        assertNull(row(id).repeat)
        assertEquals("2026-11-21", s.due)
        tasks.ensureInstances(today)
        assertEquals(1, copies(s.id).size, "today isn't made twice")
        tasks.ensureInstances(nov(22))
        assertEquals(listOf("2026-11-21", "2026-11-22"), copies(s.id).map { it.occurrence })
        val tomorrow = copyOn(s.id, nov(22))
        assertEquals(1L, db.get("SELECT count(*) FROM subtasks WHERE task_id = ?", listOf(tomorrow.id.toString())) { it.getLong(0)!! }, "the next copies get its steps")
    }

    @Test fun `a ticked task set to repeat stays ticked as the first copy`() = runBlocking {
        val id = tasks.saveTask(null, draft("gym"))
        actions.completeTask(id)
        tasks.saveTask(id, draft("gym 6pm", repeat = RepeatRule.Daily))
        assertEquals(2, rows().size)
        assertEquals(true, row(id).done)
        assertEquals("gym 6pm", row(id).title)
        tasks.ensureInstances(nov(22))
        assertEquals(listOf(true, false), copies(series().single().id).map { it.done })
    }

    @Test fun `a ticked task without a date repeats from the day it was done`() = runBlocking {
        val id = tasks.saveTask(null, draft("stretch", due = null))
        actions.completeTask(id)
        tasks.saveTask(id, draft("stretch", due = null, repeat = RepeatRule.Daily))
        assertEquals("2026-11-21", row(id).occurrence)
        assertNull(row(id).due)
    }

    @Test fun `an open task without a date needs one before it repeats`() = runBlocking {
        val id = tasks.saveTask(null, draft("stretch", due = null))
        assertEquals("pick a date for the first one.", refusal { tasks.saveTask(id, draft("stretch", due = null, repeat = RepeatRule.Daily)) })
        assertEquals(1, rows().size)
    }

    @Test fun `a late task set to daily makes no extra late copies`() = runBlocking {
        val id = tasks.saveTask(null, draft("water", due = nov(18)))
        tasks.saveTask(id, draft("water", due = nov(18), repeat = RepeatRule.Daily))
        assertEquals(listOf("2026-11-18", "2026-11-21"), copies(series().single().id).map { it.occurrence })
    }

    @Test fun `a future task set to weekly is the first one and nothing comes before it`() = runBlocking {
        val id = tasks.saveTask(null, draft("review", due = nov(28)))
        tasks.saveTask(id, draft("review", due = nov(28), repeat = weekly))
        tasks.ensureInstances(nov(28))
        val s = series().single()
        assertEquals(listOf("2026-11-28"), copies(s.id).map { it.occurrence })
        tasks.ensureInstances(LocalDate.of(2026, 12, 5))
        assertEquals(listOf("2026-11-28", "2026-12-05"), copies(s.id).map { it.occurrence })
    }

    @Test fun `a copy of a stopped series can repeat again`() = runBlocking {
        val t = tasks.saveTask(null, draft("gym", repeat = RepeatRule.Daily))
        val copy = copyOn(t, today).id
        tasks.stopRepeating(t)
        tasks.saveTask(copy, draft("gym", repeat = weekly))
        val fresh = series().single { it.through != STOPPED.toString() }
        assertEquals(fresh.id, row(copy).template)
    }

    // --- Q1 + Q3: "this and future" in place -------------------------------------------------------------------

    @Test fun `this and future changes the same series and leaves no rows behind`() = runBlocking {
        val t = tasks.saveTask(null, draft("gym", due = nov(19), repeat = RepeatRule.Daily))
        actions.completeTask(copyOn(t, nov(19)).id)
        val ids = rows().map { it.id }
        val opened = copyOn(t, today).id
        repeat(3) { n -> assertEquals(t, tasks.editSeries(t, draft("gym $n", repeat = RepeatRule.Daily, time = LocalTime.of(18, 0), notes = "bag"), opened)) }
        assertEquals(ids, rows().map { it.id }, "three edits, the same rows")
        assertEquals("gym 2", row(t).title)
        assertEquals(listOf("gym", "gym", "gym 2"), copies(t).map { it.title }, "past copies keep their name")
        assertEquals("18:00", row(opened).time)
        assertEquals(1, series().size)
        tasks.ensureInstances(nov(22))
        assertEquals("gym 2", copyOn(t, nov(22)).title)
    }

    @Test fun `a ticked copy gets the new name but keeps its tick, date and time`() = runBlocking {
        val t = tasks.saveTask(null, draft("gym", repeat = RepeatRule.Daily))
        val opened = copyOn(t, today).id
        actions.completeTask(opened)
        val list = tasks.saveList(null, "health")
        tasks.editSeries(t, draft("gym 6pm", repeat = RepeatRule.Daily, time = LocalTime.of(18, 0), list = list), opened)
        assertEquals(2, rows().size)
        val c = row(opened)
        assertEquals(listOf("gym 6pm", "2026-11-21", null, true, list.toString()), listOf(c.title, c.due, c.time, c.done, c.list))
        assertEquals("18:00", row(t).time)
        assertEquals("it's done, so its date stays. reopen it first.", refusal { tasks.editSeries(t, draft("gym", due = nov(25), repeat = RepeatRule.Daily), opened) })
    }

    @Test fun `new days take effect from today, the past makes nothing new`() = runBlocking {
        val t = tasks.saveTask(null, draft("review", due = nov(16), repeat = RepeatRule.Weekly(setOf(DayOfWeek.MONDAY))))
        tasks.editSeries(t, draft("review", due = nov(16), repeat = RepeatRule.Daily)) // opened from REPEATING
        assertEquals(listOf("2026-11-16", "2026-11-21"), copies(t).map { it.occurrence })
    }

    @Test fun `the opened copy stays when its day leaves the repeat, another open one of today goes`() = runBlocking {
        val t = tasks.saveTask(null, draft("gym", repeat = RepeatRule.Daily))
        val opened = copyOn(t, today).id
        tasks.editSeries(t, draft("gym", repeat = RepeatRule.Weekly(setOf(DayOfWeek.SUNDAY))), opened)
        assertEquals("2026-11-21", row(opened).due)
        val u = tasks.saveTask(null, draft("read", repeat = RepeatRule.Daily))
        tasks.editSeries(u, draft("read", due = today, repeat = RepeatRule.Weekly(setOf(DayOfWeek.SUNDAY)))) // from REPEATING
        assertEquals(emptyList(), copies(u))
        tasks.ensureInstances(nov(22))
        assertEquals(listOf("2026-11-22"), copies(u).map { it.occurrence })
    }

    @Test fun `a first copy off the repeat's days survives a rename`() = runBlocking {
        val id = tasks.saveTask(null, draft("review", due = today)) // a saturday
        tasks.saveTask(id, draft("review", repeat = RepeatRule.Weekly(setOf(DayOfWeek.MONDAY))))
        val t = series().single().id
        tasks.editSeries(t, draft("weekly review", due = today, repeat = RepeatRule.Weekly(setOf(DayOfWeek.MONDAY))))
        assertEquals("weekly review", row(id).title)
        tasks.editSeries(t, draft("weekly review", due = today, repeat = RepeatRule.Weekly(setOf(DayOfWeek.TUESDAY)))) // it never was on a repeat day
        assertEquals(1, copies(t).size)
    }

    @Test fun `a late copy opened with this and future is changed too`() = runBlocking {
        val t = tasks.saveTask(null, draft("gym", due = nov(18), repeat = RepeatRule.Daily))
        tasks.editSeries(t, draft("gym 6pm", due = nov(19), repeat = RepeatRule.Daily), copyOn(t, nov(19)).id)
        assertEquals(listOf("gym", "gym 6pm", "gym 6pm", "gym 6pm"), copies(t).map { it.title }, "the one opened and every one after it")
    }

    @Test fun `every n days keeps its rhythm when a copy is renamed`() = runBlocking {
        val t = tasks.saveTask(null, draft("plants", due = nov(20), repeat = RepeatRule.EveryNDays(3, nov(20))))
        val late = copyOn(t, nov(20)).id
        tasks.editSeries(t, draft("the plants", due = nov(20), repeat = RepeatRule.EveryNDays(3, today)), late)
        tasks.ensureInstances(nov(26))
        assertEquals(listOf("2026-11-20", "2026-11-23", "2026-11-26"), copies(t).map { it.occurrence })
    }

    @Test fun `never on a copy ends the series and keeps the copy you opened`() = runBlocking {
        val id = tasks.saveTask(null, draft("review", due = nov(28)))
        tasks.saveTask(id, draft("review", due = nov(28), repeat = weekly))
        val t = series().single().id
        tasks.editSeries(t, draft("one review", due = nov(28), repeat = null), id)
        assertEquals("one review", row(id).title)
        assertEquals(STOPPED.toString(), row(t).through)
        tasks.ensureInstances(LocalDate.of(2026, 12, 31))
        assertEquals(1, copies(t).size)
    }

    @Test fun `a series stopped meanwhile says so`() = runBlocking {
        val t = tasks.saveTask(null, draft("gym", repeat = RepeatRule.Daily))
        tasks.stopRepeating(t)
        assertEquals("it doesn't repeat any more. close it, open it again and set the repeat.", refusal { tasks.editSeries(t, draft("gym", repeat = RepeatRule.Daily), copyOn(t, today).id) })
    }

    @Test fun `a first one set for later can't start the series earlier`() = runBlocking {
        val id = tasks.saveTask(null, draft("review", due = nov(28)))
        tasks.saveTask(id, draft("review", due = nov(28), repeat = weekly))
        val t = series().single().id
        assertNotNull(refusal { tasks.editSeries(t, draft("review", due = today, repeat = RepeatRule.Daily)) })
        assertEquals(nov(28).toString(), row(t).due)
    }

    // --- "this one" and quick moves ----------------------------------------------------------------------------

    @Test fun `this one changes only that copy and refuses a changed repeat`() = runBlocking {
        val t = tasks.saveTask(null, draft("gym", repeat = RepeatRule.Daily))
        val c = copyOn(t, today).id
        tasks.saveTask(c, draft("gym, short", repeat = RepeatRule.Daily))
        assertEquals("gym", row(t).title)
        val no = "the repeat belongs to the whole series. choose \"this and future\" to change it."
        assertEquals(no, refusal { tasks.saveTask(c, draft("x", repeat = weekly)) })
        assertEquals(no, refusal { tasks.saveTask(c, draft("x", repeat = null)) })
        assertEquals("gym, short", row(c).title)
        // the laptop's editor sends every-n-days with the copy's own date as its first day: the same repeat
        val e = tasks.saveTask(null, draft("plants", repeat = RepeatRule.EveryNDays(2, today)))
        tasks.saveTask(copyOn(e, today).id, draft("the plants", repeat = RepeatRule.EveryNDays(2, nov(25))))
        assertEquals("the plants", copyOn(e, today).title)
    }

    @Test fun `a quick move keeps the time, no date drops it`() = runBlocking {
        val id = tasks.saveTask(null, draft("call", time = LocalTime.of(18, 0)))
        tasks.moveTask(id, nov(22))
        assertEquals("2026-11-22" to "18:00", row(id).let { it.due to it.time })
        tasks.moveTask(id, null)
        assertEquals(null to null, row(id).let { it.due to it.time })
    }
}
