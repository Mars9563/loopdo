package app.loopdo.connector

import app.loopdo.client.sync.SetAside
import app.loopdo.client.sync.message
import com.powersync.PowerSyncDatabase
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** What became of a write: only [Saved] may be reported as done. */
sealed interface Outcome {
    data object Saved : Outcome
    data class Refused(val why: String) : Outcome
    data object Pending : Outcome
}

interface Confirmer {
    /** Taken before a write: it tells that write's transactions apart from all others. */
    suspend fun mark(): Long

    /** Waits for the transactions made since [mark] to reach the server and says what it answered for THEM. */
    suspend fun confirm(mark: Long): Outcome

    /** Refusals of anything else (an earlier "not confirmed yet" change, housekeeping), each heard once. */
    fun takeLate(): List<String>
}

/**
 * The upload queue is drained by PowerSync, one transaction at a time; a refusal arrives through [add] with the
 * number of the transaction it undid. PowerSync numbers transactions in order (`ps_tx.next_tx`).
 */
class QueueConfirmer(
    private val db: PowerSyncDatabase,
    private val timeout: Duration = 20.seconds,
) : Confirmer {
    private val refusals = mutableListOf<SetAside>()

    fun add(n: SetAside) {
        synchronized(refusals) { refusals += n }
    }

    private fun take(which: (SetAside) -> Boolean): List<String> = synchronized(refusals) {
        val found = refusals.filter(which)
        refusals.removeAll(found)
        found.map { it.message() }
    }

    override suspend fun mark(): Long = db.get("SELECT next_tx FROM ps_tx WHERE id = 1") { it.getLong(0)!! }

    override suspend fun confirm(mark: Long): Outcome {
        val end = mark()
        val drained = withTimeoutOrNull(timeout) {
            while (db.get("SELECT count(*) FROM ps_crud WHERE tx_id >= ? AND tx_id < ?", listOf(mark, end)) { it.getLong(0)!! } > 0) delay(200.milliseconds)
            true
        } ?: false
        // The uploader empties the queue just before it reports the refusal: give that a moment.
        delay(250.milliseconds)
        val mine = take { n -> n.txId.let { it != null && it >= mark && it < end } }
        return when {
            mine.isNotEmpty() -> Outcome.Refused(mine.distinct().joinToString(" "))
            drained -> Outcome.Saved
            else -> Outcome.Pending
        }
    }

    override fun takeLate(): List<String> = take { true }
}
