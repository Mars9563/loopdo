package app.loopdo.shared.stats

import app.loopdo.shared.habit.DayOutcome
import app.loopdo.shared.habit.dayTallies
import app.loopdo.shared.habit.habitOutcomes
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

// M8 (spec §2.1, locked stats screen): the year, a bar a day, mood vs habits, completion. Mood is a number per day;
// no journal text is ever read here (owner).

/** One day of the year view: what was due, which of it was done (habit ids), and the mood 1..5 if one was written. */
data class YearDay(val date: LocalDate, val due: Int, val done: Set<String>, val mood: Int?) {
    val perfect get() = due > 0 && done.size == due
    /** 0..1 of what was due. */
    val part get() = if (due == 0) 0f else done.size / due.toFloat()
}

/** [year] with one place per day, 1 January first; null = still to come. */
fun yearDays(year: Int, moods: Map<LocalDate, Int>, input: WeekInput, today: LocalDate): List<YearDay?> {
    val first = LocalDate.of(year, 1, 1); val last = LocalDate.of(year, 12, 31)
    val seen = if (today < first) emptyList() else dayTallies(input.habits.map { it.habit }, input.logs, first, minOf(today, last)).map { t ->
        YearDay(t.date, t.due.size, t.done, moods[t.date]?.takeIf { it in 1..5 })
    }
    return seen + List(first.lengthOfYear() - seen.size) { null }
}

data class MoodRow(val label: String, val diff: Double)

private const val MOOD_WINDOW = 90L
private const val MOOD_DAYS_NEEDED = 30
private const val MOOD_SIDE_NEEDED = 5

private fun avgDiff(a: List<Int>, b: List<Int>): Double? =
    if (a.size < MOOD_SIDE_NEEDED || b.size < MOOD_SIDE_NEEDED) null
    else ((a.average() - b.average()) * 10).roundToInt() / 10.0

/**
 * Per habit: average mood on its done days minus on its missed days, over the 90 days before [today]; plus
 * "no journal" (days with a mood but no journal line, minus days with one). Null until 30 of those days have a
 * mood; a row needs 5 days on each side. Largest difference first.
 */
fun moodVsHabits(moods: Map<LocalDate, Int>, journalDays: Set<LocalDate>, input: WeekInput, today: LocalDate): List<MoodRow>? {
    val window = (1L..MOOD_WINDOW).map { today.minusDays(it) }.filter { it in moods }.toSet()
    if (window.size < MOOD_DAYS_NEEDED) return null
    val rows = input.habits.filter { !it.hidden }.sortedBy { it.sortOrder }.mapNotNull { h ->
        val outcomes = habitOutcomes(h.habit, input.logs[h.habit.id].orEmpty(), today).filter { it.first in window }
        val done = outcomes.filter { it.second == DayOutcome.SUCCESS }.map { moods.getValue(it.first) }
        val missed = outcomes.filter { it.second == DayOutcome.MISS }.map { moods.getValue(it.first) }
        avgDiff(done, missed)?.let { MoodRow(h.title, it) }
    }
    val noJournal = avgDiff(window.filter { it !in journalDays }.map { moods.getValue(it) }, window.filter { it in journalDays }.map { moods.getValue(it) })
    return (rows + listOfNotNull(noJournal?.let { MoodRow("no journal", it) })).sortedByDescending { abs(it.diff) }
}

data class Completion(val title: String, val percent: Int, val id: String = "")

/** Per habit: done ÷ (done + missed) — a frozen day is a miss, today counts only once done. Last 30 days or all time. */
fun completion(input: WeekInput, today: LocalDate, last30: Boolean): List<Completion> {
    val from = if (last30) today.minusDays(29) else LocalDate.MIN
    return input.habits.filter { !it.hidden }.sortedBy { it.sortOrder }.mapNotNull { h ->
        val o = habitOutcomes(h.habit, input.logs[h.habit.id].orEmpty(), today).filter { it.first >= from }
        val done = o.count { it.second == DayOutcome.SUCCESS }
        val total = done + o.count { it.second == DayOutcome.MISS }
        if (total == 0) null else Completion(h.title, (100.0 * done / total).roundToInt(), h.habit.id)
    }.sortedByDescending { it.percent }
}
