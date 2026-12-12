package app.loopdo.connector

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.sse.SSE
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.client.StreamableHttpClientTransport
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.coroutines.runBlocking
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val KEY = "test-key-0123456789-0123456789-0123456789"

private val READS = setOf("get_today", "get_done", "list_tasks", "list_habits", "list_lists", "get_stats", "get_review", "recent_changes")
private val WRITES = setOf(
    "add_task", "edit_task", "move_task", "delete_task", "stop_repeating", "add_step", "delete_step", "save_list", "delete_list",
    "add_habit", "edit_habit", "pause_habit", "end_pause", "archive_habit", "restore_habit", "set_focus",
)

class HttpTest {
    private fun serve(t: TestEngine, write: Boolean, block: suspend (url: String, http: HttpClient) -> Unit) = runBlocking {
        val server = embeddedServer(CIO, host = "127.0.0.1", port = 0) { connector(tools(t.engine, write), KEY, listOf("127.0.0.1", "localhost")) }
        server.start(wait = false)
        val http = HttpClient(OkHttp) { install(SSE) }
        try {
            block("http://127.0.0.1:${server.engine.resolvedConnectors().first().port}", http)
        } finally {
            http.close(); server.stop(0, 0)
        }
    }

    private suspend fun client(url: String, http: HttpClient, key: String = KEY) = Client(Implementation("test", "1")).also {
        it.connect(StreamableHttpClientTransport(http, "$url/mcp") { bearerAuth(key) })
    }

    @Test
    fun `no key or a wrong key gets 401 and nothing else`() = TestEngine().use { t ->
        serve(t, write = true) { url, http ->
            for (auth in listOf(null, "Bearer wrong", "Bearer ${KEY}x", KEY)) {
                val r = http.post("$url/mcp") {
                    auth?.let { header("Authorization", it) }
                    contentType(ContentType.Application.Json)
                    setBody("""{"jsonrpc":"2.0","id":1,"method":"tools/list"}""")
                }
                assertEquals(401, r.status.value, "$auth")
                assertEquals("", r.bodyAsText())
            }
            assertEquals(401, http.get("$url/anything").status.value)
            assertEquals("ok", http.get("$url/health").bodyAsText(), "health needs no key")
        }
    }

    @Test
    fun `many wrong keys are slowed down but the right key still works`() = TestEngine().use { t ->
        serve(t, write = false) { url, http ->
            val codes = (1..25).map { http.get("$url/mcp") { bearerAuth("nope") }.status.value }
            assertEquals(401, codes.first())
            assertEquals(429, codes.last())
            assertEquals(READS, client(url, http).listTools().tools.map { it.name }.toSet())
        }
    }

    @Test
    fun `with writing off only the reading tools exist`() = TestEngine().use { t ->
        serve(t, write = false) { url, http ->
            val c = client(url, http)
            assertEquals(READS, c.listTools().tools.map { it.name }.toSet())
            val call = c.callTool("add_task", mapOf("title" to "sneaky"))
            assertEquals(true, call.isError)
            assertEquals(emptyList(), t.rows("SELECT title FROM tasks"))
        }
    }

    @Test
    fun `with writing on exactly the designed tools exist, marked read-only or destructive`() = TestEngine().use { t ->
        serve(t, write = true) { url, http ->
            val tools = client(url, http).listTools().tools
            assertEquals(READS + WRITES, tools.map { it.name }.toSet())
            assertEquals(READS, tools.filter { it.annotations?.readOnlyHint == true }.map { it.name }.toSet())
            assertEquals(
                setOf("delete_task", "delete_step", "delete_list", "stop_repeating", "archive_habit"),
                tools.filter { it.annotations?.destructiveHint == true }.map { it.name }.toSet(),
            )
            assertTrue(tools.first { it.name == "add_task" }.inputSchema.required.orEmpty().contains("title"))
        }
    }

    @Test
    fun `a call works and a refusal is a tool error in plain words`() = TestEngine().use { t ->
        serve(t, write = true) { url, http ->
            val c = client(url, http)
            val ok = c.callTool("add_task", mapOf("title" to "over http"))
            assertEquals(false, ok.isError ?: false, "$ok")
            assertEquals(listOf("over http"), t.rows("SELECT title FROM tasks"))
            val no = c.callTool("save_list", mapOf("name" to " "))
            assertEquals(true, no.isError)
            assertEquals("type a name first.", (no.content.single() as TextContent).text)
            t.syncedAt = null
            val early = c.callTool("get_today", emptyMap())
            assertTrue("syncing" in (early.content.single() as TextContent).text)
        }
    }

    @Test
    fun `the settings must be complete and the key long`() {
        val good = mapOf("LOOPDO_CONNECTOR_DATA" to "/tmp/x", "LOOPDO_CONNECTOR_KEY" to KEY, "LOOPDO_CONNECTOR_USER" to UUID.randomUUID().toString())
        val c = Config.from(good)
        assertEquals(false, c.write, "writing is off unless asked for")
        assertEquals(8765, c.port)
        assertEquals("127.0.0.1", c.host)
        for (bad in listOf(good - "LOOPDO_CONNECTOR_DATA", good + ("LOOPDO_CONNECTOR_KEY" to "short"), good - "LOOPDO_CONNECTOR_USER", good + ("LOOPDO_CONNECTOR_USER" to "me"))) {
            assertFailsWith<IllegalStateException> { Config.from(bad) }
        }
    }
}
