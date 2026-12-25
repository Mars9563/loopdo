package app.loopdo.client.stats


import app.loopdo.shared.life.Tracker
import app.loopdo.shared.life.Target
import app.loopdo.client.life.TrackerPrefs
import app.loopdo.client.life.Night
import app.loopdo.client.life.LifeRows
import app.loopdo.client.life.Drink
import app.loopdo.shared.day.DaySettings
import app.loopdo.shared.day.DaySettingsVersion
import app.loopdo.shared.habit.Habit
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.HabitLog
import app.loopdo.shared.habit.HabitSchedule
import app.loopdo.shared.habit.Recurrence
import app.loopdo.shared.stats.Focus
import app.loopdo.shared.stats.FocusKind
import app.loopdo.shared.stats.StatHabit
import app.loopdo.shared.stats.StatTask
import app.loopdo.shared.stats.WeekInput
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The stats tab and the weekly review as pure models (M8). Week 47 = mon 16 – sun 22 nov 2026. */
class StatsModelTest {
    private val versions = listOf(DaySettingsVersion(Instant.EPOCH, DaySettings(ZoneId.of("Asia/Kolkata"), LocalTime.of(4, 0)), null))
    private val w47 = LocalDate.of(2026, 11, 16)
    private val w48 = LocalDate.of(2026, 11, 23)
    private val gym = Habit("gym", HabitKind.YES_NO, 1, listOf(HabitSchedule(LocalDate.of(2026, 11, 1), Recurrence.DAILY)))
    private val focus47 = Focus("f1", w47, FocusKind.HABIT, "gym", "gym", 4, null)
    private val focus48 = Focus("f2", w48, FocusKind.HABIT, "gym", "gym", 5, null)
    private fun rows(focus: List<Focus> = listOf(focus47)) = StatsRows(
        versions,
        WeekInput(
            listOf(StatHabit(gym, "gym", 0)),
            mapOf("gym" to listOf(16, 17, 18).map { HabitLog(LocalDate.of(2026, 11, it), 1) }),
            listOf(StatTask("t1", "pay rent", LocalDate.of(2026, 11, 25), null, null)),
            emptySet(),
        ),
        moods = mapOf(LocalDate.of(2026, 11, 16) to 4), journalDays = emptySet(), focus = focus,
    )
    private val sun = LocalDate.of(2026, 11, 22)
    private val mon = LocalDate.of(2026, 11, 23)
    private val wed = LocalDate.of(2026, 11, 18)

    @Test fun reviewOnSundayIsThisWeekAndEditable() {
        val r = buildReview(rows(), sun, weekStart = null)
        assertEquals(w47, r.review.start)
        assertTrue(r.isLastDay)
        assertEquals(listOf("gym 4×  →  3/4 so far"), r.lastWeekSaid)
        assertEquals(listOf(Said("gym 4 times", "3 of 4", null)), r.said)
        assertEquals(w48, r.nextWeek)
        assertTrue(r.canEdit)
        assertEquals("Pick 1 or 2", r.nextNote)
    }

    @Test fun reviewOnMondayIsLastWeekAndEditsThisWeek() {
        val r = buildReview(rows(listOf(focus47, focus48)), mon, weekStart = null)
        assertEquals(w47, r.review.start)
        assertEquals(listOf("gym 4×  →  3/4 · missed by 1"), r.lastWeekSaid)
        assertEquals(listOf(Said("gym 4 times", "3 of 4", false)), r.said)
        assertEquals(0, r.kept)
        assertEquals(w48, r.nextWeek)
        assertEquals(listOf(focus48), r.next)
        assertTrue(r.canEdit)
    }

    @Test fun reviewMidweekIsReadOnly() {
        val r = buildReview(rows(), wed, weekStart = null)
        assertEquals(w47, r.review.start)
        assertFalse(r.canEdit)
        assertEquals("Opens on Sunday", r.nextNote)
    }

    @Test fun pagingBackIsReadOnly() {
        val r = buildReview(rows(), sun, weekStart = w47.minusDays(7))
        assertEquals(46, r.review.number)
        assertFalse(r.canEdit)
        assertEquals("Closed", r.nextNote)
        assertTrue(r.canGoForward)
        assertFalse(buildReview(rows(), sun, weekStart = null).canGoForward) // nothing after the current week
    }

    @Test fun pickerListsHabitsAndOpenTasksWithGoals() {
        val p = buildReview(rows(), sun, weekStart = null).picker
        assertEquals(listOf(PickItem(FocusKind.HABIT, "gym", "gym", goal = 7, deadline = null, note = "7 due")), p.filter { it.kind == FocusKind.HABIT })
        assertEquals(listOf(PickItem(FocusKind.TASK, "t1", "pay rent", goal = null, deadline = LocalDate.of(2026, 11, 25), note = "Due Wed")), p.filter { it.kind == FocusKind.TASK })
    }

    @Test fun sundayIsTheOnlyDayThatSilencesThePing() {
        assertEquals(sun, sundayToSilence(sun))
        assertNull(sundayToSilence(mon))
    }

    private fun day(s: StatsUi, d: LocalDate) = s.show.bars[d.dayOfYear - 1]!!

    @Test fun theYearShowsEverythingThenOneThing() {
        val s = buildStats(rows(), wed, 2026)
        assertEquals(47, s.week.number)
        assertEquals(DayBar(1f, 4, false, true, "Mon 16 Nov", "1 of 1 done, good"), day(s, LocalDate.of(2026, 11, 16)))
        assertEquals("Nothing due", day(s, LocalDate.of(2026, 3, 5)).sub)
        assertEquals("3 perfect" to "days in 2026", s.show.head to s.show.sub)
        assertEquals(listOf(null, "gym", YEAR_WATER, YEAR_SLEEP), s.show.chips.map { it.key })
        assertNull(s.show.bars[wed.dayOfYear]) // tomorrow
        assertEquals(1, s.show.moodDays)

        val gym = buildStats(rows(), wed, 2026, "gym")
        assertEquals("3 days" to "gym", gym.show.head to gym.show.sub)
        assertEquals("gym, not done", day(gym, LocalDate.of(2026, 11, 15)).sub)
        assertFalse(day(gym, LocalDate.of(2026, 11, 16)).perfect) // the white dot is for whole days only
    }

    @Test fun theYearOfWaterAndSleep() {
        val life = LifeRows(
            targets = mapOf(Tracker.WATER to listOf(Target(LocalDate.of(2026, 1, 1), 2_000))),
            drinks = listOf(500, 500).mapIndexed { i, ml -> Drink("d$i", wed, Instant.EPOCH, ml) }, nights = listOf(Night("n", wed, 23 * 60, 6 * 60 + 30)),
        )
        val w = buildStats(rows(), wed, 2026, YEAR_WATER, life = life)
        assertEquals(DayBar(.5f, 0, true, false, "Wed 18 Nov", "Water, 1 L"), day(w, wed))
        assertEquals("Water, not logged", day(w, wed.minusDays(1)).sub)
        assertEquals("1 day" to "Water", w.show.head to w.show.sub)
        assertEquals("Sleep, 7h 30m", day(buildStats(rows(), wed, 2026, YEAR_SLEEP, life = life), wed).sub)
        // Switched off while it was shown: back to everything.
        assertNull(buildStats(rows(), wed, 2026, YEAR_WATER, life = life.copy(prefs = TrackerPrefs(off = setOf(Tracker.WATER)))).show.key)
    }

    @Test fun weekRangeAcrossMonths() {
        assertEquals("16 to 22 Nov", weekRange(w47))
        assertEquals("30 Nov to 6 Dec", weekRange(LocalDate.of(2026, 11, 30)))
    }
}
