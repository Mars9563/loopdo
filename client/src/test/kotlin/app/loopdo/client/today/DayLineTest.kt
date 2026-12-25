package app.loopdo.client.today

import app.loopdo.shared.day.DaySettings
import app.loopdo.shared.day.DaySettingsVersion
import app.loopdo.shared.day.dayStartAt
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class DayLineTest {
    private fun v(zone: String, end: Int, at: Instant = Instant.EPOCH) = DaySettingsVersion(at, DaySettings(ZoneId.of(zone), LocalTime.of(end, 0)), null)
    private val ist = listOf(v("Asia/Kolkata", 4))
    private fun t(s: String) = Instant.parse(s)

    @Test fun `an ordinary day runs from day end to day end`() {
        // 16:00 IST is 12 of the 24 hours after 04:00.
        val l = dayLine(ist, listOf(DayAction(t("2026-12-22T04:30:00Z"), DayAction.Kind.HABIT)), t("2026-12-22T10:30:00Z"))
        assertEquals(.5f, l.now, .001f)
        assertEquals(.25f, l.marks.single().at, .001f)
    }

    @Test fun `after midnight it is still the day before`() {
        assertEquals(t("2026-12-21T22:30:00Z"), dayStartAt(ist, t("2026-12-22T21:00:00Z"))) // 02:30 on the 23rd
        assertEquals(t("2026-12-22T22:30:00Z"), dayStartAt(ist, t("2026-12-22T22:30:00Z"))) // 04:00 sharp: the new day
    }

    @Test fun `short and long days fill the whole line`() {
        val berlin = listOf(v("Europe/Berlin", 4))
        // 25 October 2026 turns the clock back at 03:00: the day before (04:00 to 04:00) has 25 hours.
        assertEquals(12.5f / 25, dayLine(berlin, emptyList(), t("2026-10-24T14:30:00Z")).now, .001f)
        // 28 March 2027 turns it forward: 23 hours.
        assertEquals(11.5f / 23, dayLine(berlin, emptyList(), t("2027-03-27T14:30:00Z")).now, .001f)
    }

    @Test fun `a changed day end starts today when it took over`() {
        val change = t("2026-12-21T22:30:00Z") // 04:00 on the 22nd, when a 06:00 day end begins to count
        val versions = ist + v("Asia/Kolkata", 6, change).copy(floorDate = java.time.LocalDate.of(2026, 12, 22))
        assertEquals(change, dayStartAt(versions, t("2026-12-21T23:00:00Z")))
    }

    @Test fun `a mark never lies after now or before the day`() {
        val l = dayLine(ist, listOf(DayAction(t("2026-12-22T12:00:00Z"), DayAction.Kind.TASK), DayAction(t("2026-12-20T12:00:00Z"), DayAction.Kind.JOURNAL)), t("2026-12-22T10:30:00Z"))
        assertEquals(listOf(0f, .5f), l.marks.map { it.at })
    }

    @Test fun everyFourthHourIsMarked() {
        val l = dayLine(ist, emptyList(), t("2026-12-22T10:30:00Z")) // the day runs 04:00 to 04:00
        assertEquals(listOf("08", "12", "16", "20", "00"), l.hours.map { it.second })
        assertEquals(4f / 24, l.hours[0].first, .001f)
    }

    @Test fun marksTakeTheColourOfTheirHabitThenOfTheirKind() {
        val at = t("2026-12-22T04:30:00Z")
        val l = dayLine(ist, listOf(DayAction(at, DayAction.Kind.HABIT, item = "gym", words = "Gym"), DayAction(at.plusSeconds(60), DayAction.Kind.TASK), DayAction(at.plusSeconds(120), DayAction.Kind.FOOD, color = "yellow")), t("2026-12-22T10:30:00Z"), mapOf("gym" to "lime"))
        assertEquals(listOf("lime", "green", "yellow"), l.marks.map { it.color })
        assertEquals("Gym", l.marks[0].words)
    }

    @Test fun theUsualDayIsHighestWhereMostHappens() {
        val before = (1L..5).map { DayAction(t("2026-12-22T04:30:00Z").minusSeconds(86_400 * it), DayAction.Kind.HABIT) } + DayAction(t("2026-12-21T14:30:00Z"), DayAction.Kind.HABIT)
        val l = dayLine(ist, emptyList(), t("2026-12-22T10:30:00Z"), before = before)
        val top = l.usual.indices.maxBy { l.usual[it] }
        assertEquals(6f / 24, top / l.usual.size.toFloat(), .02f) // 10:00, six hours into the day
        assertEquals(.5f, l.usual[top], .001f)
        assertEquals(emptyList(), dayLine(ist, emptyList(), t("2026-12-22T10:30:00Z")).usual)
    }
}
