package app.loopdo.client.today


import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TickerTest {
    private val start = Instant.parse("2026-11-14T22:28:20Z") // 03:58:20 IST, day ends 04:00

    @Test
    fun emitsEveryMinuteAndExactlyAtDayEnd() = runTest {
        val dayEnd = Instant.parse("2026-11-14T22:30:00Z")
        val now = { start.plusMillis(testScheduler.currentTime) }
        val ticks = ticker(now) { dayEnd }.take(4).toList()
        assertEquals(
            listOf("2026-11-14T22:28:20Z", "2026-11-14T22:29:00Z", "2026-11-14T22:30:00Z", "2026-11-14T22:31:00Z").map(Instant::parse),
            ticks,
        )
    }

    @Test
    fun dayEndBetweenMinutesIsNotMissed() = runTest {
        // A DST gap can end a day off the minute grid; the ticker must still wake for it.
        val dayEnd = Instant.parse("2026-11-14T22:29:30.500Z")
        val now = { start.plusMillis(testScheduler.currentTime) }
        val ticks = ticker(now) { dayEnd }.take(4).toList()
        assertEquals(Instant.parse("2026-11-14T22:29:30.500Z"), ticks[2])
        assertEquals(Instant.parse("2026-11-14T22:30:00Z"), ticks[3])
    }

    /** While a phone or laptop sleeps, a waiting timer stands still but the time goes on. */
    @Test
    fun afterASleepTheNewTimeIsThereWithinSeconds() = runTest {
        val dayEnd = Instant.parse("2026-11-14T22:30:00Z")
        val now = { start.plusMillis(testScheduler.currentTime).plusSeconds(if (testScheduler.currentTime >= 45_000) 8 * 3600 else 0) }
        val (first, second, third) = ticker(now) { dayEnd }.take(3).toList()
        assertEquals(start, first); assertEquals(Instant.parse("2026-11-14T22:29:00Z"), second)
        assertTrue(third <= start.plusSeconds(8 * 3600 + 45 + 5), "$third")
    }

    @Test
    fun comingBackToTheAppTellsTheTimeAtOnce() = runTest {
        val seen = mutableListOf<Instant>(); val now = { start.plusMillis(testScheduler.currentTime) }
        val job = launch { ticker(now) { start.plusSeconds(9_000) }.toList(seen) }
        runCurrent(); advanceTimeBy(1_500); wakeTickers(); runCurrent()
        assertEquals(listOf(start, start.plusMillis(1_500)), seen); job.cancel()
    }
}
