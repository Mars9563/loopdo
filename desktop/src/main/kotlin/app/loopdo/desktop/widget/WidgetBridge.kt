@file:Suppress("FunctionName", "unused")

package app.loopdo.desktop.widget

import app.loopdo.shared.life.KCAL_IN_A_MEAL
import app.loopdo.client.auth.AuthState
import app.loopdo.client.journal.LogItem
import app.loopdo.client.life.parseCash
import app.loopdo.client.log.logI
import app.loopdo.client.log.logW
import app.loopdo.client.onboarding.hasDaySettings
import app.loopdo.desktop.DesktopGraph
import app.loopdo.screens.tapHabit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.messages.DBusSignal
import java.time.LocalDate
import java.time.LocalTime

const val WIDGET_BUS = "app.loopdo.Desktop"
const val WIDGET_PATH = "/Widget"

/** What the desktop widget can ask of the running app, on the session bus (only this user's programs reach it). */
@DBusInterfaceName("app.loopdo.Widget")
interface WidgetService : DBusInterface {
    /** The day as it stands ([widgetJson]); the first call wakes the bridge up. */
    fun State(): String
    /** One press: [what] and what it was about, as JSON. How it went shows in the next state. */
    fun Do(what: String, about: String)
    /** The day changed. */
    class Changed(path: String, val state: String) : DBusSignal(path, state)
}

/** Takes the widget's presses to the same view models the app's own screens use, so its rules, undo and refusals are theirs. */
class WidgetHands(private val g: DesktopGraph, private val scope: CoroutineScope, private val open: (String) -> Unit) {
    val today = g.todayViewModel(); val life = g.lifeViewModel(); val journal = g.journalViewModel()
    /** Whether the journal's lines are asked for. Off at every start: only their number shows. */
    val lines = MutableStateFlow(false)
    val saved = MutableStateFlow("")

    val said: Flow<WidgetSaid?> = combine(today.snack, life.snack, journal.snack) { a, b, c ->
        listOfNotNull(
            a?.let { WidgetSaid(it.id, it.text, it.undo != null, it.bad) }, b?.let { WidgetSaid(it.id, it.text, it.undo != null, it.bad) }, c?.let { WidgetSaid(it.id, it.text, false, it.bad) },
        ).maxByOrNull { it.id }
    }

    /** Away with this message and any older one, so none comes back from behind it. */
    private fun hush(upTo: Long) {
        today.snack.value?.id?.takeIf { it <= upTo }?.let(today::dismissSnack); life.snack.value?.id?.takeIf { it <= upTo }?.let(life::dismissSnack); journal.snack.value?.id?.takeIf { it <= upTo }?.let(journal::dismiss)
    }

    fun act(what: String, about: JsonObject) {
        fun s(k: String) = about[k]?.jsonPrimitive?.contentOrNull.orEmpty()
        fun n(k: String) = s(k).toIntOrNull()
        val day = today.state.value; val l = life.state.value?.life
        val stored = { saved.value = s("mark") }
        when (what) {
            "habit" -> day?.habits?.firstOrNull { it.id == s("id") }?.let { tapHabit(it, today) }
            "task" -> day?.let { it.late + it.dueToday + today.page.value?.upcoming.orEmpty().filter { u -> !u.series }.map { u -> u.item } }?.firstOrNull { it.id == s("id") }?.let(today::toggleTask)
            "pour" -> l?.let { life.pour(it.prefs.cups.first().ml, it.today) }
            "eat" -> l?.let { x -> n("kcal")?.takeIf { it in KCAL_IN_A_MEAL }?.let { life.eat(n("part")?.coerceIn(0, 3) ?: x.partNow, it, s("what"), x.today, stored) } }
            "read" -> l?.let { x -> x.desk.firstOrNull { it.read.id == s("book") }?.let { b -> n("pages")?.coerceAtMost(b.book.pages - b.at)?.takeIf { it > 0 }?.let { life.read(b, it, x.today, stored) } } }
            "spend" -> l?.let { x -> parseCash(s("amount"))?.let { life.spend(it, s("category").ifEmpty { null }, "", s("what"), x.today, stored) } }
            "mood" -> journal.state.value?.today?.let { d -> n("mood")?.takeIf { it in 1..5 }?.let { m -> journal.setMood(d.date, m.takeIf { it != d.mood }) } }
            "line" -> s("text").trim().takeIf { it.isNotEmpty() }?.let { today.appendJournal(it, stored) }
            "add" -> day?.let { d ->
                val list = today.page.value?.lists?.firstOrNull { it.id == s("list") }
                s("title").trim().takeIf { it.isNotEmpty() }?.let { today.addTask(it, runCatching { LocalDate.parse(s("due")) }.getOrNull(), runCatching { LocalTime.parse(s("time")) }.getOrNull(), list?.id, list?.name, d.date, null, stored) }
            }
            // The pin lock covers what you wrote here too: then the app asks for the pin first.
            "lines" -> if (s("on") != "true") lines.value = false else { g.pinLock.windowOpened(); if (g.pinLock.needed.value) open("journal") else lines.value = true }
            "undo" -> s("id").toLongOrNull()?.let { id -> hush(id - 1); today.snack.value?.takeIf { it.id == id }?.let(today::undo) ?: life.snack.value?.takeIf { it.id == id }?.let(life::undo) }
            "hush" -> s("id").toLongOrNull()?.let(::hush)
            "open" -> open(s("place"))
            else -> logW("loopdo_widget", "unknown press: $what", null)
        }
    }

    private val mode: Flow<WidgetMode> = combine(g.auth.session, g.sync.blocked, g.sync.db.currentStatus.asFlow(), g.sync.db.hasDaySettings()) { session, blocked, status, settings ->
        when {
            session is AuthState.Loading -> WidgetMode.WAIT
            session !is AuthState.SignedIn -> WidgetMode.SIGNED_OUT
            blocked != null -> WidgetMode.BLOCKED
            settings -> WidgetMode.OK
            status.hasSynced != true -> WidgetMode.WAIT
            else -> WidgetMode.SETUP
        }
    }.distinctUntilChanged()

    /** Where today's photos lie, once they are here; asked for only while the lines are shown. */
    private val photos = MutableStateFlow<Map<String, String>>(emptyMap())
    private fun fetch(ids: Map<String, String?>) = ids.filterKeys { it !in photos.value }.forEach { (id, path) ->
        scope.launch { runCatching { journal.photo(id, path) }.getOrNull()?.let { f -> photos.value += id to f.absolutePath } }
    }

    private class Shown(val lines: Boolean, val locked: Boolean, val photos: Map<String, String>, val saved: String, val said: WidgetSaid?)

    @OptIn(FlowPreview::class)
    val state: Flow<String> = combine(
        mode, combine(today.state, today.dayLine, today.page, ::Triple), life.state, journal.state,
        combine(lines, g.pinLock.needed, photos, saved, said) { a, b, c, d, e -> Shown(a && !b, b, c, d, e) },
    ) { mode, (day, line, page), life, jm, x ->
        // Another account, or none: what was open is closed again.
        if (mode != WidgetMode.OK) lines.value = false
        if (x.lines) jm?.today?.let { d -> fetch(d.blocks.flatMap { it.items }.filterIsInstance<LogItem.Photo>().associate { it.id to d.localPaths[it.id] }) }
        // All of it or nothing: half a day would show empty bays for a moment.
        widgetJson(mode, day?.takeIf { life != null && jm != null }?.let { WidgetDay(it, line, page, life, jm?.today, x.lines, x.photos, jm?.now?.clock().orEmpty()) }, x.said, x.saved, x.locked).toString()
    }.debounce(30).distinctUntilChanged()
}

/** The bridge on the session bus. [start] answers null where there is no bus, or another loopdo_ already has the name. */
class WidgetBridge private constructor(private val conn: DBusConnection, private val scope: CoroutineScope, make: () -> WidgetHands) : WidgetService, AutoCloseable {
    private val hands by lazy(make)
    private val now = MutableStateFlow<String?>(null)
    private var job: Job? = null

    /** Nothing is read before a widget asks for the first time. */
    @Synchronized private fun wake() {
        if (job != null) return
        job = scope.launch {
            hands.state.collect { s -> now.value = s; runCatching { conn.sendMessage(WidgetService.Changed(WIDGET_PATH, s)) }.onFailure { logW("loopdo_widget", "couldn't tell the widget", it) } }
        }
    }

    override fun State(): String { wake(); return now.value ?: widgetJson(WidgetMode.WAIT).toString() }
    override fun Do(what: String, about: String) {
        wake()
        val args = runCatching { Json.parseToJsonElement(about.ifBlank { "{}" }).jsonObject }.getOrNull() ?: return
        scope.launch(Dispatchers.Main) { runCatching { hands.act(what, args) }.onFailure { logW("loopdo_widget", "$what failed", it) } }
    }
    override fun getObjectPath() = WIDGET_PATH
    override fun close() { job?.cancel(); runCatching { conn.close() } }

    companion object {
        fun start(scope: CoroutineScope, name: String = WIDGET_BUS, make: () -> WidgetHands): WidgetBridge? = runCatching {
            if (System.getenv("DBUS_SESSION_BUS_ADDRESS").isNullOrBlank()) return null
            val conn = DBusConnectionBuilder.forSessionBus().withShared(false).build()
            val b = WidgetBridge(conn, scope, make)
            runCatching { conn.exportObject(WIDGET_PATH, b); conn.requestBusName(name) }.onFailure { b.close() }.getOrThrow()
            logI("loopdo_widget", "ready for the desktop widget")
            b
        }.getOrElse { logW("loopdo_widget", "no desktop widget", it); null }
    }
}
