package app.loopdo.client.notify

import app.loopdo.client.sync.LoopDoSchema
import app.loopdo.client.time.AnchorStore
import app.loopdo.client.time.DeviceClocks
import app.loopdo.client.time.SignedAnchor
import app.loopdo.client.time.TrustedClock
import app.loopdo.shared.life.Tracker
import app.loopdo.client.life.LifeActions
import app.loopdo.client.life.TrackerPing
import app.loopdo.shared.remind.ReminderKind
import app.loopdo.shared.remind.planReminders
import com.powersync.DatabaseDriverFactory
import com.powersync.PowerSyncDatabase
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Tracker reminders on a real local database: what is planned, and what one says when it fires. */
class TrackerReminderTest {
    private var now = Instant.parse("2026-12-25T12:00:00Z")
    private val clocks = object : DeviceClocks {
        override fun wallClock() = now
        override fun elapsedRealtimeMs() = 1000L
        override fun bootCount() = 1
        override fun networkTime() = now
    }
    private val anchors = object : AnchorStore { override fun current(): SignedAnchor? = null; override fun save(a: SignedAnchor) {} }
    private val user = UUID.randomUUID()
    private val dir = Files.createTempDirectory("loopdo-life").toFile()
    private val db = PowerSyncDatabase(DatabaseDriverFactory(), LoopDoSchema.schema, dbFilename = "t.db", dbDirectory = dir.path)
    private val act = LifeActions(db, TrustedClock(clocks, anchors), { it.atZone(ZoneOffset.UTC).toLocalDate() }, { user })
    private val today = LocalDate.parse("2026-12-25")

    @AfterTest fun close() = runBlocking { db.close(); dir.deleteRecursively(); Unit }
    private val data = ReminderData(db)
    private suspend fun planned() = data.input(now).let { planReminders(now, it) }.filter { it.kind == ReminderKind.TRACKER }
    private suspend fun says(t: Tracker) = planned().first { it.itemId == t.key }.let { decide(it, data.state(it), today, quiet = false) }

    @Test fun waterRingsUntilTheTargetIsReached() = runBlocking {
        now = Instant.parse("2026-12-25T06:00:00Z")
        db.execute("INSERT INTO profiles (id, settings) VALUES (?, '{}')", listOf(user.toString()))
        db.execute(
            "INSERT INTO day_settings_versions (id, user_id, effective_at, time_zone, day_end) VALUES (?, ?, '2026-01-01T00:00:00Z', 'UTC', '00:00')", listOf(UUID.randomUUID().toString(), user.toString()),
        )
        assertTrue(planned().isEmpty())
        act.setPrefs { it.copy(pings = mapOf(Tracker.WATER to TrackerPing(true, LocalTime.of(16, 0)), Tracker.FOOD to TrackerPing(true, LocalTime.of(21, 0)))) }
        assertEquals(listOf("water" to today, "food" to today, "water" to today.plusDays(1), "food" to today.plusDays(1)), planned().map { it.itemId to it.date })
        act.drink(1100); assertEquals("Water, 1.1 L of 2.5 L", says(Tracker.WATER)!!.title)
        val water = planned().first(); act.drink(1400); act.eat(1, 640, "Dal", null)
        assertEquals(null, decide(water, data.state(water), today, quiet = false)); assertEquals(listOf(today.plusDays(1)), planned().map { it.date }.distinct())
        // Switched off while its alarm was already set: it says nothing.
        val food = planned().first { it.itemId == "food" }; act.setPrefs { it.copy(off = setOf(Tracker.FOOD)) }; assertEquals(ItemState.Gone, data.state(food))
    }
}
