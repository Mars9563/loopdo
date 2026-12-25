package app.loopdo.shared.life

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LifeTest {
    private fun d(s: String) = LocalDate.parse(s)
    private val today = d("2026-12-22")

    // --- trackers

    @Test fun aNewTargetNeverRejudgesEarlierDays() {
        val t = listOf(Target(d("2026-12-01"), 2000), Target(d("2026-12-20"), 3000))
        assertEquals(2000, targetOn(t, d("2026-12-19"), Tracker.WATER))
        assertEquals(3000, targetOn(t, d("2026-12-20"), Tracker.WATER))
        assertEquals(2000, targetOn(t, d("2026-11-01"), Tracker.WATER)) // filled in later: the first target speaks for it
        assertEquals(2500, targetOn(emptyList(), today, Tracker.WATER))
    }

    @Test fun earlierDaysMayBeLoggedLaterOnesNot() {
        assertTrue(mayLogOn(d("2025-01-01"), today)); assertTrue(mayLogOn(today, today)); assertFalse(mayLogOn(today.plusDays(1), today))
    }

    @Test fun partsOfTheDay() {
        assertEquals(
            listOf(DayPart.NIGHT, DayPart.MORNING, DayPart.MORNING, DayPart.MIDDAY, DayPart.EVENING, DayPart.NIGHT, DayPart.NIGHT),
            listOf("03:59", "04:00", "10:59", "11:00", "16:00", "21:00", "00:10").map { dayPartAt(LocalTime.parse(it)) },
        )
    }

    @Test fun nights() {
        assertEquals(420, asleep(23 * 60 + 30, 6 * 60 + 30))
        assertEquals(480, asleep(60, 540))
        assertTrue(nightIsValid(0, 960)); assertFalse(nightIsValid(0, 961)); assertFalse(nightIsValid(400, 420)); assertFalse(nightIsValid(400, 400))
        assertEquals(0, usualTime(listOf(23 * 60 + 50, 10))) // midnight, not noon
        assertNull(usualTime(emptyList()))
    }

    @Test fun blankDaysAreLeftOutAndFoodIsNeverJudgedByCalories() {
        assertNull(dayScore(Tracker.WATER, null, 2500))
        assertEquals(.5, dayScore(Tracker.WATER, TrackerDay(1250), 2500))
        assertEquals(1.0, dayScore(Tracker.WATER, TrackerDay(4000), 2500))
        assertEquals(.75, dayScore(Tracker.FOOD, TrackerDay(9000, parts = 3), 2200))
        assertTrue(dayIsDone(Tracker.FOOD, TrackerDay(100, parts = 4), 2200))
        assertFalse(dayIsDone(Tracker.READING, TrackerDay(19), 20)); assertTrue(dayIsDone(Tracker.READING, TrackerDay(20), 20))
        assertTrue(dayIsDone(Tracker.MONEY, TrackerDay(500), 500)); assertFalse(dayIsDone(Tracker.MONEY, TrackerDay(501), 500))
        assertNull(averageLogged(emptyList())); assertEquals(3, averageLogged(listOf(2, 4)))
    }

    // --- reading and money

    @Test fun readingPaceAndFinish() {
        val pages = (0L..13L).associate { today.minusDays(it) to 20 }
        assertEquals(20.0, readingPace(pages, d("2026-01-01"), today))
        assertEquals(20.0, readingPace(mapOf(today to 40), today.minusDays(1), today)) // a book two days old isn't judged over 14
        assertEquals(today.plusDays(5), finishDay(100, 20.0, today)); assertNull(finishDay(100, 0.0, today)); assertEquals(today, finishDay(0, 0.0, today))
        assertEquals(30, pagesToLog(30, false, 100, 300)); assertEquals(20, pagesToLog(120, true, 100, 300))
        assertEquals(10, pagesToLog(500, false, 290, 300)); assertEquals(10, pagesToLog(500, true, 290, 300))
        assertNull(pagesToLog(90, true, 100, 300)); assertNull(pagesToLog(0, false, 1, 300))
        assertEquals(10, daysPerBook(11, 12, today)); assertNull(daysPerBook(12, 12, today)); assertEquals(1, daysPerBook(0, 200, today))
    }

    @Test fun moneyThatFits() {
        assertEquals(500_00, dayFits(20_000_00, 15_000_00, today)) // 10 days left with today
        assertEquals(0, dayFits(100, 200, today))
        assertEquals(1000_00, dayShare(31_000_00, today))
        assertEquals(listOf(0L, 5L, 5L, 12L), runningTotal(mapOf(d("2026-12-02") to 5L, d("2026-12-04") to 7L), YearMonth.of(2026, 12), d("2026-12-04")))
    }

    // --- goals

    private val n5 = UUID(0, 4); private val n4 = UUID(0, 3); private val n3 = UUID(0, 2); private val place = UUID(0, 9)
    private val road = listOf(
        Step(n5, null, d("2027-07-04"), 5), Step(n4, n5, d("2027-12-05"), 4), Step(n3, n4, d("2028-07-02"), 3), Step(place, n3, d("2028-10-01")),
    )

    @Test fun aGoalIsPassedOnlyOnceItsDateHasCome() {
        assertFalse(canPass(d("2027-07-04"), d("2027-07-03"))); assertTrue(canPass(d("2027-07-04"), d("2027-07-04"))); assertTrue(canPass(null, today))
    }

    @Test fun jlptDaysAreTheMockupsDays() {
        assertEquals(listOf(d("2027-07-04"), d("2027-12-05")), jlptDays(2027)); assertEquals(listOf(d("2028-07-02"), d("2028-12-03")), jlptDays(2028))
        assertEquals(d("2027-07-04"), nextJlpt(today)); assertEquals(d("2027-12-05"), nextJlpt(d("2027-07-04"))); assertEquals(d("2027-07-04"), nextJlpt(d("2026-12-06")))
    }

    @Test fun aNameTellsItsJlptLevel() {
        assertEquals(listOf(4, 2, 5, null, null, null), listOf("JLPT N4", "n2", "Pass the N5 test", "N6", "Run 10k", "JN1x").map(::jlptIn))
    }

    @Test fun missingAStepMovesEverythingAfterIt() {
        assertEquals(d("2027-12-05"), suggestedRetry(road[0])); assertNull(suggestedRetry(road[3]))
        val s = slip(road, n5, d("2027-12-05"))
        assertEquals(d("2028-07-02"), s[n4]); assertEquals(d("2028-12-03"), s[n3]); assertEquals(d("2029-03-04"), s[place])
        assertEquals(setOf(n3, place), slip(road, n3, d("2028-12-03")).keys) // nothing before it moves
        assertEquals(mapOf(place to d("2029-01-01")), slip(road, place, d("2029-01-01")))
        val passed = road.map { if (it.id == n5) it.copy(passedOn = d("2027-07-04")) else it }
        assertEquals(n4, currentStep(passed)?.id); assertFalse(n5 in slip(passed, n4, d("2028-07-02")))
    }

    @Test fun chainsAreOrderedAndNeverLoop() {
        val single = Step(UUID(0, 1), null, null)
        assertEquals(listOf(listOf(n5, n4, n3, place), listOf(single.id)), chains(road.shuffled(java.util.Random(3)).sortedBy { it.id != n5 } + single).sortedByDescending { it.size })
        assertEquals(listOf(listOf(n4, n3, place)), chains(road.drop(1))) // N5 deleted: the rest is still a chain
        val loop = listOf(Step(n5, n4, null), Step(n4, n5, null))
        assertEquals(setOf(n5, n4), chains(loop).flatten().toSet()); assertEquals(2, chains(loop).flatten().size)
        assertFalse(mayFollow(n5, place, road)); assertFalse(mayFollow(n5, n5, road)); assertTrue(mayFollow(single.id, place, road + single))
    }

    @Test fun percentAndPace() {
        assertEquals(75, goalPercent(listOf(Fed(7.0, 7.0), Fed(3.5, 7.0), Fed(0.0, 0.0)))); assertNull(goalPercent(listOf(Fed(0.0, 0.0))))
        assertEquals(Fed(1.5, 2.0), trackerFed(listOf(1.0, null, .5)))
        assertEquals(194 * 35L, paceTo(d("2027-07-04"), today, 35)); assertEquals(0, paceTo(today, d("2027-01-01"), 35))
        assertEquals(d("2028-01-01"), weighingOpens(2027))
    }

    @Test fun theCurveNeverSwingsPastItsPoints() {
        val x = floatArrayOf(0f, 1f, 2f, 3f, 5f, 6f); val y = floatArrayOf(0f, 10f, 10f, 2f, 3f, 30f)
        val m = monotoneSlopes(x, y)
        for (i in 0 until x.size - 1) for (k in 0..50) {
            val h = x[i + 1] - x[i]; val t = k / 50f
            val v = (2*t*t*t - 3*t*t + 1) * y[i] + (t*t*t - 2*t*t + t) * h * m[i] + (-2*t*t*t + 3*t*t) * y[i + 1] + (t*t*t - t*t) * h * m[i + 1]
            assertTrue(v in minOf(y[i], y[i + 1]) - 1e-3f..maxOf(y[i], y[i + 1]) + 1e-3f, "at $i+$t: $v")
        }
    }
}
