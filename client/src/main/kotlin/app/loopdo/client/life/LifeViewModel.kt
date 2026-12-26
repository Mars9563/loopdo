package app.loopdo.client.life

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.loopdo.client.log.logW
import app.loopdo.client.today.Snack
import app.loopdo.client.today.TodayRows
import app.loopdo.shared.day.dayEndAt
import app.loopdo.client.today.ticker
import app.loopdo.client.today.toModel
import app.loopdo.shared.day.dateResolver
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.life.asleep
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** Everything the life pages show at one moment. */
class LifeUi(val life: Life, val goals: Goals)

/** What the life pages can ask for. Every one of them says what it did, with an undo where there is something to undo. */
interface LifeHands {
    fun pour(ml: Int, on: LocalDate)
    fun unpour(d: DrinkLine)
    fun sleep(bed: Int, wake: Int, on: LocalDate)
    fun forgetNight(n: Night)
    fun eat(part: Int, kcal: Int, what: String, on: LocalDate, onSaved: () -> Unit)
    fun editMeal(m: Meal, part: Int, kcal: Int, what: String, onSaved: () -> Unit)
    fun removeMeal(m: Meal)
    fun addBook(title: String, author: String, pages: Int, cloth: String, startNow: Boolean, onSaved: () -> Unit)
    fun editBook(b: Book, title: String, author: String, pages: Int, cloth: String, onSaved: () -> Unit)
    fun removeBook(b: Book)
    fun startBook(b: Book)
    fun bringToFront(b: DeskBook)
    fun read(b: DeskBook, pages: Int, on: LocalDate, onSaved: () -> Unit)
    fun finish(b: DeskBook, onSaved: () -> Unit)
    fun removePages(p: Pages)
    /** [category] = an id, or null with the [newCategory]'s name. */
    fun spend(amount: Long, category: String?, newCategory: String, what: String, on: LocalDate, onSaved: () -> Unit) = spend(amount, category, newCategory, what, on, null, onSaved)
    /** [amount] = my own share of the [bill]; none of it = I paid only for them, so I lent it. */
    fun spend(amount: Long, category: String?, newCategory: String, what: String, on: LocalDate, bill: Bill?, onSaved: () -> Unit)
    fun editSpend(s: Spend, amount: Long, category: String, what: String, on: LocalDate, bill: Bill?, onSaved: () -> Unit)
    fun removeSpend(s: Spend)
    fun addFriend(name: String, onSaved: (String) -> Unit)
    fun renameFriend(id: String, name: String)
    fun removeFriend(f: Friend)
    /** More than 0 = I gave it to them. */
    fun handOver(f: Friend, amount: Long, what: String, on: LocalDate, onSaved: () -> Unit)
    fun removePayment(b: Between)
    fun renameCategory(id: String, name: String)
    fun removeCategory(c: Category)
    fun target(t: Tracker, value: Long)
    fun prefs(change: (TrackerPrefs) -> TrackerPrefs)
    fun createGoal(d: GoalDraft, onSaved: (String) -> Unit)
    fun editGoal(g: Goal, title: String, end: LocalDate?)
    fun removeGoal(g: Goal, onDone: () -> Unit)
    fun attach(goalId: String, feeds: List<Feed>)
    /** Writes a new task down and lets it feed the goal. */
    fun attachNewTask(goalId: String, title: String)
    fun detach(l: Linked)
    fun move(l: Linked, to: GoalStep)
    fun pass(chain: Chain, s: GoalStep)
    /** Missed: the new dates of it and of everything after it. */
    fun moveDates(dates: Map<UUID, LocalDate>, words: String)
    fun place(goalId: String, places: Map<String, Pair<Float, Float>>, laptop: Boolean)
    fun yearGoal(kind: GoalKind, year: Int, target: Long?, direction: String?, onSaved: () -> Unit = {})
    fun weigh(g: Goal, grams: Int, end: Boolean)
}

@OptIn(ExperimentalCoroutinesApi::class)
class LifeViewModel(
    rows: Flow<TodayRows>, life: Flow<LifeRows>, private val actions: LifeActions,
    private val addTask: suspend (String) -> String,
    private val now: () -> Instant,
) : ViewModel(), LifeHands {
    @Volatile private var dateNow: (() -> LocalDate)? = null
    val state: StateFlow<LifeUi?> = combine(rows, life) { r, l -> r to l }.flatMapLatest { (r, l) ->
        if (r.versions.isEmpty()) return@flatMapLatest flowOf(null)
        dateNow = { dateResolver(r.versions)(now()) }
        // Only the part of the day matters here, so the pages are worked out again once an hour, not every minute.
        ticker(now) { dayEndAt(r.versions, now()) }.map { t ->
            val zone = r.versions.filter { it.effectiveAt <= t }.maxByOrNull { it.effectiveAt }?.settings?.zone ?: r.versions.first().settings.zone
            Triple(dateResolver(r.versions)(t), zone, t.atZone(zone).toLocalTime().withMinute(0).withSecond(0).withNano(0)) to t
        }.distinctUntilChanged { a, b -> a.first == b.first }.map { (k, t) ->
            val model = r.toModel(t)?.first ?: return@map null
            Life(l, k.first, k.second, k.third).let { LifeUi(it, Goals(it, r, model)) }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _snack = MutableStateFlow<Snack?>(null)
    val snack: StateFlow<Snack?> = _snack.asStateFlow()
    fun dismissSnack(id: Long) { _snack.compareAndSet(_snack.value?.takeIf { it.id == id }, null) }
    fun undo(s: Snack) { _snack.value = null; s.undo?.let { u -> run { u() } } }
    private fun say(text: String, undo: Undo? = null) { _snack.value = Snack(text, undo) }

    private fun run(block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e }
            catch (e: IllegalArgumentException) { _snack.value = Snack(e.message ?: GENERIC, null, bad = true) }
            catch (e: IllegalStateException) { _snack.value = Snack(e.message ?: GENERIC, null, bad = true) }
            catch (e: Exception) { logW("loopdo_life", "action failed", e); _snack.value = Snack(GENERIC, null, bad = true) }
        }
    }
    private val l: Life? get() = state.value?.life
    /** The day a key writes on. "Today" is the day it is now: after a night asleep the screen still shows the old one for a moment. */
    private fun day(shown: LocalDate) = if (shown == l?.today) dateNow?.invoke() ?: shown else shown
    private fun on(d: LocalDate) = l?.takeIf { it.today != d }?.let { ", ${it.dayName(d).replaceFirstChar(Char::lowercase)}" }.orEmpty()

    override fun pour(ml: Int, on: LocalDate) = run {
        val x = l ?: return@run; val on = day(on); val was = x.drunk[on] ?: 0; val t = x.target(Tracker.WATER, on)
        val undo = actions.drink(ml, on)
        say(poured(was, ml, t, x.prefs.ounces) + on(on), undo)
    }
    override fun unpour(d: DrinkLine) = run { val u = actions.removeDrink(d.id); say("${d.amount} taken out", u) }
    override fun sleep(bed: Int, wake: Int, on: LocalDate) = run {
        val on = day(on); val n = asleep(bed, wake); val t = l?.target(Tracker.SLEEP, on)?.toInt() ?: return@run; val u = actions.sleep(bed, wake, on)
        say(if (n >= t) "${hours(n)}. You kept your word" else "${hours(n)}. ${if (t - n < 60) "${t - n} min" else hours(t - n)} short of your word", u)
    }
    override fun forgetNight(n: Night) = run { val u = actions.removeNight(n.id); say("Night taken out", u) }
    override fun eat(part: Int, kcal: Int, what: String, on: LocalDate, onSaved: () -> Unit) = run { val on = day(on); val u = actions.eat(part, kcal, what, on); onSaved(); say("${PART_NAMES[part]}, ${num(kcal.toLong())} kcal${on(on)}", u) }
    override fun editMeal(m: Meal, part: Int, kcal: Int, what: String, onSaved: () -> Unit) = run { val u = actions.editMeal(m.id, part, kcal, what); onSaved(); say("Saved", u) }
    override fun removeMeal(m: Meal) = run { val u = actions.removeMeal(m.id); say("${num(m.kcal.toLong())} kcal taken out", u) }

    override fun addBook(title: String, author: String, pages: Int, cloth: String, startNow: Boolean, onSaved: () -> Unit) = run {
        val id = actions.addBook(title, author, pages, cloth, startNow); onSaved(); say(if (startNow) "On the desk" else "On the pile") { actions.removeBook(id) }
    }
    override fun editBook(b: Book, title: String, author: String, pages: Int, cloth: String, onSaved: () -> Unit) = run { val u = actions.editBook(b.id, title, author, pages, cloth); onSaved(); say("Saved", u) }
    override fun removeBook(b: Book) = run { val u = actions.removeBook(b.id); say("Book removed", u) }
    override fun startBook(b: Book) = run { val again = (l?.readTimes(b.id) ?: 0) > 0; val u = actions.startBook(b.id); say(if (again) "Back on the desk, from page 1" else "On the desk", u) }
    override fun bringToFront(b: DeskBook) = run { actions.bringToFront(b.read.id) }
    override fun read(b: DeskBook, pages: Int, on: LocalDate, onSaved: () -> Unit) = run {
        val on = day(on); val ends = b.at + pages >= b.book.pages; val nth = nth(on)
        val u = actions.read(b.read.id, pages, ends, on); onSaved()
        say(if (ends) nth else "$pages ${if (pages == 1) "page" else "pages"}${on(on)}. ${b.book.pages - b.at - pages} left in this one", u)
    }
    override fun finish(b: DeskBook, onSaved: () -> Unit) = run { val nth = l?.today?.let(::nth) ?: "Finished"; val u = actions.finish(b.read.id); onSaved(); say(nth, u) }
    private fun nth(on: LocalDate) = "Book ${(l?.shelfOf(on.year)?.size ?: 0) + 1} of ${if (on.year == l?.today?.year) "the year" else on.year}. Well read"
    override fun removePages(p: Pages) = run { val u = actions.removePages(p.id); say("${p.pages} pages taken out", u) }

    override fun spend(amount: Long, category: String?, newCategory: String, what: String, on: LocalDate, bill: Bill?, onSaved: () -> Unit) = run {
        val x = l ?: return@run; val on = day(on)
        if (amount == 0L && bill != null) {
            require(bill.paidBy == null) { "nothing of that bill is yours." }
            val u = actions.handOver(bill.shares, what.ifBlank { null }, on); onSaved(); return@run say(x.owing(bill, 0) + on(on), u)
        }
        require(category != null || newCategory.isNotBlank()) { "which category is it?" }
        // Checked here first: a refused amount must not leave a new category behind.
        require(amount > 0) { "how much was it?" }
        val c = category ?: actions.addCategory(newCategory)
        val name = if (category != null) x.nameOf(category) else newCategory.trim()
        val u = actions.spend(amount, c, what.ifBlank { null }, on, bill); onSaved()
        say("${x.cash(amount)} on ${if (name.drop(1).any(Char::isUpperCase)) name else name.lowercase()}${on(on)}" + bill?.let { ". " + x.owing(it, amount) }.orEmpty(), u)
    }
    override fun editSpend(s: Spend, amount: Long, category: String, what: String, on: LocalDate, bill: Bill?, onSaved: () -> Unit) = run {
        require(amount > 0 || bill == null) { "nothing of it is yours. delete it, and hand over the money instead." }
        val u = actions.editSpend(s.id, amount, category, what, on, bill); onSaved(); say("Saved", u)
    }
    override fun addFriend(name: String, onSaved: (String) -> Unit) = run { onSaved(actions.addFriend(name)) }
    override fun renameFriend(id: String, name: String) = run { val u = actions.renameFriend(id, name); say("Renamed", u) }
    override fun removeFriend(f: Friend) = run {
        check((l ?: return@run).balance(f.id) == 0L) { "settle up with ${f.name} first." }
        val u = actions.removeFriend(f.id); say("${f.name} is off the list. The old bills stay", u)
    }
    override fun handOver(f: Friend, amount: Long, what: String, on: LocalDate, onSaved: () -> Unit) = run {
        val x = l ?: return@run; val on = day(on); val u = actions.handOver(mapOf(f.id to amount), what.ifBlank { null }, on); onSaved()
        val b = x.balance(f.id) + amount
        say(if (b == 0L) "You and ${f.name} are even" else if (b > 0) "${f.name} owes you ${x.cash(b)}" else "You owe ${f.name} ${x.cash(-b)}", u)
    }
    override fun removePayment(b: Between) = run { val u = actions.removePayment(b.id); say("Taken out", u) }
    override fun removeSpend(s: Spend) = run { val u = actions.removeSpend(s.id); say("Spend deleted", u) }
    override fun renameCategory(id: String, name: String) = run { val u = actions.renameCategory(id, name); say("Renamed", u) }
    override fun removeCategory(c: Category) = run { val u = actions.removeCategory(c.id); say("${c.name} is gone from the list. What you spent on it stays", u) }
    override fun target(t: Tracker, value: Long) = run { actions.setTarget(t, value) }
    override fun prefs(change: (TrackerPrefs) -> TrackerPrefs) = run { actions.setPrefs(change) }

    override fun createGoal(d: GoalDraft, onSaved: (String) -> Unit) = run {
        val before = d.after?.let { id -> l?.rows?.goals?.firstOrNull { it.id == id } }
        val id = actions.createGoal(d); onSaved(id)
        say(if (before != null) "${d.title.trim()} joined the chain" else "There it is. Now feed it") { actions.removeGoal(id) }
    }
    override fun editGoal(g: Goal, title: String, end: LocalDate?) = run { val u = actions.editGoal(g.id, title, end); say("Saved", u) }
    override fun removeGoal(g: Goal, onDone: () -> Unit) = run { val u = actions.removeGoal(g.id); onDone(); say("${g.title} is gone. What fed it keeps running", u) }
    override fun attach(goalId: String, feeds: List<Feed>) = run { if (feeds.isNotEmpty()) actions.attach(goalId, feeds) }
    override fun attachNewTask(goalId: String, title: String) = run { require(title.isNotBlank()) { "what is the task?" }; actions.attach(goalId, listOf(Feed.OfTask(addTask(title.trim())))) }
    override fun detach(l: Linked) = run { val u = actions.detach(l.linkId); say("Detached. It keeps running on its own", u) }
    override fun move(l: Linked, to: GoalStep) = run { val u = actions.moveLink(l.linkId, to.goal.id); say("${l.source.name} feeds ${to.goal.title} now", u) }
    override fun pass(chain: Chain, s: GoalStep) = run {
        val next = chain.steps.getOrNull(chain.steps.indexOf(s) + 1); val along = next != null && !next.place && s.fed.any { it.source.feed is Feed.OfHabit }
        val u = actions.pass(s.goal.id)
        say(if (next == null) "${s.goal.title}, done" else "${s.goal.title}, done. ${next.goal.title} is up" + if (along) ", and your habits came along" else "", u)
    }
    override fun moveDates(dates: Map<UUID, LocalDate>, words: String) = run { val u = actions.moveDates(dates); say(words, u) }
    override fun place(goalId: String, places: Map<String, Pair<Float, Float>>, laptop: Boolean) = run { actions.place(goalId, places, laptop) }
    override fun yearGoal(kind: GoalKind, year: Int, target: Long?, direction: String?, onSaved: () -> Unit) = run { actions.yearGoal(kind, year, "${Goals.KIND_LOOK.getValue(kind).first} $year", target, direction); onSaved() }
    override fun weigh(g: Goal, grams: Int, end: Boolean) = run { actions.weigh(g.id, g.year ?: return@run, grams, end); say(if (end) "Written down. That was your year" else "Written down. See you next January") }

    private companion object { const val GENERIC = "couldn't save that. try again." }
}
