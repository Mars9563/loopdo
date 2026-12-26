package app.loopdo.client.life

import app.loopdo.client.sync.LoopDoSchema
import app.loopdo.client.time.AnchorStore
import app.loopdo.client.time.DeviceClocks
import app.loopdo.client.time.SignedAnchor
import app.loopdo.client.time.TrustedClock
import app.loopdo.shared.life.Tracker
import app.loopdo.client.today.TodayData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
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
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a key on a life page does, end to end: it is stored, the page shows it, the message says it, and Undo takes it back. */
@OptIn(ExperimentalCoroutinesApi::class)
class LifeViewModelTest {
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

    private val vm = LifeViewModel(TodayData(db).rows(), LifeData(db).rows(), act, { error("no tasks here") }) { now }

    @BeforeTest fun open() = Dispatchers.setMain(Dispatchers.Default)
    @AfterTest fun close() = runBlocking { db.close(); dir.deleteRecursively(); Dispatchers.resetMain() }

    private fun page(block: suspend (suspend ((Life) -> Boolean) -> Life) -> Unit) = runBlocking {
        db.execute("INSERT INTO profiles (id, settings) VALUES (?, '{}')", listOf(user.toString()))
        db.execute("INSERT INTO day_settings_versions (id, user_id, effective_at, time_zone, day_end) VALUES (?, ?, '2026-01-01T00:00:00Z', 'UTC', '00:00')", listOf(UUID.randomUUID().toString(), user.toString()))
        val seen = launch(Dispatchers.Default) { vm.state.collect { } } // the page is open
        try { block { ok -> withTimeout(5_000) { vm.state.first { it != null && ok(it.life) }!!.life } } } finally { seen.cancel() }
    }
    private suspend fun said(words: String) = withTimeout(5_000) { vm.snack.first { it?.text == words }!! }

    @Test fun aDrinkSaysHowFarAndUndoTakesItBack() = page { life ->
        life { it.today == today }
        vm.pour(1000, today); said("1 L in, 1.5 L to go"); life { it.drunk[today] == 1000L }
        vm.pour(1500, today); val s = said("That's your 2.5 L. Nice"); life { it.drunk[today] == 2500L }
        vm.undo(s); life { it.drunk[today] == 1000L }
        vm.pour(250, today.minusDays(1)); life { it.drunk[today.minusDays(1)] == 250L }; said("250 ml in, 2.25 L to go, yesterday"); Unit
    }

    @Test fun aRefusalSaysWhyAndStoresNothing() = page { life ->
        val x = life { true }; var closed = false
        vm.spend(0, null, "Food", "tea", today) { closed = true }; assertTrue(said("how much was it?").bad)
        vm.pour(250, today.plusDays(1)); assertTrue(said("that day hasn't come yet.").bad)
        delay(100); assertTrue(!closed && x.categories.isEmpty()); assertTrue(LifeData(db).rows().first().let { it.categories.isEmpty() && it.drinks.isEmpty() })
    }

    @Test fun aSpendInANewCategoryClosesTheFormOnce() = page { life ->
        life { true }; var closed = 0
        vm.spend(12_050, null, "Travel", "bus", today) { closed++ }; val x = life { it.rows.spends.size == 1 && it.categories.size == 1 } // two lists, each arriving in its own time
        assertEquals("Travel" to 12_050L, x.nameOf(x.rows.spends.single().categoryId) to x.rows.spends.single().amount)
        withTimeout(5_000) { while (closed == 0) delay(10) }; assertEquals(1, closed)
    }

    @Test fun settlingUpSaysWhereItStands() = page { life ->
        life { true }; var id = ""; vm.addFriend("Aman") { id = it }; val aman = life { it.friends.isNotEmpty() }.friends.single(); assertEquals(aman.id, id)
        vm.spend(300_00, null, "Food", "Dinner", today, Bill(900_00, id, mapOf(id to 600_00))) { }; said("₹300 on food. You owe Aman ₹300"); life { it.balance(id) == -300_00L }
        vm.removeFriend(aman); assertTrue(said("settle up with Aman first.").bad)
        vm.handOver(aman, 100_00, "", today) { }; said("You owe Aman ₹200"); life { it.balance(id) == -200_00L }
        vm.handOver(aman, 200_00, "", today) { }; val s = said("You and Aman are even"); life { it.balance(id) == 0L }
        vm.undo(s); assertEquals(300_00L, life { it.balance(id) == -200_00L }.spent(java.time.YearMonth.from(today)))
    }

    /** I paid, and nothing of it was mine: that is lending, not a spend of nothing. */
    @Test fun aBillThatWasAllTheirsIsLent() = page { life ->
        life { true }; var id = ""; vm.addFriend("Riya") { id = it }; life { it.friends.isNotEmpty() }
        vm.spend(0, null, "Food", "Her ticket", today, Bill(250_00, id, emptyMap())) { }; assertTrue(said("nothing of that bill is yours.").bad)
        vm.spend(0, null, "Food", "Her ticket", today, Bill(250_00, null, mapOf(id to 250_00))) { }; said("Riya owes you ₹250")
        val x = life { it.balance(id) == 250_00L }; assertTrue(x.rows.spends.isEmpty() && x.rows.categories.isEmpty()); assertEquals("Her ticket", x.between(id).single().words)
    }

    @Test fun theLastPageFinishesTheBook() = page { life ->
        vm.addBook("Kokoro", "", 100, "navy", startNow = true) { }; val b = life { it.desk.isNotEmpty() }.desk.single()
        vm.read(b, 100, today) { }; val s = said("Book 1 of the year. Well read"); assertEquals(1, life { it.shelfOf(2026).size == 1 }.shelfOf(2026).size)
        vm.undo(s); assertNull(life { it.desk.isNotEmpty() }.desk.single().read.finished)
    }

    /** A laptop that slept through the day's end shows the old day for up to a minute; its water key wrote on that day. */
    @Test fun aKeyOnYesterdaysScreenWritesOnTheDayItIs() = page { life ->
        life { it.today == today }; now = Instant.parse("2026-12-26T00:00:20Z")
        vm.pour(250, today); vm.eat(0, 300, "toast", today) { }
        val x = life { it.rows.drinks.size == 1 && it.rows.meals.size == 1 }
        assertEquals(listOf(today.plusDays(1), today.plusDays(1)), listOf(x.rows.drinks.single().date, x.rows.meals.single().date))
        vm.pour(250, today.minusDays(3)); life { l -> l.rows.drinks.any { it.date == today.minusDays(3) } }; Unit
    }
}
