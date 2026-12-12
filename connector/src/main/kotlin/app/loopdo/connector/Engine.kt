package app.loopdo.connector

import app.loopdo.client.habits.HabitActions
import app.loopdo.client.stats.FocusActions
import app.loopdo.client.tasks.TaskActions
import app.loopdo.client.time.EvidenceFactory
import app.loopdo.client.time.TrustedClock
import app.loopdo.client.today.TodayData
import app.loopdo.shared.day.dateResolver
import com.powersync.PowerSyncDatabase
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** Something Claude is told in plain words; nothing was written. */
class Refusal(message: String) : Exception(message)

interface SyncState {
    /** A sync has finished since this process started: the local copy can be trusted to act on. */
    fun ready(): Boolean
    fun syncedAt(): Instant?
    fun connected(): Boolean
    /** What Claude is told while [ready] is false. */
    fun notReady(): String = NOT_SYNCED
}

private const val NOT_SYNCED = "loopdo_ hasn't finished syncing yet. try again in a moment."

/**
 * loopdo_ without a screen: the apps' own actions on the connector's copy of the data. It deliberately has no
 * `Actions` (ticks) and no `JournalActions`: what Claude must never do is not reachable from here.
 */
class Engine(
    val db: PowerSyncDatabase,
    val clock: TrustedClock,
    val evidence: EvidenceFactory,
    userId: () -> UUID?,
    val sync: SyncState,
    val confirmer: Confirmer,
    val log: ChangeLog,
) {
    val today = TodayData(db)
    private val dateAt: suspend (Instant) -> LocalDate = { t -> dateResolver(versions())(t) }
    val tasks = TaskActions(db, userId = userId, dateAt = dateAt, clock = clock, evidence = evidence)
    val habits = HabitActions(db, clock, evidence, dateAt = dateAt, userId = userId)
    val focus = FocusActions(db, userId = { userId()?.toString() }, today = { date() }, evidence = evidence)

    private val writing = Mutex()

    /** Refusals nobody has been told about yet: logged, and put in the next answer. */
    fun heard(): List<String> = confirmer.takeLate().onEach { log.add("late_refusal", JsonObject(emptyMap()), it, null) }

    suspend fun versions() = today.versionsNow().ifEmpty { throw Refusal(NOT_SYNCED) }

    /** The loopdo_ date now (the owner's own day end). */
    suspend fun date(): LocalDate = dateAt(clock.now().instant)

    /** Every answer says which day it is about and how old the data is. */
    suspend fun envelope(data: JsonElement): JsonObject {
        val late = heard()
        return JsonObject(
            listOfNotNull(
                "date" to JsonPrimitive(date().toString()),
                "synced_at" to (sync.syncedAt()?.let { JsonPrimitive(it.toString()) } ?: JsonNull),
                "stale" to JsonPrimitive(!sync.connected()),
                ("refused_since_last_answer" to JsonArray(late.map(::JsonPrimitive))).takeIf { late.isNotEmpty() },
                "data" to data,
            ).toMap(),
        )
    }

    /** What opening the app does: today's copies of repeating tasks and "skip if missed" stamps. */
    suspend fun housekeeping() {
        if (!sync.ready() || !sync.connected()) return
        writing.withLock { tasks.ensureInstances(date()) }
    }

    /**
     * Runs one change (one at a time, so a refusal belongs to the change that caused it) and waits for the server's
     * answer. A rule of the app that says no becomes a [Refusal] with nothing written.
     */
    suspend fun <T> write(block: suspend () -> T): Pair<T, Outcome> = writing.withLock {
        if (!sync.ready()) throw Refusal(sync.notReady())
        val mark = confirmer.mark()
        val value = try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e // also an IllegalStateException: never turn a cancel into an answer
        } catch (e: IllegalArgumentException) {
            throw Refusal(e.message ?: "that isn't allowed.")
        } catch (e: IllegalStateException) {
            throw Refusal(e.message ?: "that isn't allowed.")
        }
        value to confirmer.confirm(mark)
    }
}
