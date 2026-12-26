package app.loopdo.desktop

import app.loopdo.client.auth.AuthRepository
import app.loopdo.client.auth.AuthState
import app.loopdo.client.auth.SupabaseAuthBackend
import app.loopdo.client.config.AppConfig
import app.loopdo.client.journal.JournalActions
import app.loopdo.client.log.logE
import app.loopdo.client.tasks.TaskActions
import app.loopdo.client.time.AnchorRefresher
import app.loopdo.client.time.EvidenceFactory
import app.loopdo.client.time.KtorTimeApi
import app.loopdo.client.time.TrustedClock
import app.loopdo.client.today.Actions
import app.loopdo.client.today.TodayData
import app.loopdo.client.today.TodayViewModel
import app.loopdo.client.files.FileSessionManager
import app.loopdo.client.files.FileAnchorStore
import app.loopdo.desktop.sync.DesktopSync
import app.loopdo.client.files.LinuxDeviceClocks
import app.loopdo.shared.day.dateResolver
import app.loopdo.shared.day.settingsAt
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
import java.io.File

/** The laptop's dependency graph: the phone's AppGraph with Linux clocks and file-backed stores (D2). */
class DesktopGraph(val dataDir: File) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, e -> logE("loopdo", "background job failed", e) })
    val supabase = createSupabaseClient(AppConfig.supabaseUrl, AppConfig.publishableKey) {
        install(Auth) {
            sessionManager = FileSessionManager(File(dataDir, "session.json"))
            // D8: Google through the browser. A fixed port, so Supabase can allow exactly this redirect; the code
            // flow (PKCE), so tokens never travel in a URL; xdg-open, which works on KDE where AWT's browse may not.
            flowType = io.github.jan.supabase.auth.FlowType.PKCE
            httpCallbackConfig {
                httpPort = GOOGLE_CALLBACK_PORT
                timeout = kotlin.time.Duration.parse("3m")
                htmlTitle = "loopdo_"
                redirectHtml = GOOGLE_DONE_PAGE
            }
            @OptIn(io.github.jan.supabase.annotations.SupabaseExperimental::class)
            urlLauncher = io.github.jan.supabase.auth.UrlLauncher { _, url -> ProcessBuilder("xdg-open", url).start() }
        }
    }
    val auth = AuthRepository(SupabaseAuthBackend(supabase, scope), scope)
    val clocks = LinuxDeviceClocks()
    val anchorStore = FileAnchorStore(File(dataDir, "anchor.json"))
    val trustedClock = TrustedClock(clocks, anchorStore)
    val evidence = EvidenceFactory(clocks, anchorStore)
    private val http = HttpClient(OkHttp) { install(HttpTimeout) { requestTimeoutMillis = 15_000 } }
    private val token: suspend () -> String? = { auth.freshToken() }
    /** Unsaved journal text (before sync: an account switch sets the previous account's aside). */
    val popupDrafts = app.loopdo.desktop.store.FilePopupDrafts(File(dataDir, "drafts.json"))
    val sync = DesktopSync(dataDir, auth, scope, AnchorRefresher(KtorTimeApi(http, token), anchorStore, clocks), { trustedClock.now().instant }, http = http,
        onAccountSwitch = { from, to -> popupDrafts.switchAccount(from, to) })
    val todayData = TodayData(sync.db)
    private val userId = { (auth.session.value as? AuthState.SignedIn)?.userId }
    val journalActions = JournalActions(
        sync.db, trustedClock,
        dateAt = { t -> dateResolver(todayData.versionsNow())(t) },
        settingsAt = { t -> settingsAt(todayData.versionsNow(), t) },
        userId = userId,
    )
    val taskActions = TaskActions(sync.db, userId = userId, dateAt = { t -> dateResolver(todayData.versionsNow())(t) }, clock = trustedClock, evidence = evidence)
    val actions = Actions(
        sync.db, trustedClock, evidence,
        dateAt = { t -> dateResolver(todayData.versionsNow())(t) },
        userId = userId,
        series = { draft -> taskActions.saveTask(null, draft) },
        journal = journalActions,
        debug = false,
    )

    val habitActions = app.loopdo.client.habits.HabitActions(sync.db, trustedClock, evidence, dateAt = { t -> dateResolver(todayData.versionsNow())(t) }, userId = userId)
    val onboarding = app.loopdo.client.onboarding.Onboarding(
        app.loopdo.client.onboarding.KtorSettingsApi(http, token),
        app.loopdo.client.onboarding.PowerSyncProfileWriter(sync.db, userId),
    )
    private val photoApi = app.loopdo.client.journal.KtorPhotoApi(http, token)
    val photoCache = app.loopdo.client.journal.PhotoCache(File(dataDir, "photos"), photoApi)
    val photoUploader = app.loopdo.client.journal.PhotoUploader(
        photoApi,
        pending = {
            sync.db.getAll("SELECT f.id, f.path, p.entry_id, p.bytes FROM photo_files f JOIN journal_photos p ON p.id = f.id WHERE f.uploaded = 0") {
                app.loopdo.client.journal.PendingPhoto(java.util.UUID.fromString(it.getString(0)!!), it.getString(1)!!, it.getString(2)!!, it.getLong(3) ?: 0L)
            }
        },
        onError = { app.loopdo.client.log.logI("loopdo_photos", "upload later: ${it.message}") },
    ) { id -> sync.db.execute("UPDATE photo_files SET uploaded = 1 WHERE id = ?", listOf(id.toString())) }
    /** The phone's PhotoWorker: uploads after each add, every 5 min, and retries while photos wait (offline). */
    val photoLoop = app.loopdo.desktop.journal.PhotoLoop(scope, run = { photoUploader.runOnce() }, pending = { sync.db.get(app.loopdo.client.sync.PENDING_PHOTOS_SQL) { it.getLong(0) ?: 0L } })
    /** Where the laptop keeps photos it compressed itself (and downloads, by id). */
    val photoDir = File(dataDir, "photos")
    /** ONE store for unsaved text (the writer and quick add share it, like the phone's app and widget pop-up). */
    val drafts = app.loopdo.client.journal.LineDrafts(popupDrafts)

    fun popupViewModel() = app.loopdo.client.popup.PopupViewModel(actions, popupDrafts) {}
    suspend fun today(): java.time.LocalDate = dateResolver(todayData.versionsNow())(trustedClock.now().instant)
    /** "HH:mm" now in the account's LoopDo time zone (the stamp a line saved now gets). */
    suspend fun stampNow(): String { val now = trustedClock.now().instant
        return now.atZone(settingsAt(todayData.versionsNow(), now).zone).toLocalTime().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) }

    fun journalViewModel() = app.loopdo.client.journal.JournalViewModel(
        todayData.rows(), app.loopdo.client.journal.JournalData(sync.db), journalActions, { trustedClock.now().instant },
        photoFile = { id, path -> photoCache.file(id, path) }, uploadSoon = { photoLoop.kick() }, drafts = drafts,
    )

    val focusActions = app.loopdo.client.stats.FocusActions(
        sync.db, userId = { userId()?.toString() }, today = { dateResolver(todayData.versionsNow())(trustedClock.now().instant) }, evidence = evidence,
    )
    /** Laptop reminder state (D6 reads it): opening the review on a Sunday marks that Sunday as reviewed (phone parity). */
    val reminderKeys = app.loopdo.client.files.FileKeyValue(File(dataDir, "reminders.json"))

    /** The pings (set by Main once made): ~/settings switches them, and hands them back on sign-out. */
    @Volatile var pings: app.loopdo.desktop.notify.DesktopPings? = null

    /** "start at login" (~/settings). */
    val autostart = app.loopdo.desktop.shell.Autostart()

    /** Signing out: pings back to the phone first (D7), then sign out; nothing waiting to upload is touched. */
    suspend fun signOut(): Result<Unit> { runCatching { pings?.handBack() }; return auth.signOut() }

    /** ~/settings: the phone's shared view model (name and reminders are the synced profile row). */
    fun settingsViewModel() = app.loopdo.client.settings.SettingsViewModel(
        profile = sync.db.watch("SELECT display_name, settings, is_admin, delete_requested_at, wipe_claimed_at FROM profiles LIMIT 1") {
            app.loopdo.client.settings.ProfileRow(
                it.getString(0).orEmpty(), it.getString(1), (it.getLong(2) ?: 0L) != 0L,
                it.getString(3)?.let { s -> app.loopdo.client.today.parseInstant(s) }, it.getString(4)?.let { s -> app.loopdo.client.today.parseInstant(s) },
            )
        }.map { it.firstOrNull() },
        versions = todayData.versionsFlow(),
        waiting = app.loopdo.client.settings.DataSafety(sync.db, app.loopdo.client.files.FileKeyValue(File(dataDir, "data.json"))) { trustedClock.now().instant }.waiting(),
        db = sync.db,
        daySettings = app.loopdo.client.onboarding.KtorSettingsApi(http, token),
        account = app.loopdo.client.settings.KtorAccountApi(http, token),
        // Export and account deletion stay on the phone (locked ~/settings: "on the phone").
        export = { throw IllegalStateException("export from the phone.") },
        now = { trustedClock.now().instant },
        version = VERSION,
    )

    /** The laptop's light pin lock (owner, 2026-11-19; off by default). */
    val pinLock = app.loopdo.desktop.lock.PinLock(app.loopdo.client.files.FileKeyValue(File(dataDir, "lock.json")))

    /** Set by the pings (D6): the review was just opened, so its Sunday ping can go away. */
    @Volatile var onReviewOpened: () -> Unit = {}

    fun statsViewModel() = app.loopdo.client.stats.StatsViewModel(app.loopdo.client.stats.StatsData(sync.db).rows(), app.loopdo.client.life.LifeData(sync.db).rows(), focusActions, now = { trustedClock.now().instant }) { today ->
        app.loopdo.client.stats.sundayToSilence(today)?.let { reminderKeys.putLong("reviewed:$it", 1L); onReviewOpened() }
    }

    /** This week's promises, checked ("last week you said" on ~/stats), from the phone's buildReview for this week. */
    fun thisWeek(): kotlinx.coroutines.flow.Flow<app.loopdo.client.stats.ReviewUi?> =
        app.loopdo.client.stats.StatsData(sync.db).rows().map { r ->
            if (r.versions.isEmpty()) null
            else { val today = dateResolver(r.versions)(trustedClock.now().instant); app.loopdo.client.stats.buildReview(r, today, app.loopdo.shared.stats.weekStart(today)) }
        }

    fun tasksViewModel() = app.loopdo.client.tasks.TasksViewModel(app.loopdo.client.tasks.TaskData(sync.db), taskActions)

    val lifeActions = app.loopdo.client.life.LifeActions(sync.db, trustedClock, dateAt = { t -> dateResolver(todayData.versionsNow())(t) }, userId = userId)
    /** What you track, and the goals it feeds. */
    /** The page a tracker's reminder asks for; the window goes there and clears it. */
    val openTracker = kotlinx.coroutines.flow.MutableStateFlow<app.loopdo.shared.life.Tracker?>(null)

    /** What the desktop widget opens: "journal", "tasks", "goals", "habit:<id>", "task:<id>", "goal:<id>", a tracker's key; the window goes there and clears it. */
    val openPlace = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    fun lifeViewModel() = app.loopdo.client.life.LifeViewModel(todayData.rows(), app.loopdo.client.life.LifeData(sync.db).rows(), lifeActions, { title -> actions.addTask(title, null, null, null).toString() }) { trustedClock.now().instant }

    fun habitsViewModel() = app.loopdo.client.habits.HabitsViewModel(todayData.rows(), habitActions) { trustedClock.now().instant }

    fun todayViewModel() = TodayViewModel(todayData.rows(), actions, sync.notices, app.loopdo.client.tasks.TaskData(sync.db).templates(), todayData::actionsOn) { trustedClock.now().instant }
}

/** The laptop app's version (shown in ~/settings). */
const val VERSION = "1.3.1"

// Google sign-in's local callback; Supabase → Authentication → Redirect URLs must allow http://localhost:36584 (and below).
const val GOOGLE_CALLBACK_PORT = 36584

/** The browser tab after Google, in loopdo_'s words. */
val GOOGLE_DONE_PAGE = """<!doctype html><html><head><meta charset="utf-8"><title>loopdo_</title></head>
<body style="background:#050a10;color:#d4eee2;font:15px/1.7 monospace;display:flex;align-items:center;justify-content:center;height:100vh;margin:0">
<div><div style="font-size:24px">loopdo<span style="color:#8fe3b8">_</span></div><div>signed in. you can close this tab and go back to loopdo_.</div></div></body></html>"""
