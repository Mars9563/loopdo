package app.loopdo.android.widget

import app.loopdo.shared.life.Tracker
import app.loopdo.client.life.TrackerPrefs
import app.loopdo.client.life.Drink
import app.loopdo.client.life.LifeRows
import app.loopdo.android.today.TodayFixture
import app.loopdo.android.today.TodayFixture.d
import app.loopdo.client.notify.TapKind
import app.loopdo.client.notify.WidgetTap
import app.loopdo.client.onboarding.StartState
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetModelTest {
    private val today = TodayFixture.today()
    private val m = widgetModel(today, TodayFixture.dayEndAt)
    private fun row(id: String) = m.rows.first { it.id == id }
    private fun tap(kind: TapKind, id: String, done: Boolean, step: Int = 1) = WidgetTap(kind, id, d(14), done, step)

    @Test
    fun habitsInTheOwnersOrderThenTasksLateFirst() {
        assertEquals(listOf("water", "gym", "med", "jp", "rent", "apply", "call"), m.rows.map { it.id })
        assertEquals(listOf(Ring.OPEN, Ring.OPEN, Ring.DONE, Ring.DONE, Ring.LATE, Ring.OPEN, Ring.DONE), m.rows.map { it.ring })
        assertEquals("rent", m.rows.single { it.split }.id)
        assertEquals(3, m.done)
    }

    @Test
    fun whatStandsAtTheRight() {
        assertEquals("5 of 8", row("water").right)
        assertEquals("18:00", row("gym").right)
        assertEquals(app.loopdo.screens.days(today.habits.first { it.id == "med" }.streak), row("med").right)
        assertEquals("since Fri", row("rent").right)
        assertEquals("", row("call").right)
    }

    /** Each circle and key names its own item, what it was drawn as, and the day it was drawn for. */
    @Test
    fun everyTapNamesItsOwnRow() {
        assertEquals(tap(TapKind.COMPLETE, "water", false), row("water").check)
        assertEquals(tap(TapKind.PLUS, "water", false), row("water").plus)
        assertEquals(tap(TapKind.TICK, "gym", false), row("gym").check)
        assertEquals(tap(TapKind.UNTICK, "med", true), row("med").check)
        assertEquals(tap(TapKind.TASK, "call", true), row("call").check)
        m.rows.forEach { r -> assertTrue(listOfNotNull(r.check, r.plus).all { it.id == r.id && it.date == m.date }) }
    }

    /** A full count habit can't be emptied by a stray tap: its circle opens the habit. */
    @Test
    fun aFullCountHabitOpensInstead() {
        val full = widgetModel(today.copy(habits = today.habits.map { if (it.id == "water") it.copy(count = 8) else it }), TodayFixture.dayEndAt).rows.first()
        assertEquals(Ring.DONE, full.ring); assertNull(full.check); assertNull(full.plus)
    }

    /** Ticking never moves a row: the same items, in the same places, with the same numbers. */
    @Test
    fun aFinishedRowStaysWhereItWas() {
        val rent = today.late.single()
        val after = today.copy(
            habits = today.habits.map { if (it.id == "gym") it.copy(count = 1) else it }, late = emptyList(),
            dueToday = today.dueToday + rent.copy(done = true, lateSince = null, doneOn = today.date),
        )
        val now = widgetModel(after, TodayFixture.dayEndAt)
        assertEquals(m.rows.map { it.key }, now.rows.map { it.key })
        assertEquals(Ring.DONE, now.rows.first { it.id == "rent" }.ring)
    }

    @Test
    fun rowNumbersComeFromTheItemNotItsPlace() {
        val a = UUID.randomUUID().toString(); val b = UUID.randomUUID().toString()
        assertEquals(rowKey(true, a), rowKey(true, a))
        assertNotEquals(rowKey(true, a), rowKey(false, a))
        assertNotEquals(rowKey(true, a), rowKey(true, b))
        val many = (1..20_000).map { rowKey(it % 2 == 0, UUID.randomUUID().toString()) }
        assertEquals(many.size, many.toSet().size)
    }

    @Test
    fun undoTakesBackExactlyTheLastTap() {
        fun undo(id: String, plus: Boolean = false) = row(id).let { saidFor((if (plus) it.plus else it.check)!!, it) }
        assertEquals(WidgetSaid("gym done", tap(TapKind.UNTICK, "gym", true)), undo("gym"))
        assertEquals(WidgetSaid("water, 6 of 8", tap(TapKind.SET, "water", false, 5)), undo("water", plus = true))
        assertEquals(WidgetSaid("water done", tap(TapKind.SET, "water", true, 5)), undo("water"))
        assertEquals(WidgetSaid("meditate not done", tap(TapKind.TICK, "med", false)), undo("med"))
        assertEquals(WidgetSaid("pay rent done", tap(TapKind.TASK, "rent", true)), undo("rent"))
        assertNull(saidFor(tap(TapKind.SET, "water", false, 5), row("water")))
    }

    private val life = LifeRows(drinks = listOf(Drink("a", d(14), TodayFixture.now, 750), Drink("b", d(14), TodayFixture.now, 350), Drink("c", d(13), TodayFixture.now, 2000)))
    private fun withWater(l: LifeRows = life) = widgetModel(today, TodayFixture.dayEndAt, l)

    /** Water stands first with one key, and is never part of what the strip counts. */
    @Test
    fun waterHasItsOwnRow() {
        val w = withWater().water!!
        assertEquals("1.1 L of 2.5 L", w.right); assertEquals("+250", w.plusText); assertNull(w.check)
        assertEquals(tap(TapKind.DRINK, "water", false, 250), w.plus)
        assertEquals(m.done to m.rows.size, withWater().let { it.done to it.rows.size })
        assertNotEquals(rowKey(true, "water"), rowKey(false, "water")); assertEquals(Opens.TRACKER, w.opens)
        assertNull(m.water); assertNull(withWater(life.copy(prefs = TrackerPrefs(off = setOf(Tracker.WATER)))).water)
        val oz = withWater(life.copy(prefs = TrackerPrefs(ounces = true))).water!!
        assertEquals("+8" to "37 fl oz of 85 fl oz", oz.plusText to oz.right)
    }

    /** The undo names the one drink that the tap made. */
    @Test
    fun aDrinkSaysHowFarAndCanBeTakenBack() {
        val drink = tap(TapKind.DRINK, "6f1d6c1a-1111-4c55-9d8e-3f0a1b2c3d4e", false, 250)
        assertEquals(WidgetSaid("250 ml in, 1.15 L to go", drink.copy(kind = TapKind.UNDRINK, done = true, step = 1)), saidFor(drink, withWater().water!!))
        val full = withWater(life.copy(drinks = listOf(Drink("a", d(14), TodayFixture.now, 2400)))).water!!
        assertEquals("That's your 2.5 L. Nice", saidFor(drink, full)!!.text)
    }

    /** The strip lights each finished thing in its own colour, tasks in green. */
    @Test
    fun theStripHasTheColoursOfWhatIsDone() {
        val colored = today.copy(habits = today.habits.map { if (it.id == "jp") it.copy(color = "lime") else it.copy(color = "pink") })
        assertEquals(listOf("pink", "lime", "green", null, null, null, null), pieceColors(widgetModel(colored, TodayFixture.dayEndAt).rows))
        val many = List(48) { m.rows[2].copy(color = if (it < 24) "blue" else "teal") }
        assertEquals(List(12) { "blue" } + List(12) { "teal" }, pieceColors(many))
        assertEquals(emptyList(), pieceColors(emptyList()))
    }

    @Test
    fun headerAndJournalLamp() {
        assertEquals("Sat 14 Nov", m.dateLabel)
        assertEquals("3h 18m left", m.left)
        assertEquals(listOf("Journal ${today.streaks.journal}", "Perfect ${today.streaks.perfect}", "Active ${today.streaks.active}", "Freezes ${today.streaks.freezes}"), m.streaks)
        assertEquals(false, m.journalWritten)
        assertEquals(true, widgetModel(TodayFixture.today(journalDays = setOf(d(14))), TodayFixture.dayEndAt).journalWritten)
    }

    @Test
    fun theStripNeverLightsUpFullyTooEarly() {
        assertEquals(3 to 7, pieces(3, 7))
        assertEquals(23 to 24, pieces(49, 50))
        assertEquals(24 to 24, pieces(50, 50))
        assertEquals(0 to 0, pieces(0, 0))
    }

    @Test
    fun notReadyWidgetHasNoTicks() {
        assertEquals(WidgetState.SignedOut, widgetState(StartState.SignedOut, today, TodayFixture.dayEndAt))
        assertEquals(WidgetState.Restoring, widgetState(StartState.SyncingFirstTime, today, TodayFixture.dayEndAt))
        assertEquals(WidgetState.Restoring, widgetState(StartState.Loading, today, TodayFixture.dayEndAt))
        assertEquals(WidgetState.NeedsSetup, widgetState(StartState.NeedsOnboarding, today, TodayFixture.dayEndAt))
        assertEquals(WidgetState.Restoring, widgetState(StartState.Ready, null, null))
        assertIs<WidgetState.Ready>(widgetState(StartState.Ready, today, TodayFixture.dayEndAt))
    }
}
