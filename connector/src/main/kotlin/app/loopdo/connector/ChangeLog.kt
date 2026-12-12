package app.loopdo.connector

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.time.Instant

/**
 * One JSON line per change the connector made: what was asked, what the server said and the row as it was before
 * (so a wrong delete can be put back by hand). Owner-readable only: it holds task titles and notes.
 */
class ChangeLog(private val file: File) {
    @Synchronized
    fun add(tool: String, args: JsonObject, outcome: String, before: JsonElement?) {
        if (!file.exists()) {
            file.parentFile?.mkdirs()
            runCatching { Files.createFile(file.toPath(), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"))) }
        }
        val line = JsonObject(
            mapOf(
                "at" to JsonPrimitive(Instant.now().toString()), "tool" to JsonPrimitive(tool), "args" to args,
                "outcome" to JsonPrimitive(outcome), "before" to (before ?: JsonNull),
            ),
        )
        file.appendText("$line\n")
    }

    /** Newest first. A line cut short by a crash is skipped, not fatal. */
    @Synchronized
    fun recent(n: Int): List<JsonObject> =
        if (!file.exists()) emptyList()
        else file.readLines().asReversed().asSequence()
            .mapNotNull { l -> runCatching { Json.parseToJsonElement(l).jsonObject }.getOrNull() }
            .take(n).toList()
}
