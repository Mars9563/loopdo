package app.loopdo.connector

import app.loopdo.client.auth.AuthRepository
import app.loopdo.client.auth.AuthState
import app.loopdo.client.auth.SupabaseAuthBackend
import app.loopdo.client.config.AppConfig
import app.loopdo.client.files.FileAnchorStore
import app.loopdo.client.files.FileSessionManager
import app.loopdo.client.files.LinuxDeviceClocks
import app.loopdo.client.log.logI
import app.loopdo.client.sync.KtorUploadApi
import app.loopdo.client.sync.LoopDoConnector
import app.loopdo.client.sync.LoopDoSchema
import app.loopdo.client.sync.PowerSyncDraftStore
import app.loopdo.client.sync.PowerSyncUploadState
import app.loopdo.client.sync.Uploader
import app.loopdo.client.time.AnchorRefresher
import app.loopdo.client.time.EvidenceFactory
import app.loopdo.client.time.KtorTimeApi
import app.loopdo.client.time.TrustedClock
import com.powersync.DatabaseDriverFactory
import com.powersync.PowerSyncDatabase
import com.powersync.sync.SyncOptions
import com.powersync.sync.SyncStreamSubscription
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.createSupabaseClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.time.Instant
import java.util.UUID
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Makes [dir] if needed and lets only this user in: it holds the session and a full copy of the account. */
internal fun privateDir(dir: File): File {
    dir.mkdirs()
    // A volume on the server may not be ours to re-permission; its own mount settings keep others out there.
    runCatching { Files.setPosixFilePermissions(dir.toPath(), PosixFilePermissions.fromString("rwx------")) }
        .onFailure { app.loopdo.client.log.logW("loopdo_connector", "could not change the permissions of ${dir.path}: ${it.message}") }
    return dir
}

/**
 * What the connector syncs, by stream name (powersync/sync-config.yaml). It asks for these and nothing else, so the
 * journal is never sent to it and is never on its disk. A new table must be added here to reach it.
 */
internal val CONNECTOR_STREAMS = listOf(
    "profile", "day_settings_versions", "habits", "habit_schedules", "habit_logs", "lists", "tasks", "subtasks", "weekly_focus",
)

/** The browser sign-in comes back to this port; Supabase already allows it for the laptop app. */
private const val CALLBACK_PORT = 36584

/**
 * The connector wired to the real services: its own session and database in [dataDir], the same upload path as the
 * apps. It syncs only for [user]; a session for anyone else is refused before a single row is fetched.
 */
class Live(val dataDir: File, private val user: UUID?) {
    init { privateDir(dataDir) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> app.loopdo.client.log.logE(TAG, "background job failed", e) })
    private val supabase = createSupabaseClient(AppConfig.supabaseUrl, AppConfig.publishableKey) {
        install(Auth) {
            sessionManager = FileSessionManager(File(dataDir, "session.json"))
            flowType = FlowType.PKCE
            httpCallbackConfig {
                httpPort = CALLBACK_PORT
                timeout = 3.minutes
                htmlTitle = "loopdo_"
                redirectHtml = "<p>signed in. close this tab and go back to the terminal.</p>"
            }
            @OptIn(io.github.jan.supabase.annotations.SupabaseExperimental::class)
            urlLauncher = io.github.jan.supabase.auth.UrlLauncher { _, url ->
                println("open this in your browser:\n$url")
                runCatching { ProcessBuilder("xdg-open", url).start() }
            }
        }
    }
    val auth = AuthRepository(SupabaseAuthBackend(supabase, scope), scope)
    private val clocks = LinuxDeviceClocks()
    private val anchors = FileAnchorStore(File(dataDir, "anchor.json"))
    private val clock = TrustedClock(clocks, anchors)
    private val http = HttpClient(OkHttp) { install(HttpTimeout) { requestTimeoutMillis = 15_000 } }
    private val db by lazy {
        PowerSyncDatabase(DatabaseDriverFactory(), LoopDoSchema.schema, dbFilename = "loopdo.db", dbDirectory = dataDir.path)
    }
    private val startedAt = Instant.now()
    private val confirmer by lazy { QueueConfirmer(db) }

    /** Held so they stay subscribed. */
    private var subscriptions: List<SyncStreamSubscription> = emptyList()

    private fun signedInAs(): UUID? = (auth.session.value as? AuthState.SignedIn)?.userId

    val sync = object : SyncState {
        override fun syncedAt(): Instant? = db.currentStatus.lastSyncedAt?.let { Instant.ofEpochMilli(it.toEpochMilliseconds()) }
        override fun connected() = db.currentStatus.connected
        // Signed out (the session was revoked, say) never fixes itself by waiting.
        override fun notReady() = if (user != null && signedInAs() == user) super.notReady()
        else "the connector is signed out of loopdo_, so nothing can be read or changed. it needs signing in again where it runs."
        // A sync stored by an earlier run doesn't count: the copy may be days old until this one finishes.
        override fun ready() = user != null && signedInAs() == user && syncedAt()?.let { it >= startedAt } == true
    }

    val engine by lazy {
        Engine(db, clock, EvidenceFactory(clocks, anchors), userId = ::signedInAs, sync, confirmer, ChangeLog(File(dataDir, "changes.jsonl")))
    }

    /** Waits for the saved session to load. True if there is one. */
    suspend fun restore(): Boolean {
        withTimeoutOrNull(30.seconds) { auth.session.first { it !is AuthState.Loading } }
        return signedInAs() != null
    }

    /** The signed-in account, waiting a little: the state settles a moment after a sign-in or a restore. */
    suspend fun awaitUser(): UUID? {
        withTimeoutOrNull(15.seconds) { auth.session.first { it is AuthState.SignedIn } }
        return signedInAs()
    }

    /** Connects the sync. Fails if nobody, or somebody else, is signed in. */
    suspend fun start() {
        val wanted = checkNotNull(user) { "LOOPDO_CONNECTOR_USER is not set" }
        restore()
        val who = checkNotNull(awaitUser()) { "not signed in. run: connector login" }
        check(who == wanted) { "the saved sign-in is for another account than LOOPDO_CONNECTOR_USER." }
        val uploader = Uploader(KtorUploadApi(http) { auth.freshToken() }, PowerSyncDraftStore(db), PowerSyncUploadState(db), confirmer::add, Instant::now)
        // Subscribed before connecting, so the first sync already holds all of them.
        subscriptions = CONNECTOR_STREAMS.map { db.syncStream(it).subscribe() }
        db.connect(LoopDoConnector(auth, uploader), options = SyncOptions(includeDefaultStreams = false))
        val time = AnchorRefresher(KtorTimeApi(http) { auth.freshToken() }, anchors, clocks)
        scope.launch {
            while (isActive) {
                runCatching { time.refresh() }.onFailure { logI(TAG, "time anchor not refreshed: ${it.message}") }
                delay(30.minutes)
            }
        }
    }

    suspend fun close() {
        scope.cancel()
        db.disconnect()
        db.close()
        http.close()
        supabase.close()
    }

    private companion object { const val TAG = "loopdo_connector" }
}
