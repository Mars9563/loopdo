package app.loopdo.client.today

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant

/**
 * Emits "now" immediately, then at every whole minute (for the countdown) and at the
 * exact day end, even when it falls between minutes (DST gaps). [dayEndAt] is read
 * again after every tick, so it moves on to the next day by itself.
 *
 * It waits in short pieces and looks at the clock after each: while a device sleeps a timer
 * stands still, and one long wait would show yesterday for up to a minute in the morning.
 */
fun ticker(now: () -> Instant, dayEndAt: () -> Instant): Flow<Instant> = flow {
    while (true) {
        val woken = wakes.value
        val t = now()
        emit(t)
        val toMinute = MINUTE_MS - Math.floorMod(t.toEpochMilli(), MINUTE_MS)
        val toEnd = Duration.between(t, dayEndAt()).toMillis()
        val next = t.plusMillis(if (toEnd in 1 until toMinute) toEnd else toMinute)
        while (true) {
            val at = now(); val left = Duration.between(at, next).toMillis()
            if (left <= 0 || at < t) break // due, or the clock was set back
            if (withTimeoutOrNull(minOf(left, PIECE_MS)) { wakes.first { it != woken } } != null) break
        }
    }
}

/** Every running [ticker] tells the time again at once: the app came back to the front. */
fun wakeTickers() = wakes.update { it + 1 }

private val wakes = MutableStateFlow(0)
private const val MINUTE_MS = 60_000L
private const val PIECE_MS = 5_000L
