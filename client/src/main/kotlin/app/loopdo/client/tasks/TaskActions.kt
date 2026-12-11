package app.loopdo.client.tasks

import app.loopdo.client.sync.oneTransaction
import app.loopdo.client.time.TrustedClock
import app.loopdo.client.today.short
import app.loopdo.shared.task.RepeatRule
import app.loopdo.shared.task.toJson
import com.powersync.PowerSyncDatabase
import com.powersync.db.internal.PowerSyncTransaction
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** What the task editor saves. [repeat] null = a one-off task; [due] null = the inbox. */
data class TaskDraft(
    val title: String,
    val notes: String?,
    val due: LocalDate?,
    val time: LocalTime?,
    val listId: UUID?,
    val repeat: RepeatRule?,
    /** M12: a repeating task's switch: a day that ends untouched is skipped (stamped), never late. Only means something with [repeat]. */
    val skipIfMissed: Boolean = false,
)

/** What the task screens ask of the database (a fake in JVM tests). */
interface TaskCommands {
    suspend fun saveTask(id: UUID?, draft: TaskDraft): UUID
    suspend fun moveTask(id: UUID, due: LocalDate?)
    suspend fun moveToList(id: UUID, listId: UUID?)
    suspend fun deleteTask(id: UUID)
    suspend fun stopRepeating(templateId: UUID)
    /** [openedId] = the copy it was opened from (null = the series itself, from REPEATING). */
    suspend fun editSeries(templateId: UUID, draft: TaskDraft, openedId: UUID? = null): UUID
    suspend fun addSubtask(taskId: UUID, title: String): UUID
    suspend fun toggleSubtask(id: UUID)
    suspend fun deleteSubtask(id: UUID)
    suspend fun saveList(id: UUID?, name: String): UUID
    suspend fun deleteList(id: UUID)
    suspend fun ensureInstances(today: LocalDate)
}

/**
 * Tasks, checklists, lists and repeating tasks (M5). Each action is ONE local transaction.
 * A repeating task is a template row (repeat_rule set, due_date = its first day) plus one
 * ordinary task per occurrence, created up to today with a deterministic id, so two devices
 * never make the same occurrence twice and a deleted one never comes back.
 */
class TaskActions(
    private val db: PowerSyncDatabase,
    private val userId: () -> UUID?,
    private val dateAt: suspend (Instant) -> LocalDate,
    private val clock: TrustedClock,
    /** Proof of when a move was made (M6.5, M5 item 4): an on-time move made offline isn't marked late. */
    private val evidence: app.loopdo.client.time.EvidenceFactory? = null,
) : TaskCommands {
    /** The re-dated task's evidence column: proof of the day the move was made (the server checks it, never stores it). */
    private fun moveProof(today: LocalDate): String? = evidence?.forTick(today)?.toString()

    private suspend fun today(): LocalDate = dateAt(clock.now().instant)
    private fun user(): String? = userId()?.toString()

    /**
     * New ([id] null): a task, or with [TaskDraft.repeat] a series starting on its date (today if
     * none) with its occurrences up to today. Edit: this one task changes. Giving a plain task (ticked or not) a
     * repeat makes it the first copy of one new series (owner, 2026-11-25: editing never makes a twin); a copy's
     * repeat belongs to its series, so changing it here is refused.
     * Returns the task's id (the template's for a new series).
     */
    override suspend fun saveTask(id: UUID?, draft: TaskDraft): UUID {
        val d = checkTask(draft)
        val today = today()
        return db.oneTransaction { tx ->
            if (id == null) {
                if (d.repeat == null) tx.insertTask(d, null).also { return@oneTransaction it }
                val t = tx.insertTask(d.copy(due = d.due ?: today), d.repeat)
                tx.template(t)?.let { tx.createInstances(it, today, user()) }
                tx.stampSkips(today)
                return@oneTransaction t
            }
            val row = tx.existing(id) ?: throw IllegalStateException("that task is gone.")
            check(!row.isTemplate) { "edit the whole series with \"this and future\"." }
            // A done task keeps its date: re-dating a late one would make it on time (the server refuses it too).
            check(!row.done || (d.due == row.due && d.time == row.time)) { DONE_DATE }
            val series = row.template?.let { tx.template(it) }?.takeIf { it.generatedThrough != STOPPED }
            if (series != null) require(d.repeat != null && sameRepeat(series.rule, d.repeat)) { "the repeat belongs to the whole series. choose \"this and future\" to change it." }
            if (series != null) require(d.skipIfMissed == series.skipIfMissed) { "skip if missed belongs to the whole series. choose \"this and future\" to change it." }
            tx.updateOne(id, row, d, today)
            if (d.repeat != null && series == null) tx.startSeriesFrom(id, row, d, d.repeat, today)
            id
        }
    }

    /** The opened task's own columns. A re-date carries its proof in the same change (review of M6.5: a second PATCH came too late to count). */
    private fun PowerSyncTransaction.updateOne(id: UUID, row: Existing, d: TaskDraft, today: LocalDate) {
        val proof = if (!row.done && d.due != row.due) moveProof(today) else null
        execute(
            "UPDATE tasks SET title = ?, notes = ?, due_date = ?, due_time = ?, list_id = ?, evidence = coalesce(?, evidence) WHERE id = ?",
            listOf(d.title, d.notes, d.due?.toString(), d.time?.takeIf { d.due != null }?.toString(), d.listId?.toString(), proof, id.toString()),
        )
    }

    /**
     * [id] becomes the first copy of a new series with its steps. The series counts as made up to that copy (and up to
     * yesterday, so a late task makes no more late ones): the day is never made a second time, here or on another device.
     */
    private fun PowerSyncTransaction.startSeriesFrom(id: UUID, row: Existing, d: TaskDraft, repeat: RepeatRule, today: LocalDate) {
        val first = requireNotNull(d.due ?: row.doneOn) { "pick a date for the first one." }
        val t = insertTask(d.copy(due = first), repeat, generatedThrough = maxOf(first, today.minusDays(1)))
        getAll("SELECT title, sort_order FROM subtasks WHERE task_id = ?", listOf(id.toString())) { it.getString(0)!! to (it.getLong(1) ?: 0L) }
            .forEach { (title, sort) -> insertSubtask(t, title, sort) }
        execute("UPDATE tasks SET template_id = ?, occurrence_date = ? WHERE id = ?", listOf(t.toString(), first.toString(), id.toString()))
        template(t)?.let { createInstances(it, today, user()) }
    }

    /** Another day, at the same time; no date (the inbox) drops the time. A late task keeps its late history: the server records it. */
    override suspend fun moveTask(id: UUID, due: LocalDate?) {
        val today = today()
        require(due == null || due >= today) { "pick today or a later day." }
        db.oneTransaction { tx ->
            tx.openTask(id)
            tx.execute(
                "UPDATE tasks SET due_date = ?, due_time = CASE WHEN ? IS NULL THEN NULL ELSE due_time END, evidence = coalesce(?, evidence) WHERE id = ?",
                listOf(due?.toString(), due?.toString(), moveProof(today), id.toString()),
            )
        }
    }

    /** Another list (null = the inbox). */
    override suspend fun moveToList(id: UUID, listId: UUID?) {
        db.oneTransaction { tx ->
            tx.execute("UPDATE tasks SET list_id = ? WHERE id = ?", listOf(listId?.toString(), id.toString()))
        }
    }

    /** The task and its checklist. A deleted occurrence of a series is never created again. */
    override suspend fun deleteTask(id: UUID) {
        db.oneTransaction { tx ->
            // A done task is part of a past day (active days, a late record); the server refuses it too.
            val done = tx.getOptional("SELECT completed_at IS NOT NULL FROM tasks WHERE id = ?", listOf(id.toString())) { it.getLong(0) == 1L } ?: false
            check(!done) { "a done task stays in your history, so it can't be deleted." }
            tx.execute("DELETE FROM subtasks WHERE task_id = ?", listOf(id.toString()))
            tx.execute("DELETE FROM tasks WHERE id = ?", listOf(id.toString()))
        }
    }

    /** [stop repeating]: no new occurrences; the ones that exist stay. */
    override suspend fun stopRepeating(templateId: UUID) {
        db.oneTransaction { tx ->
            tx.execute("UPDATE tasks SET generated_through = ? WHERE id = ? AND repeat_rule IS NOT NULL", listOf(STOPPED.toString(), templateId.toString()))
        }
    }

    /**
     * "This and future", in place (owner, 2026-11-25): the series keeps its id and its rows. The copy it was opened
     * from ([openedId]) and the open copies after it (from today, when opened as the series itself) take the edit; past
     * and ticked copies stay, except that an opened ticked copy takes the title, note and list (its tick, date and time
     * are frozen). New days apply from today; copies of days that leave the repeat go, never the one opened. A draft
     * without a repeat ends the series.
     */
    override suspend fun editSeries(templateId: UUID, draft: TaskDraft, openedId: UUID?): UUID {
        val d = checkTask(draft)
        val today = today()
        return db.oneTransaction { tx ->
            val old = tx.template(templateId) ?: throw IllegalStateException("that repeating task is gone.")
            check(old.generatedThrough != STOPPED) { "it doesn't repeat any more. close it, open it again and set the repeat." }
            val opened = openedId?.let { tx.existing(it) ?: throw IllegalStateException("that task is gone.") }
            check(opened == null || !opened.done || d.due == opened.due) { DONE_DATE }
            val from = minOf(today, opened?.occurrence ?: today)
            if (opened != null) {
                if (opened.done) tx.execute("UPDATE tasks SET title = ?, notes = ?, list_id = ? WHERE id = ?", listOf(d.title, d.notes, d.listId?.toString(), openedId.toString()))
                else tx.updateOne(openedId, opened, d, today)
            }
            if (d.repeat == null) {
                // Ending the series keeps today's open copy, with the edit (owner, 2026-11-18), and the one opened; only later ones go.
                tx.openCopies(templateId, today.plusDays(1), openedId).forEach { (id, _) -> tx.removeCopy(id) }
                tx.updateCopies(templateId, d, from, openedId)
                tx.execute("UPDATE tasks SET generated_through = ? WHERE id = ?", listOf(STOPPED.toString(), templateId.toString()))
                return@oneTransaction templateId
            }
            val rule = if (sameRepeat(old.rule, d.repeat)) old.rule else d.repeat
            val start = if (opened == null) d.due ?: old.start else old.start
            val through = old.generatedThrough
            require(start >= old.start || through == null || through <= today) { "the first one is set for ${through!!.short()}. move that one, or pick that day or later." }
            val newDays = rule != old.rule || start != old.start
            tx.execute(
                "UPDATE tasks SET title = ?, notes = ?, due_date = ?, due_time = ?, list_id = ?, repeat_rule = ?, skip_if_missed = ?, generated_through = ? WHERE id = ?",
                listOf(
                    d.title, d.notes, start.toString(), d.time?.toString(), d.listId?.toString(), rule.toJson(), if (d.skipIfMissed) 1 else null,
                    // New days never fill in the past.
                    (if (newDays) maxOf(through ?: LocalDate.MIN, today.minusDays(1)) else through)?.toString(), templateId.toString(),
                ),
            )
            if (newDays) tx.openCopies(templateId, today, openedId).forEach { (id, day) ->
                if (old.start <= day && day in old.rule && !(start <= day && day in rule)) tx.removeCopy(id)
            }
            tx.updateCopies(templateId, d, from, openedId)
            tx.template(templateId)?.let { tx.createInstances(it, today, user()) }
            tx.stampSkips(today)
            templateId
        }
    }

    private fun PowerSyncTransaction.openCopies(templateId: UUID, from: LocalDate, except: UUID?): List<Pair<String, LocalDate>> = getAll(
        "SELECT id, occurrence_date FROM tasks WHERE template_id = ? AND completed_at IS NULL AND occurrence_date >= ? AND id <> ?",
        listOf(templateId.toString(), from.toString(), except?.toString().orEmpty()),
    ) { it.getString(0)!! to LocalDate.parse(it.getString(1)!!.take(10)) }

    private fun PowerSyncTransaction.updateCopies(templateId: UUID, d: TaskDraft, from: LocalDate, except: UUID?) = execute(
        "UPDATE tasks SET title = ?, notes = ?, due_time = CASE WHEN due_date IS NULL THEN NULL ELSE ? END, list_id = ? WHERE template_id = ? AND completed_at IS NULL AND occurrence_date >= ? AND id <> ?",
        listOf(d.title, d.notes, d.time?.toString(), d.listId?.toString(), templateId.toString(), from.toString(), except?.toString().orEmpty()),
    )

    private fun PowerSyncTransaction.removeCopy(id: String) {
        execute("DELETE FROM subtasks WHERE task_id = ?", listOf(id))
        execute("DELETE FROM tasks WHERE id = ?", listOf(id))
    }

    override suspend fun addSubtask(taskId: UUID, title: String): UUID {
        val text = title.trim()
        require(text.isNotEmpty()) { "type something first." }
        require(text.length <= MAX_TITLE) { "that's too long. keep it under $MAX_TITLE characters." }
        return db.oneTransaction { tx ->
            val order = tx.get("SELECT coalesce(max(sort_order), -1) + 1 FROM subtasks WHERE task_id = ?", listOf(taskId.toString())) { it.getLong(0)!! }
            tx.insertSubtask(taskId, text, order)
        }
    }

    override suspend fun toggleSubtask(id: UUID) {
        db.oneTransaction { tx -> tx.execute("UPDATE subtasks SET done = 1 - coalesce(done, 0) WHERE id = ?", listOf(id.toString())) }
    }

    override suspend fun deleteSubtask(id: UUID) {
        db.oneTransaction { tx -> tx.execute("DELETE FROM subtasks WHERE id = ?", listOf(id.toString())) }
    }

    /** A new list at the end ([id] null) or a rename. */
    override suspend fun saveList(id: UUID?, name: String): UUID {
        val n = name.trim()
        require(n.isNotEmpty()) { "type a name first." }
        require(n.length <= MAX_LIST) { "keep the name under $MAX_LIST characters." }
        return db.oneTransaction { tx ->
            if (id != null) {
                tx.execute("UPDATE lists SET name = ? WHERE id = ?", listOf(n, id.toString()))
                id
            } else {
                val new = UUID.randomUUID()
                val order = tx.get("SELECT coalesce(max(sort_order), -1) + 1 FROM lists") { it.getLong(0)!! }
                tx.execute("INSERT INTO lists (id, user_id, name, sort_order) VALUES (?, ?, ?, ?)", listOf(new.toString(), user(), n, order))
                new
            }
        }
    }

    /** Deletes the list; its tasks (open, done and repeating) move to the inbox first. Nothing else is deleted. */
    override suspend fun deleteList(id: UUID) {
        db.oneTransaction { tx ->
            tx.execute("UPDATE tasks SET list_id = NULL WHERE list_id = ?", listOf(id.toString()))
            tx.execute("DELETE FROM lists WHERE id = ?", listOf(id.toString()))
        }
    }

    /** Creates every series' missing occurrences up to [today] (app start, day rollover, widget redraw). */
    override suspend fun ensureInstances(today: LocalDate) {
        db.oneTransaction { tx ->
            tx.openTemplates(today).forEach { tx.createInstances(it, today, user()) }
            tx.stampSkips(today)
        }
    }

    // --- inside a transaction ------------------------------------------------

    /**
     * M12 "skip if missed": stamps `skipped_on = due_date` on every open copy of a series with the switch on whose day
     * ended (due before [today]). Idempotent, and two devices write the same value, so they never conflict. A ticked
     * copy is never stamped (completion wins), and a plain task is not a copy. Turning the switch on stamps the whole
     * late pile of that series here, at once; turning it off stamps nothing new and leaves old stamps (history).
     */
    private fun PowerSyncTransaction.stampSkips(today: LocalDate) = execute(
        "UPDATE tasks SET skipped_on = due_date WHERE skipped_on IS NULL AND completed_at IS NULL AND repeat_rule IS NULL AND due_date IS NOT NULL AND due_date < ? " +
            "AND template_id IN (SELECT id FROM tasks WHERE skip_if_missed = 1)",
        listOf(today.toString()),
    )

    private fun PowerSyncTransaction.insertTask(d: TaskDraft, repeat: RepeatRule?, generatedThrough: LocalDate? = null): UUID {
        val id = UUID.randomUUID()
        val order = get("SELECT coalesce(max(sort_order), 0) + 1 FROM tasks") { it.getLong(0)!! }
        execute(
            "INSERT INTO tasks (id, user_id, list_id, title, notes, due_date, due_time, repeat_rule, generated_through, sort_order, skip_if_missed) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            listOf(
                id.toString(), user(), d.listId?.toString(), d.title, d.notes, d.due?.toString(), d.time?.toString(),
                repeat?.toJson(), generatedThrough?.toString(), order, if (repeat != null && d.skipIfMissed) 1 else null,
            ),
        )
        return id
    }

    private fun PowerSyncTransaction.insertSubtask(taskId: UUID, title: String, order: Long): UUID {
        val id = UUID.randomUUID()
        execute(
            "INSERT INTO subtasks (id, user_id, task_id, title, done, sort_order) VALUES (?, ?, ?, ?, 0, ?)",
            listOf(id.toString(), user(), taskId.toString(), title, order),
        )
        return id
    }

    private fun PowerSyncTransaction.openTask(id: UUID) {
        val done = getOptional("SELECT completed_at IS NOT NULL FROM tasks WHERE id = ?", listOf(id.toString())) { it.getLong(0) == 1L }
            ?: throw IllegalStateException("that task is gone.")
        check(!done) { "it's done already." }
    }

    private fun checkTask(d: TaskDraft): TaskDraft {
        val title = d.title.trim()
        require(title.isNotEmpty()) { "type something first." }
        require(title.length <= MAX_TITLE) { "that's too long. keep it under $MAX_TITLE characters." }
        val notes = d.notes?.trim()?.ifEmpty { null }
        require(notes == null || notes.length <= MAX_NOTES) { "the notes are too long. keep them under $MAX_NOTES characters." }
        require(d.time == null || d.due != null || d.repeat != null) { "pick a date before a time." }
        return d.copy(title = title, notes = notes)
    }

    private class Existing(
        val isTemplate: Boolean, val template: UUID?, val occurrence: LocalDate?, val done: Boolean, val doneOn: LocalDate?,
        val due: LocalDate?, val time: LocalTime?,
    )

    private fun PowerSyncTransaction.existing(id: UUID): Existing? {
        fun day(s: String?) = s?.let { LocalDate.parse(it.take(10)) }
        return getOptional(
            "SELECT repeat_rule IS NOT NULL, template_id, occurrence_date, completed_at IS NOT NULL, completed_on, due_date, due_time FROM tasks WHERE id = ?", listOf(id.toString()),
        ) {
            Existing(it.getLong(0) == 1L, it.getString(1)?.let(UUID::fromString), day(it.getString(2)), it.getLong(3) == 1L, day(it.getString(4)), day(it.getString(5)), it.getString(6)?.let(LocalTime::parse))
        }
    }

    private companion object {
        const val DONE_DATE = "it's done, so its date stays. reopen it first."
        const val MAX_TITLE = 300 // tasks.title and subtasks.title checks (migration 0001)
        const val MAX_NOTES = 10_000 // tasks.notes check
        const val MAX_LIST = 80 // lists.name check
    }
}
