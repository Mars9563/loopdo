package app.loopdo.client.stats

import app.loopdo.client.life.LifeRows
import app.loopdo.client.life.hours
import app.loopdo.client.life.water
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.life.TrackerDay
import app.loopdo.shared.life.asleep
import app.loopdo.shared.life.dayScore
import app.loopdo.shared.stats.yearDays
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// The year as light (locked, 2026-12-25): everything with the mood as its colour, or one habit, the water or the sleep
// in its own colour.

const val YEAR_WATER = "@water"
const val YEAR_SLEEP = "@sleep"
private val MOODS = listOf("awful", "low", "okay", "good", "great")

/** One day's bar. [part] 0..1; [mood] 1..5, 0 = none, only for "everything"; [lit] = drawn in the thing's own colour. */
data class DayBar(val part: Float, val mood: Int, val lit: Boolean, val perfect: Boolean, val head: String, val sub: String)
/** A week of the wave: the mean of its bars, and its mood 1..5 (between two colours) for "everything". */
data class WeekWave(val part: Float, val mood: Float)
/** A thing whose year can be shown; [color] null = everything. */
data class YearChip(val key: String?, val label: String, val color: String?)

data class YearShow(
    /** null = everything. */
    val key: String?, val color: String?, val head: String, val sub: String,
    val bars: List<DayBar?>, val wave: List<WeekWave>, val chips: List<YearChip>,
    val moodDays: Int, val averageMood: Double?, val perfectDays: Int,
)

private val TIP = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

fun yearShow(rows: StatsRows, life: LifeRows, year: Int, of: String?, today: LocalDate): YearShow {
    val days = yearDays(year, rows.moods, rows.input, today)
    val live = rows.input.habits.filter { !it.hidden }.sortedWith(compareBy({ it.sortOrder }, { it.title }))
    val colors = colorsOf(rows.input)
    val chips = listOf(YearChip(null, "Everything", null)) + live.filter { it.habit.archivedOn == null }.map { YearChip(it.habit.id, it.title, colors[it.habit.id]) } +
        listOfNotNull(YearChip(YEAR_WATER, "Water", "blue").takeIf { life.prefs.on(Tracker.WATER) }, YearChip(YEAR_SLEEP, "Sleep", "violet").takeIf { life.prefs.on(Tracker.SLEEP) })
    // A habit that was archived or a tracker that was switched off falls back to everything.
    val chip = chips.firstOrNull { it.key == of } ?: chips[0]
    val drunk by lazy { life.drinks.groupBy { it.date }.mapValues { (_, l) -> l.sumOf { it.ml.toLong() } } }
    val slept by lazy { life.nights.associate { it.morning to asleep(it.sleptMin, it.wokeMin) } }
    val bars = days.map { d ->
        if (d == null) return@map null
        val head = d.date.format(TIP)
        fun one(part: Float, words: String) = DayBar(part, 0, part > 0f, false, head, "${chip.label}, $words")
        when (chip.key) {
            null -> DayBar(d.part, d.mood ?: 0, false, d.perfect, head, (if (d.due == 0) "Nothing due" else "${d.done.size} of ${d.due} done") + d.mood?.let { ", ${MOODS[it - 1]}" }.orEmpty())
            YEAR_WATER -> drunk[d.date].let { v -> one(dayScore(Tracker.WATER, v?.let(::TrackerDay), life.target(Tracker.WATER, d.date))?.toFloat() ?: 0f, v?.let { water(it, life.prefs.ounces) } ?: "not logged") }
            YEAR_SLEEP -> slept[d.date].let { v -> one(dayScore(Tracker.SLEEP, v?.let { TrackerDay(it.toLong()) }, life.target(Tracker.SLEEP, d.date))?.toFloat() ?: 0f, v?.let(::hours) ?: "not logged") }
            else -> (chip.key in d.done).let { one(if (it) 1f else 0f, if (it) "done" else "not done") }
        }
    }
    val wave = bars.zip(days).takeWhile { it.first != null }.chunked(7).map { w ->
        val moods = w.mapNotNull { it.second!!.mood }
        WeekWave(w.map { it.first!!.part }.average().toFloat(), if (moods.isEmpty()) 1f else ((moods.average() - 2) * 1.9 + 1).coerceIn(1.0, 5.0).toFloat())
    }
    val seen = days.filterNotNull(); val moods = seen.mapNotNull { it.mood }; val perfect = seen.count { it.perfect }; val lit = bars.count { it?.lit == true }
    return YearShow(
        chip.key, chip.color, if (chip.key == null) "$perfect perfect" else if (lit == 1) "1 day" else "$lit days", if (chip.key == null) (if (perfect == 1) "day in $year" else "days in $year") else chip.label,
        bars, wave, chips, moods.size, moods.takeIf { it.isNotEmpty() }?.average(), perfect,
    )
}
