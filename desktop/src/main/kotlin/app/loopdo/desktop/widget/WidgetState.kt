package app.loopdo.desktop.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.loopdo.client.journal.DayView
import app.loopdo.client.journal.LogItem
import app.loopdo.client.life.Chain
import app.loopdo.client.life.Goals
import app.loopdo.client.life.GoalStep
import app.loopdo.client.life.Life
import app.loopdo.client.life.LifeUi
import app.loopdo.client.life.PART_NAMES
import app.loopdo.client.life.clock
import app.loopdo.client.life.hasCents
import app.loopdo.client.life.hours
import app.loopdo.client.life.num
import app.loopdo.client.life.sign
import app.loopdo.client.tasks.TasksPage
import app.loopdo.client.tasks.taskTag
import app.loopdo.client.today.DayLine
import app.loopdo.client.today.HabitItem
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TodayModel
import app.loopdo.client.today.countdown
import app.loopdo.client.today.short
import app.loopdo.look.Hue
import app.loopdo.screens.count
import app.loopdo.screens.habitMeta
import app.loopdo.screens.isDone
import app.loopdo.screens.lateMeta
import app.loopdo.screens.life.TRACKER_HUE
import app.loopdo.screens.life.bound
import app.loopdo.screens.life.face
import app.loopdo.screens.life.letters
import app.loopdo.screens.life.nowWords
import app.loopdo.screens.life.parts
import app.loopdo.screens.life.seen
import app.loopdo.screens.life.standing
import app.loopdo.screens.life.stops
import app.loopdo.screens.todayMeta
import app.loopdo.screens.weekendAfter
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Tracker
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.util.Locale
import kotlin.math.abs

// The desktop widget (a Plasma widget, desktop/plasmoid) knows no rules: everything it shows is worked out here, in the
// app's own words and colours, and goes to it as one piece of JSON. It only draws, and says what was pressed.

/** What the widget can show besides a day. */
enum class WidgetMode(val key: String) { OK("ok"), WAIT("wait"), SIGNED_OUT("out"), BLOCKED("blocked"), SETUP("setup") }

/** The newest message, as the widget shows it. */
data class WidgetSaid(val id: Long, val text: String, val undo: Boolean, val bad: Boolean)

/** [lines] = today's journal lines are asked for and may be shown; without it only their number leaves the app. */
class WidgetDay(
    val today: TodayModel, val line: DayLine?, val page: TasksPage?, val life: LifeUi?, val journal: DayView?,
    val lines: Boolean = false, val photos: Map<String, String> = emptyMap(), val clock: String = "",
)

private const val SOON = 4

fun widgetJson(mode: WidgetMode, day: WidgetDay? = null, said: WidgetSaid? = null, saved: String = "", locked: Boolean = false): JsonObject = buildJsonObject {
    put("state", (if (mode == WidgetMode.OK && day == null) WidgetMode.WAIT else mode).key)
    // The mark of the last thing typed in the widget that is stored: only then its field is emptied.
    put("saved", saved)
    said?.let { s -> putJsonObject("said") { put("id", s.id.toString()); put("text", s.text); put("undo", s.undo); put("bad", s.bad) } }
    if (mode != WidgetMode.OK || day == null) return@buildJsonObject
    day(day); habits(day.today); tasks(day.today, day.page); journal(day, locked)
    day.life?.let { trackers(it.life); goals(it) }
}

internal fun Color.hex(): String = "#%06x".format(Locale.ROOT, toArgb() and 0xFFFFFF)
private fun JsonObjectBuilder.hue(h: Hue) { putJsonArray("hue") { add(h.from.hex()); add(h.to.hex()) } }
private fun part(x: Float) = (x * 1000).toInt() / 1000f

private fun JsonObjectBuilder.day(d: WidgetDay) = putJsonObject("day") {
    val m = d.today; val s = m.streaks
    put("date", m.date.toString()); put("title", m.date.short()); put("left", m.endsIn.countdown() + " left"); put("clock", d.clock)
    putJsonArray("counters") { listOf("Journal" to s.journal, "Perfect" to s.perfect, "Active" to s.active, "Freezes" to s.freezes).forEach { (n, v) -> addJsonObject { put("name", n); put("n", v) } } }
    val l = d.line ?: return@putJsonObject
    put("now", part(l.now))
    putJsonArray("usual") { l.usual.forEach { add(part(it)) } }
    putJsonArray("hours") { l.hours.forEach { (at, h) -> addJsonObject { put("at", part(at)); put("h", h) } } }
    putJsonArray("marks") { l.marks.forEach { k -> addJsonObject { put("id", k.id); put("at", part(k.at)); put("s", part(k.strength)); put("words", k.words); hue(Hue.of(k.color)) } } }
}

private fun JsonObjectBuilder.habits(m: TodayModel) = putJsonObject("habits") {
    put("note", if (m.habits.isEmpty()) "" else "${m.habits.count { it.isDone }} of ${m.habits.size}")
    putJsonArray("items") { m.habits.forEach { habit(it) } }
}

private fun JsonArrayBuilder.habit(h: HabitItem) = addJsonObject {
    put("id", h.id); put("title", h.title); put("meta", habitMeta(h)); put("done", h.isDone); put("focus", h.focus != null)
    put("counts", h.kind == HabitKind.COUNT); put("n", h.count); put("of", h.target); put("share", part((h.count.toFloat() / h.target.coerceAtLeast(1)).coerceIn(0f, 1f)))
    hue(Hue.of(h.color))
}

private fun JsonObjectBuilder.tasks(m: TodayModel, page: TasksPage?) = putJsonObject("tasks") {
    val left = m.late.size + m.dueToday.count { !it.done }
    put("note", if (left == 0) "" else "$left left")
    fun JsonArrayBuilder.task(t: TaskItem, meta: String, late: Boolean = false, series: Boolean = false) =
        addJsonObject { put("id", t.id); put("title", t.title); put("meta", meta); put("done", t.done); put("late", late && !t.done); put("focus", t.focus); put("series", series) }
    putJsonArray("late") { m.late.forEach { task(it, lateMeta(it, m.date), late = true) } }
    putJsonArray("today") { m.dueToday.forEach { task(it, todayMeta(it)) } }
    putJsonArray("soon") { page?.upcoming?.take(SOON)?.forEach { task(it.item, taskTag(it.item, m.date, day = true, list = true), series = it.series) } }
    putJsonArray("lists") { page?.lists?.forEach { addJsonObject { put("id", it.id); put("name", it.name) } } }
    putJsonArray("days") { listOf("Today" to m.date, "Tomorrow" to m.date.plusDays(1), weekendAfter(m.date).let { it.short() to it }).distinctBy { it.second }.forEach { (n, d) -> addJsonObject { put("name", n); put("date", d.toString()) } } }
    put("more", ((page?.upcoming?.size ?: 0) - SOON).coerceAtLeast(0) + (page?.noDate?.size ?: 0))
}

private fun JsonObjectBuilder.journal(d: WidgetDay, locked: Boolean) = putJsonObject("journal") {
    val items = d.journal?.blocks?.flatMap { it.items }.orEmpty(); val n = items.count { it is LogItem.Line }; val pics = items.size - n
    put("note", if (n == 0) "" else count(n, "line")); put("mood", d.journal?.mood ?: 0); put("locked", locked); put("open", d.lines); put("any", items.isNotEmpty())
    put("hidden", listOfNotNull(if (n > 0) count(n, "line") else null, if (pics > 0) count(pics, "photo") else null).joinToString(" and "))
    // Words you wrote leave the app only while the widget shows them.
    if (d.lines) putJsonArray("lines") {
        items.forEach { i ->
            addJsonObject {
                when (i) {
                    is LogItem.Line -> { put("time", i.line.time?.clock().orEmpty()); put("text", i.line.text) }
                    is LogItem.Photo -> { put("time", i.time?.clock().orEmpty()); put("photo", d.photos[i.id].orEmpty()) }
                }
            }
        }
    }
}

private fun JsonObjectBuilder.trackers(life: Life) = putJsonArray("trackers") {
    fun on(t: Tracker, block: JsonObjectBuilder.() -> Unit) { if (life.prefs.on(t)) addJsonObject { put("key", t.key); hue(TRACKER_HUE.getValue(t)); block() } }
    val today = life.today
    on(Tracker.WATER) {
        val ml = life.drunk[today] ?: 0; val target = life.target(Tracker.WATER); val said = life.water(ml, liters = true).substringBefore(' ')
        put("value", if ('.' in said && !life.prefs.ounces) "%.1f".format(Locale.ENGLISH, ml / 1000.0) else said); put("sub", "of ${life.water(target)}")
        put("share", part((ml.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1.06f))); put("add", "+${life.water(life.prefs.cups.first().ml.toLong())}")
    }
    on(Tracker.SLEEP) {
        val n = life.nights[today]
        put("label", if (n == null) "Last night" else "Slept"); put("value", if (n == null) "--" else hours(life.slept(today)!!))
        put("sub", if (n == null) "not logged yet" else "${clock(n.sleptMin)} to ${clock(n.wokeMin)}")
        if (n != null) putJsonArray("bars") { (6L downTo 0).forEach { b -> add(part((life.slept(today.minusDays(b)) ?: 0) / 560f)) } }
    }
    on(Tracker.FOOD) {
        put("label", "Food"); put("value", num(life.kcal(today).toLong())); put("part", life.partNow); put("say", "Log food")
        putJsonArray("parts") { life.parts(today).forEachIndexed { i, k -> addJsonObject { put("name", PART_NAMES[i]); put("share", part(((k ?: 0) / 800f).coerceAtMost(1f))); hue(Hue.PARTS[i]) } } }
    }
    on(Tracker.READING) {
        val b = life.desk.firstOrNull()
        put("label", if (b != null) "Page" else "Books"); put("value", "${b?.at ?: life.shelf.size}"); put("say", if (b != null) "Log pages" else "Add a book")
        if (b != null) { put("share", part(b.at / b.book.pages.toFloat())); put("book", b.read.id); put("title", b.book.title); put("at", b.at); put("pages", b.book.pages) }
    }
    on(Tracker.MONEY) {
        val left = life.left; val limit = life.limit(life.month).coerceAtLeast(1)
        if (left < 0) hue(Hue.AMBER)
        put("label", if (left < 0) "Over" else "Left"); put("value", life.cash(abs(left))); put("say", "Add a spend"); put("share", part((life.spent(life.month).toFloat() / limit).coerceAtMost(1f)))
        put("sign", sign(life.prefs.currency).trim()); put("cents", hasCents(life.prefs.currency))
        putJsonArray("categories") { life.categories.forEach { c -> addJsonObject { put("id", c.id); put("name", c.name); hue(Hue.of(life.colorOf(c.id))) } } }
    }
}

private fun JsonObjectBuilder.goals(ui: LifeUi) = putJsonObject("goals") {
    val g = ui.goals; val open = g.chains.count { !it.finished }
    put("note", if (open == 0) "" else "$open open")
    putJsonArray("chains") { g.chains.forEach { c -> addJsonObject { if (c.steps.size > 1) chain(c) else one(c.now) } } }
    put("year", ui.life.today.year)
    putJsonArray("years") {
        g.yearGoals.filter { it.goal != null }.forEach { y ->
            addJsonObject {
                val (name, color) = Goals.KIND_LOOK.getValue(y.kind)
                put("id", "year:${y.kind.key}"); put("kind", y.kind.key); put("label", name); put("value", y.head); put("sub", y.sub); hue(Hue.of(color))
                when (y.kind) {
                    GoalKind.BOOKS -> {
                        val b = ui.life.shelfOf(ui.life.today.year).map { it.book.bound() }
                        putJsonArray("books") { b.take(24).forEach { addJsonObject { put("h", part(.6f + (it.tall % 7) * .06f)); put("c", it.cloth.color.hex()) } } }
                        put("places", ((y.goal!!.target ?: 12).toInt() - b.size).coerceIn(0, 24))
                    }
                    GoalKind.WATER -> { val l = g.litersByMonth(ui.life.today.year); val top = maxOf(1.0, l.max() * 1.02); putJsonArray("months") { l.forEach { add(part((it / top).toFloat())) } } }
                    GoalKind.SLEEP -> putJsonArray("months") { g.sleepByMonth(ui.life.today.year).forEach { v -> add(part(v?.let { ((it - 300) / 240f).coerceIn(.05f, 1f) } ?: 0f)) } }
                    else -> Unit
                }
            }
        }
    }
}

private fun JsonObjectBuilder.feeds(s: GoalStep) = putJsonArray("parts") { s.parts().forEach { p -> addJsonObject { put("share", part(p.share)); put("c", p.hue.from.hex()) } } }

private fun JsonObjectBuilder.chain(c: Chain) {
    val now = c.now; val (big, rest, due) = c.nowWords()
    put("kind", "chain"); put("id", now.goal.id); put("title", "${c.last.goal.title}, step by step"); put("big", big); put("rest", rest); put("due", due)
    feeds(now)
    putJsonArray("stops") { stops(c.seen()).forEach { s -> addJsonObject { put("short", s.short); put("under", s.under); put("face", s.face.name.lowercase()) } } }
}

private fun JsonObjectBuilder.one(s: GoalStep) {
    put("kind", "goal"); put("id", s.goal.id); put("title", s.goal.title); put("sub", s.standing()); put("due", s.due); put("face", s.face.name.lowercase()); put("letters", s.letters)
    feeds(s)
    putJsonArray("fed") { s.fed.filter { it.source.task == null }.forEach { l -> addJsonObject { put("name", l.source.name); put("c", Hue.of(l.source.color).from.hex()) } } }
    val tasks = s.fed.count { it.source.task != null }
    put("none", when { s.fed.isEmpty() && !s.passed -> "Nothing connected yet"; tasks == s.fed.size && tasks > 0 -> count(tasks, "task"); else -> "" })
}

/** Hours and minutes: a line is stored to the split second. */
internal fun java.time.LocalTime.clock() = "%02d:%02d".format(hour, minute)
