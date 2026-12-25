package app.loopdo.client.today

import app.loopdo.shared.day.DaySettingsVersion
import app.loopdo.shared.day.dayEndAt
import app.loopdo.shared.day.dayStartAt
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.exp

/**
 * Something done today, for the lit day display. [strength] = how big a thing it was (0..1), [item] = the habit it
 * belongs to (it brings its colour), [words] = what the display says when it is touched. [on] = its loopdo_ day.
 */
data class DayAction(
    val at: Instant, val kind: Kind, val strength: Float = kind.strength, val item: String? = null, val words: String = "", val id: String = "$kind$at", val on: LocalDate? = null,
    /** Its colour, when the kind alone doesn't say (a part of the day). */
    val color: String? = null,
) {
    enum class Kind(val strength: Float, val color: String) {
        HABIT(.75f, "cyan"), TASK(.6f, "green"), JOURNAL(.35f, "ice"), WATER(.4f, "blue"), FOOD(.7f, "orange"), PAGES(.6f, "pink"), SPEND(.35f, "teal"), GOAL(1f, "coral")
    }
}

/** One hump of the display: where in the day (0 = its start, 1 = its end), how high (0..1), its colour and its words. */
data class DayMark(val at: Float, val strength: Float, val color: String = "ice", val words: String = "", val id: String = "")

/** Today as a line from day start to day end, whatever its length (23 and 25 hour days too). */
data class DayLine(
    val now: Float, val marks: List<DayMark>,
    /** How busy each moment usually is (0..1), from the last four weeks: the gray behind. */
    val usual: List<Float> = emptyList(),
    /** Where 08, 12, 16... stand. */
    val hours: List<Pair<Float, String>> = emptyList(),
)

const val USUAL_DAYS = 28
private const val BINS = 144

fun dayLine(versions: List<DaySettingsVersion>, actions: List<DayAction>, now: Instant, colors: Map<String, String> = emptyMap(), before: List<DayAction> = emptyList()): DayLine {
    val start = dayStartAt(versions, now); val end = dayEndAt(versions, now)
    val length = Duration.between(start, end).toMillis().coerceAtLeast(1)
    fun part(t: Instant) = (Duration.between(start, t).toMillis().toFloat() / length)
    val zone = versions.filter { it.effectiveAt <= now }.maxByOrNull { it.effectiveAt }?.settings?.zone ?: versions.firstOrNull()?.settings?.zone
    val nowAt = part(now).coerceIn(0f, 1f)
    // An action from another device's clock can lie just outside the day; it is shown at the edge, never dropped.
    return DayLine(
        nowAt, actions.sortedBy { it.at }.map { a -> DayMark(part(a.at).coerceIn(0f, nowAt), a.strength, a.color ?: a.item?.let(colors::get) ?: a.kind.color, a.words, a.id) },
        usual(before, start, zone), if (zone == null) emptyList() else hours(start, end, zone).map { (t, h) -> part(t) to h },
    )
}

/** Every fourth hour of the clock inside the day. */
private fun hours(start: Instant, end: Instant, zone: ZoneId): List<Pair<Instant, String>> =
    generateSequence(start.atZone(zone).withMinute(0).withSecond(0).withNano(0).plusHours(1)) { it.plusHours(1) }.takeWhile { it.toInstant() < end }
        .filter { it.hour % 4 == 0 }.map { it.toInstant() to "%02d".format(it.hour) }.toList()

/** How much is usually going on at each moment: every action of the days [before] as a small bump, laid over each other. */
private fun usual(before: List<DayAction>, start: Instant, zone: ZoneId?): List<Float> {
    if (before.isEmpty() || zone == null) return emptyList()
    val from = start.atZone(zone).toLocalTime().toSecondOfDay()
    val sums = FloatArray(BINS)
    before.forEach { a ->
        val at = Math.floorMod(a.at.atZone(zone).toLocalTime().toSecondOfDay() - from, 86_400) * BINS / 86_400f
        for (i in sums.indices) { val d = (i + .5f - at) / 1.6f; if (d > -4 && d < 4) sums[i] += a.strength * exp(-d * d / 2) }
    }
    val top = sums.max().coerceAtLeast(.001f)
    return sums.map { it / top * .5f }
}
