package app.loopdo.connector

import app.loopdo.client.sync.LoopDoSchema
import app.loopdo.client.time.AnchorStore
import app.loopdo.client.time.DeviceClocks
import app.loopdo.client.time.EvidenceFactory
import app.loopdo.client.time.SignedAnchor
import app.loopdo.client.time.TrustedClock
import com.powersync.DatabaseDriverFactory
import com.powersync.PowerSyncDatabase
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.util.UUID

/** An offline engine on a throwaway database: no network, a clock the test sets, uploads "answered" by [outcome]. */
class TestEngine(now: String = "2026-03-10T12:00:00Z", dayEnd: String = "04:00") : AutoCloseable {
    val user: UUID = UUID.randomUUID()
    val dir: File = Files.createTempDirectory("loopdo-connector").toFile()
    var now: Instant = Instant.parse(now)
    var outcome: Outcome = Outcome.Saved
    var syncedAt: Instant? = this.now
    var online = true
    var notReady: String? = null
    val late = mutableListOf<String>()

    val db = PowerSyncDatabase(DatabaseDriverFactory(), LoopDoSchema.schema, dbFilename = "t.db", dbDirectory = dir.path)

    private val clocks = object : DeviceClocks {
        override fun wallClock() = this@TestEngine.now
        override fun elapsedRealtimeMs() = 1000L
        override fun bootCount() = 1
        override fun networkTime() = this@TestEngine.now
    }
    private val anchors = object : AnchorStore {
        override fun current(): SignedAnchor? = null
        override fun save(a: SignedAnchor) {}
    }

    val log = ChangeLog(File(dir, "changes.jsonl"))

    val engine = Engine(
        db, TrustedClock(clocks, anchors), EvidenceFactory(clocks, anchors), userId = { user },
        sync = object : SyncState {
            override fun ready() = syncedAt != null
            override fun notReady() = notReady ?: super.notReady()
            override fun syncedAt() = syncedAt
            override fun connected() = online
        },
        confirmer = object : Confirmer {
            override suspend fun mark() = 0L
            override suspend fun confirm(mark: Long) = outcome
            override fun takeLate(): List<String> = late.toList().also { late.clear() }
        },
        log = log,
    )

    init {
        runBlocking {
            db.execute(
                "INSERT INTO day_settings_versions (id, user_id, effective_at, time_zone, day_end) VALUES (?, ?, ?, ?, ?)",
                listOf(UUID.randomUUID().toString(), user.toString(), "2025-01-01 00:00:00+00", "UTC", dayEnd),
            )
        }
    }

    suspend fun rows(sql: String): List<String> = db.getAll(sql) { c -> (0 until c.columnCount).joinToString("|") { c.getString(it) ?: "-" } }

    override fun close() = runBlocking { db.close(); dir.deleteRecursively(); Unit }
}
