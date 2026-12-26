package app.loopdo.client.life

import kotlinx.coroutines.flow.map
import app.loopdo.client.today.parseInstant
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Step
import app.loopdo.shared.life.Target
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.life.targetOn
import com.powersync.PowerSyncDatabase
import com.powersync.db.SqlCursor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.float
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class Drink(val id: String, val date: LocalDate, val at: Instant, val ml: Int)
data class Night(val id: String, val morning: LocalDate, val sleptMin: Int, val wokeMin: Int)
data class Meal(val id: String, val date: LocalDate, val part: Int, val at: Instant, val kcal: Int, val what: String?)
data class Book(val id: String, val title: String, val author: String?, val pages: Int, val cloth: String, val order: Int)
/** One reading of a book; reading it again is another one. */
data class Reading(val id: String, val bookId: String, val started: LocalDate, val finished: LocalDate?, val frontAt: Instant)
data class Pages(val id: String, val readId: String, val date: LocalDate, val at: Instant, val pages: Int)
data class Category(val id: String, val name: String, val order: Int, val deleted: Boolean)
/** [amount] = my own share, in hundredths. [bill] = the whole bill when it was shared with friends; [paidBy] = the friend who paid it, null = I did. */
data class Spend(val id: String, val date: LocalDate, val at: Instant, val categoryId: String, val what: String?, val amount: Long, val bill: Long? = null, val paidBy: String? = null)
/** Someone money goes back and forth with: a name, only in here. Taken off the list, the name stays for the old bills. */
data class Friend(val id: String, val name: String, val order: Int, val deleted: Boolean)
/** What one friend had of a shared bill. */
data class Share(val spendId: String, val friendId: String, val amount: Long)
/** Money handed over, paying back or lending: more than 0 = I gave it to them, less than 0 = they gave it to me. */
data class Payment(val id: String, val friendId: String, val date: LocalDate, val at: Instant, val amount: Long, val what: String?)
data class Goal(
    val id: String, val title: String, val kind: GoalKind, val year: Int?, val end: LocalDate?, val after: String?, val target: Long?,
    val direction: String?, val jlpt: Int?, val order: Int, val passedOn: LocalDate?,
    /** Where each node was dragged to, 0..1 of the graph's box, apart for phone and laptop. */
    val phone: Map<String, Pair<Float, Float>>, val laptop: Map<String, Pair<Float, Float>>,
) {
    val step get() = Step(UUID.fromString(id), after?.let(UUID::fromString), end, jlpt, passedOn)
}
/** What feeds a goal. [kind] habit or task with [item], or tracker with [tracker]. */
data class GoalLink(val id: String, val goalId: String, val kind: String, val item: String?, val tracker: Tracker?)
data class WeighIn(val goalId: String, val slot: String, val on: LocalDate, val grams: Int)

/** Everything the life pages read, as one snapshot. Deleted rows are left out (a category stays, for its old spends). */
data class LifeRows(
    val targets: Map<Tracker, List<Target>> = emptyMap(),
    val drinks: List<Drink> = emptyList(), val nights: List<Night> = emptyList(), val meals: List<Meal> = emptyList(),
    val books: List<Book> = emptyList(), val readings: List<Reading> = emptyList(), val pages: List<Pages> = emptyList(),
    val categories: List<Category> = emptyList(), val spends: List<Spend> = emptyList(),
    val goals: List<Goal> = emptyList(), val links: List<GoalLink> = emptyList(), val weighIns: List<WeighIn> = emptyList(),
    val prefs: TrackerPrefs = TrackerPrefs(),
    val friends: List<Friend> = emptyList(), val shares: List<Share> = emptyList(), val payments: List<Payment> = emptyList(),
) {
    fun target(t: Tracker, on: LocalDate): Long = targetOn(targets[t].orEmpty(), on, t)
}

private fun SqlCursor.day(i: Int) = getString(i)?.let { LocalDate.parse(it.take(10)) }
private fun SqlCursor.int(i: Int) = getLong(i)?.toInt() ?: 0
private fun SqlCursor.at(i: Int) = parseInstant(getString(i)!!)

internal fun places(json: String?): Map<String, Pair<Float, Float>> = runCatching {
    Json.parseToJsonElement(json!!).jsonObject.mapValues { (_, v) -> v.jsonArray[0].jsonPrimitive.float to v.jsonArray[1].jsonPrimitive.float }
}.getOrDefault(emptyMap())

class LifeData(private val db: PowerSyncDatabase) {
    /** Only what the widget's water row needs: targets, drinks and what is tracked. */
    fun water(): Flow<LifeRows> = combine(targets(), drinks(), prefs()) { t, d, p -> LifeRows(targets = t.toTargets(), drinks = d, prefs = p.firstOrNull() ?: TrackerPrefs()) }

    /** Emits after every change to what a tracker's reminder asks about. */
    fun written(): Flow<Unit> = db.watch(
        """SELECT (SELECT count(*) FROM water_logs) + (SELECT count(*) FROM sleep_logs) + (SELECT count(*) FROM food_logs) + (SELECT count(*) FROM reading_logs)
           + (SELECT count(*) FROM spends) + (SELECT count(*) FROM tracker_targets)""",
    ) { it.getLong(0) ?: 0L }.map { }

    private fun targets(): Flow<List<List<Pair<Tracker, Target>>>> = db.watch("SELECT tracker, valid_from, value FROM tracker_targets") { c -> listOfNotNull(Tracker.of(c.getString(0))?.let { it to Target(c.day(1)!!, c.getLong(2)!!) }) }
    private fun drinks(): Flow<List<Drink>> = db.watch("SELECT id, loopdo_date, logged_at, ml FROM water_logs WHERE deleted_at IS NULL ORDER BY logged_at") { Drink(it.getString(0)!!, it.day(1)!!, it.at(2), it.int(3)) }
    private fun prefs(): Flow<List<TrackerPrefs>> = db.watch("SELECT settings FROM profiles LIMIT 1") { trackerPrefs(it.getString(0)) }
    private fun List<List<Pair<Tracker, Target>>>.toTargets() = flatten().groupBy({ it.first }, { it.second })

    @Suppress("UNCHECKED_CAST")
    fun rows(): Flow<LifeRows> {
        val flows: List<Flow<List<Any>>> = listOf(
            targets(), drinks(),
            db.watch("SELECT id, loopdo_date, slept_min, woke_min FROM sleep_logs WHERE deleted_at IS NULL ORDER BY loopdo_date") { Night(it.getString(0)!!, it.day(1)!!, it.int(2), it.int(3)) },
            db.watch("SELECT id, loopdo_date, part, logged_at, kcal, what FROM food_logs WHERE deleted_at IS NULL ORDER BY logged_at") { Meal(it.getString(0)!!, it.day(1)!!, it.int(2), it.at(3), it.int(4), it.getString(5)) },
            db.watch("SELECT id, title, author, pages, cloth, sort_order FROM books WHERE deleted_at IS NULL ORDER BY sort_order, created_at") {
                Book(it.getString(0)!!, it.getString(1)!!, it.getString(2), it.int(3).coerceAtLeast(1), it.getString(4)!!, it.int(5))
            },
            db.watch("SELECT id, book_id, started_on, finished_on, front_at FROM book_reads WHERE deleted_at IS NULL ORDER BY started_on") { Reading(it.getString(0)!!, it.getString(1)!!, it.day(2)!!, it.day(3), it.at(4)) },
            db.watch("SELECT id, read_id, loopdo_date, logged_at, pages FROM reading_logs WHERE deleted_at IS NULL ORDER BY logged_at") { Pages(it.getString(0)!!, it.getString(1)!!, it.day(2)!!, it.at(3), it.int(4)) },
            db.watch("SELECT id, name, sort_order, deleted_at FROM money_categories ORDER BY sort_order, created_at") { Category(it.getString(0)!!, it.getString(1)!!, it.int(2), it.getString(3) != null) },
            db.watch("SELECT id, loopdo_date, logged_at, category_id, what, amount, bill, paid_by FROM spends WHERE deleted_at IS NULL ORDER BY logged_at") {
                Spend(it.getString(0)!!, it.day(1)!!, it.at(2), it.getString(3)!!, it.getString(4), it.getLong(5)!!, it.getLong(6), it.getString(7))
            },
            db.watch(
                """SELECT id, title, kind, year, end_date, after_goal_id, target, direction, jlpt, sort_order, passed_on, layout_phone, layout_laptop
                   FROM goals WHERE deleted_at IS NULL ORDER BY sort_order, created_at""",
            ) {
                Goal(it.getString(0)!!, it.getString(1)!!, GoalKind.of(it.getString(2)), it.getLong(3)?.toInt(), it.day(4), it.getString(5), it.getLong(6), it.getString(7),
                    it.getLong(8)?.toInt(), it.int(9), it.day(10), places(it.getString(11)), places(it.getString(12)))
            },
            db.watch("SELECT id, goal_id, kind, item_id, tracker FROM goal_links WHERE deleted_at IS NULL ORDER BY created_at, id") {
                GoalLink(it.getString(0)!!, it.getString(1)!!, it.getString(2)!!, it.getString(3), Tracker.of(it.getString(4)))
            },
            db.watch("SELECT goal_id, slot, weighed_on, grams FROM weigh_ins") { WeighIn(it.getString(0)!!, it.getString(1)!!, it.day(2)!!, it.int(3)) },
            prefs(),
            db.watch("SELECT id, name, sort_order, deleted_at FROM friends ORDER BY sort_order, created_at") { Friend(it.getString(0)!!, it.getString(1)!!, it.int(2), it.getString(3) != null) },
            db.watch("SELECT spend_id, friend_id, amount FROM spend_shares WHERE deleted_at IS NULL ORDER BY created_at, id") { Share(it.getString(0)!!, it.getString(1)!!, it.getLong(2)!!) },
            db.watch("SELECT id, friend_id, loopdo_date, logged_at, amount, what FROM friend_payments WHERE deleted_at IS NULL ORDER BY logged_at") {
                Payment(it.getString(0)!!, it.getString(1)!!, it.day(2)!!, it.at(3), it.getLong(4)!!, it.getString(5))
            },
        )
        return combine(flows) { r ->
            LifeRows(
                (r[0] as List<List<Pair<Tracker, Target>>>).toTargets(),
                r[1] as List<Drink>, r[2] as List<Night>, r[3] as List<Meal>, r[4] as List<Book>, r[5] as List<Reading>, r[6] as List<Pages>,
                r[7] as List<Category>, r[8] as List<Spend>, r[9] as List<Goal>, r[10] as List<GoalLink>, r[11] as List<WeighIn>,
                (r[12] as List<TrackerPrefs>).firstOrNull() ?: TrackerPrefs(),
                r[13] as List<Friend>, r[14] as List<Share>, r[15] as List<Payment>,
            )
        }
    }
}
