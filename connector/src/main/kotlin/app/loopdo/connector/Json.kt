package app.loopdo.connector

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.DayOfWeek

/** Plain values (dates and ids as their text) to JSON. */
fun json(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is JsonElement -> v
    is Boolean -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    is Map<*, *> -> JsonObject(v.entries.associate { it.key.toString() to json(it.value) })
    is Iterable<*> -> JsonArray(v.map(::json))
    else -> JsonPrimitive(v.toString())
}

/** An object without its empty fields: less for Claude to read. */
fun obj(vararg fields: Pair<String, Any?>): JsonObject =
    JsonObject(fields.filter { it.second != null }.associate { it.first to json(it.second) })

fun DayOfWeek.short(): String = name.take(3).lowercase()
