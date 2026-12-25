package app.loopdo.shared.life

import java.time.LocalDate
import java.time.YearMonth

/** What a day may cost for the month to stay within [limit]: what is left, shared over the days left, today included. */
fun dayFits(limit: Long, spent: Long, today: LocalDate): Long =
    ((limit - spent) / (YearMonth.from(today).lengthOfMonth() - today.dayOfMonth + 1)).coerceAtLeast(0)

/** An even share of the month's limit: what one day is measured against in a goal. */
fun dayShare(limit: Long, date: LocalDate): Long = limit / YearMonth.from(date).lengthOfMonth()

/** Running total per day of the month up to [until] (days without a spend stay level). */
fun runningTotal(byDay: Map<LocalDate, Long>, month: YearMonth, until: LocalDate): List<Long> {
    var sum = 0L
    return (1..month.lengthOfMonth()).map(month::atDay).takeWhile { it <= until }.map { sum += byDay[it] ?: 0; sum }
}
