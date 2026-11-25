package app.loopdo.client.journal


import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

/** The journal as a time log (M6, locked journal-log-v2): stamps, order, 30-minute blocks, line edits. */
class JournalLogTest {
    private fun t(h: Int, m: Int) = LocalTime.of(h, m)
    private fun lines(b: LogBlock) = b.items.map { when (it) { is LogItem.Line -> it.line.text; is LogItem.Photo -> "photo:${it.id}" } }

    @Test
    fun stampFormatsHoursAndMinutes() {
        assertEquals(listOf("a", "b"), splitInput("a\n\n  b  "))
        assertEquals("[09:05] a", shown(t(9, 5), "a"))
        assertEquals(listOf(LogLine(t(9, 5), "a"), LogLine(null, "old line")), parseLines("[09:05] a\nold line\n\n"))
    }

    @Test
    fun untimedLinesComeFirst() {
        val blocks = dayLog("[11:00] new\nwritten before times\n[11:05] newer", emptyList())
        assertEquals(listOf(listOf("written before times"), listOf("new", "newer")), blocks.map(::lines))
    }

    @Test
    fun photosMergeByTime() {
        val text = "[11:00] so i heard something funny today.\n[13:00] had this for lunch\n[22:40] gym skipped"
        val blocks = dayLog(text, listOf("p1" to t(11, 0), "p2" to t(13, 2), "p3" to null))
        assertEquals(
            listOf(
                listOf("so i heard something funny today.", "photo:p1"),
                listOf("had this for lunch", "photo:p2"),
                listOf("gym skipped", "photo:p3"), // a photo without a time goes last
            ),
            blocks.map(::lines),
        )
    }

    @Test
    fun gapOf30MinutesStartsABlock() {
        assertEquals(1, dayLog("[10:00] a\n[10:29] b", emptyList()).size)
        assertEquals(2, dayLog("[10:00] a\n[10:30] b", emptyList()).size)
    }

    @Test
    fun afterMidnightLineStaysInOrder() {
        // Day end 04:00: a line at 01:30 belongs to the same LoopDo day and stays after 23:50 (save order).
        val blocks = dayLog("[23:50] late night\n[01:30] still up", listOf("p" to t(0, 10)))
        assertEquals(listOf("late night", "photo:p", "still up"), blocks.flatMap(::lines))
    }

    @Test
    fun rowsCarryTheirIdsAndShowTheirStamp() {
        // M6.5: a line is a row; an edit or delete names its id, never its text (two equal lines stay apart).
        val blocks = dayLog(listOf(DayLine("a", t(13, 0), "ok"), DayLine("b", t(13, 0), "ok")), emptyList())
        val items = blocks.flatMap { it.items }.filterIsInstance<LogItem.Line>()
        assertEquals(listOf("a", "b"), items.map { it.id })
        assertEquals("[13:00] ok", items.first().raw)
    }

    @Test
    fun photosAndLinesOfOneMinuteKeepTheirRealOrder() {
        // Owner's #9: a photo, then text a few seconds later, showed the text first (order went by the minute).
        fun ts(m: Int, s: Int) = LocalTime.of(19, m, s)
        val after = dayLog(listOf(DayLine("l", ts(2, 40), "after")), listOf("p" to ts(2, 10)))
        assertEquals(listOf("photo:p", "after"), after.flatMap(::lines))
        val between = dayLog(listOf(DayLine("a", ts(2, 5), "first"), DayLine("b", ts(2, 50), "last")), listOf("p" to ts(2, 30)))
        assertEquals(listOf("first", "photo:p", "last"), between.flatMap(::lines))
        // Two photos around two lines, and across midnight (the day starts at 04:00).
        val night = dayLog(
            listOf(DayLine("a", LocalTime.of(23, 59, 58), "a"), DayLine("b", LocalTime.of(0, 0, 4), "b")),
            listOf("p2" to LocalTime.of(0, 0, 2), "p1" to LocalTime.of(23, 59, 50)),
        )
        assertEquals(listOf("photo:p1", "a", "photo:p2", "b"), night.flatMap(::lines))
    }

    @Test
    fun theGapIsCountedInShownMinutes() {
        // [10:00] and [10:30] look 30 minutes apart, so they are, whatever the seconds.
        assertEquals(2, dayLog(listOf(DayLine("a", LocalTime.of(10, 0, 50), "a"), DayLine("b", LocalTime.of(10, 30, 10), "b")), emptyList()).size)
    }
}
