package app.loopdo.screens

import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.loopdo.client.today.short
import app.loopdo.look.Actions
import app.loopdo.look.DayFace
import app.loopdo.look.DayTile
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.LocalDesk
import app.loopdo.look.Look
import app.loopdo.look.MonthGrid
import app.loopdo.look.MonthHead
import app.loopdo.look.Note
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.WeekHead
import app.loopdo.look.Well
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

fun YearMonth.name(year: Boolean = true): String = month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + if (year) " ${this.year}" else ""

/** "today", "tomorrow", "21 nov", "3 january 2027" or "2026-11-21" as a date; null when it isn't one. */
fun parseDay(s: String, today: LocalDate): LocalDate? {
    val v = s.trim().lowercase()
    if (v == "today") return today
    if (v == "tomorrow") return today.plusDays(1)
    runCatching { return LocalDate.parse(v) }
    val m = Regex("""^(\d{1,2})\s+([a-z]{3})[a-z]*(?:\s+(\d{4}))?$""").matchEntire(v) ?: return null
    val month = java.time.Month.entries.firstOrNull { it.name.lowercase().startsWith(m.groupValues[2]) } ?: return null
    val year = m.groupValues[3].toIntOrNull()
    return runCatching {
        val d = LocalDate.of(year ?: today.year, month, m.groupValues[1].toInt())
        if (year == null && d < today) d.plusYears(1) else d
    }.getOrNull()
}

/** "9:05", "0905" or "9" as a time; null when it isn't one. */
fun parseTime(s: String): LocalTime? = Regex("""^(\d{1,2})[:. ]?(\d{2})?$""").matchEntire(s.trim())?.let { m ->
    runCatching { LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].ifEmpty { "0" }.toInt()) }.getOrNull()
}

/** The phone's pickers need the room the keyboard takes (it covered their keys). */
@Composable
private fun HideKeyboard() {
    val keyboard = LocalSoftwareKeyboardController.current
    val desk = LocalDesk.current
    LaunchedEffect(Unit) { if (!desk) keyboard?.hide() }
}

/** One day, or with [onRange] a first and a last day, from [earliest] on. */
@Composable
fun DateSheet(title: String, start: LocalDate?, today: LocalDate, earliest: LocalDate, onPick: (LocalDate) -> Unit, onClose: () -> Unit, end: LocalDate? = null, /** The last day there is to pick. */ latest: LocalDate? = null, /** Years away, so the phone may type it too. */ far: Boolean = false, onRange: ((LocalDate, LocalDate) -> Unit)? = null) = Sheet(title, onClose) {
    HideKeyboard()
    fun open(d: LocalDate) = d >= earliest && (latest == null || d <= latest)
    var month by rememberSaveable { mutableStateOf(YearMonth.from(maxOf(start ?: earliest, earliest)).toString()) }
    var a by rememberSaveable { mutableStateOf(start?.toString()) }
    var b by rememberSaveable { mutableStateOf(end?.toString()) }
    var typed by rememberSaveable { mutableStateOf("") }
    val m = YearMonth.parse(month)
    val from = a?.let(LocalDate::parse); val to = b?.let(LocalDate::parse) ?: from
    fun tap(d: LocalDate) = when {
        onRange == null -> { onPick(d); onClose() }
        from == null || b != null || d < from -> { a = d.toString(); b = null }
        else -> b = d.toString()
    }
    SheetTitle(title, if (onRange != null && from != null && to != null) (if (from == to) from.short() else "${from.short()} to ${to.short()}") else null)
    MonthHead(m.name(), "Month before", "Month after", m > YearMonth.from(earliest), latest == null || m < YearMonth.from(latest), { month = m.minusMonths(1).toString() }, { month = m.plusMonths(1).toString() })
    WeekHead()
    MonthGrid(m.atDay(1).dayOfWeek.value - 1, (1..m.lengthOfMonth()).map(m::atDay)) { d ->
        val on = from != null && to != null && d in from..to
        DayTile(d.dayOfMonth, if (on) DayFace.DONE else DayFace.PLAIN, d == today, !open(d), Modifier.weight(1f), words = d.short() + if (on) ", chosen" else "", onClick = if (!open(d)) null else ({ tap(d) }))
    }
    if ((LocalDesk.current || far) && onRange == null) {
        Spacer(Modifier.height(14.dp))
        // Without a year, a day that must be past is the last one of that name.
        val read = parseDay(typed, today)?.let { if (latest != null && it > latest && !Regex("\\d{4}").containsMatchIn(typed)) it.minusYears(1) else it }
        val day = read?.takeIf(::open)
        Well(typed, { typed = it }, if (far) "Or type it, like 4 Jul ${today.year + 1}" else "Or type it, like 21 Nov", label = "Date", onDone = { day?.let(::tap) })
        if (typed.isNotBlank()) Note(if (day != null) "Enter picks ${day.short()} ${day.year}." else if (read != null) (if (latest != null) "Pick today or an earlier day." else "Pick today or a later day.") else "Type a day like 21 Nov, tomorrow or 2026-11-21.", Modifier.padding(top = 8.dp))
    }
    Actions {
        Spacer(Modifier.weight(1f))
        Key("Cancel", kind = Kind.TEXT, onClick = onClose)
        if (onRange != null) Key("Choose", kind = Kind.PALE, enabled = from != null) { onRange(from!!, to!!); onClose() }
    }
}

/**
 * Picks a time. The phone gives Android's clock dial ([LocalTimeDial]); the laptop types it. [onNone] offers "No time".
 */
@Composable
fun TimeSheet(title: String, start: LocalTime?, onPick: (LocalTime) -> Unit, onClose: () -> Unit, onNone: (() -> Unit)? = null, fallback: LocalTime = LocalTime.of(18, 0)) = Sheet(title, onClose) {
    HideKeyboard()
    var typed by rememberSaveable { mutableStateOf(start?.toString().orEmpty()) }
    val dial = LocalTimeDial.current
    val time = if (dial == null) parseTime(typed) else LocalTime.parse(typed.ifEmpty { fallback.toString() })
    SheetTitle(title)
    if (dial != null) dial(start ?: fallback) { typed = it.toString() }
    else {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Well(typed, { typed = it }, "18:30", field = Modifier.focusRequester(focus), label = title, keyboard = KeyboardOptions(imeAction = ImeAction.Done), onDone = { time?.let { onPick(it); onClose() } })
        if (typed.isNotBlank() && time == null) Note("Write it as 18:30.", Modifier.padding(top = 8.dp), Look.hot)
    }
    Actions {
        if (onNone != null && start != null) Key("No time", kind = Kind.TEXT) { onNone(); onClose() }
        Spacer(Modifier.weight(1f))
        Key("Cancel", kind = Kind.TEXT, onClick = onClose)
        Key("Choose", kind = Kind.PALE, enabled = time != null) { onPick(time!!); onClose() }
    }
}

/** The phone's clock dial: starts at a time and reports every change. */
val LocalTimeDial = staticCompositionLocalOf<(@Composable (LocalTime, (LocalTime) -> Unit) -> Unit)?> { null }
