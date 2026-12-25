package app.loopdo.shared.life

import app.loopdo.shared.task.uuidV5
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.UUID

/** PLACE = where a chain leads (Iceland): fed only by the steps before it. The last four are the year goals. */
enum class GoalKind(val key: String) {
    GOAL("goal"), PLACE("place"), BOOKS("books"), WATER("water"), SLEEP("sleep"), WEIGHT("weight");
    val ofYear: Boolean get() = this != GOAL && this != PLACE
    companion object { fun of(key: String?): GoalKind = entries.firstOrNull { it.key == key } ?: GOAL }
}

data class Step(val id: UUID, val after: UUID?, val endDate: LocalDate?, val jlpt: Int? = null, val passedOn: LocalDate? = null)

/** A goal can only be passed once its date has come (owner, 2026-12-25). Without a date, any day. */
fun canPass(endDate: LocalDate?, today: LocalDate): Boolean = endDate == null || today >= endDate

/** The JLPT is held twice a year, on the first Sunday of July and of December. */
fun jlptDays(year: Int): List<LocalDate> =
    listOf(Month.JULY, Month.DECEMBER).map { LocalDate.of(year, it, 1).with(TemporalAdjusters.firstInMonth(DayOfWeek.SUNDAY)) }

/** "JLPT N4" or just "N4" names a level of the JLPT; its dates are known then. */
fun jlptIn(title: String): Int? = Regex("""(?<![A-Za-z0-9])N([1-5])(?![A-Za-z0-9])""", RegexOption.IGNORE_CASE).find(title)?.groupValues?.get(1)?.toInt()

fun nextJlpt(after: LocalDate): LocalDate = (jlptDays(after.year) + jlptDays(after.year + 1)).first { it > after }

/**
 * Chains, each from its first step on. A step whose goal before it is gone starts its own chain. If two steps follow
 * the same one, both stay in the chain, in the order given. A loop (two devices linking at once) is cut, never followed forever.
 */
fun chains(steps: List<Step>): List<List<UUID>> {
    val byId = steps.associateBy { it.id }
    val next = steps.filter { it.after in byId }.groupBy { it.after }
    val seen = mutableSetOf<UUID>()
    fun walk(id: UUID): List<UUID> = if (!seen.add(id)) emptyList() else listOf(id) + next[id].orEmpty().flatMap { walk(it.id) }
    val heads = steps.filter { it.after == null || it.after !in byId }
    return (heads.map { walk(it.id) } + steps.map { walk(it.id) }).filter { it.isNotEmpty() }
}

/** The step being worked on: the first one not passed yet. */
fun currentStep(chain: List<Step>): Step? = chain.firstOrNull { it.passedOn == null }

/** May [goal] come after [after] without the chain biting its own tail? */
fun mayFollow(goal: UUID, after: UUID, steps: List<Step>): Boolean {
    val byId = steps.associateBy { it.id }
    var at: UUID? = after
    val seen = mutableSetOf<UUID>()
    while (at != null && seen.add(at)) { if (at == goal) return false; at = byId[at]?.after }
    return true
}

/**
 * The dates after missing [chain]'s step [missed] and trying again on [newDate]: every later step moves by as many days,
 * and a JLPT step then lands on a test day after the step before it. Passed steps and steps without a date stay.
 */
fun slip(chain: List<Step>, missed: UUID, newDate: LocalDate): Map<UUID, LocalDate> {
    val at = chain.indexOfFirst { it.id == missed }
    val old = chain.getOrNull(at)?.endDate ?: return if (at >= 0) mapOf(missed to newDate) else emptyMap()
    val by = ChronoUnit.DAYS.between(old, newDate)
    val out = linkedMapOf(missed to newDate)
    var before = newDate
    chain.drop(at + 1).forEach { s ->
        val end = s.endDate ?: return@forEach
        if (s.passedOn != null) return@forEach
        val moved = end.plusDays(by)
        before = if (s.jlpt == null) moved else nearestJlpt(moved, before)
        out[s.id] = before
    }
    return out
}

/** The test day closest to [date] that is later than [after]. */
private fun nearestJlpt(date: LocalDate, after: LocalDate): LocalDate =
    (date.year - 1..maxOf(date.year, after.year) + 1).flatMap(::jlptDays).filter { it > after }
        .minBy { kotlin.math.abs(ChronoUnit.DAYS.between(it, date)) }

/** The date to try again on: the next test for the JLPT; for any other goal the owner picks it. */
fun suggestedRetry(step: Step): LocalDate? = step.endDate?.takeIf { step.jlpt != null }?.let(::nextJlpt)

/** One habit's last days: how many were due and how many of those were done. Today counts only once it is done. */
data class Fed(val done: Double, val outOf: Double) { val share: Double? get() = if (outOf > 0) (done / outOf).coerceIn(0.0, 1.0) else null }

/** A goal's percent: the plain average of what feeds it. Things with nothing to judge yet are left out. */
fun goalPercent(fed: List<Fed>): Int? = fed.mapNotNull { it.share }.takeIf { it.isNotEmpty() }?.let { Math.round(it.average() * 100).toInt() }

fun trackerFed(scores: List<Double?>): Fed = scores.filterNotNull().let { Fed(it.sum(), it.size.toDouble()) }

/** "Keep today's pace": a day's target times the days left before [endDate]. */
fun paceTo(endDate: LocalDate, today: LocalDate, perDay: Int): Long = ChronoUnit.DAYS.between(today, endDate).coerceAtLeast(0) * perDay

/** The second weighing stays sealed until the 1 January after the goal's year. */
fun weighingOpens(year: Int): LocalDate = LocalDate.of(year + 1, 1, 1)

fun goalLinkId(goal: UUID, kind: String, item: String): UUID = uuidV5(goal, "link:$kind:$item")
fun weighInId(goal: UUID, slot: String): UUID = uuidV5(goal, "weigh:$slot")
/** One goal of each built-in kind per year, whichever device makes it. */
fun yearGoalId(user: UUID, kind: GoalKind, year: Int): UUID = uuidV5(user, "goal:${kind.key}:$year")
