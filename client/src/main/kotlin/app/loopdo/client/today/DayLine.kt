package app.loopdo.client.today

import app.loopdo.shared.day.DaySettingsVersion
import app.loopdo.shared.day.dayEndAt
import app.loopdo.shared.day.dayStartAt
import java.time.Duration
import java.time.Instant

/** Something done today, for the dot display: only its time and kind, never what it was. */
data class DayAction(val at: Instant, val kind: Kind) {
    enum class Kind(val strength: Float) { HABIT(.85f), TASK(.7f), JOURNAL(.55f) }
}

/** One swell of the display: where in the day (0 = its start, 1 = its end) and how high (0..1). */
data class DayMark(val at: Float, val strength: Float)

/** Today as a line from day start to day end, whatever its length (23 and 25 hour days too). */
data class DayLine(val now: Float, val marks: List<DayMark>)

fun dayLine(versions: List<DaySettingsVersion>, actions: List<DayAction>, now: Instant): DayLine {
    val start = dayStartAt(versions, now)
    val length = Duration.between(start, dayEndAt(versions, now)).toMillis().coerceAtLeast(1)
    fun part(t: Instant) = (Duration.between(start, t).toMillis().toFloat() / length)
    // An action from another device's clock can lie just outside the day; it is shown at the edge, never dropped.
    return DayLine(part(now).coerceIn(0f, 1f), actions.sortedBy { it.at }.map { DayMark(part(it.at).coerceIn(0f, part(now).coerceIn(0f, 1f)), it.kind.strength) })
}
