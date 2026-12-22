package app.loopdo.client.today

import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val lateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val nameFmt = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

/** `Sat 14 Nov` (every date in the apps and the widget). */
fun LocalDate.short(): String = format(dayFmt)

/** Since when something is late: `Sat` within the last week, else `13 Nov`. */
fun LocalDate.lateName(today: LocalDate): String = format(if (this > today.minusDays(7)) nameFmt else lateFmt)

/** `3h 18m`, or `42m` in the last hour. */
fun Duration.countdown(): String = toMinutes().let { if (it >= 60) "${it / 60}h ${it % 60}m" else "${it}m" }
