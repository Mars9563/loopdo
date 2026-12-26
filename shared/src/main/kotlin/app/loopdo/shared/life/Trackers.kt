package app.loopdo.shared.life

import app.loopdo.shared.task.uuidV5
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/**
 * What is tracked besides habits. No streaks and no missed days here: a day without a log is blank, and blank days
 * are left out of every average (owner, 2026-12-25).
 */
enum class Tracker(val key: String, val firstTarget: Long) {
    /** Target in ml. */
    WATER("water", 2_500),
    /** Target in minutes a night. */
    SLEEP("sleep", 450),
    /** Target in kcal: only a line in the graph, never a limit. */
    FOOD("food", 2_200),
    /** Target in pages a day. */
    READING("reading", 20),
    /** Target = the month's limit, in hundredths of the currency. */
    MONEY("money", 20_000_00);

    companion object { fun of(key: String?): Tracker? = entries.firstOrNull { it.key == key } }
}

/** A target from a day on; a new one never re-judges the days before it. */
data class Target(val validFrom: LocalDate, val value: Long)

/** The target of [date]. Days before the first one use the first one (it is the only thing ever said about them). */
fun targetOn(targets: List<Target>, date: LocalDate, tracker: Tracker): Long =
    (targets.filter { it.validFrom <= date }.maxByOrNull { it.validFrom } ?: targets.minByOrNull { it.validFrom })?.value ?: tracker.firstTarget

/** Two devices setting a target on the same day write the same row. */
fun targetId(user: UUID, tracker: Tracker, from: LocalDate): UUID = uuidV5(user, "target:${tracker.key}:$from")

/** One night per morning, whichever device it was typed on. */
fun sleepId(user: UUID, morning: LocalDate): UUID = uuidV5(user, "sleep:$morning")

/** Any earlier day may be filled in or fixed (owner); a later one may not. */
fun mayLogOn(date: LocalDate, today: LocalDate): Boolean = date <= today

/** The four parts of a day, from their first hour. Night runs over midnight. */
enum class DayPart(val from: Int, val to: Int) { MORNING(4, 11), MIDDAY(11, 16), EVENING(16, 21), NIGHT(21, 4) }

fun dayPartAt(time: LocalTime): DayPart = when (time.hour) {
    in 4..10 -> DayPart.MORNING
    in 11..15 -> DayPart.MIDDAY
    in 16..20 -> DayPart.EVENING
    else -> DayPart.NIGHT
}

/** What one meal may have, and one book or one sitting. The boxes let nothing else through; the actions and the server check again. */
val KCAL_IN_A_MEAL = 1..20_000
val PAGES_IN_A_BOOK = 1..20_000

const val MIN_NIGHT = 30
const val MAX_NIGHT = 960

/** Minutes asleep, from two clock times (minutes after midnight). */
fun asleep(sleptMin: Int, wokeMin: Int): Int = Math.floorMod(wokeMin - sleptMin, 1440)

fun nightIsValid(sleptMin: Int, wokeMin: Int): Boolean = asleep(sleptMin, wokeMin) in MIN_NIGHT..MAX_NIGHT

/**
 * The usual clock time of [minutes]. Times are laid out from [cut] on, so 23:50 and 00:10 average to midnight, not noon.
 */
fun usualTime(minutes: List<Int>, cut: Int = 720): Int? =
    if (minutes.isEmpty()) null else Math.floorMod(Math.round(minutes.map { Math.floorMod(it - cut, 1440) }.average()).toInt() + cut, 1440)

/** The mean of the days that have a value; null when none has. */
fun averageLogged(byDay: Collection<Long>): Long? = if (byDay.isEmpty()) null else Math.round(byDay.average())

/** What one day of a tracker adds up to. [parts] = how many of the four food parts have a log. */
data class TrackerDay(val total: Long, val parts: Int = 0)

/**
 * How much of a day's aim was reached, 0..1; null = blank day, left out.
 * Food counts the parts written down (what was eaten is never judged); money is all or nothing against the day's share.
 */
fun dayScore(tracker: Tracker, day: TrackerDay?, target: Long): Double? = when {
    day == null -> null
    tracker == Tracker.FOOD -> day.parts.coerceIn(0, 4) / 4.0
    tracker == Tracker.MONEY -> if (day.total <= target) 1.0 else 0.0
    else -> (day.total.toDouble() / target).coerceIn(0.0, 1.0)
}

fun dayIsDone(tracker: Tracker, day: TrackerDay?, target: Long): Boolean = dayScore(tracker, day, target) == 1.0
