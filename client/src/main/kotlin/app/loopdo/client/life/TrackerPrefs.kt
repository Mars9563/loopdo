package app.loopdo.client.life

import app.loopdo.shared.life.Tracker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.time.LocalTime

data class Cup(val name: String, val ml: Int)
data class TrackerPing(val on: Boolean, val at: LocalTime)

/** Settings → What you track. Synced in profiles.settings, next to the reminders. Off only hides a tracker. */
data class TrackerPrefs(
    val off: Set<Tracker> = emptySet(),
    val cups: List<Cup> = listOf(Cup("Glass", 250), Cup("Mug", 350), Cup("Bottle", 750)),
    /** Water in fl oz instead of ml and L. Amounts are always kept in ml. */
    val ounces: Boolean = false,
    /** ISO 4217. Changing it changes only the sign. */
    val currency: String = "INR",
    val pings: Map<Tracker, TrackerPing> = emptyMap(),
) {
    fun on(t: Tracker) = t !in off
    /** All off at first (owner, 2026-12-25). */
    fun ping(t: Tracker): TrackerPing = pings[t] ?: TrackerPing(false, FIRST_PING.getValue(t))

    companion object {
        const val CUP_MIN = 50
        const val CUP_STEP = 50
        val FIRST_PING: Map<Tracker, LocalTime> = mapOf(
            Tracker.WATER to LocalTime.of(16, 0), Tracker.SLEEP to LocalTime.of(9, 0), Tracker.FOOD to LocalTime.of(21, 0),
            Tracker.READING to LocalTime.of(21, 30), Tracker.MONEY to LocalTime.of(20, 0),
        )
    }
}

private fun JsonElement?.text() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
private fun JsonElement?.flag() = (this as? JsonPrimitive)?.booleanOrNull
private fun JsonElement?.obj() = this as? JsonObject
private fun root(json: String?) = runCatching { Json.parseToJsonElement(json!!).jsonObject }.getOrNull() ?: JsonObject(emptyMap())

/** profiles.settings → what is tracked; anything missing or odd keeps its default. */
fun trackerPrefs(settingsJson: String?): TrackerPrefs {
    val o = root(settingsJson)["trackers"].obj() ?: return TrackerPrefs()
    val d = TrackerPrefs()
    return TrackerPrefs(
        off = Tracker.entries.filter { o["on"].obj()?.get(it.key).flag() == false }.toSet(),
        cups = (o["cups"] as? JsonArray)?.mapNotNull { c ->
            val ml = (c.obj()?.get("ml") as? JsonPrimitive)?.intOrNull
            c.obj()?.get("name").text()?.takeIf { it.isNotBlank() }?.let { n -> ml?.takeIf { it in 1..10_000 }?.let { Cup(n, it) } }
        }?.takeIf { it.isNotEmpty() } ?: d.cups,
        ounces = o["ounces"].flag() ?: d.ounces,
        currency = o["currency"].text()?.takeIf { c -> runCatching { java.util.Currency.getInstance(c) }.isSuccess } ?: d.currency,
        pings = Tracker.entries.mapNotNull { t ->
            val p = o["pings"].obj()?.get(t.key).obj() ?: return@mapNotNull null
            t to TrackerPing(p["on"].flag() ?: false, p["at"].text()?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: TrackerPrefs.FIRST_PING.getValue(t))
        }.toMap(),
    )
}

/** profiles.settings with the trackers part replaced; every other key is kept as it was. */
fun withTrackers(settingsJson: String?, p: TrackerPrefs): String = JsonObject(root(settingsJson) + ("trackers" to buildJsonObject {
    putJsonObject("on") { Tracker.entries.forEach { put(it.key, p.on(it)) } }
    put("cups", buildJsonArray { p.cups.forEach { c -> add(buildJsonObject { put("name", c.name); put("ml", c.ml) }) } })
    put("ounces", p.ounces)
    put("currency", p.currency)
    putJsonObject("pings") { p.pings.forEach { (t, v) -> putJsonObject(t.key) { put("on", v.on); put("at", v.at.toString()) } } }
})).toString()
