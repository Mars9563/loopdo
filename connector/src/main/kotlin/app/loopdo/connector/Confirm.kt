package app.loopdo.connector

import app.loopdo.client.sync.SetAsideNotices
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
    /** Waits for the queued change to reach the server and says what it answered. */
    suspend fun confirm(): Outcome
    /** Refusals that arrived after their write had already answered "not confirmed yet". */
    fun takeLate(): List<String>
}

/** The upload queue is drained by PowerSync; a refusal shows up in [notices] (the app's own set-aside path). */
class QueueConfirmer(
    private val db: PowerSyncDatabase,
    private val notices: SetAsideNotices,
    private val timeout: Duration = 20.seconds,
) : Confirmer {
    override suspend fun confirm(): Outcome {
        val drained = withTimeoutOrNull(timeout) {
            while (db.get("SELECT count(*) FROM ps_crud") { it.getLong(0)!! } > 0) delay(200.milliseconds)
            true
        } ?: false
        // The uploader empties the queue just before it posts the notice: give that line time to run.
        delay(250.milliseconds)
        val refused = takeLate()
        return when {
            refused.isNotEmpty() -> Outcome.Refused(refused.joinToString(" "))
            drained -> Outcome.Saved
            else -> Outcome.Pending
        }
    }

    override fun takeLate(): List<String> {
        val list = notices.pending.value
        notices.consume(list)
        return list.map { it.message() }
    }
}
