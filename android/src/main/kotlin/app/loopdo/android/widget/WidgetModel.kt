package app.loopdo.android.widget

import app.loopdo.client.today.lateName
import app.loopdo.shared.life.Tracker
import app.loopdo.client.life.water
import app.loopdo.client.life.poured
import app.loopdo.client.life.ounces
import app.loopdo.client.life.num
import app.loopdo.client.life.LifeRows
import app.loopdo.client.notify.TapKind
import app.loopdo.client.notify.WidgetTap
import app.loopdo.client.onboarding.StartState
import app.loopdo.client.today.HabitItem
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TodayModel
import app.loopdo.client.today.countdown
import app.loopdo.client.today.short
import app.loopdo.screens.days
import app.loopdo.shared.habit.HabitKind
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.coroutines.flow.map

enum class Ring { OPEN, DONE, LATE }

/**
 * One widget row. [key] is the same for the same item on every redraw, so Android can never mistake one row for another;
 * [check] and [plus] name the item and the day they were drawn for. [check] null = the circle opens the item.
 */
data class WidgetRow(
    val key: Long, val id: String, val isHabit: Boolean, val title: String, val ring: Ring, val right: String,
    val check: WidgetTap?, val plus: WidgetTap? = null,
    /** The first task under the habits gets a deeper groove. */
    val split: Boolean = false,
    /** A habit's count when it was drawn: what Undo goes back to. */
    val count: Int = 0, val target: Int = 1,
    /** A habit's own colour (a key of [Hue]); null = a task: grey while open, green when done. */
    val color: String? = null,
    /** What stands on [plus]'s key. */
    val plusText: String = "",
    /** Water: the only row that is neither a habit nor a task. What a tap on its key will say. */
    val pours: String? = null,
) { val isWater get() = pours != null }

/** Everything the widget shows, built only from the today rules. */
data class WidgetModel(
    val date: LocalDate, val dateLabel: String, val left: String, val dayEndAt: Instant,
    val streaks: List<String>, val rows: List<WidgetRow>, val journalWritten: Boolean,
    /** The first row while water is tracked. It never counts in the strip on top. */
    val water: WidgetRow? = null,
) { val done: Int get() = rows.count { it.ring == Ring.DONE } }

/** What the last tap did, shown for a few seconds with an [undo]. */
data class WidgetSaid(val text: String, val undo: WidgetTap)

sealed interface WidgetState {
    data object SignedOut : WidgetState
    data object Restoring : WidgetState
    data object NeedsSetup : WidgetState
    data class Ready(val model: WidgetModel) : WidgetState
}

/** A row's number: the item's own id, so it never depends on where the row stands. */
fun rowKey(isHabit: Boolean, id: String): Long =
    (runCatching { UUID.fromString(id) }.getOrElse { UUID.nameUUIDFromBytes(id.toByteArray()) }).let { it.mostSignificantBits xor java.lang.Long.rotateLeft(it.leastSignificantBits, 17) } xor (if (isHabit) 0L else 0x5DEECE66DL)

private fun habitRow(h: HabitItem, date: LocalDate): WidgetRow {
    val done = h.count >= h.target; val counts = h.kind == HabitKind.COUNT
    fun tap(kind: TapKind, step: Int = 1) = WidgetTap(kind, h.id, date, done, step)
    return WidgetRow(
        rowKey(true, h.id), h.id, true, h.title, if (done) Ring.DONE else Ring.OPEN,
        right = when { counts -> "${h.count} of ${h.target}"; done -> days(h.streak); else -> h.reminderTime?.toString().orEmpty() },
        // The circle of a count habit fills it up; once full it opens the habit, where the exact number is set.
        check = when { counts && done -> null; counts -> tap(TapKind.COMPLETE); done -> tap(TapKind.UNTICK); else -> tap(TapKind.TICK) },
        plus = if (counts && !done) tap(TapKind.PLUS, h.step) else null, count = h.count, target = h.target,
        color = h.color, plusText = "+${h.step}",
    )
}

private fun taskRow(t: TaskItem, date: LocalDate, split: Boolean) = WidgetRow(
    rowKey(false, t.id), t.id, false, t.title, when { t.done -> Ring.DONE; t.lateSince != null -> Ring.LATE; else -> Ring.OPEN },
    right = when { t.done -> ""; t.lateSince != null -> "since " + (t.due ?: t.lateSince!!).lateName(date); else -> t.dueTime?.toString().orEmpty() },
    check = WidgetTap(TapKind.TASK, t.id, date, t.done), split = split,
)

/** Water with one quick key, the first cup. Null while water isn't tracked. */
private fun waterRow(l: LifeRows, date: LocalDate): WidgetRow? {
    if (!l.prefs.on(Tracker.WATER)) return null
    val was = l.drinks.filter { it.date == date }.sumOf { it.ml.toLong() }; val target = l.target(Tracker.WATER, date); val cup = l.prefs.cups.first().ml; val oz = l.prefs.ounces
    return WidgetRow(
        rowKey(true, Tracker.WATER.key), Tracker.WATER.key, false, "Water", Ring.OPEN, "${water(was, oz)} of ${water(target, oz)}", check = null,
        plus = WidgetTap(TapKind.DRINK, Tracker.WATER.key, date, done = false, step = cup), color = "blue",
        plusText = "+" + if (oz) num(ounces(cup.toLong())) else "$cup", pours = poured(was, cup, target, oz),
    )
}

/**
 * Habits in the owner's order, then tasks: late ones first. A finished row stays where it is and lights up, so nothing
 * moves under a finger (in November 2025's scrolling widget a tap on one row once ticked another).
 */
fun widgetModel(t: TodayModel, dayEndAt: Instant, life: LifeRows? = null): WidgetModel {
    val habits = t.habits.map { habitRow(it, t.date) }
    // A late task ticked today is in "due today" by the today rules; here it keeps its place among the late ones.
    val (wasLate, today) = t.dueToday.partition { it.done && it.due?.isBefore(t.date) == true }
    val late = (t.late + wasLate).sortedWith(compareBy({ it.due }, { it.id }))
    val s = t.streaks; val water = life?.let { waterRow(it, t.date) }
    return WidgetModel(
        date = t.date, dateLabel = t.date.short(), left = t.endsIn.countdown() + " left", dayEndAt = dayEndAt,
        streaks = listOf("Journal ${s.journal}", "Perfect ${s.perfect}", "Active ${s.active}", "Freezes ${s.freezes}"),
        rows = habits + (late + today).mapIndexed { i, task -> taskRow(task, t.date, split = i == 0 && (habits.isNotEmpty() || water != null)) },
        journalWritten = t.journalToday, water = water,
    )
}

/** What a tap on [row] will say, and how to take it back; null when there is nothing to take back. */
fun saidFor(tap: WidgetTap, row: WidgetRow): WidgetSaid? {
    fun back(kind: TapKind, done: Boolean, step: Int = 1) = WidgetTap(kind, tap.id, tap.date, done, step)
    return when (tap.kind) {
        TapKind.TICK -> WidgetSaid("${row.title} done", back(TapKind.UNTICK, true))
        TapKind.UNTICK -> WidgetSaid("${row.title} not done", back(TapKind.TICK, false))
        TapKind.COMPLETE -> WidgetSaid("${row.title} done", back(TapKind.SET, true, row.count))
        TapKind.PLUS -> WidgetSaid("${row.title}, ${row.count + tap.step} of ${row.target}", back(TapKind.SET, false, row.count))
        TapKind.TASK -> WidgetSaid("${row.title} ${if (tap.done) "not done" else "done"}", back(TapKind.TASK, !tap.done))
        TapKind.DRINK -> row.pours?.let { WidgetSaid(it, back(TapKind.UNDRINK, true)) }
        TapKind.SET, TapKind.UNDRINK -> null
    }
}

/** Nothing tickable until the app is ready: ticks before the first sync could collide with restored data. */
fun widgetState(start: StartState, today: TodayModel?, dayEndAt: Instant?, life: LifeRows? = null): WidgetState = when (start) {
    StartState.SignedOut -> WidgetState.SignedOut
    StartState.NeedsOnboarding -> WidgetState.NeedsSetup
    StartState.Ready -> if (today != null && dayEndAt != null) WidgetState.Ready(widgetModel(today, dayEndAt, life)) else WidgetState.Restoring
    else -> WidgetState.Restoring
}

/**
 * Everything that must redraw the widget: database changes, sign-in/out (signing out keeps the
 * local rows, so the database alone never fires) and an account switch being refused.
 */
fun widgetTriggers(rows: kotlinx.coroutines.flow.Flow<*>, session: kotlinx.coroutines.flow.Flow<*>, blocked: kotlinx.coroutines.flow.Flow<*>): kotlinx.coroutines.flow.Flow<Unit> =
    kotlinx.coroutines.flow.merge(rows.map { }, session.map { }, blocked.map { })
