package app.loopdo.desktop

import app.loopdo.client.journal.EntryRow
import app.loopdo.client.journal.LineRow
import app.loopdo.client.journal.PhotoRow
import app.loopdo.client.journal.buildJournal
import app.loopdo.client.life.Drink
import app.loopdo.client.life.LifeRows
import app.loopdo.client.tasks.tasksPage
import app.loopdo.client.today.DayLine
import app.loopdo.client.today.DayMark
import app.loopdo.desktop.widget.WIDGET_PATH
import app.loopdo.desktop.widget.WidgetDay
import app.loopdo.desktop.widget.WidgetMode
import app.loopdo.desktop.widget.WidgetSaid
import app.loopdo.desktop.widget.widgetJson
import app.loopdo.shared.life.Tracker
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the desktop widget is told: the app's words, and never more of the journal than is shown. */
class WidgetStateTest {
    private val s = LifeSample
    private fun at(t: String) = s.today.atTime(LocalTime.parse(t)).atZone(s.zone).toInstant()
    private val journal = buildJournal(
        listOf(EntryRow("e", s.today, "", 4)), listOf(PhotoRow("ph", "e", at("13:04:07.5"), null)), s.today, s.zone, LocalTime.of(4, 0), 34,
        listOf(LineRow("l1", "e", at("09:19:42.123456"), "Slow start, good coffee.", 1), LineRow("l2", "e", at("13:02"), "Finished the phone tests. Nothing lost, not even after a reinstall.", 2), LineRow("l3", "e", at("18:40"), "Skipped the gym, walked by the lake instead.", 3)),
    ).today
    private val line = DayLine(.694f, listOf("cyan 0.15 0.75 Meditate", "ice 0.17 0.35 Journal", "orange 0.18 0.62 Morning, 420 kcal", "yellow 0.29 0.7 Vocab 20", "orange 0.4 0.85 Midday, 640 kcal", "ice 0.42 0.35 Journal", "magenta 0.46 0.6 Kanji 5", "yellow 0.5 0.55 Vocab 10", "blue 0.54 0.4 Water, 250 ml", "lime 0.62 0.9 Push-ups")
        .mapIndexed { i, x -> x.split(' ', limit = 4).let { (c, a, h, w) -> DayMark(a.toFloat(), h.toFloat(), c, w, "m$i") } }, (0 until 144).map { (it * 37 % 11) / 30f * if (it in 20..120) 1f else .2f }, listOf(.167f to "08", .333f to "12", .5f to "16", .667f to "20", .833f to "00"))

    private fun json(rows: LifeRows = s.life, lines: Boolean = false, said: WidgetSaid? = null): JsonObject {
        val ui = s.ui(rows); val m = ui.goals.model
        return widgetJson(WidgetMode.OK, WidgetDay(m, line, tasksPage(ui.goals.rows, emptyList(), s.today), ui, journal, lines, mapOf("ph" to "/tmp/x.jpg"), "20:40"), said)
    }
    private fun JsonObject.o(k: String) = getValue(k).jsonObject
    private fun JsonObject.a(k: String) = getValue(k).jsonArray.map { it.jsonObject }
    private fun JsonObject.t(k: String) = getValue(k).jsonPrimitive.content

    @Test
    fun `it says what the app says`() {
        val j = json(said = WidgetSaid(7, "250 ml in, 1.15 L to go", undo = true, bad = false))
        assertEquals("ok", j.t("state")); assertEquals("Tue 22 Dec", j.o("day").t("title")); assertEquals("7h 20m left", j.o("day").t("left"))
        val water = j.a("trackers").first { it.t("key") == Tracker.WATER.key }
        assertEquals(listOf("1.1", "of 2.5 L", "+250 ml"), listOf(water.t("value"), water.t("sub"), water.t("add"))); assertEquals(.44f, water.getValue("share").jsonPrimitive.float, .001f)
        val vocab = j.o("habits").a("items").first { it.t("id") == "vocab" }
        assertEquals("words", vocab.t("meta")); assertTrue(vocab.getValue("done").jsonPrimitive.boolean); assertTrue(vocab.getValue("counts").jsonPrimitive.boolean)
        val chain = j.o("goals").a("chains").first()
        assertEquals("Iceland, step by step", chain.t("title")); assertEquals("194", chain.t("big")); assertEquals(" days to N5", chain.t("rest"))
        assertEquals(listOf("now", "later", "later", "place"), chain.a("stops").map { it.t("face") })
        assertEquals("7", j.o("said").t("id"))
        File("build/widget").mkdirs(); File("build/widget/sample.json").writeText(json().toString()); File("build/widget/sample-lines.json").writeText(json(lines = true).toString())
    }

    @Test
    fun `what you wrote stays in the app until the lines are shown`() {
        val shut = json(); val text = shut.toString()
        assertEquals("3 lines", shut.o("journal").t("note")); assertEquals("3 lines and 1 photo", shut.o("journal").t("hidden"))
        assertFalse("coffee" in text || "lake" in text || "x.jpg" in text, "no word of the journal")
        val open = json(lines = true).o("journal").a("lines")
        assertEquals(listOf("09:19", "13:02", "13:04", "18:40"), open.map { it.t("time") }); assertEquals("/tmp/x.jpg", open[2].t("photo"))
    }

    @Test
    fun `a tracker that is off is not told, and one over its limit says so`() {
        val off = json(s.life.copy(prefs = s.life.prefs.copy(off = setOf(Tracker.FOOD, Tracker.WATER))))
        assertEquals(setOf(Tracker.SLEEP.key, Tracker.READING.key, Tracker.MONEY.key), off.a("trackers").map { it.t("key") }.toSet())
        val over = json(s.life.copy(targets = s.life.targets + (Tracker.MONEY to listOf(app.loopdo.shared.life.Target(s.today.minusYears(1), 100)))))
        assertEquals("Over", over.a("trackers").last().t("label"))
        // More than the whole glass is still one glass.
        val full = json(s.life.copy(drinks = s.life.drinks + Drink("w9", s.today, at("20:00"), 9000)))
        assertTrue(full.a("trackers").first().getValue("share").jsonPrimitive.float <= 1.06f)
    }

    @Test
    fun `without a day it only says why`() {
        assertEquals("""{"state":"out","saved":""}""", widgetJson(WidgetMode.SIGNED_OUT).toString())
        assertEquals("wait", widgetJson(WidgetMode.OK).t("state")); assertEquals("/Widget", WIDGET_PATH)
    }
}
