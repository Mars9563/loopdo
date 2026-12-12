package app.loopdo.connector

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.util.UUID

// What Claude can change. Every one goes through the app's own action classes; none of them ticks anything, and
// there is no way from here to `Actions` (ticks) or the journal.

fun writeTools(e: Engine): List<Tool> = taskWrites(e) + habitWrites(e) + focusWrites(e)

/**
 * One editing tool. [before] is what is there now (it goes in the log, so a mistake can be put back); [run] does the
 * change and returns the id it made or changed. The answer says "saved" only if the server took it.
 */
internal fun write(
    e: Engine, name: String, description: String, params: Map<String, JsonObject>, required: List<String> = emptyList(),
    destructive: Boolean = false, before: suspend (Args) -> JsonElement? = { null }, run: suspend (Args) -> Any?,
) = Tool(name, description, params, required, readOnly = false, destructive = destructive) { a ->
    var prior: JsonElement? = null
    try {
        if (!e.sync.ready()) throw Refusal(e.sync.notReady())
        e.versions()
        e.housekeeping()
        prior = before(a)
        val (id, outcome) = e.write { run(a) }
        val (status, message) = when (outcome) {
            Outcome.Saved -> "saved" to null
            is Outcome.Refused -> "refused" to outcome.why
            Outcome.Pending -> "not confirmed yet" to "it is queued and will be sent when the server answers. don't report it as done, and don't repeat it."
        }
        e.log.add(name, a.raw, listOfNotNull(status, message.takeIf { outcome is Outcome.Refused }).joinToString(": "), prior)
        obj(
            "saved" to (outcome == Outcome.Saved), "status" to status, "id" to (id as? UUID)?.toString(), "message" to message,
            "refused_since_last_answer" to e.heard().ifEmpty { null },
        )
    } catch (r: Refusal) {
        e.log.add(name, a.raw, "refused: ${r.message}", prior)
        throw r
    }
}

/** A row as a plain object, or null: for the log and for the "is it there" checks. */
internal suspend fun Engine.row(table: String, id: UUID, columns: List<String>): Map<String, String?>? =
    db.getOptional("SELECT ${columns.joinToString()} FROM $table WHERE id = ?", listOf(id.toString())) { c ->
        columns.indices.associate { columns[it] to c.getString(it) }
    }
