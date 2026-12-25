package app.loopdo.client.life

import app.loopdo.client.today.HabitItem
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TaskRow
import app.loopdo.client.today.TodayModel
import app.loopdo.client.today.TodayRows
import app.loopdo.client.today.colorsOf
import app.loopdo.client.today.short
import app.loopdo.client.today.taskItems
import app.loopdo.shared.habit.DayOutcome
import app.loopdo.shared.habit.Habit
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.HabitLog
import app.loopdo.shared.habit.HabitSchedule
import app.loopdo.shared.habit.habitOutcomes
import app.loopdo.shared.habit.isSwitchedOff
import app.loopdo.shared.life.Fed
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.life.TrackerDay
import app.loopdo.shared.life.canPass
import app.loopdo.shared.life.chains
import app.loopdo.shared.life.currentStep
import app.loopdo.shared.life.dayScore
import app.loopdo.shared.life.dayShare
import app.loopdo.shared.life.goalPercent
import app.loopdo.shared.life.paceTo
import app.loopdo.shared.life.slip
import app.loopdo.shared.life.suggestedRetry
import app.loopdo.shared.life.trackerFed
import app.loopdo.shared.life.weighingOpens
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

// Goals as plain data: the chains, what feeds each step and how well, and the four goals of a year.

private val LONG = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)
private val MONTH_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
/** "Sun 4 Jul 2027". */
fun LocalDate.full(): String = format(LONG)

/** Something that can feed a goal, as it stands today. */
data class Source(
    val feed: Feed, val name: String, val color: String,
    /** Of today's aim, 0..1, and whether it is done. */
    val share: Float, val done: Boolean,
    /** "5 of 10 kanji today". */
    val say: String,
    /** The last seven days; not known for a task or before the first judged day. */
    val week: Fed?,
    val habit: HabitItem? = null, val task: TaskItem? = null,
) {
    val percent: Int? get() = week?.share?.let { (it * 100).roundToInt() }
    /** Steady for one thing: what the graph remembers a node's place by. */
    val key: String get() = when (feed) { is Feed.OfHabit -> "h:${feed.id}"; is Feed.OfTask -> "t:${feed.id}"; is Feed.OfTracker -> "w:${feed.tracker.key}" }
}

data class Linked(val linkId: String, val source: Source)

data class GoalStep(val goal: Goal, val fed: List<Linked>, val today: LocalDate, val current: Boolean) {
    val passed get() = goal.passedOn != null
    val place get() = goal.kind == GoalKind.PLACE
    /** "N4" on the node of a JLPT step, "ICELAND" on the sun; else the percent stands there. */
    val short: String? get() = goal.jlpt?.let { "N$it" } ?: goal.title.takeIf { place }?.uppercase()?.let { if (it.length > 7) it.take(6) + "…" else it }
    val percent: Int? get() = goalPercent(fed.mapNotNull { it.source.week })
    val daysLeft: Int? get() = goal.end?.let { ChronoUnit.DAYS.between(today, it).toInt() }
    val date: String? get() = goal.end?.let { if (place) it.format(MONTH_YEAR) else it.full() }
    val canPass get() = !passed && canPass(goal.end, today)
    /** Its date has come: passed or missed is the owner's to say. */
    val due get() = !passed && goal.end != null && today >= goal.end
    /** What to try next by itself: the JLPT's next test. Null = the owner picks a date. */
    val retry: LocalDate? get() = suggestedRetry(goal.step)
}

data class Chain(val steps: List<GoalStep>) {
    val last get() = steps.last()
    val now: GoalStep get() = steps.firstOrNull { it.current } ?: steps.last()
    val finished get() = steps.all { it.passed }
    operator fun get(goalId: String) = steps.firstOrNull { it.goal.id == goalId }
    /** All dates after trying [goalId] again on [date]. */
    fun slip(goalId: String, date: LocalDate): Map<UUID, LocalDate> = slip(steps.map { it.goal.step }, UUID.fromString(goalId), date)
}

/** A goal of the year; [goal] null = not started. */
data class YearGoal(val kind: GoalKind, val goal: Goal?, val head: String, val sub: String)

class Goals(val life: Life, val rows: TodayRows, val model: TodayModel) {
    private val today = life.today
    private val goals = life.rows.goals.filter { !it.kind.ofYear }

    /** Everything that could feed a goal: habits first, then the trackers that are on. */
    val sources: List<Source> by lazy { habits.values + Tracker.entries.filter(life.prefs::on).map(::tracker) }

    private val habits: Map<String, Source> by lazy {
        val colors = colorsOf(rows.habits); val items = model.habits.associateBy { it.id }; val from = today.minusDays(6)
        rows.habits.filter { it.deletedAt == null && it.archivedOn == null }.sortedWith(compareBy({ it.sortOrder }, { it.title })).associate { h ->
            val schedules = rows.schedules.filter { it.habitId == h.id }.map { HabitSchedule(it.validFrom, it.recurrence, it.weekdays, it.target) }
            val seen = habitOutcomes(Habit(h.id, h.kind, h.target, schedules, null), rows.logs.filter { it.habitId == h.id }.map { HabitLog(it.date, it.count, it.verified) }, today).filter { it.first >= from }
            val done = seen.count { it.second == DayOutcome.SUCCESS }; val missed = seen.count { it.second == DayOutcome.MISS }
            val i = items[h.id]
            val say = when {
                isSwitchedOff(schedules, today) && i == null -> "off"
                i == null -> "not due today"
                h.kind == HabitKind.COUNT -> "${i.count} of ${i.target}${h.unit?.let { " $it" }.orEmpty()} today"
                i.count >= i.target -> "done today"
                h.reminderTime != null -> "today at ${h.reminderTime}"
                else -> "not yet today"
            }
            h.id to Source(Feed.OfHabit(h.id), h.title, colors[h.id] ?: "cyan", i?.let { (it.count.toFloat() / it.target).coerceAtMost(1f) } ?: 0f, i != null && i.count >= i.target, say, Fed(done.toDouble(), (done + missed).toDouble()), habit = i)
        }
    }

    private fun day(t: Tracker, d: LocalDate): TrackerDay? = when (t) {
        Tracker.WATER -> life.drunk[d]?.let(::TrackerDay)
        Tracker.SLEEP -> life.slept(d)?.let { TrackerDay(it.toLong()) }
        Tracker.FOOD -> life.parts(d).count { it != null }.takeIf { it > 0 }?.let { TrackerDay(life.kcal(d).toLong(), it) }
        Tracker.READING -> life.read[d]?.let { TrackerDay(it.toLong()) }
        Tracker.MONEY -> life.paid[d]?.let(::TrackerDay)
    }
    private fun aim(t: Tracker, d: LocalDate): Long = life.target(t, d).let { if (t == Tracker.MONEY) dayShare(it, d) else it }

    private fun tracker(t: Tracker): Source {
        val now = dayScore(t, day(t, today), aim(t, today)) ?: 0.0
        // Today counts only once it is done, like a habit: a morning is never a bad day.
        val scores = (1L..6).map { today.minusDays(it) }.map { dayScore(t, day(t, it), aim(t, it)) } + now.takeIf { it >= 1.0 }
        val (name, color) = TRACKER_LOOK.getValue(t)
        val say = when (t) {
            Tracker.WATER -> "${life.water(life.drunk[today] ?: 0, liters = true)} of ${life.water(aim(t, today), liters = true)} today"
            Tracker.SLEEP -> life.slept(today)?.let { "${hours(it)} last night" } ?: "last night isn't written down"
            Tracker.FOOD -> "${life.parts(today).count { it != null }} of 4 logged today"
            Tracker.READING -> (life.read[today] ?: 0).let { "$it ${if (it == 1) "page" else "pages"} today" }
            Tracker.MONEY -> if (life.left >= 0) "${life.cash(life.left)} left this month" else "${life.cash(-life.left)} over this month"
        }
        return Source(Feed.OfTracker(t), name, color, now.toFloat(), now >= 1.0, say, trackerFed(scores))
    }

    private val taskItem: (TaskRow) -> TaskItem = taskItems(rows.lists, rows.focus, today)
    private fun task(id: String): Source? = rows.tasks.firstOrNull { it.id == id }?.let(::taskSource)
    private fun taskSource(r: TaskRow): Source {
        val done = r.completedOn != null
        val say = when { done -> "done"; r.dueDate == null -> "no date yet"; r.dueDate == today -> "due today"; r.dueDate < today -> "late since ${r.dueDate.short()}"; else -> "due ${r.dueDate.short()}" }
        return Source(Feed.OfTask(r.id), r.title, "green", if (done) 1f else 0f, done, say, null, task = taskItem(r))
    }
    /** One-off open tasks that feed no goal yet, the newest first. */
    val freeTasks: List<Source> by lazy {
        val taken = life.rows.links.filter { it.kind == "task" }.map { it.item }.toSet()
        rows.tasks.filter { it.completedOn == null && it.templateId == null && it.id !in taken }.sortedByDescending { it.sortOrder }.map(::taskSource)
    }

    private val bySource by lazy { sources.associateBy { it.key } }
    private fun linked(l: GoalLink): Linked? = when (l.kind) {
        "habit" -> habits[l.item]; "task" -> l.item?.let(::task); else -> l.tracker?.let { bySource["w:${it.key}"] }
    }?.let { Linked(l.id, it) }

    val chains: List<Chain> by lazy {
        val byId = goals.associateBy { it.id }; val links = life.rows.links.groupBy { it.goalId }
        chains(goals.map { it.step }).map { ids ->
            val steps = ids.mapNotNull { byId[it.toString()] }; val now = currentStep(steps.map { it.step })?.id?.toString()
            Chain(steps.map { g -> GoalStep(g, links[g.id].orEmpty().mapNotNull(::linked), today, g.id == now) })
        }
    }
    fun chainOf(goalId: String): Chain? = chains.firstOrNull { it[goalId] != null }
    /** The goals a new one can come after: the last step of each chain. */
    val ends: List<Goal> get() = chains.map { it.last.goal }.filter { it.passedOn == null }
    /** The goals [f] feeds, for the pages of a habit or a tracker. */
    fun fedBy(f: Feed): List<Goal> {
        val key = when (f) { is Feed.OfHabit -> "h:${f.id}"; is Feed.OfTask -> "t:${f.id}"; is Feed.OfTracker -> "w:${f.tracker.key}" }
        return chains.flatMap { it.steps }.filter { s -> !s.passed && s.fed.any { it.source.key == key } }.map { it.goal }
    }

    /** "6,790 words and 1,940 kanji": what keeping today's pace brings by the goal's date. */
    fun pacing(s: GoalStep): String? {
        val end = s.goal.end?.takeIf { it > today } ?: return null
        return s.fed.mapNotNull { l -> l.source.habit?.takeIf { it.kind == HabitKind.COUNT && it.unit != null }?.let { "${num(paceTo(end, today, it.target))} ${it.unit}" } }.take(3)
            .takeIf { it.isNotEmpty() }?.let { if (it.size == 1) it[0] else it.dropLast(1).joinToString(", ") + " and " + it.last() }
    }

    // ---- the four goals of a year ----
    fun yearRow(k: GoalKind, year: Int = today.year): Goal? = life.rows.goals.firstOrNull { it.kind == k && it.year == year }
    val daysLeftInYear: Int get() = today.lengthOfYear() - today.dayOfYear
    fun litersByMonth(year: Int): List<Double> = Month.entries.map { m -> life.drunk.filterKeys { it.year == year && it.month == m }.values.sum() / 1000.0 }
    fun sleepByMonth(year: Int): List<Int?> = Month.entries.map { m -> life.rows.nights.filter { it.morning.year == year && it.morning.month == m }.mapNotNull { life.slept(it.morning) }.let { l -> if (l.isEmpty()) null else l.average().roundToInt() } }
    fun kcalByMonth(year: Int): List<Int?> = Month.entries.map { m -> val ym = YearMonth.of(year, m); (1..ym.lengthOfMonth()).map(ym::atDay).filter { it < today }.map(life::kcal).filter { it > 0 }.let { l -> if (l.isEmpty()) null else l.average().roundToInt() } }
    private fun sleptIn(year: Int) = life.rows.nights.filter { it.morning.year == year }.mapNotNull { life.slept(it.morning) }
    fun sleptMinutes(year: Int): Int = sleptIn(year).sum()
    fun sleepAverage(year: Int): Int? = sleptIn(year).let { if (it.isEmpty()) null else it.average().roundToInt() }
    fun weighed(g: Goal, end: Boolean): WeighIn? = life.rows.weighIns.firstOrNull { it.goalId == g.id && it.slot == if (end) "end" else "start" }
    fun opensIn(g: Goal): Int = ChronoUnit.DAYS.between(today, weighingOpens(g.year ?: today.year)).toInt()

    /** The four in a row, for the list. A weight goal of last year stays until its second weighing is done. */
    val yearGoals: List<YearGoal> by lazy {
        GoalKind.entries.filter { it.ofYear }.map { k ->
            val last = yearRow(k, today.year - 1)?.takeIf { k == GoalKind.WEIGHT && weighed(it, false) != null && weighed(it, true) == null && today.dayOfYear <= 31 }
            val g = last ?: yearRow(k)
            when {
                g == null -> YearGoal(k, null, "", "")
                k == GoalKind.BOOKS -> YearGoal(k, g, "${life.shelfOf(today.year).size} of ${g.target ?: 12}", "books this year")
                k == GoalKind.WATER -> YearGoal(k, g, "${num(litersByMonth(today.year).sum().roundToInt().toLong())} L", "of ${num((g.target ?: 800_000) / 1000)} this year")
                k == GoalKind.SLEEP -> YearGoal(k, g, sleepAverage(today.year)?.let(::hours) ?: "--", "you said ${hours(life.target(Tracker.SLEEP).toInt())}")
                else -> {
                    val a = weighed(g, false); val b = weighed(g, true); val open = opensIn(g)
                    YearGoal(k, g, (b ?: a)?.let { "${kilos(it.grams)} kg" } ?: "-- kg", when {
                        a == null -> "weigh in once"; b != null -> "on ${b.on.day()} ${b.on.year}"; open <= 0 -> "look now"; open == 1 -> "next look tomorrow"; else -> "next look in $open days"
                    })
                }
            }
        }
    }

    companion object {
        val TRACKER_LOOK = mapOf(Tracker.WATER to ("Water" to "blue"), Tracker.SLEEP to ("Sleep" to "violet"), Tracker.FOOD to ("Food" to "orange"), Tracker.READING to ("Reading" to "pink"), Tracker.MONEY to ("Spending" to "teal"))
        val KIND_LOOK = mapOf(GoalKind.BOOKS to ("Books" to "pink"), GoalKind.WATER to ("Water" to "blue"), GoalKind.SLEEP to ("Sleep" to "violet"), GoalKind.WEIGHT to ("Weight" to "orange"))
    }
}

/** "+1.4 kg in a year". */
fun weightChange(from: Int, to: Int): String = (to - from).let { d -> (if (d > 0) "+" else if (d < 0) "−" else "") + kilos(abs(d)) + " kg in a year" }
