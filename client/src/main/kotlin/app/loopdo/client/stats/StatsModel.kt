package app.loopdo.client.stats

import app.loopdo.shared.stats.WeekInput
import app.loopdo.shared.habit.habitColors
import app.loopdo.shared.habit.isDue
import app.loopdo.shared.stats.Completion
import app.loopdo.shared.stats.Focus
import app.loopdo.shared.stats.FocusKind
import app.loopdo.shared.stats.FocusResult
import app.loopdo.shared.stats.MoodRow
import app.loopdo.shared.stats.WeekReview
import app.loopdo.shared.stats.completion
import app.loopdo.shared.stats.defaultGoal
import app.loopdo.shared.stats.focusLine
import app.loopdo.shared.stats.focusResult
import app.loopdo.shared.stats.focusWindowOpen
import app.loopdo.shared.stats.kept
import app.loopdo.shared.stats.moodVsHabits
import app.loopdo.shared.stats.reviewWeekFor
import app.loopdo.shared.stats.taskDeadline
import app.loopdo.shared.stats.weekReview
import app.loopdo.shared.stats.weekStart
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

import app.loopdo.client.life.LifeRows

// M8: the stats tab (locked screen 4) and the weekly review (locked weekly-review-v1 A/B) as plain data, so every
// rule on them is tested on the JVM. Built from StatsRows and the trusted LoopDo date.

class StatsUi(
    val today: LocalDate, val year: Int, val show: YearShow,
    val week: WeekReview, val moodRows: List<MoodRow>?, val completion: List<Completion>, val last30: Boolean,
    /** Every habit's colour, by its id. */
    val colors: Map<String, String> = emptyMap(),
    /** The habits and their days, for "Worth knowing" beside the months of the trackers. */
    val input: WeekInput = WeekInput(emptyList(), emptyMap(), emptyList(), emptySet()),
)

/** One row of the focus picker (mock B). */
data class PickItem(val kind: FocusKind, val itemId: String, val title: String, val goal: Int?, val deadline: LocalDate?, val note: String)

/** A promise of last week: `gym 4 times`, `3 of 4`; [kept] null = its week is still running. */
data class Said(val title: String, val result: String, val kept: Boolean?)
data class ReviewUi(
    val review: WeekReview,
    /** Today is the week's Sunday ("today is its last day"). */
    val isLastDay: Boolean,
    /** LAST WEEK YOU SAID: the promises made for this week, checked. */
    val lastWeekSaid: List<String>,
    /** The same promises as the screens show them: name left, how it went right. */
    val said: List<Said>,
    val kept: Int,
    /** Items promised for this week: marked `›` in the grid. */
    val focusIds: Set<String>,
    val nextWeek: LocalDate,
    val next: List<Focus>,
    val canEdit: Boolean,
    /** What the window allows now: pick, not yet, or closed. */
    val nextNote: String,
    val canGoForward: Boolean,
    val picker: List<PickItem>,
    val colors: Map<String, String> = emptyMap(),
)

fun buildStats(rows: StatsRows, today: LocalDate, year: Int, of: String? = null, last30: Boolean = true, life: LifeRows = LifeRows()) = StatsUi(
    today, year, yearShow(rows, life, year, of, today),
    weekReview(rows.input, weekStart(today), today),
    moodVsHabits(rows.moods, rows.journalDays, rows.input, today),
    completion(rows.input, today, last30), last30, colorsOf(rows.input), rows.input,
)

internal fun colorsOf(input: WeekInput) = habitColors(input.habits.filter { !it.hidden }.sortedWith(compareBy({ it.sortOrder }, { it.title })).map { it.habit.id to it.color })

private fun LocalDate.dow() = dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
private fun said(f: Focus, r: FocusResult, today: LocalDate): Said {
    val running = today <= f.weekStart.plusDays(6)
    return when (r) {
        is FocusResult.Habit -> Said("${f.title} ${r.goal} ${if (r.goal == 1) "time" else "times"}", "${r.done} of ${r.goal}", if (r.kept()) true else if (running && r.done + r.left >= r.goal) null else false)
        is FocusResult.Task -> r.completedOn.let { done ->
            Said(f.title, when { done == null && today <= r.deadline -> "Due ${r.deadline.dow()}"; done == null -> "Not done"; r.kept() -> "Done ${done.dow()}"; else -> "Done ${done.dow()}, late" },
                if (r.kept()) true else if (done == null && today <= r.deadline) null else false)
        }
    }
}

/** The review of [weekStart] (null = the one `[review >]` opens today, spec §2.2). */
fun buildReview(rows: StatsRows, today: LocalDate, weekStart: LocalDate?): ReviewUi {
    val start = weekStart ?: reviewWeekFor(today)
    val promises = rows.focus.filter { it.weekStart == start }
    val results = promises.map { it to focusResult(it, rows.input, today) }
    val next = start.plusDays(7)
    val canEdit = focusWindowOpen(next, today)
    val picker = rows.input.habits.filter { !it.hidden }.sortedBy { it.sortOrder }
        .filter { h -> (0L until 7L).map { next.plusDays(it) }.any { d -> (h.habit.archivedOn == null || d < h.habit.archivedOn) && isDue(h.habit.schedules, d) } }
        .map { h -> defaultGoal(h.habit, next).let { g -> PickItem(FocusKind.HABIT, h.habit.id, h.title, g, null, "$g due") } } +
        rows.input.tasks.filter { it.completedOn == null }.sortedWith(compareBy(nullsLast()) { it.due }).map { t ->
            val due = t.due
            val note = when {
                due == null -> "No date"
                due < today -> "Late, " + java.time.temporal.ChronoUnit.DAYS.between(due, today).let { if (it == 1L) "1 day" else "$it days" }
                else -> "Due ${due.dow()}"
            }
            PickItem(FocusKind.TASK, t.id, t.title, null, taskDeadline(t.due, next), note)
        }
    return ReviewUi(
        review = weekReview(rows.input, start, today),
        isLastDay = today == start.plusDays(6),
        lastWeekSaid = results.map { (f, r) -> focusLine(f, r, today) },
        said = results.map { (f, r) -> said(f, r, today) },
        kept = results.count { it.second.kept() },
        focusIds = promises.map { it.itemId }.toSet(),
        nextWeek = next,
        next = rows.focus.filter { it.weekStart == next },
        canEdit = canEdit,
        nextNote = when { canEdit -> "Pick 1 or 2"; today < next.minusDays(1) -> "Opens on Sunday"; else -> "Closed" },
        canGoForward = start < reviewWeekFor(today),
        picker = picker, colors = colorsOf(rows.input),
    )
}

/** "16 to 22 Nov", or "30 Nov to 6 Dec" across months. */
fun weekRange(start: LocalDate): String {
    val end = start.plusDays(6)
    val f = java.time.format.DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    return if (start.month == end.month) "${start.dayOfMonth} to ${end.format(f)}" else "${start.format(f)} to ${end.format(f)}"
}

/** Opening the review on a Sunday silences that Sunday's 20:00 ping (spec §4.3); any other day doesn't. */
fun sundayToSilence(today: LocalDate): LocalDate? = today.takeIf { it.dayOfWeek == DayOfWeek.SUNDAY }
