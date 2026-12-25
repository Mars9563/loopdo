package app.loopdo.desktop

import app.loopdo.client.auth.AuthState
import app.loopdo.client.onboarding.hasDaySettings
import app.loopdo.desktop.notify.runCommand
import app.loopdo.desktop.widget.WidgetBridge
import app.loopdo.desktop.widget.WidgetHands
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The desktop widget's way in, over the real session bus (under its own name, so the installed app is left alone). */
class WidgetBridgeTest {
    private val name = "app.loopdo.Test${ProcessHandle.current().pid()}x${System.nanoTime() % 100_000}"
    private val dest = arrayOf("--dest", name, "--object-path", "/Widget", "--method")
    private fun call(vararg a: String) = runCommand(listOf("gdbus", "call", "--session") + dest + a)
    /** gdbus prints a Variant: ('…',), with its own escapes. */
    private fun state(): JsonObject = Json.parseToJsonElement(
        call("app.loopdo.Widget.State")!!.trim().removePrefix("(").removeSuffix(",)").drop(1).dropLast(1).replace(Regex("""\\(.)"""), "$1"),
    ).jsonObject
    private fun JsonObject.t(k: String) = getValue(k).jsonPrimitive.content
    private fun press(what: String, vararg about: Pair<String, String>) = assertNotNull(call("app.loopdo.Widget.Do", what, JsonObject(about.associate { it.first to JsonPrimitive(it.second) }).toString()))
    private suspend fun wait(what: String, ok: (JsonObject) -> Boolean): JsonObject {
        var s = state(); repeat(100) { if (runCatching { ok(s) }.getOrDefault(false)) return s; delay(200); s = state() }
        error("never: $what; ${s.toString().take(600)}")
    }
    private fun bus() = assumeTrue("needs a session bus + gdbus", System.getenv("DBUS_SESSION_BUS_ADDRESS") != null && File("/usr/bin/gdbus").exists())

    @Test
    fun `signed out it says so, and a second app doesn't take its place`() = runBlocking {
        bus(); val g = DesktopGraph(Files.createTempDirectory("loopdo-widget").toFile()); val opened = CopyOnWriteArrayList<String>()
        val b = assertNotNull(WidgetBridge.start(g.scope, name) { WidgetHands(g, g.scope) { opened += it } })
        try {
            assertEquals("out", wait("out") { it.t("state") == "out" }.t("state"))
            press("open", "place" to "goals"); press("nonsense"); press("habit", "id" to "x"); press("eat", "kcal" to "many")
            assertNotNull(call("app.loopdo.Widget.Do", "open", "not json")); withTimeout(5_000) { while (opened.isEmpty()) delay(50) }
            assertEquals(listOf("goals"), opened.toList())
            assertNull(WidgetBridge.start(g.scope, name) { error("never made") })
            assertEquals("out", state().t("state"))
        } finally { b.close(); g.scope.cancel() }
    }

    @Test
    fun `presses from the desktop reach the test account's day`() = runBlocking {
        LiveTestUser.assumeLive(); bus()
        val g = DesktopGraph(Files.createTempDirectory("loopdo-live-widget").toFile()); val opened = CopyOnWriteArrayList<String>()
        assertTrue(g.auth.signIn(LiveTestUser.email, LiveTestUser.password).isSuccess)
        withTimeout(20_000) { g.auth.session.first { it is AuthState.SignedIn } }
        withTimeout(60_000) { g.sync.db.currentStatus.asFlow().first { it.hasSynced == true } }; withTimeout(30_000) { g.sync.db.hasDaySettings().first { it } }
        withTimeout(30_000) { while (g.anchorStore.current() == null) delay(300) }
        val b = assertNotNull(WidgetBridge.start(g.scope, name) { WidgetHands(g, g.scope) { opened += it } }); val tag = "widget ${System.currentTimeMillis()}"
        suspend fun count(sql: String, vararg a: String) = g.sync.db.get(sql, a.toList()) { it.getLong(0)!! }
        try {
            val first = wait("the day") { it.t("state") == "ok" && "journal" in it }
            // A task: added, stored exactly once, ticked, and open again.
            val today = LocalDate.parse(first.getValue("day").jsonObject.t("date"))
            press("add", "title" to tag, "due" to "$today", "list" to "", "mark" to "m1")
            val task = wait("the new task") { s -> s.t("saved") == "m1" && s.getValue("tasks").jsonObject.getValue("today").jsonArray.any { it.jsonObject.t("title") == tag } }
                .getValue("tasks").jsonObject.getValue("today").jsonArray.first { it.jsonObject.t("title") == tag }.jsonObject.t("id")
            fun done(s: JsonObject) = s.getValue("tasks").jsonObject.getValue("today").jsonArray.map { it.jsonObject }.first { it.t("id") == task }.getValue("done").jsonPrimitive.boolean
            press("task", "id" to task); wait("ticked") { done(it) }; press("task", "id" to task); wait("open again") { !done(it) }
            assertEquals(1, count("SELECT count(*) FROM tasks WHERE title = ?", tag))
            // A glass of water, and its undo.
            fun glass(s: JsonObject) = s.getValue("trackers").jsonArray.map { it.jsonObject }.first { it.t("key") == "water" }.t("value")
            if (first.getValue("trackers").jsonArray.any { it.jsonObject.t("key") == "water" }) {
                val before = glass(state()); press("pour"); val s = wait("poured") { glass(it) != before && it.getValue("said").jsonObject.getValue("undo").jsonPrimitive.boolean }
                press("undo", "id" to s.getValue("said").jsonObject.t("id")); wait("undone") { glass(it) == before }
            }
            // A line: stored, counted, and its words nowhere until the lines are asked for.
            press("line", "text" to "$tag, a line", "mark" to "m2"); val shut = wait("the line") { it.t("saved") == "m2" && it.getValue("journal").jsonObject.getValue("any").jsonPrimitive.boolean }
            assertFalse("a line" in shut.getValue("journal").toString())
            press("lines", "on" to "true"); val open = wait("the lines") { "$tag, a line" in it.getValue("journal").toString() }
            assertTrue(open.getValue("journal").jsonObject.getValue("open").jsonPrimitive.boolean); press("lines", "on" to "false"); wait("hidden") { "a line" !in it.getValue("journal").toString() }
            // Two messages at once: the newer one goes, and the older one doesn't come back.
            press("pour"); wait("poured again") { "ml in" in it.getValue("said").jsonObject.t("text") || "goal" in it.getValue("said").jsonObject.t("text") }; press("line", "text" to "$tag, again", "mark" to "m3")
            val last = wait("the journal's word") { it.t("saved") == "m3" && "journal" in it.getValue("said").jsonObject.t("text") }; press("hush", "id" to last.getValue("said").jsonObject.t("id")); wait("silence") { "said" !in it }
            // Mood on, and the same again takes it away.
            val mood = state().getValue("journal").jsonObject["mood"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0; val other = if (mood == 2) 3 else 2
            press("mood", "mood" to "$other"); wait("mood") { it.getValue("journal").jsonObject.getValue("mood").jsonPrimitive.int == other }; press("mood", "mood" to "$other"); wait("no mood") { (it.getValue("journal").jsonObject["mood"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0) == 0 }
            // All of it goes up, and nothing is refused.
            withTimeout(60_000) { while (count("SELECT count(*) FROM ps_crud") > 0) delay(300) }
            assertEquals(1, count("SELECT count(*) FROM tasks WHERE title = ?", tag))
            g.auth.signOut(); assertEquals("out", wait("signed out") { it.t("state") == "out" }.t("state"))
        } finally { b.close(); g.sync.db.disconnect(); g.scope.cancel() }
    }
}
