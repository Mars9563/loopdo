package app.loopdo.android

import android.app.Application
import app.loopdo.client.auth.AuthRepository
import app.loopdo.android.auth.GoogleSignIn
import app.loopdo.client.auth.SupabaseAuthBackend
import app.loopdo.client.config.AppConfig
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import app.loopdo.client.onboarding.hasDaySettings
import app.loopdo.client.onboarding.isOnboarded
import app.loopdo.client.today.toModel

/** Manual dependency graph: one of each, alive for the app's lifetime. */
class AppGraph(context: android.content.Context) {
    init {
        // Shared client code (view models, D2) logs through this, to the same logcat tags as before.
        app.loopdo.client.log.Logs.sink = app.loopdo.client.log.LogSink { level, tag, msg, e ->
            when (level) {
                app.loopdo.client.log.Level.DEBUG -> android.util.Log.d(tag, msg, e)
                app.loopdo.client.log.Level.INFO -> android.util.Log.i(tag, msg, e)
                app.loopdo.client.log.Level.WARN -> android.util.Log.w(tag, msg, e)
                app.loopdo.client.log.Level.ERROR -> android.util.Log.e(tag, msg, e)
            }
        }
    }

    // A failure in a background job is logged, never a crash (e.g. a network call that throws).
    val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            kotlinx.coroutines.CoroutineExceptionHandler { _, e -> android.util.Log.e("loopdo", "background job failed", e) },
    )
    val supabase = createSupabaseClient(AppConfig.supabaseUrl, AppConfig.publishableKey) {
        install(Auth) {
            // Off: on Android it stops token refresh and reports "Initializing" whenever the app is in the
            // background, which stalled background sync and blanked the widget (M4 Task 8).
            enableLifecycleCallbacks = false
        }
    }
    val auth = AuthRepository(SupabaseAuthBackend(supabase, scope), scope)
    val google = GoogleSignIn(AppConfig.googleWebClientId)
    val clocks = app.loopdo.android.time.AndroidDeviceClocks(context)
    val anchorStore = app.loopdo.android.time.PrefsAnchorStore(context)
    val trustedClock = app.loopdo.client.time.TrustedClock(clocks, anchorStore)
    val evidence = app.loopdo.client.time.EvidenceFactory(clocks, anchorStore)
    private val http = io.ktor.client.HttpClient(io.ktor.client.engine.okhttp.OkHttp) {
        install(io.ktor.client.plugins.HttpTimeout) { requestTimeoutMillis = 15_000 }
    }
    private val token: suspend () -> String? = { auth.freshToken() }
    private val timeApi = app.loopdo.client.time.KtorTimeApi(http, token)
    val sync = app.loopdo.android.sync.SyncModule(
        context, auth, scope, app.loopdo.client.time.AnchorRefresher(timeApi, anchorStore, clocks),
    ) { trustedClock.now().instant }
    val onboarding = app.loopdo.client.onboarding.Onboarding(
        app.loopdo.client.onboarding.KtorSettingsApi(http, token),
        app.loopdo.client.onboarding.PowerSyncProfileWriter(sync.db) { (auth.session.value as? app.loopdo.client.auth.AuthState.SignedIn)?.userId },
        logFailure = { android.util.Log.w("loopdo_onboarding", "setup failed", it) },
    )
    val todayData = app.loopdo.client.today.TodayData(sync.db)
    val journalActions = app.loopdo.client.journal.JournalActions(
        sync.db, trustedClock,
        dateAt = { t -> app.loopdo.shared.day.dateResolver(todayData.versionsNow())(t) },
        settingsAt = { t -> app.loopdo.shared.day.settingsAt(todayData.versionsNow(), t) },
        userId = { (auth.session.value as? app.loopdo.client.auth.AuthState.SignedIn)?.userId },
    )
    val actions = app.loopdo.client.today.Actions(
        sync.db, trustedClock, evidence,
        dateAt = { t -> app.loopdo.shared.day.dateResolver(todayData.versionsNow())(t) },
        userId = { (auth.session.value as? app.loopdo.client.auth.AuthState.SignedIn)?.userId },
        series = { draft -> taskActions.saveTask(null, draft) },
        journal = journalActions,
        debug = app.loopdo.android.BuildConfig.DEBUG,
    )
    private val appContext = context.applicationContext

    /** M6: the optional app lock (boot clock, so a changed wall clock can't skip it). */
    val appLock = app.loopdo.android.lock.AppLock(app.loopdo.android.lock.PrefsLockStore(context.applicationContext)) { android.os.SystemClock.elapsedRealtime() }

    // M6 photos: rows sync with PowerSync; files go to R2 through the API's signed URLs.
    private val photoApi = app.loopdo.client.journal.KtorPhotoApi(http, token)
    val photoUploader = app.loopdo.client.journal.PhotoUploader(
        photoApi,
        pending = {
            sync.db.getAll(
                "SELECT f.id, f.path, p.entry_id, p.bytes FROM photo_files f JOIN journal_photos p ON p.id = f.id WHERE f.uploaded = 0",
            ) { app.loopdo.client.journal.PendingPhoto(java.util.UUID.fromString(it.getString(0)!!), it.getString(1)!!, it.getString(2)!!, it.getLong(3) ?: 0L) }
        },
        onError = { android.util.Log.i("loopdo_photos", "upload later: ${it.message}") },
    ) { id -> sync.db.execute("UPDATE photo_files SET uploaded = 1 WHERE id = ?", listOf(id.toString())) }
    val photoCache = app.loopdo.client.journal.PhotoCache(java.io.File(appContext.cacheDir, "photos"), photoApi)
    suspend fun pendingPhotoCount(): Long = sync.db.get(app.loopdo.client.sync.PENDING_PHOTOS_SQL) { it.getLong(0) ?: 0L }
    /** Frees the phone's own copies of photos already in R2 for 90 days (they download again when opened). */
    suspend fun freeOldPhotoCopies() {
        val own = sync.db.getAll("SELECT path, uploaded FROM photo_files WHERE coalesce(path, '') <> ''") {
            val f = java.io.File(it.getString(0)!!)
            app.loopdo.android.journal.OwnPhoto(f.path, it.getLong(1) == 1L, java.time.Instant.ofEpochMilli(f.lastModified()))
        }
        app.loopdo.android.journal.photosToFree(own.filter { java.io.File(it.path).exists() }, trustedClock.now().instant).forEach { java.io.File(it).delete() }
    }
    fun uploadPhotosSoon() = runCatching { app.loopdo.android.journal.PhotoWorker.enqueue(appContext) }

    /** What the widget's last tap did, while it can be undone there. */
    @Volatile private var widgetSaid: app.loopdo.android.widget.WidgetSaid? = null
    /** Taps are done one after the other, in the order they came. */
    private val tapping = kotlinx.coroutines.sync.Mutex()
    /** Each redraw reads the data inside the lock, so the last one drawn is always the newest. */
    private val drawing = kotlinx.coroutines.sync.Mutex()

    private val widgetRefresher = app.loopdo.android.widget.WidgetRefresher(appContext)

    val taskActions = app.loopdo.client.tasks.TaskActions(
        sync.db,
        userId = { (auth.session.value as? app.loopdo.client.auth.AuthState.SignedIn)?.userId },
        dateAt = { t -> app.loopdo.shared.day.dateResolver(todayData.versionsNow())(t) },
        clock = trustedClock,
        evidence = evidence,
    )

    /**
     * Creates repeating tasks' occurrences up to today. Only once the app is ready (signed in,
     * synced, this account's data): before the first sync a series would look new. A no-op when
     * nothing is due, so the redraw it causes ends there.
     */
    private suspend fun ensureInstances() {
        val ready = widgetSnapshot() as? app.loopdo.android.widget.WidgetState.Ready ?: return
        runCatching { taskActions.ensureInstances(ready.model.date) }
            .onFailure { android.util.Log.w("loopdo_tasks", "creating repeating tasks failed", it) }
    }

    /**
     * Draws the widget from the data as it is now and re-arms the day-end and 15-minute alarms.
     * It runs at app start, at day end, every ~15 minutes and after every change, so repeating tasks'
     * occurrences are created here first (M5).
     */
    suspend fun redrawWidget() { ensureInstances(); drawWidget() }

    /** What the widget shows now. A redraw while a finger is down makes Android drop that tap, so the same picture is never drawn twice. */
    private var drawn: Pair<app.loopdo.android.widget.WidgetState, app.loopdo.android.widget.WidgetSaid?>? = null

    /** The launcher asks for the picture again (a new or a resized widget, a restart). */
    suspend fun redrawWidgetAnew() { drawing.withLock { drawn = null }; redrawWidget() }

    private suspend fun drawWidget() {
        val ready = drawing.withLock {
            val state = widgetSnapshot()
            val said = widgetSaid
            if (drawn != state to said) { app.loopdo.android.widget.LoopDoWidget.draw(appContext, state, said); drawn = state to said }
            state as? app.loopdo.android.widget.WidgetState.Ready
        }
        widgetRefresher.schedule(ready?.model?.dayEndAt, trustedClock.now().instant)
        // M7: every redraw trigger (a change, sync, sign-in/out, boot, clock change, app update) also re-plans the
        // reminders. Launched, not awaited: a reminder button redraws from inside the scheduler's lock.
        scope.launch { runCatching { reminders.replan() }.onFailure { android.util.Log.w("loopdo_remind", "replan failed", it) } }
    }

    /**
     * The jobs that run for the app's lifetime. Never from `init`: they run on other threads, and could ask for
     * something declared further down before it is there (that once stopped every redraw and new reminder plan).
     */
    fun start() {
        // A change (sync, the app), sign-in/out or a refused account switch reaches the widget. Signing out keeps the
        // local rows, so the database alone would never say so.
        @OptIn(kotlinx.coroutines.FlowPreview::class)
        scope.launch { app.loopdo.android.widget.widgetTriggers(kotlinx.coroutines.flow.merge(todayData.rows().map { }, lifeData.water().map { }, lifeData.written()).debounce(500), auth.session.drop(1), sync.blocked.drop(1)).collect { runCatching { redrawWidget() } } }
        // M6.5: a day's text saved before lines were rows (also arriving by sync) becomes rows, once. Watches the
        // settings too, since the move needs the day settings (they may arrive after the entries on a new phone).
        scope.launch {
            sync.db.watch(
                "SELECT (SELECT count(*) FROM journal_entries WHERE trim(coalesce(text, '')) <> ''), (SELECT count(*) FROM day_settings_versions)",
            ) { (it.getLong(0) ?: 0L) to (it.getLong(1) ?: 0L) }.collect { rows ->
                val (old, versions) = rows.firstOrNull() ?: return@collect
                if (old > 0 && versions > 0) runCatching { journalActions.moveOldText() }
                    .onFailure { android.util.Log.w("loopdo_journal", "moving old journal text failed", it) }
            }
        }
        runCatching { app.loopdo.android.notify.ensureChannels(appContext) }
        // Background sync every ~15 min while online (owner, 2026-11-16).
        runCatching { app.loopdo.android.sync.SyncWorker.schedule(appContext) }
        // Photos taken earlier (offline, or before a restart) go up as soon as there is a network.
        uploadPhotosSoon()
        // The app lock counts time in the background from the whole app (not one screen).
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStop(owner: androidx.lifecycle.LifecycleOwner) = appLock.onBackground()
            override fun onStart(owner: androidx.lifecycle.LifecycleOwner) { appLock.onForeground(); app.loopdo.client.today.wakeTickers(); scope.launch { redrawWidget() } }
        })
    }

    /** A tap on the widget: does it, and says so there with an Undo for a few seconds. */
    suspend fun widgetTap(from: app.loopdo.client.notify.WidgetTap, undo: Boolean) {
        // Each tap on the water key is a drink of its own; its Undo carries the same id.
        val drink = from.kind == app.loopdo.client.notify.TapKind.DRINK
        val tap = if (drink) from.copy(id = java.util.UUID.randomUUID().toString()) else from
        val said = tapping.withLock {
            val model = (widgetSnapshot() as? app.loopdo.android.widget.WidgetState.Ready)?.model
            val row = model?.let { m -> if (drink) m.water else m.rows.firstOrNull { it.id == tap.id } }
            val s = row?.takeIf { !undo }?.let { app.loopdo.android.widget.saidFor(tap, it) }
            widgetSaid = s
            if (widgetCommands.handle(tap, model?.date) != app.loopdo.client.notify.TapResult.DONE && s != null) { widgetSaid = null; redrawWidget() }
            widgetSaid
        } ?: return
        scope.launch {
            kotlinx.coroutines.delay(8_000)
            if (widgetSaid === said) { widgetSaid = null; redrawWidget() }
        }
    }

    val widgetCommands by lazy {
        app.loopdo.client.notify.WidgetCommands(
            actions,
            readyOn = { (widgetSnapshot() as? app.loopdo.android.widget.WidgetState.Ready)?.model?.date }, water = lifeActions,
        ) { drawWidget() } // fast; what the tap changed redraws once more, with the repeating tasks
    }

    /** M7: the phone's own reminders (alarms + notifications), ready on the same day the widget is. */
    val reminders by lazy {
        app.loopdo.client.notify.ReminderScheduler(
            app.loopdo.client.notify.ReminderData(sync.db) { sunday -> weekPingState(sunday) },
            app.loopdo.android.notify.ReminderStore(appContext.getSharedPreferences("reminders", android.content.Context.MODE_PRIVATE)),
            app.loopdo.android.notify.AndroidAlarmSetter(appContext),
            app.loopdo.android.notify.AndroidPoster(appContext),
            today = { (widgetSnapshot() as? app.loopdo.android.widget.WidgetState.Ready)?.model?.date },
            trustedNow = { trustedClock.now().instant },
            elapsedNow = { android.os.SystemClock.elapsedRealtime() },
            signedOut = { sync.blocked.value != null || auth.session.value is app.loopdo.client.auth.AuthState.SignedOut },
            // D7: a laptop in use takes the ring; this phone shows the ping quietly (its local copy, never waits for sync).
            laptopInUse = {
                app.loopdo.shared.remind.laptopInUse(app.loopdo.client.notify.ReminderData(sync.db) { weekPingState(it) }.laptopActiveUntil(), trustedClock.now().instant)
            },
        ) { widgetCommands.handle(it) }
    }

    /** What the widget shows right now: nothing tickable until the app is ready (M3 start rules). */
    suspend fun widgetSnapshot(): app.loopdo.android.widget.WidgetState {
        if (sync.blocked.value != null) return app.loopdo.android.widget.WidgetState.SignedOut // another account's data: show none of it
        val session = kotlinx.coroutines.withTimeoutOrNull(3_000) {
            auth.session.first { it !is app.loopdo.client.auth.AuthState.Loading }
        } ?: auth.session.value
        val start = app.loopdo.client.onboarding.startState(
            session, sync.db.currentStatus.hasSynced, sync.db.hasDaySettings().first(), sync.db.isOnboarded().first(),
        )
        val built = if (start == app.loopdo.client.onboarding.StartState.Ready) todayData.rows().first().toModel(trustedClock.now().instant) else null
        return app.loopdo.android.widget.widgetState(start, built?.first, built?.second, if (built == null) null else lifeData.water().first())
    }

    /** Today for a pop-up, or null when the app isn't ready (same gate as the widget). */
    suspend fun todayForPopup(): app.loopdo.client.today.TodayModel? =
        if (widgetSnapshot() is app.loopdo.android.widget.WidgetState.Ready) todayData.rows().first().toModel(trustedClock.now().instant)?.first else null

    val habitActions = app.loopdo.client.habits.HabitActions(
        sync.db, trustedClock, evidence,
        dateAt = { t -> app.loopdo.shared.day.dateResolver(todayData.versionsNow())(t) },
        userId = { (auth.session.value as? app.loopdo.client.auth.AuthState.SignedIn)?.userId },
    )

    private val lifeData by lazy { app.loopdo.client.life.LifeData(sync.db) }
    val lifeActions = app.loopdo.client.life.LifeActions(
        sync.db, trustedClock,
        dateAt = { t -> app.loopdo.shared.day.dateResolver(todayData.versionsNow())(t) },
        userId = { (auth.session.value as? app.loopdo.client.auth.AuthState.SignedIn)?.userId },
    )
    /** What you track, and the goals it feeds. */
    fun lifeViewModel() = app.loopdo.client.life.LifeViewModel(
        todayData.rows(), lifeData.rows(), lifeActions, { title -> actions.addTask(title, null, null, null).toString() },
    ) { trustedClock.now().instant }

    fun habitsViewModel() = app.loopdo.client.habits.HabitsViewModel(todayData.rows(), habitActions) { trustedClock.now().instant }

    fun tasksViewModel() = app.loopdo.client.tasks.TasksViewModel(app.loopdo.client.tasks.TaskData(sync.db), taskActions)

    /** M8: the Sunday ping's content: that week's numbers and its focus so far. */
    private suspend fun weekPingState(sunday: java.time.LocalDate): app.loopdo.client.notify.ItemState =
        app.loopdo.client.notify.weekPingState(app.loopdo.client.stats.StatsData(sync.db).rows().first(), sunday, reviewOpenedOn(sunday))

    /** M8: the weekly focus (Sun/Mon only, at most 2; the server checks the same). */
    val focusActions by lazy {
        app.loopdo.client.stats.FocusActions(
            sync.db,
            userId = { (auth.session.value as? app.loopdo.client.auth.AuthState.SignedIn)?.userId?.toString() },
            today = { app.loopdo.shared.day.dateResolver(todayData.versionsNow())(trustedClock.now().instant) },
            evidence = evidence,
        )
    }

    /** M8: opening the review on a Sunday silences that Sunday's 20:00 ping (this phone only). */
    val reviewOpened by lazy { appContext.getSharedPreferences("stats", android.content.Context.MODE_PRIVATE) }
    fun reviewOpenedOn(sunday: java.time.LocalDate): Boolean = reviewOpened.getBoolean("reviewed:$sunday", false)

    /** M9: ~/settings. */
    fun settingsViewModel() = app.loopdo.client.settings.SettingsViewModel(
        profile = sync.db.watch("SELECT display_name, settings, is_admin, delete_requested_at, wipe_claimed_at FROM profiles LIMIT 1") {
            app.loopdo.client.settings.ProfileRow(
                it.getString(0).orEmpty(), it.getString(1), (it.getLong(2) ?: 0L) != 0L,
                it.getString(3)?.let { s -> app.loopdo.client.today.parseInstant(s) }, it.getString(4)?.let { s -> app.loopdo.client.today.parseInstant(s) },
            )
        }.map { it.firstOrNull() },
        versions = todayData.versionsFlow(),
        waiting = dataSafety.waiting(),
        db = sync.db,
        daySettings = app.loopdo.client.onboarding.KtorSettingsApi(http, token),
        account = accountApi,
        export = { out -> exportData.export(out, app.loopdo.shared.day.dateResolver(todayData.versionsNow())(trustedClock.now().instant)) },
        now = { trustedClock.now().instant },
        version = app.loopdo.android.BuildConfig.VERSION_NAME,
    )
    val dataSafety by lazy { app.loopdo.client.settings.DataSafety(sync.db, app.loopdo.android.settings.PrefsKeyValueStore(appContext, "data_safety")) { trustedClock.now().instant } }
    val accountApi by lazy { app.loopdo.client.settings.KtorAccountApi(http, token) }
    val exportData by lazy { app.loopdo.client.settings.ExportData(sync.db) { id, path -> photoCache.file(id, path) } }

    fun statsViewModel() = app.loopdo.client.stats.StatsViewModel(
        app.loopdo.client.stats.StatsData(sync.db).rows(), lifeData.rows(), focusActions, now = { trustedClock.now().instant },
    ) { today ->
        app.loopdo.client.stats.sundayToSilence(today)?.let { reviewOpened.edit().putBoolean("reviewed:$it", true).apply() }
        scope.launch { runCatching { reminders.replan() } }
    }

    fun journalViewModel() = app.loopdo.client.journal.JournalViewModel(
        todayData.rows(), app.loopdo.client.journal.JournalData(sync.db), journalActions, { trustedClock.now().instant },
        photoFile = { id, path -> photoCache.file(id, path) }, uploadSoon = { uploadPhotosSoon() },
        drafts = app.loopdo.client.journal.LineDrafts(app.loopdo.android.popup.PrefsPopupDrafts(appContext)),
    )

    fun todayViewModel() = app.loopdo.client.today.TodayViewModel(todayData.rows(), actions, sync.notices, app.loopdo.client.tasks.TaskData(sync.db).templates(), todayData::actionsOn) { trustedClock.now().instant }
}

class LoopDoApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        graph.start()
    }
}
