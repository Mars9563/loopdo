package app.loopdo.connector

import app.loopdo.shared.task.RepeatRule
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** One thing Claude can do. [params] is the JSON Schema of each argument, by name. */
class Tool(
    val name: String,
    val description: String,
    val params: Map<String, JsonObject>,
    val required: List<String>,
    val readOnly: Boolean,
    val destructive: Boolean,
    private val run: suspend (Args) -> JsonElement,
) {
    /** An argument the tool doesn't know is refused: ignoring a misspelt one would silently change the request. */
    suspend fun call(args: JsonObject): JsonElement {
        val unknown = args.keys - params.keys
        if (unknown.isNotEmpty()) {
            throw Refusal("unknown argument: ${unknown.joinToString()}. this takes: ${params.keys.joinToString().ifEmpty { "nothing" }}.")
        }
        required.forEach { if (args[it] == null || args[it] is JsonNull) throw Refusal("$it is needed.") }
        return run(Args(args))
    }
}

fun string(description: String) = obj("type" to "string", "description" to description)
fun bool(description: String) = obj("type" to "boolean", "description" to description)
fun int(description: String) = obj("type" to "integer", "description" to description)

class Args(val raw: JsonObject) {
    /** Present in the call, even as null (null = "clear it"). */
    fun has(k: String) = k in raw

    private fun prim(k: String): JsonPrimitive? = when (val v = raw[k]) {
        null, JsonNull -> null
        is JsonPrimitive -> v
        else -> throw Refusal("$k must be a single value.")
    }

    fun str(k: String): String? = prim(k)?.content
    fun need(k: String): String = str(k) ?: throw Refusal("$k is needed.")
    fun bool(k: String): Boolean? = prim(k)?.let { it.content.toBooleanStrictOrNull() ?: throw Refusal("$k must be true or false.") }
    fun int(k: String): Int? = prim(k)?.let { it.content.toIntOrNull() ?: throw Refusal("$k must be a whole number.") }
    fun uuid(k: String): UUID? = str(k)?.let { runCatching { UUID.fromString(it) }.getOrNull() ?: throw Refusal("$k must be an id from a list_ answer.") }
    fun needUuid(k: String): UUID = uuid(k) ?: throw Refusal("$k is needed.")
    fun date(k: String): LocalDate? = str(k)?.let { runCatching { LocalDate.parse(it) }.getOrNull() ?: throw Refusal("$k must be a date as YYYY-MM-DD, like 2026-12-13.") }
    fun needDate(k: String): LocalDate = date(k) ?: throw Refusal("$k is needed.")
    fun time(k: String): LocalTime? = str(k)?.let { runCatching { LocalTime.parse(it) }.getOrNull() ?: throw Refusal("$k must be a time as HH:MM, like 18:30.") }
    fun array(k: String): List<JsonElement>? = when (val v = raw[k]) {
        null, JsonNull -> null
        is JsonArray -> v
        else -> throw Refusal("$k must be a list.")
    }
}

private val DAYS = DayOfWeek.entries.associateBy { it.short() }

fun weekdays(values: List<JsonElement>): Set<DayOfWeek> = values.map { v ->
    DAYS[(v as? JsonPrimitive)?.content?.lowercase()?.take(3)] ?: throw Refusal("days are mon, tue, wed, thu, fri, sat, sun.")
}.toSet()

/** The repeat as Claude reads and writes it. */
fun repeatJson(r: RepeatRule): JsonObject = when (r) {
    RepeatRule.Daily -> obj("type" to "daily")
    is RepeatRule.Weekly -> obj("type" to "weekly", "days" to r.days.sorted().map { it.short() })
    is RepeatRule.MonthlyOnDay -> obj("type" to "monthly", "day" to r.day)
    is RepeatRule.EveryNDays -> obj("type" to "every_n_days", "n" to r.n)
}

val REPEAT_PARAM = obj(
    "type" to "object",
    "description" to """how it repeats: {"type":"daily"}, {"type":"weekly","days":["mon","thu"]}, {"type":"monthly","day":5} or {"type":"every_n_days","n":3}""",
)

/** [anchor]: where "every n days" counts from (the series' first day). */
fun parseRepeat(v: JsonElement, anchor: LocalDate): RepeatRule {
    val o = v as? JsonObject ?: throw Refusal("""repeat must look like {"type":"daily"}.""")
    val a = Args(o)
    return try {
        when (a.str("type")) {
            "daily" -> RepeatRule.Daily
            "weekly" -> RepeatRule.Weekly(weekdays(a.array("days").orEmpty()))
            "monthly" -> RepeatRule.MonthlyOnDay(a.int("day") ?: throw Refusal("monthly needs a day, 1 to 31."))
            "every_n_days" -> RepeatRule.EveryNDays(a.int("n") ?: throw Refusal("every_n_days needs n."), anchor)
            else -> throw Refusal("repeat type is daily, weekly, monthly or every_n_days.")
        }
    } catch (e: IllegalArgumentException) {
        throw Refusal(e.message ?: "that repeat isn't valid.")
    }
}
