package app.loopdo.connector

import app.loopdo.client.log.logE
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.request.header
import io.ktor.server.request.path
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStatelessStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.JsonObject
import java.security.MessageDigest

/** What Claude is told on connecting: the phone's Claude knows nothing else about this app. */
private const val INSTRUCTIONS = """loopdo_ is the user's own to-do and habit app, and this is their real data.
You can never tick or untick anything: the user does that in the app, and you only see it.
The journal is not available here.
Dates are YYYY-MM-DD. The user's day ends at an hour they chose, so take today's date from the "date" field of an answer, not from your own clock.
If an answer says "stale": true, the data may be old: say so. A change is done only when it answers "saved": true.
Ask the user before deleting, stopping or archiving anything."""

fun tools(e: Engine, write: Boolean): List<Tool> = readTools(e) + if (write) writeTools(e) else emptyList()

private fun server(tools: List<Tool>) = Server(
    Implementation(name = "loopdo", version = "1.0.0"),
    ServerOptions(capabilities = ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false))),
    INSTRUCTIONS,
).also { server ->
    tools.forEach { tool ->
        server.addTool(
            name = tool.name,
            description = tool.description,
            inputSchema = ToolSchema(properties = JsonObject(tool.params), required = tool.required),
            toolAnnotations = ToolAnnotations(readOnlyHint = tool.readOnly, destructiveHint = tool.destructive),
        ) { request -> answer(tool, request.arguments ?: JsonObject(emptyMap())) }
    }
}

private suspend fun answer(tool: Tool, args: JsonObject): CallToolResult = try {
    CallToolResult(content = listOf(TextContent(tool.call(args).toString())), isError = false)
} catch (r: Refusal) {
    CallToolResult(content = listOf(TextContent(r.message ?: "that isn't allowed.")), isError = true)
} catch (c: kotlinx.coroutines.CancellationException) {
    throw c
} catch (x: Exception) {
    logE("loopdo_connector", "${tool.name} failed", x)
    CallToolResult(content = listOf(TextContent("something went wrong in the connector. nothing more is known here; check its log.")), isError = true)
}

private const val BAD_PER_MINUTE = 20

private fun digest(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())

/**
 * Everything except /health needs `Authorization: Bearer <key>`. Wrong keys beyond [BAD_PER_MINUTE] get 429, and
 * only the wrong ones: a right key is never locked out by someone else's guessing.
 */
fun Application.connector(tools: List<Tool>, key: String, allowedHosts: List<String>) {
    val expected = digest("Bearer $key")
    var minute = 0L
    var bad = 0
    val lock = Any()
    intercept(ApplicationCallPipeline.Plugins) {
        if (call.request.path() == "/health") return@intercept
        val sent = call.request.header("Authorization").orEmpty()
        if (MessageDigest.isEqual(digest(sent), expected)) return@intercept
        val tooMany = synchronized(lock) {
            val now = System.nanoTime() / 60_000_000_000L
            if (now != minute) { minute = now; bad = 0 }
            ++bad > BAD_PER_MINUTE
        }
        call.respond(if (tooMany) HttpStatusCode.TooManyRequests else HttpStatusCode.Unauthorized)
        finish()
    }
    routing { get("/health") { call.respondText("ok") } }
    mcpStatelessStreamableHttp(path = "/mcp", allowedHosts = allowedHosts) { server(tools) }
}
