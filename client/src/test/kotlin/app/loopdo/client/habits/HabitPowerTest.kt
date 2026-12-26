package app.loopdo.client.habits

import app.loopdo.client.sync.LoopDoSchema
import app.loopdo.client.time.AnchorStore
import app.loopdo.client.time.DeviceClocks
import app.loopdo.client.time.EvidenceFactory
import app.loopdo.client.time.SignedAnchor
import app.loopdo.client.time.TrustedClock
import app.loopdo.client.today.TodayData
import app.loopdo.client.today.toModel
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.Recurrence
import com.powersync.DatabaseDriverFactory
import com.powersync.PowerSyncDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The power key on a real local database. Today = Fri 25 Dec 2026. */
class HabitPowerTest {
    private var now = Instant.parse("2026-12-25T12:00:00Z")
    private val clocks = object : DeviceClocks { override fun wallClock() = now; override fun elapsedRealtimeMs() = 1000L; override fun bootCount() = 1; override fun networkTime() = now }
    private val anchors = object : AnchorStore { override fun current(): SignedAnchor? = null; override fun save(a: SignedAnchor) {} }
    private val dir = Files.createTempDirectory("loopdo-power").toFile()
    private val db = PowerSyncDatabase(DatabaseDriverFactory(), LoopDoSchema.schema, dbFilename = "t.db", dbDirectory = dir.path)
    private val user = UUID.randomUUID()
    private val act = HabitActions(db, TrustedClock(clocks, anchors), EvidenceFactory(clocks, anchors), { it.atZone(ZoneOffset.UTC).toLocalDate() }, { user })
    private fun day(s: String) = LocalDate.parse(s)
    private fun later(days: Long) { now = now.plusSeconds(days * 86_400) }
    private fun draft(target: Int = 35, color: String? = null) = HabitDraft("Vocab", HabitKind.COUNT, target, "words", 5, Recurrence.DAILY, emptySet(), null, color)

    init { runBlocking { db.execute("INSERT INTO day_settings_versions (id, effective_at, time_zone, day_end) VALUES (?, ?, ?, ?)", listOf("s", "2020-01-01 00:00:00+00", "UTC", "00:00")) } }
    @AfterTest fun close() = runBlocking { db.close(); dir.deleteRecursively(); Unit }
    private suspend fun model() = TodayData(db).rows().first().toModel(now)!!.first
    private suspend fun list() = TodayData(db).rows().first().let { buildHabitsList(it.habits, it.schedules, it.logs, model().date) }

    @Test fun offTodayStillCountsThenItWaitsForYou() = runBlocking {
        val h = act.createHabit(draft()); later(1); act.switchOff(h)
        model().habits.single().let { assertTrue(it.off); assertEquals(35, it.target) }; assertTrue(model().off.isEmpty())
        assertEquals("off from tomorrow", list().active.single().note); assertFalse(list().active.single().on)
        later(1); assertTrue(model().habits.isEmpty()); assertEquals(h.toString(), model().off.single().id); assertEquals("off", list().paused.single().note)
        later(400); assertFalse(model().off.single().on)
        act.switchOn(h); assertTrue(model().off.single().on); act.switchOff(h); assertFalse(model().off.single().on) // undo
        act.switchOn(h); later(1); assertTrue(model().off.isEmpty()); assertFalse(model().habits.single().off)
    }

    @Test fun onAgainTheSameDayLeavesNoTrace() = runBlocking {
        val h = act.createHabit(draft()); act.switchOff(h); act.switchOn(h)
        assertEquals(1L, db.get("SELECT count(*) FROM habit_schedules") { it.getLong(0)!! }); assertFalse(model().habits.single().off)
    }

    @Test fun anArchivedHabitHasNoPowerKeyLeft() = runBlocking {
        val h = act.createHabit(draft()); act.switchOff(h); later(2); assertEquals(1, model().off.size)
        act.archiveHabit(h); assertTrue(model().off.isEmpty()); assertEquals(1, list().archived.size)
    }

    @Test fun theEndCanBeSetMovedAndTakenAway() = runBlocking {
        val h = act.createHabit(draft()); act.switchOff(h, day("2027-01-01")); later(2)
        assertEquals("off until Fri 1 Jan", list().paused.single().note)
        act.switchOff(h, day("2027-01-05")); assertEquals("off until Tue 5 Jan", list().paused.single().note)
        act.switchOff(h); assertEquals("off", list().paused.single().note)
        assertEquals(3L, db.get("SELECT count(*) FROM habit_schedules") { it.getLong(0)!! })
    }

    @Test fun anEditMadeWhileOffWaitsToo() = runBlocking {
        val h = act.createHabit(draft()); act.switchOff(h); later(3); act.editHabit(h, draft(50, "pink")); act.switchOn(h); later(1)
        model().habits.single().let { assertEquals(50, it.target); assertEquals("pink", it.color) }
    }

    @Test fun oldHabitsGetTheirColoursOnce() = runBlocking {
        val a = act.createHabit(draft()); val b = act.createHabit(draft(color = "teal"))
        db.execute("UPDATE habits SET color = NULL WHERE id = ?", listOf(a.toString())); act.giveColors()
        suspend fun colors() = TodayData(db).rows().first().habits.associate { it.id to it.color }
        assertEquals(mapOf<String, String?>(a.toString() to "cyan", b.toString() to "teal"), colors())
        act.editHabit(a, draft(color = "lime")); act.giveColors(); assertEquals("lime", colors()[a.toString()])
        assertNull(TodayData(db).rows().first().toModel(now)!!.first.habits.firstOrNull { it.off })
    }
}
