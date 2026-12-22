package app.loopdo.desktop

import app.loopdo.client.journal.DayView
import app.loopdo.client.journal.LogBlock
import app.loopdo.client.journal.LogItem
import app.loopdo.client.today.DemoUi
import app.loopdo.client.today.demoLine
import app.loopdo.client.today.demoToday
import app.loopdo.desktop.ui.Place
import app.loopdo.desktop.ui.Saved
import app.loopdo.desktop.ui.Shell
import app.loopdo.desktop.ui.TodayLinks
import app.loopdo.desktop.ui.TodayPane
import app.loopdo.desktop.ui.Writer
import app.loopdo.screens.rememberLogHands
import app.loopdo.client.journal.LogLine
import java.io.File
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertTrue

/** Today renders the locked layout with the phone's demo day, at the first window size and the smallest one (PNGs kept for a look). */
class TodayPaneRenderTest {
    @Test
    fun `today renders with the demo day`() {
        val m = demoToday()
        val day = DayView(m.date, 4, listOf(LogBlock(listOf("08:10" to "slow start, good coffee.", "13:02" to "finished the phone tests, nothing lost.").mapIndexed { i, (t, x) -> LogItem.Line(i, LogLine(LocalTime.parse(t), x), "", "l$i") })), emptyMap(), "", "", "today")
        for ((name, w, h) in listOf(Triple("today", 1440, 820), Triple("today-small", 1000, 640))) {
            val out = File("build/renders/$name.png")
            selfCheck(out, w, h) {
                Shell(Place.TODAY, {}, Saved("All saved", "just now")) {
                    TodayPane(m, demoLine(), DemoUi, TodayLinks(), elsewhere = 7, journal = day, hands = rememberLogHands()) { Writer(m.date, m.date, LocalTime.of(20, 40), JournalPaneRenderTest.FakeUi, { null }) }
                }
            }
            assertTrue(out.length() > 10_000)
        }
    }
}
