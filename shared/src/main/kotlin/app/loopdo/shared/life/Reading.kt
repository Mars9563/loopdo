package app.loopdo.shared.life

import java.time.LocalDate

/** Days that set the reading pace. */
const val PACE_DAYS = 14

/** Pages a day over the last [PACE_DAYS] days, blank days included: it answers "when will I be done". */
fun readingPace(pagesByDay: Map<LocalDate, Int>, started: LocalDate, today: LocalDate): Double {
    val from = maxOf(today.minusDays(PACE_DAYS - 1L), started)
    val days = (today.toEpochDay() - from.toEpochDay() + 1).coerceAtLeast(1)
    return pagesByDay.filterKeys { it in from..today }.values.sum().toDouble() / days
}

/** The day the book ends at [pace]; null when nothing was read lately. */
fun finishDay(pagesLeft: Int, pace: Double, today: LocalDate): LocalDate? = when {
    pagesLeft <= 0 -> today
    pace <= 0.0 -> null
    else -> today.plusDays(Math.ceil(pagesLeft / pace).toLong()).takeIf { pagesLeft / pace < 36_500 }
}

/** What to log for "pages I read" ([page] false) or "page I'm on" (true): null when it says nothing new. */
fun pagesToLog(value: Int, page: Boolean, at: Int, total: Int): Int? =
    (if (page) value.coerceAtMost(total) - at else value.coerceAtMost(total - at)).takeIf { it > 0 }

/** "A book every N days" for the rest of the year; null when the goal is reached or the year is over. */
fun daysPerBook(read: Int, goal: Int, today: LocalDate): Int? {
    val left = goal - read
    val days = LocalDate.of(today.year, 12, 31).toEpochDay() - today.toEpochDay() + 1
    return if (left <= 0) null else (days / left).toInt().coerceAtLeast(1)
}
