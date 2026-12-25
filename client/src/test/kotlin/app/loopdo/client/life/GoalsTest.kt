package app.loopdo.client.life

import app.loopdo.client.today.HabitRow
import app.loopdo.client.today.LogRow
import app.loopdo.client.today.ScheduleRow
import app.loopdo.client.today.TaskRow
import app.loopdo.client.today.TodayRows
import app.loopdo.client.today.short
import app.loopdo.client.today.toModel
import app.loopdo.shared.day.DaySettings
import app.loopdo.shared.day.DaySettingsVersion
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.Recurrence
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Tracker
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Chains and year goals as the pages say them (Tue 22 Dec 2026, 20:40). */
class GoalsTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun id(n: Int) = "00000000-0000-0000-0000-%012d".format(n)
    private fun d(s: String) = LocalDate.parse(s)
    private fun goal(n: Int, title: String, end: String?, after: Int? = null, jlpt: Int? = null, kind: GoalKind = GoalKind.GOAL, passed: String? = null) =
        Goal(id(n), title, kind, null, end?.let(::d), after?.let(::id), null, null, jlpt, n, passed?.let(::d), emptyMap(), emptyMap())
    private fun year(n: Int, kind: GoalKind, year: Int, target: Long? = null) = Goal(id(n), kind.key, kind, year, null, null, target, null, null, n, null, emptyMap(), emptyMap())

    private val since = today.minusDays(30)
    private val habits = listOf(
        HabitRow("v", "Vocab", HabitKind.COUNT, 35, null, null, 0, 5, "words"), HabitRow("k", "Kanji", HabitKind.COUNT, 10, null, null, 1, 1, "kanji"),
        HabitRow("g", "Gym", HabitKind.YES_NO, 1, LocalTime.of(18, 0), null, 2),
    )
    // Vocab: every day but two of the last six; Kanji: every one of them; today neither is finished.
    private val logs = (1L..6).map { today.minusDays(it) }.flatMap { listOf(LogRow("v", it, if (it.dayOfMonth in 17..18) 3 else 35), LogRow("k", it, 10)) } + LogRow("k", today, 5)
    private val tasks = listOf(TaskRow("t1", null, "Send the exam form", d("2027-03-12"), null, null, 1), TaskRow("t2", null, "Buy a book", null, null, null, 2))

    private fun goals(life: LifeRows, tasks: List<TaskRow> = this.tasks): Goals {
        val rows = TodayRows(
            listOf(DaySettingsVersion(Instant.parse("2020-01-01T00:00:00Z"), DaySettings(zone, LocalTime.of(4, 0)), null)), since.atStartOfDay(zone).toInstant(), habits,
            habits.map { ScheduleRow(it.id, since, Recurrence.DAILY, emptySet(), it.target) }, logs, tasks, emptyList(), emptySet(), emptySet(),
        )
        return Goals(Life(life, today, zone, LocalTime.of(20, 40)), rows, rows.toModel(today.atTime(20, 40).atZone(zone).toInstant())!!.first)
    }
    private val chain = listOf(goal(1, "JLPT N5", "2027-07-04", jlpt = 5), goal(2, "JLPT N4", "2027-12-05", 1, 4), goal(3, "JLPT N3", "2028-07-02", 2, 3), goal(4, "Iceland", "2028-10-01", 3, kind = GoalKind.PLACE), goal(5, "Good health", null))
    private fun link(goal: Int, kind: String, item: String?, t: Tracker? = null) = GoalLink("l$goal$item$t", id(goal), kind, item, t)

    @Test fun aChainKnowsItsStepItsPercentAndItsPace() {
        val g = goals(LifeRows(goals = chain, links = listOf(link(1, "habit", "v"), link(1, "habit", "k"), link(1, "task", "t1"), link(1, "habit", "gone"))))
        assertEquals(listOf(4, 1), g.chains.map { it.steps.size })
        val now = g.chains[0].now
        assertEquals(Triple("N5", 194, "Sun 4 Jul 2027"), Triple(now.short, now.daysLeft, now.date))
        assertEquals("ICELAND" to "October 2028", g.chains[0].last.let { it.short to it.date })
        assertEquals(listOf("Vocab", "Kanji", "Send the exam form"), now.fed.map { it.source.name }) // a deleted habit is simply gone
        assertEquals(listOf(67, 100, null), now.fed.map { it.source.percent }) // today isn't over, so it isn't a miss
        assertEquals(83, now.percent)
        assertEquals(listOf("0 of 35 words today", "5 of 10 kanji today", "due ${tasks[0].dueDate!!.short()}"), now.fed.map { it.source.say })
        assertEquals("6,790 words and 1,940 kanji", g.pacing(now))
        assertFalse(now.canPass)
        assertEquals(listOf("t2"), g.freeTasks.map { (it.feed as Feed.OfTask).id })
        assertEquals(listOf("JLPT N5"), g.fedBy(Feed.OfHabit("v")).map { it.title })
        assertEquals("today at 18:00", g.sources.first { it.name == "Gym" }.say)
    }

    @Test fun missingATestMovesEverythingAfterIt() {
        val c = goals(LifeRows(goals = chain)).chains[0]
        assertEquals(d("2027-12-05"), c.now.retry)
        assertEquals(listOf("2027-12-05", "2028-07-02", "2028-12-03", "2029-03-04").map(::d), c.slip(id(1), c.now.retry!!).values.toList())
    }

    @Test fun aPassedStepHandsOver() {
        val c = goals(LifeRows(goals = listOf(goal(1, "JLPT N5", "2026-12-06", jlpt = 5, passed = "2026-12-06"), goal(2, "JLPT N4", "2026-12-22", 1, 4)))).chains.single()
        assertEquals("JLPT N4", c.now.goal.title); assertTrue(c.now.canPass); assertTrue(c.now.due); assertFalse(c.steps[0].canPass)
        assertEquals("100%", "${goals(LifeRows(goals = listOf(goal(1, "x", null)), links = listOf(link(1, "habit", "k")))).chains[0].now.percent}%")
    }

    @Test fun trackersFeedByTheirOwnRule() {
        val g = goals(LifeRows(drinks = listOf(Drink("a", today, Instant.EPOCH, 1_100), Drink("b", today.minusDays(1), Instant.EPOCH, 2_500)), nights = listOf(Night("n", today, 1_380, 420))))
        val by = g.sources.associateBy { it.name }
        assertEquals("1.1 L of 2.5 L today" to 100, by.getValue("Water").let { it.say to it.percent }) // yesterday full, today not over, blank days left out
        assertEquals("8h 00m last night", by.getValue("Sleep").say); assertTrue(by.getValue("Sleep").done)
        assertEquals("0 of 4 logged today" to null, by.getValue("Food").let { it.say to it.percent })
        assertEquals("0 pages today", by.getValue("Reading").say)
    }

    @Test fun theFourOfTheYear() {
        val w = year(9, GoalKind.WEIGHT, 2026)
        val g = goals(LifeRows(
            goals = listOf(year(7, GoalKind.BOOKS, 2026, 12), w), weighIns = listOf(WeighIn(w.id, "start", d("2026-01-01"), 72_400)),
            books = listOf(Book("b", "1984", null, 328, "moss", 0)), readings = listOf(Reading("r", "b", d("2026-02-01"), d("2026-03-01"), Instant.EPOCH)),
        ))
        assertEquals(listOf("1 of 12", "", "", "72.4 kg"), g.yearGoals.map { it.head })
        assertNull(g.yearGoals[1].goal)
        assertEquals("next look in 10 days", g.yearGoals[3].sub)
        assertEquals("+1.4 kg in a year", weightChange(72_400, 73_800))
    }
}
