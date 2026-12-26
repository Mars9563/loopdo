package app.loopdo.shared.life

import app.loopdo.shared.task.uuidV5
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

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

// ---- money with friends ----
// Only my own share of a bill is spending. What stands between me and a friend is never stored: it is always added up
// from the bills and from the money that was handed over, so it can't drift away from them.

/** What each of [friends] pays when a [bill] is split alike, in steps of [unit]; what can't be split stays with me. */
fun evenShare(bill: Long, friends: Int, unit: Long): Long {
    require(bill >= 0 && friends >= 0 && unit > 0)
    val each = bill / (friends + 1)
    return if (each >= unit) each / unit * unit else each
}

/**
 * How a shared bill moves what stands between me and [friend]: up = they owe me more, down = I owe them more.
 * [paidBy] null = I paid it. A bill that somebody else paid is between them and me, and nobody else.
 */
fun <T : Any> billMoves(paidBy: T?, friend: T, mine: Long, theirs: Long): Long = when (paidBy) { null -> theirs; friend -> -mine; else -> 0 }

/** Two devices writing the same friend's share of the same bill write the same row. */
fun shareId(spend: UUID, friend: UUID): UUID = uuidV5(spend, "share:$friend")
