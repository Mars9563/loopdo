package app.loopdo.client.life

import app.loopdo.client.sync.LoopDoSchema
import app.loopdo.client.time.AnchorStore
import app.loopdo.client.time.DeviceClocks
import app.loopdo.client.time.SignedAnchor
import app.loopdo.client.time.TrustedClock
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Tracker
import com.powersync.DatabaseDriverFactory
import com.powersync.PowerSyncDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The life actions on a real local database: what they store, and that every undo brings back exactly what was there. */
class LifeActionsTest {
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
    private suspend fun rows() = LifeData(db).rows().first()

    @Test fun waterForTodayOrAnyEarlierDay() = runBlocking {
        act.drink(250); act.drink(350, LocalDate.parse("2026-12-01")); val undo = act.drink(750)
        assertFailsWith<IllegalArgumentException> { act.drink(250, today.plusDays(1)) }
        assertEquals(listOf(250, 350, 750), rows().drinks.map { it.ml }.sorted()); undo(); assertEquals(listOf(250, 350), rows().drinks.map { it.ml }.sorted())
        act.removeDrink(rows().drinks.first { it.ml == 350 }.id)(); assertEquals(2, rows().drinks.size)
    }

    /** The widget's key: the same tap handled twice pours once, and its undo takes out only that drink. */
    @Test fun aDrinkFromTheWidgetPoursOnce() = runBlocking {
        act.drink(250); val id = UUID.randomUUID().toString(); act.drink(id, 350, today); act.drink(id, 350, today)
        assertEquals(listOf(250, 350), LifeData(db).water().first().drinks.map { it.ml }.sorted())
        act.undrink(id); assertEquals(listOf(250), LifeData(db).water().first().drinks.map { it.ml })
    }

    @Test fun aNightWrittenAgainReplacesItAndUndoBringsTheOldOneBack() = runBlocking {
        val first = act.sleep(1410, 390); val second = act.sleep(1380, 420)
        assertEquals(listOf(1380 to 420), rows().nights.map { it.sleptMin to it.wokeMin })
        second(); assertEquals(listOf(1410 to 390), rows().nights.map { it.sleptMin to it.wokeMin })
        first(); assertTrue(rows().nights.isEmpty())
        act.sleep(0, 480); assertEquals(1, rows().nights.size) // the removed row is used again
        assertFailsWith<IllegalArgumentException> { act.sleep(400, 410) }; Unit
    }

    @Test fun mealsCanBeFixed() = runBlocking {
        act.eat(1, 640, " Dal "); val m = rows().meals.single(); assertEquals("Dal", m.what)
        val undo = act.editMeal(m.id, 2, 700, ""); assertEquals(Triple(2, 700, null), rows().meals.single().let { Triple(it.part, it.kcal, it.what) })
        undo(); assertEquals(m, rows().meals.single())
    }

    @Test fun aBookReadTwiceKeepsBothReadings() = runBlocking {
        val b = act.addBook("Kokoro", null, 100, "navy", startNow = true); val r = rows().readings.single()
        val undo = act.read(r.id, 100, finishes = true); assertEquals(today, rows().readings.single().finished)
        undo(); assertNull(rows().readings.single().finished); assertTrue(rows().pages.isEmpty())
        assertFailsWith<IllegalStateException> { act.startBook(b) }
        act.finish(r.id); now = now.plusSeconds(86_400); act.startBook(b)
        assertEquals(listOf(today, null), rows().readings.map { it.finished }); assertTrue(rows().pages.isEmpty())
    }

    @Test fun undoingAFinishAlsoBringsBackTheDayItWasStarted() = runBlocking {
        act.addBook("Kokoro", null, 100, "navy", startNow = true); val r = rows().readings.single()
        val undo = act.read(r.id, 100, finishes = true, date = today.minusDays(10)); assertEquals(today.minusDays(10), rows().readings.single().started)
        undo(); assertEquals(r, rows().readings.single())
    }

    @Test fun aPassedGoalKeepsADateTheServerAccepts() = runBlocking {
        val g = act.createGoal(GoalDraft("Ship it", end = today)); act.pass(g)
        assertFailsWith<IllegalArgumentException> { act.editGoal(g, "Ship it", today.plusDays(6)) }
        act.editGoal(g, "Shipped", today); assertEquals("Shipped", rows().goals.single().title)
    }

    /** The reminders are planned again on each of these, also when a drink is only taken back. */
    @Test fun everyChangeToWhatIsWrittenIsSeen() = runBlocking {
        val seen = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
        val job = launch(kotlinx.coroutines.Dispatchers.Default) { LifeData(db).written().collect { seen.send(it) } }
        suspend fun next(what: String) = kotlinx.coroutines.withTimeoutOrNull(5_000) { seen.receive() } ?: error("not seen: $what")
        next("the start"); val undo = act.drink(250); next("a drink"); kotlinx.coroutines.delay(300); seen.tryReceive()
        undo(); next("its undo"); job.cancel()
    }

    private suspend fun shared() = rows().let { r -> Triple(r.spends, r.shares.sortedBy { it.amount }, r.payments) }

    @Test fun aSharedBillIsStoredAsMyShareAndTheirs() = runBlocking {
        val food = act.addCategory("Food"); val aman = act.addFriend("Aman"); val riya = act.addFriend("Riya")
        val undo = act.spend(300_00, food, "Dinner", bill = Bill(1000_00, aman, mapOf(aman to 400_00, riya to 300_00)))
        val (s, sh) = shared().let { it.first.single() to it.second }
        assertEquals(listOf(300_00L, 1000_00L, aman), listOf(s.amount, s.bill, s.paidBy)); assertEquals(listOf(Share(s.id, riya, 300_00), Share(s.id, aman, 400_00)), sh)
        // Changed to only me, and back again by its undo.
        val back = act.editSpend(s.id, 1000_00, food, "Dinner", today); assertEquals(null to null, rows().spends.single().let { it.bill to it.paidBy }); assertTrue(rows().shares.isEmpty())
        back(); assertEquals(s, rows().spends.single()); assertEquals(sh.toSet(), rows().shares.toSet())
        // One friend less, one amount more: the same rows, written again.
        act.editSpend(s.id, 500_00, food, "Dinner", today, Bill(1000_00, null, mapOf(aman to 500_00)))(); assertEquals(sh.toSet(), rows().shares.toSet())
        undo(); assertTrue(rows().spends.isEmpty())
        for (bad in listOf(Bill(1000_00, null, mapOf(aman to 100_00)), Bill(1000_00, null, mapOf(aman to 0, riya to 700_00)), Bill(300_00, null, emptyMap())))
            assertFailsWith<IllegalArgumentException> { act.spend(300_00, food, null, bill = bad) }
        assertTrue(rows().spends.isEmpty())
    }

    @Test fun moneyHandedOverIsNoSpendAndTheSameNameIsTheSameFriend() = runBlocking {
        val aman = act.addFriend(" Aman "); val riya = act.addFriend("Riya"); assertEquals(aman, act.addFriend("aman"))
        val undo = act.handOver(mapOf(aman to 200_00, riya to -50_00), " ticket "); assertEquals(setOf(aman to 200_00L, riya to -50_00L), rows().payments.map { it.friendId to it.amount }.toSet()); assertEquals("ticket", rows().payments[0].what)
        assertTrue(rows().spends.isEmpty()); undo(); assertTrue(rows().payments.isEmpty())
        act.removeFriend(aman); assertTrue(rows().friends.first { it.id == aman }.deleted); assertEquals(aman, act.addFriend("AMAN")); assertEquals("Aman" to false, rows().friends.first { it.id == aman }.let { it.name to it.deleted })
        act.renameFriend(aman, "Aman K")(); assertEquals("Aman", rows().friends.first { it.id == aman }.name)
        assertFailsWith<IllegalArgumentException> { act.handOver(mapOf(aman to 0L), null) }; assertFailsWith<IllegalArgumentException> { act.handOver(mapOf(aman to 100L), null, today.plusDays(1)) }
        assertFailsWith<IllegalArgumentException> { act.addFriend("  ") }; Unit
    }

    @Test fun moneyKeepsOldSpendsUnderARemovedCategory() = runBlocking {
        val food = act.addCategory("Food"); act.spend(40_00, food, "Milk"); val s = rows().spends.single()
        act.editSpend(s.id, 45_50, food, "Milk", today.minusDays(1))(); assertEquals(s, rows().spends.single())
        act.removeCategory(food); assertTrue(rows().categories.single().deleted); assertEquals(1, rows().spends.size)
        assertEquals(food, act.addCategory(" food ")); assertTrue(!rows().categories.single().deleted)
        assertFailsWith<IllegalArgumentException> { act.spend(0, food, null) }; Unit
    }

    @Test fun targetsAndSettings() = runBlocking {
        act.setTarget(Tracker.WATER, 3000); act.setTarget(Tracker.WATER, 2750); assertEquals(1, rows().targets.getValue(Tracker.WATER).size)
        now = now.plusSeconds(86_400); act.setTarget(Tracker.WATER, 2000)
        assertEquals(2750, rows().target(Tracker.WATER, today)); assertEquals(2000, rows().target(Tracker.WATER, today.plusDays(1)))
        db.execute("INSERT INTO profiles (id, settings) VALUES (?, ?)", listOf(user.toString(), """{"reminders":{"habits":false},"later":1}"""))
        act.setPrefs { it.copy(off = setOf(Tracker.FOOD), currency = "JPY", cups = listOf(Cup("Glass", 300)), pings = mapOf(Tracker.WATER to TrackerPing(true, LocalTime.of(15, 30)))) }
        val json = db.get("SELECT settings FROM profiles") { it.getString(0)!! }
        assertTrue("\"habits\":false" in json && "\"later\":1" in json, json)
        val p = rows().prefs; assertTrue(!p.on(Tracker.FOOD) && p.on(Tracker.WATER)); assertEquals("JPY", p.currency); assertEquals(LocalTime.of(15, 30), p.ping(Tracker.WATER).at); assertTrue(!p.ping(Tracker.SLEEP).on)
        assertEquals(TrackerPrefs(), trackerPrefs("""{"trackers":{"currency":"???","cups":[]}}""")); assertEquals(TrackerPrefs(), trackerPrefs("not json"))
    }

    @Test fun passingAGoalMovesItsHabitsAndLeavesItsTasks() = runBlocking {
        val vocab = Feed.OfHabit(UUID.randomUUID().toString()); val kanji = Feed.OfHabit(UUID.randomUUID().toString()); val form = Feed.OfTask(UUID.randomUUID().toString())
        val n5 = act.createGoal(GoalDraft("JLPT N5", end = today, jlpt = 5, feeds = listOf(vocab, kanji, form, Feed.OfTracker(Tracker.SLEEP))))
        val n4 = act.createGoal(GoalDraft("JLPT N4", end = LocalDate.parse("2027-07-04"), after = n5, jlpt = 4, feeds = listOf(kanji)))
        val place = act.createGoal(GoalDraft("Iceland", GoalKind.PLACE, after = n4))
        suspend fun fed(g: String) = rows().links.filter { it.goalId == g }.map { it.item ?: it.tracker!!.key }.toSet()
        val before = listOf(n5, n4, place).associateWith { fed(it) }
        assertFailsWith<IllegalStateException> { act.pass(n4) } // its date hasn't come
        val undo = act.pass(n5)
        assertEquals(setOf(vocab.id, kanji.id, "sleep"), fed(n4)); assertTrue(fed(n5).isEmpty()); assertEquals(today, rows().goals.first { it.id == n5 }.passedOn)
        undo(); assertEquals(before, listOf(n5, n4, place).associateWith { fed(it) }); assertNull(rows().goals.first { it.id == n5 }.passedOn)
        // A goal put after N4 goes between N4 and Iceland.
        val n3 = act.createGoal(GoalDraft("JLPT N3", after = n4, jlpt = 3)); assertEquals(mapOf(n3 to n4, place to n3), rows().goals.filter { it.id == n3 || it.id == place }.associate { it.id to it.after }); act.removeGoal(n3)
        // N4 deleted: Iceland now follows N5, and back.
        val back = act.removeGoal(n4); assertEquals(n5, rows().goals.first { it.id == place }.after); back(); assertEquals(n4, rows().goals.first { it.id == place }.after)
    }

    @Test fun aTaskFeedsOneGoalAndLinksMove() = runBlocking {
        val task = Feed.OfTask(UUID.randomUUID().toString()); val a = act.createGoal(GoalDraft("A", feeds = listOf(task))); val b = act.createGoal(GoalDraft("B"))
        val undo = act.attach(b, listOf(task)); assertEquals(listOf(b), rows().links.map { it.goalId }); undo(); assertEquals(listOf(a), rows().links.map { it.goalId })
        val move = act.moveLink(rows().links.single().id, b); assertEquals(listOf(b), rows().links.map { it.goalId }); move(); assertEquals(listOf(a), rows().links.map { it.goalId })
        act.place(a, mapOf("g:$a" to (.5f to .25f)), laptop = false); assertEquals(.25f, rows().goals.first { it.id == a }.phone.getValue("g:$a").second); assertTrue(rows().goals.first { it.id == a }.laptop.isEmpty())
    }

    @Test fun theYearGoalsAndTheSealedWeight() = runBlocking {
        val g = act.yearGoal(GoalKind.WEIGHT, 2026, "Weight", null, "down"); assertEquals(g, act.yearGoal(GoalKind.WEIGHT, 2026, "Weight", null, "stay"))
        act.weigh(g, 2026, 70_500, end = false); assertFailsWith<IllegalStateException> { act.weigh(g, 2026, 68_000, end = true) }
        now = Instant.parse("2027-01-01T12:00:00Z"); act.weigh(g, 2026, 68_000, end = true)
        assertEquals(listOf("end" to 68_000, "start" to 70_500), rows().weighIns.map { it.slot to it.grams }.sortedBy { it.first }); assertEquals("stay", rows().goals.single().direction)
    }
}
