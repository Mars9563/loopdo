package app.loopdo.client.stats

import app.loopdo.client.life.Life
import app.loopdo.client.life.PART_COLORS
import app.loopdo.client.life.PART_NAMES
import app.loopdo.client.life.hours
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.stats.WeekInput
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** One line of "Worth knowing": what it is about, and what came out. */
data class Worth(val color: String, val label: String, val value: String)

/** Fewer days than this on either side say nothing. */
const val WORTH_DAYS = 5
private const val WORTH_BACK = 90L

/**
 * What the days have in common. The two comparisons look at the 90 days up to the end of [month], and only at days on
 * which something was written down; the other lines are about [month] itself. A line without enough behind it is left out.
 */
fun worthKnowing(life: Life, input: WeekInput, month: YearMonth): List<Worth> {
    val end = minOf(life.today, month.atEndOfMonth()); val on = life.prefs::on
    // Today isn't over: its water and its pages would count as too few.
    val days = (0 until WORTH_BACK).map(end::minusDays).filter { it < life.today }
    val inMonth = { d: LocalDate -> YearMonth.from(d) == month && d <= life.today }
    return listOfNotNull(
        if (on(Tracker.WATER)) waterOnHabitDays(life, input, days) else null,
        if (on(Tracker.SLEEP) && on(Tracker.READING)) sleepBeforeReading(life, days) else null,
        if (on(Tracker.FOOD)) life.rows.meals.filter { inMonth(it.date) }.groupBy { it.part }.mapValues { (_, l) -> l.sumOf { it.kcal } }.takeIf { it.values.sum() > 0 }?.let { by ->
            val (part, kcal) = by.maxBy { it.value }; Worth(PART_COLORS[part], "Biggest part of the day", "${PART_NAMES[part]}, ${(kcal * 100.0 / by.values.sum()).roundToInt()}%")
        } else null,
        if (on(Tracker.READING)) life.read.filterKeys(inMonth).filterValues { it > 0 }.maxByOrNull { it.value }?.let { (d, n) ->
            Worth("pink", "Best reading day", "${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${d.dayOfMonth}, $n ${if (n == 1) "page" else "pages"}")
        } else null,
        if (on(Tracker.MONEY)) life.shares(month).firstOrNull()?.takeIf { it.amount > 0 }?.let { Worth(it.color, "Most spent on", "${it.name}, ${it.percent}%") } else null,
    )
}

/** The habit whose days differ most in water from the days it was not done. */
private fun waterOnHabitDays(life: Life, input: WeekInput, days: List<LocalDate>): Worth? {
    val best = input.habits.filter { !it.hidden && it.habit.archivedOn == null }.mapNotNull { h ->
        val done = input.logs[h.habit.id].orEmpty().filter { it.count >= h.habit.target }.map { it.date }.toSet()
        val (yes, no) = days.filter { life.drunk[it] != null }.partition { it in done }
        if (yes.size < WORTH_DAYS || no.size < WORTH_DAYS) return@mapNotNull null
        val a = yes.map { life.drunk.getValue(it) }.average(); Triple(h.title, a, a - no.map { life.drunk.getValue(it) }.average())
    }.maxByOrNull { abs(it.third) } ?: return null
    val (title, mean, diff) = best; val off = (abs(diff) / 10).roundToLong() * 10
    val name = if (title.getOrNull(1)?.isUpperCase() == true) title else title.replaceFirstChar(Char::lowercase)
    return Worth("blue", "Water on $name days", life.water((mean / 100).roundToLong() * 100, liters = true) + ", " + if (off == 0L) "like any day" else "${life.water(off)} ${if (diff > 0) "more" else "less"}")
}

/** How long the night was before a day on which the reading target was reached, against the other nights. */
private fun sleepBeforeReading(life: Life, days: List<LocalDate>): Worth? {
    val target = life.target(Tracker.READING)
    val (yes, no) = days.filter { life.slept(it) != null }.partition { (life.read[it] ?: 0) >= target }
    if (yes.size < WORTH_DAYS || no.size < WORTH_DAYS) return null
    val diff = (yes.map { life.slept(it)!! }.average() - no.map { life.slept(it)!! }.average()).roundToInt(); val n = abs(diff)
    return Worth("violet", "Sleep before a $target page day", if (n == 0) "like any night" else "${if (n < 60) "$n min" else hours(n)} ${if (diff > 0) "more" else "less"}")
}
