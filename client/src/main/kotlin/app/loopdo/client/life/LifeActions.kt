package app.loopdo.client.life

import app.loopdo.shared.life.PAGES_IN_A_BOOK
import app.loopdo.shared.life.KCAL_IN_A_MEAL
import app.loopdo.client.notify.QuickDrink
import app.loopdo.client.sync.oneTransaction
import app.loopdo.client.time.TrustedClock
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.life.canPass
import app.loopdo.shared.life.goalLinkId
import app.loopdo.shared.life.mayLogOn
import app.loopdo.shared.life.nightIsValid
import app.loopdo.shared.life.shareId
import app.loopdo.shared.life.sleepId
import app.loopdo.shared.life.targetId
import app.loopdo.shared.life.weighInId
import app.loopdo.shared.life.weighingOpens
import app.loopdo.shared.life.yearGoalId
import com.powersync.PowerSyncDatabase
import com.powersync.db.internal.PowerSyncTransaction
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** Takes back exactly what one action did (the strip that confirms it offers this). */
typealias Undo = suspend () -> Unit

/** What feeds a goal: a habit, a task or a tracker. */
sealed interface Feed {
    data class OfHabit(val id: String) : Feed
    data class OfTask(val id: String) : Feed
    data class OfTracker(val tracker: Tracker) : Feed
}

data class GoalDraft(
    val title: String, val kind: GoalKind = GoalKind.GOAL, val end: LocalDate? = null, val after: String? = null, val jlpt: Int? = null,
    val feeds: List<Feed> = emptyList(),
)

/** A bill shared with friends: the whole of it, who paid ([paidBy] null = me), and what each friend had. The rest is mine. */
data class Bill(val total: Long, val paidBy: String?, val shares: Map<String, Long>)

/**
 * Everything the life pages can change. Each action is ONE local transaction, so it uploads as one batch. Nothing is
 * ever removed: a delete sets deleted_at, and every action gives back its own [Undo].
 */
class LifeActions(
    private val db: PowerSyncDatabase,
    private val clock: TrustedClock,
    private val dateAt: suspend (Instant) -> LocalDate,
    private val userId: () -> UUID?,
) : QuickDrink {
    private fun user(): UUID = userId() ?: throw IllegalStateException("sign in first.")
    suspend fun today(): LocalDate = dateAt(clock.now().instant)
    private suspend fun write(block: (PowerSyncTransaction) -> Unit) = db.oneTransaction(block)

    private suspend fun loggable(date: LocalDate?): LocalDate {
        val today = today()
        return (date ?: today).also { require(mayLogOn(it, today)) { "that day hasn't come yet." } }
    }

    /** New row, or the same row written over (ids made from a day or slot exist once per account). */
    private fun PowerSyncTransaction.put(table: String, id: String, vararg cols: Pair<String, Any?>) {
        if (getOptional("SELECT 1 FROM $table WHERE id = ?", listOf(id)) { true } == true) return set(table, id, *cols)
        execute("INSERT INTO $table (id, user_id, ${cols.joinToString { it.first }}) VALUES (?, ?${", ?".repeat(cols.size)})", listOf(id, user().toString()) + cols.map { it.second })
    }

    private fun PowerSyncTransaction.set(table: String, id: String, vararg cols: Pair<String, Any?>) {
        execute("UPDATE $table SET ${cols.joinToString { "${it.first} = ?" }} WHERE id = ?", cols.map { it.second } + id)
    }

    private fun PowerSyncTransaction.now_(table: String, id: String, vararg cols: String): Array<Pair<String, Any?>> =
        getOptional("SELECT ${cols.joinToString()} FROM $table WHERE id = ?", listOf(id)) { c -> cols.mapIndexed { i, n -> n to (c.getString(i) as Any?) }.toTypedArray() }
            ?: throw IllegalStateException("that is gone already.")

    /** Changes [cols] and remembers what stood there. Numbers come back as numbers: the columns are typed by the schema. */
    private suspend fun change(table: String, id: String, vararg cols: Pair<String, Any?>): Undo {
        var old = emptyArray<Pair<String, Any?>>()
        write { tx -> old = tx.now_(table, id, *cols.map { it.first }.toTypedArray()); tx.set(table, id, *cols) }
        val back = old.map { (k, v) -> k to if (k in NUMBERS) (v as String?)?.toLong() else v }.toTypedArray()
        return { write { it.set(table, id, *back) } }
    }

    private suspend fun insert(table: String, vararg cols: Pair<String, Any?>, id: String = UUID.randomUUID().toString()): Pair<String, Undo> {
        write { it.put(table, id, *cols) }
        return id to { remove(table, id) }
    }

    /** Marks a row deleted; the undo brings it back as it was. */
    private suspend fun remove(table: String, id: String): Undo {
        write { it.set(table, id, "deleted_at" to clock.now().instant.toString()) }
        return { write { it.set(table, id, "deleted_at" to null) } }
    }

    private fun stamp() = clock.now().instant.toString()

    // --- targets and settings ------------------------------------------------

    /** From today on; the days before keep the target they had. */
    suspend fun setTarget(t: Tracker, value: Long) {
        require(value > 0) { "a target has to be more than nothing." }
        val from = today()
        write { it.put("tracker_targets", targetId(user(), t, from).toString(), "tracker" to t.key, "valid_from" to from.toString(), "value" to value) }
    }

    suspend fun setPrefs(change: (TrackerPrefs) -> TrackerPrefs) = write { tx ->
        val old = tx.getOptional("SELECT settings FROM profiles LIMIT 1") { listOf(it.getString(0)) }?.first()
        tx.execute("UPDATE profiles SET settings = ?", listOf(withTrackers(old, change(trackerPrefs(old)))))
    }

    // --- water, sleep, food ----------------------------------------------------

    /** [id]: made for this drink by the widget or a reminder, so the same tap never pours twice. */
    suspend fun drink(ml: Int, date: LocalDate? = null, id: String = UUID.randomUUID().toString()): Undo {
        require(ml in 1..10_000) { "that's not a drink loopdo_ can write down." }
        return insert("water_logs", "loopdo_date" to loggable(date).toString(), "logged_at" to stamp(), "ml" to ml, id = id).second
    }
    suspend fun removeDrink(id: String) = remove("water_logs", id)
    override suspend fun drink(id: String, ml: Int, on: LocalDate) { drink(ml, on, id) }
    override suspend fun undrink(id: String) { removeDrink(id) }

    /** The night that ended on [morning]; writing it again replaces it. */
    suspend fun sleep(sleptMin: Int, wokeMin: Int, morning: LocalDate? = null): Undo {
        require(nightIsValid(sleptMin, wokeMin)) { "a night is between 30 minutes and 16 hours." }
        val on = loggable(morning); val id = sleepId(user(), on).toString()
        var old: Pair<Long, Long>? = null
        write { tx ->
            old = tx.getOptional("SELECT slept_min, woke_min FROM sleep_logs WHERE id = ? AND deleted_at IS NULL", listOf(id)) { it.getLong(0)!! to it.getLong(1)!! }
            tx.put("sleep_logs", id, "loopdo_date" to on.toString(), "slept_min" to sleptMin, "woke_min" to wokeMin, "deleted_at" to null)
        }
        return { old?.let { o -> write { it.set("sleep_logs", id, "slept_min" to o.first, "woke_min" to o.second) } } ?: remove("sleep_logs", id) }
    }
    suspend fun removeNight(id: String) = remove("sleep_logs", id)

    suspend fun eat(part: Int, kcal: Int, what: String?, date: LocalDate? = null): Undo {
        checkMeal(part, kcal)
        return insert("food_logs", "loopdo_date" to loggable(date).toString(), "part" to part, "logged_at" to stamp(), "kcal" to kcal, "what" to what.clean()).second
    }
    suspend fun editMeal(id: String, part: Int, kcal: Int, what: String?): Undo { checkMeal(part, kcal); return change("food_logs", id, "part" to part, "kcal" to kcal, "what" to what.clean()) }
    suspend fun removeMeal(id: String) = remove("food_logs", id)
    private fun checkMeal(part: Int, kcal: Int) { require(part in 0..3); require(kcal in KCAL_IN_A_MEAL) { "how many calories? a number from 1 to 20,000." } }

    // --- library -----------------------------------------------------------------

    suspend fun addBook(title: String, author: String?, pages: Int, cloth: String, startNow: Boolean): String {
        checkBook(title, pages)
        val id = UUID.randomUUID().toString(); val today = today()
        write { tx ->
            val order = tx.get("SELECT coalesce(max(sort_order), -1) + 1 FROM books") { it.getLong(0)!! }
            tx.put("books", id, "title" to title.trim(), "author" to author.clean(), "pages" to pages, "cloth" to cloth, "sort_order" to order)
            if (startNow) tx.open(id, today)
        }
        return id
    }
    suspend fun editBook(id: String, title: String, author: String?, pages: Int, cloth: String): Undo {
        checkBook(title, pages)
        return change("books", id, "title" to title.trim(), "author" to author.clean(), "pages" to pages, "cloth" to cloth)
    }
    private fun checkBook(title: String, pages: Int) {
        require(title.isNotBlank()) { "what is the book called?" }
        require(title.trim().length <= 200) { "that title is too long." }
        require(pages in PAGES_IN_A_BOOK) { "how many pages does it have?" }
    }
    suspend fun removeBook(id: String) = remove("books", id)

    private fun PowerSyncTransaction.open(bookId: String, today: LocalDate): String = UUID.randomUUID().toString().also {
        put("book_reads", it, "book_id" to bookId, "started_on" to today.toString(), "front_at" to stamp())
    }

    /** Starts it, or starts it again from page 1; the earlier readings stay on their years' shelves. */
    suspend fun startBook(bookId: String): Undo {
        val today = today(); var id = ""
        write { tx ->
            check(tx.getOptional("SELECT 1 FROM book_reads WHERE book_id = ? AND finished_on IS NULL AND deleted_at IS NULL", listOf(bookId)) { true } == null) { "you're reading it already." }
            id = tx.open(bookId, today)
        }
        return { remove("book_reads", id) }
    }
    /** Puts an open book on top of the desk. */
    suspend fun bringToFront(readId: String) = write { it.set("book_reads", readId, "front_at" to stamp()) }

    /** Pages read on [date]; the last page finishes the book on that day. */
    suspend fun read(readId: String, pages: Int, finishes: Boolean, date: LocalDate? = null): Undo {
        require(pages in PAGES_IN_A_BOOK) { "how many pages?" }
        val on = loggable(date).toString(); val id = UUID.randomUUID().toString(); var started = ""
        write { tx ->
            tx.put("reading_logs", id, "read_id" to readId, "loopdo_date" to on, "logged_at" to stamp(), "pages" to pages)
            if (finishes) started = tx.finish(readId, on)
        }
        return { write { tx ->
            tx.set("reading_logs", id, "deleted_at" to stamp())
            if (finishes) tx.set("book_reads", readId, "finished_on" to null, "started_on" to started)
        } }
    }
    suspend fun removePages(id: String) = remove("reading_logs", id)

    /** "Finished it": closes the book today. Pages that were never written down stay unwritten. */
    suspend fun finish(readId: String): Undo {
        val on = today().toString(); var started = ""
        write { started = it.finish(readId, on) }
        return { write { it.set("book_reads", readId, "finished_on" to null, "started_on" to started) } }
    }
    /** Returns the day it was started, for the undo. */
    private fun PowerSyncTransaction.finish(readId: String, on: String): String {
        val started = getOptional("SELECT started_on FROM book_reads WHERE id = ?", listOf(readId)) { it.getString(0)!!.take(10) } ?: throw IllegalStateException("that book is gone already.")
        if (on < started) set("book_reads", readId, "started_on" to on) // filled in for a day before it was opened here
        set("book_reads", readId, "finished_on" to on)
        return started
    }

    // --- money ---------------------------------------------------------------------

    suspend fun addCategory(name: String): String = addNamed("money_categories", name, "give the category a name.")
    private suspend fun addNamed(table: String, name: String, ask: String): String {
        val n = name.trim(); require(n.isNotEmpty()) { ask }; require(n.length <= 60) { "that name is too long." }
        var id = UUID.randomUUID().toString()
        write { tx ->
            // The same name again brings the old one back, with everything that was written on it.
            val same = tx.getOptional("SELECT id FROM $table WHERE lower(name) = lower(?)", listOf(n)) { it.getString(0)!! }
            val order = tx.get("SELECT coalesce(max(sort_order), -1) + 1 FROM $table") { it.getLong(0)!! }
            if (same != null) { id = same; tx.set(table, id, "deleted_at" to null) } else tx.put(table, id, "name" to n, "sort_order" to order)
        }
        return id
    }
    suspend fun renameCategory(id: String, name: String): Undo { require(name.isNotBlank() && name.trim().length <= 60) { "give the category a name." }; return change("money_categories", id, "name" to name.trim()) }
    /** Its spends stay counted under its name. */
    suspend fun removeCategory(id: String) = remove("money_categories", id)

    /** [amount] = my own share, all of it when there is no [bill]. */
    suspend fun spend(amount: Long, categoryId: String, what: String?, date: LocalDate? = null, bill: Bill? = null): Undo {
        checkAmount(amount); bill?.check(amount)
        val on = loggable(date).toString(); val id = UUID.randomUUID().toString()
        write { tx ->
            tx.put("spends", id, "loopdo_date" to on, "logged_at" to stamp(), "category_id" to categoryId, "what" to what.clean(), "amount" to amount, "bill" to bill?.total, "paid_by" to bill?.paidBy)
            tx.shareOut(id, bill?.shares.orEmpty())
        }
        return { remove("spends", id) } // its shares only count together with it
    }
    suspend fun editSpend(id: String, amount: Long, categoryId: String, what: String?, date: LocalDate, bill: Bill? = null): Undo {
        checkAmount(amount); bill?.check(amount)
        val new = arrayOf<Pair<String, Any?>>("amount" to amount, "category_id" to categoryId, "what" to what.clean(), "loopdo_date" to loggable(date).toString(), "bill" to bill?.total, "paid_by" to bill?.paidBy)
        var old = emptyArray<Pair<String, Any?>>(); var had = emptyMap<String, Long>()
        write { tx ->
            old = tx.now_("spends", id, *new.map { it.first }.toTypedArray()).map { (k, v) -> k to if (k in NUMBERS) (v as String?)?.toLong() else v }.toTypedArray()
            had = tx.sharesOf(id); tx.set("spends", id, *new); tx.shareOut(id, bill?.shares.orEmpty())
        }
        return { write { it.set("spends", id, *old); it.shareOut(id, had) } }
    }
    private fun checkAmount(a: Long) = require(a in 1..1_000_000_000_000) { "how much was it?" }
    private fun Bill.check(mine: Long) {
        checkAmount(total); require(shares.values.all { it > 0 } && mine + shares.values.sum() == total) { "the shares don't add up to the bill." }
        require(paidBy != null || shares.isNotEmpty()) { "who was there?" }
    }
    private fun PowerSyncTransaction.sharesOf(spendId: String): Map<String, Long> =
        getAll("SELECT friend_id, amount FROM spend_shares WHERE spend_id = ? AND deleted_at IS NULL", listOf(spendId)) { it.getString(0)!! to it.getLong(1)!! }.toMap()
    /** Writes only what is different from what stands there. */
    private fun PowerSyncTransaction.shareOut(spendId: String, shares: Map<String, Long>) {
        val had = sharesOf(spendId); fun row(friend: String) = shareId(UUID.fromString(spendId), UUID.fromString(friend)).toString()
        (had.keys - shares.keys).forEach { set("spend_shares", row(it), "deleted_at" to stamp()) }
        shares.filter { (f, a) -> had[f] != a }.forEach { (f, a) -> put("spend_shares", row(f), "spend_id" to spendId, "friend_id" to f, "amount" to a, "deleted_at" to null) }
    }
    suspend fun removeSpend(id: String) = remove("spends", id)

    // --- friends ------------------------------------------------------------------

    suspend fun addFriend(name: String): String = addNamed("friends", name, "what is their name?")
    suspend fun renameFriend(id: String, name: String): Undo { require(name.isNotBlank() && name.trim().length <= 60) { "what is their name?" }; return change("friends", id, "name" to name.trim()) }
    /** The bills they were part of keep their name. */
    suspend fun removeFriend(id: String) = remove("friends", id)

    /** Money handed over, one amount per friend: more than 0 = I gave it, less than 0 = they gave it. Paying back and lending are the same thing, and neither is spending. */
    suspend fun handOver(amounts: Map<String, Long>, what: String?, date: LocalDate? = null): Undo {
        require(amounts.isNotEmpty()) { "who was it?" }; amounts.values.forEach { checkAmount(kotlin.math.abs(it)) }
        val on = loggable(date).toString(); val ids = amounts.keys.associateWith { UUID.randomUUID().toString() }
        write { tx -> amounts.forEach { (f, a) -> tx.put("friend_payments", ids.getValue(f), "friend_id" to f, "loopdo_date" to on, "logged_at" to stamp(), "amount" to a, "what" to what.clean()) } }
        return { write { tx -> ids.values.forEach { tx.set("friend_payments", it, "deleted_at" to stamp()) } } }
    }
    suspend fun removePayment(id: String) = remove("friend_payments", id)

    // --- goals -----------------------------------------------------------------------

    suspend fun createGoal(d: GoalDraft): String {
        checkTitle(d.title)
        val id = UUID.randomUUID()
        write { tx ->
            val order = tx.get("SELECT coalesce(max(sort_order), -1) + 1 FROM goals") { it.getLong(0)!! }
            tx.put("goals", id.toString(), "title" to d.title.trim(), "kind" to d.kind.key, "end_date" to d.end?.toString(), "after_goal_id" to d.after, "jlpt" to d.jlpt, "sort_order" to order)
            // Put after a step that already had one after it, it goes between the two.
            d.after?.let { a -> tx.getAll("SELECT id FROM goals WHERE after_goal_id = ? AND id <> ? AND deleted_at IS NULL", listOf(a, id.toString())) { it.getString(0)!! } }?.forEach { tx.set("goals", it, "after_goal_id" to id.toString()) }
            d.feeds.forEach { tx.link(id, it) }
        }
        return id.toString()
    }
    private fun checkTitle(t: String) { require(t.isNotBlank()) { "what do you want to reach?" }; require(t.trim().length <= 120) { "that name is too long." } }
    suspend fun editGoal(id: String, title: String, end: LocalDate?): Undo {
        checkTitle(title)
        val passed = db.getOptional("SELECT passed_on FROM goals WHERE id = ?", listOf(id)) { listOf(it.getString(0)) }?.first()?.let { LocalDate.parse(it.take(10)) }
        require(passed == null || end == null || end <= passed) { "you passed it already, so its date can't be later than that day." }
        return change("goals", id, "title" to title.trim(), "end_date" to end?.toString())
    }

    /** Moves end dates (a missed goal and the ones after it). */
    suspend fun moveDates(dates: Map<UUID, LocalDate>): Undo {
        val old = mutableMapOf<String, String?>()
        write { tx -> dates.forEach { (id, d) -> old[id.toString()] = tx.now_("goals", id.toString(), "end_date")[0].second as String?; tx.set("goals", id.toString(), "end_date" to d.toString()) } }
        return { write { tx -> old.forEach { (id, d) -> tx.set("goals", id, "end_date" to d?.take(10)) } } }
    }

    /** Deletes a goal; the one after it follows the one before it, so the chain stays whole. What fed it keeps running. */
    suspend fun removeGoal(id: String): Undo {
        var after: String? = null; var next = emptyList<String>()
        write { tx ->
            after = tx.now_("goals", id, "after_goal_id")[0].second as String?
            next = tx.getAll("SELECT id FROM goals WHERE after_goal_id = ? AND deleted_at IS NULL", listOf(id)) { it.getString(0)!! }
            next.forEach { tx.set("goals", it, "after_goal_id" to after) }
            tx.set("goals", id, "deleted_at" to stamp())
        }
        return { write { tx -> tx.set("goals", id, "deleted_at" to null); next.forEach { tx.set("goals", it, "after_goal_id" to id) } } }
    }

    private fun PowerSyncTransaction.link(goal: UUID, f: Feed): String {
        val (kind, item) = when (f) { is Feed.OfHabit -> "habit" to f.id; is Feed.OfTask -> "task" to f.id; is Feed.OfTracker -> "tracker" to f.tracker.key }
        val id = goalLinkId(goal, kind, item).toString()
        put("goal_links", id, "goal_id" to goal.toString(), "kind" to kind, "item_id" to item.takeIf { kind != "tracker" }, "tracker" to item.takeIf { kind == "tracker" }, "deleted_at" to null)
        return id
    }

    /** A task feeds one goal at a time; a habit or tracker may feed several. */
    suspend fun attach(goalId: String, feeds: List<Feed>): Undo {
        var added = emptyList<String>(); val taken = mutableListOf<String>()
        write { tx ->
            feeds.filterIsInstance<Feed.OfTask>().forEach { t ->
                val others = tx.getAll("SELECT id FROM goal_links WHERE kind = 'task' AND item_id = ? AND goal_id <> ? AND deleted_at IS NULL", listOf(t.id, goalId)) { it.getString(0)!! }
                others.forEach { tx.set("goal_links", it, "deleted_at" to stamp()) }; taken += others
            }
            added = feeds.map { tx.link(UUID.fromString(goalId), it) }
        }
        return { write { tx -> added.forEach { tx.set("goal_links", it, "deleted_at" to stamp()) }; taken.forEach { tx.set("goal_links", it, "deleted_at" to null) } } }
    }
    suspend fun detach(linkId: String) = remove("goal_links", linkId)

    private fun PowerSyncTransaction.feed(linkId: String): Feed = getOptional("SELECT kind, item_id, tracker FROM goal_links WHERE id = ?", listOf(linkId)) {
        when (it.getString(0)) { "habit" -> Feed.OfHabit(it.getString(1)!!); "task" -> Feed.OfTask(it.getString(1)!!); else -> Feed.OfTracker(Tracker.of(it.getString(2))!!) }
    } ?: throw IllegalStateException("that is gone already.")

    /** Lets what [linkId] stands for feed [toGoal] instead. */
    suspend fun moveLink(linkId: String, toGoal: String): Undo {
        var made: String? = null
        write { tx -> val f = tx.feed(linkId); tx.set("goal_links", linkId, "deleted_at" to stamp()); made = tx.link(UUID.fromString(toGoal), f) }
        return { write { tx -> made?.takeIf { it != linkId }?.let { tx.set("goal_links", it, "deleted_at" to stamp()) }; tx.set("goal_links", linkId, "deleted_at" to null) } }
    }

    /**
     * "Passed it", from the goal's date on (owner). Habits and trackers go on to feed the next goal; unfinished tasks
     * become ordinary ones in their lists. A place (Iceland) is fed only by the steps before it, so nothing moves there.
     */
    suspend fun pass(goalId: String): Undo {
        val today = today(); val made = mutableListOf<String>(); var closed = emptyList<String>()
        write { tx ->
            val end = tx.now_("goals", goalId, "end_date")[0].second as String?
            check(canPass(end?.let { LocalDate.parse(it.take(10)) }, today)) { "you can pass it once its date comes." }
            val next = tx.getOptional("SELECT id FROM goals WHERE after_goal_id = ? AND kind = 'goal' AND deleted_at IS NULL ORDER BY sort_order LIMIT 1", listOf(goalId)) { it.getString(0)!! }
            val links = tx.getAll("SELECT id, kind FROM goal_links WHERE goal_id = ? AND deleted_at IS NULL", listOf(goalId)) { it.getString(0)!! to it.getString(1)!! }
            if (next != null) links.filter { it.second != "task" }.forEach { (id, _) ->
                val f = tx.feed(id)
                val already = tx.getOptional("SELECT 1 FROM goal_links WHERE id = ? AND deleted_at IS NULL", listOf(goalLinkId(UUID.fromString(next), kindOf(f), itemOf(f)).toString())) { true } == true
                val new = tx.link(UUID.fromString(next), f); if (!already) made += new
            }
            closed = links.map { it.first }
            closed.forEach { tx.set("goal_links", it, "deleted_at" to stamp()) }
            tx.set("goals", goalId, "passed_on" to today.toString())
        }
        return { write { tx ->
            tx.set("goals", goalId, "passed_on" to null)
            made.forEach { tx.set("goal_links", it, "deleted_at" to stamp()) }; closed.forEach { tx.set("goal_links", it, "deleted_at" to null) }
        } }
    }
    private fun kindOf(f: Feed) = when (f) { is Feed.OfHabit -> "habit"; is Feed.OfTask -> "task"; is Feed.OfTracker -> "tracker" }
    private fun itemOf(f: Feed) = when (f) { is Feed.OfHabit -> f.id; is Feed.OfTask -> f.id; is Feed.OfTracker -> f.tracker.key }

    /** Where the nodes were dragged to, on this kind of device. */
    suspend fun place(goalId: String, places: Map<String, Pair<Float, Float>>, laptop: Boolean) = write {
        val json = JsonObject(places.mapValues { (_, p) -> JsonArray(listOf(JsonPrimitive(p.first), JsonPrimitive(p.second))) }).toString()
        it.set("goals", goalId, (if (laptop) "layout_laptop" else "layout_phone") to json)
    }

    /** One of the four year goals: made the first time, changed after that. */
    suspend fun yearGoal(kind: GoalKind, year: Int, title: String, target: Long?, direction: String? = null): String {
        require(kind.ofYear)
        val id = yearGoalId(user(), kind, year).toString()
        write { it.put("goals", id, "title" to title, "kind" to kind.key, "year" to year, "target" to target, "direction" to direction, "deleted_at" to null) }
        return id
    }

    suspend fun weigh(goalId: String, year: Int, grams: Int, end: Boolean) {
        val today = today()
        require(grams in 20_000..400_000) { "that weight doesn't look right." }
        check(!end || today >= weighingOpens(year)) { "sealed until 1 January ${year + 1}." }
        val slot = if (end) "end" else "start"
        write { it.put("weigh_ins", weighInId(UUID.fromString(goalId), slot).toString(), "goal_id" to goalId, "slot" to slot, "weighed_on" to today.toString(), "grams" to grams) }
    }

    private fun String?.clean() = this?.trim()?.take(200)?.ifEmpty { null }

    private companion object { val NUMBERS = setOf("part", "kcal", "pages", "amount", "bill") }
}
