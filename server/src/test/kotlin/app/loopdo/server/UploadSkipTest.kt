package app.loopdo.server

import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * M12 #1 "skip if missed" (design 2026-12-12): the series carries `skip_if_missed`; a day that ended untouched is stamped
 * on its copy as `skipped_on` (= its due_date). The API accepts a stamp only on an open series copy, on its own day, and
 * has no "before today" check: a device whose clock is a second ahead at the day boundary must never be rejected.
 */
class UploadSkipTest {
    private val secret = "test-anchor-secret-32-bytes-long!!".toByteArray()
    private val a = TestDb.userA
    private val sat = Instant.parse("2026-12-12T03:30:00Z") // Sat 09:00 IST: today = 12 dec

    private fun app(now: Instant = sat, block: suspend ApplicationTestBuilder.() -> Unit) = testApplication {
        application { loopdoModule(Deps(Db(TestDb.apiDataSource()), TestAuth.jwkProvider, TestAuth.ISSUER, secret) { now }) }
        block()
    }
    private fun op(op: String, table: String, id: UUID, data: JsonObject? = null) = buildJsonObject {
        put("op", op); put("table", table); put("id", id.toString()); if (data != null) put("data", data)
    }
    private suspend fun ApplicationTestBuilder.upload(vararg ops: JsonObject): HttpResponse = client.post("/api/sync/upload") {
        bearerAuth(TestAuth.token(a)); contentType(ContentType.Application.Json)
        setBody(buildJsonObject { put("ops", buildJsonArray { ops.forEach { add(it) } }) }.toString())
    }
    private fun assertRejected(r: String, code: String) {
        val b = Json.parseToJsonElement(r).jsonObject
        assertEquals(code, b.getValue("code").jsonPrimitive.content, r); assertEquals(0, b.getValue("opIndex").jsonPrimitive.int, r)
    }

    private fun series(skip: Boolean?) = buildJsonObject {
        put("title", "lipoma drops"); putJsonObject("repeat_rule") { put("type", "daily") }
        if (skip != null) put("skip_if_missed", skip)
    }
    private fun copy(tpl: UUID, day: String) = buildJsonObject {
        put("title", "lipoma drops"); put("template_id", tpl.toString()); put("occurrence_date", day); put("due_date", day)
    }
    private fun stamp(day: String?) = buildJsonObject { if (day == null) put("skipped_on", JsonNull) else put("skipped_on", day) }

    private suspend fun ApplicationTestBuilder.seriesWithCopy(day: String = "2026-12-10"): Pair<UUID, UUID> {
        val tpl = UUID.randomUUID(); val c = UUID.randomUUID()
        val r = upload(op("PUT", "tasks", tpl, series(true)), op("PUT", "tasks", c, copy(tpl, day)))
        assertEquals(HttpStatusCode.OK, r.status, r.bodyAsText())
        return tpl to c
    }

    @Test
    fun theSwitchIsStoredOnTheSeries() = app {
        val tpl = UUID.randomUUID()
        assertEquals(HttpStatusCode.OK, upload(op("PUT", "tasks", tpl, series(true))).status)
        assertEquals("true", TestDb.scalar("select skip_if_missed::text from public.tasks where id = '$tpl'"))
        assertEquals(HttpStatusCode.OK, upload(op("PATCH", "tasks", tpl, buildJsonObject { put("skip_if_missed", false) })).status)
        assertEquals("false", TestDb.scalar("select skip_if_missed::text from public.tasks where id = '$tpl'"))
    }

    @Test
    fun aStampOnAnOpenSeriesCopyOnItsOwnDayIsAccepted() = app {
        val (_, c) = seriesWithCopy("2026-12-10")
        assertEquals(HttpStatusCode.OK, upload(op("PATCH", "tasks", c, stamp("2026-12-10"))).status)
        assertEquals("2026-12-10", TestDb.scalar("select skipped_on from public.tasks where id = '$c'"))
        // Clearing it again (undo) is allowed.
        assertEquals(HttpStatusCode.OK, upload(op("PATCH", "tasks", c, stamp(null))).status)
        assertEquals("", TestDb.scalar("select coalesce(skipped_on::text, '') from public.tasks where id = '$c'"))
    }

    @Test
    fun aStampOnADayThatIsStillTodayIsNotRejectedForClockSkew() = app {
        val (_, c) = seriesWithCopy("2026-12-12")
        assertEquals(HttpStatusCode.OK, upload(op("PATCH", "tasks", c, stamp("2026-12-12"))).status)
    }

    @Test
    fun aStampOnADifferentDayIsRejected() = app {
        val (_, c) = seriesWithCopy("2026-12-10")
        assertRejected(upload(op("PATCH", "tasks", c, stamp("2026-12-09"))).bodyAsText(), "BAD_OP")
    }

    @Test
    fun aStampOnAOneOffTaskIsRejected() = app {
        val t = UUID.randomUUID()
        upload(op("PUT", "tasks", t, buildJsonObject { put("title", "pay rent"); put("due_date", "2026-12-10") }))
        assertRejected(upload(op("PATCH", "tasks", t, stamp("2026-12-10"))).bodyAsText(), "BAD_OP")
    }

    @Test
    fun aStampOnATickedCopyIsRejected() = app {
        val (_, c) = seriesWithCopy("2026-12-10")
        TestDb.admin("update public.tasks set completed_at = '2026-12-10T05:00:00Z', completed_on = '2026-12-10' where id = '$c'")
        assertRejected(upload(op("PATCH", "tasks", c, stamp("2026-12-10"))).bodyAsText(), "BAD_OP")
    }

    @Test
    fun aStampInTheSameBatchAsTheCopyIsAccepted() = app {
        val tpl = UUID.randomUUID(); val c = UUID.randomUUID()
        val r = upload(op("PUT", "tasks", tpl, series(true)), op("PUT", "tasks", c, merge(copy(tpl, "2026-12-11"), stamp("2026-12-11"))))
        assertEquals(HttpStatusCode.OK, r.status, r.bodyAsText())
        assertEquals("2026-12-11", TestDb.scalar("select skipped_on from public.tasks where id = '$c'"))
    }

    private fun merge(x: JsonObject, y: JsonObject) = JsonObject(x.toMap() + y.toMap())
}
