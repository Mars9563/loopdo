package app.loopdo.client.life

import java.util.Currency
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// How amounts read, the same on every screen, the widget and in reminders.

const val ML_PER_OUNCE = 29.574

fun ounces(ml: Long): Long = (ml / ML_PER_OUNCE).roundToLong()

/** "6,790": groups of three; [indian] = 1,23,456. */
fun num(n: Long, indian: Boolean = false): String {
    val s = abs(n).toString(); val first = s.takeLast(3); val rest = s.dropLast(3)
    val head = if (rest.isEmpty()) "" else rest.reversed().chunked(if (indian) 2 else 3).joinToString(",").reversed() + ","
    return (if (n < 0) "−" else "") + head + first
}

/** At most [places] decimals, none for a round number: 2.5, 1.35, 3. */
fun short(v: Double, places: Int = 2): String = String.format(Locale.ENGLISH, "%.${places}f", v).let { if ('.' in it) it.trimEnd('0').trimEnd('.') else it }

/** "250 ml", "1.35 L"; [liters] = also below a liter; or "9 fl oz". */
fun water(ml: Long, ounces: Boolean, liters: Boolean = false): String = when {
    ounces -> "${num(ounces(ml))} fl oz"
    liters || ml >= 1000 -> "${short(ml / 1000.0, if (ml >= 10_000) 1 else 2)} L"
    else -> "$ml ml"
}

/** What is said after pouring [ml] on top of [was]: how far the target still is. */
fun poured(was: Long, ml: Int, target: Long, ounces: Boolean): String = when {
    was < target && was + ml >= target -> "That's your ${water(target, ounces)}. Nice"
    was >= target -> "${water(ml.toLong(), ounces)} in, past your target"
    else -> "${water(ml.toLong(), ounces)} in, ${water(target - was - ml, ounces)} to go"
}

/** "7h 05m". */
fun hours(minutes: Int): String = "${minutes / 60}h ${"%02d".format(minutes % 60)}m"

/** Minutes after midnight (also before it, below 0) as "23:45". */
fun clock(minutes: Int): String = Math.floorMod(minutes, 1440).let { "%02d:%02d".format(it / 60, it % 60) }

/** The ones offered first, with their signs. */
val CURRENCIES = listOf("INR" to "₹", "JPY" to "¥", "USD" to "$", "EUR" to "€", "GBP" to "£", "KRW" to "₩")

fun sign(currency: String): String = CURRENCIES.firstOrNull { it.first == currency }?.second
    ?: runCatching { Currency.getInstance(currency).getSymbol(Locale.ENGLISH) }.getOrDefault(currency).let { if (it.length > 1 && it.last().isLetter()) "$it " else it }

/** Whether this currency has cents. Amounts are kept in hundredths either way. */
fun hasCents(currency: String): Boolean = runCatching { Currency.getInstance(currency).defaultFractionDigits }.getOrDefault(2) != 0

/** The smallest step a bill is split in: nobody pays a friend back 33 paise, but 33 cents they do. */
fun splitUnit(currency: String): Long = if (currency == "INR" || !hasCents(currency)) 100 else 1

/** "Aman, Riya and Kabir". */
fun andList(names: List<String>): String = if (names.size < 2) names.joinToString("") else names.dropLast(1).joinToString() + " and " + names.last()

/** "₹1,23,456", and the cents only when there are some. */
fun cash(hundredths: Long, currency: String): String {
    val a = abs(hundredths); val cents = (a % 100).toInt()
    val whole = if (hasCents(currency) && cents != 0) a / 100 else (a / 100.0).roundToLong()
    return (if (hundredths < 0) "−" else "") + sign(currency) + num(whole, currency == "INR") + if (hasCents(currency) && cents != 0) ".%02d".format(cents) else ""
}

/** What was typed as an amount ("180", "12.5", "1,200") in hundredths, or null. */
fun parseCash(text: String): Long? = text.replace(",", "").trim().takeIf { Regex("""\d{1,10}(\.\d{0,2})?""").matches(it) }?.toBigDecimalOrNull()?.movePointRight(2)?.toLong()?.takeIf { it > 0 }

fun kilos(grams: Int): String = String.format(Locale.ENGLISH, "%.1f", grams / 1000.0)
fun percent(part: Double): Int = (part * 100).roundToInt()
