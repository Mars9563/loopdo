package app.loopdo.android

import app.loopdo.shared.life.Tracker
import app.loopdo.screens.tapHabit
import app.loopdo.screens.life.rememberLifeState
import app.loopdo.screens.life.LifeSheets
import app.loopdo.screens.life.LifeWays
import app.loopdo.screens.life.LifeScope
import app.loopdo.android.life.LifePlaces
import app.loopdo.android.life.LifePlace
import app.loopdo.android.habits.say
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.loopdo.android.auth.AuthFlow
import app.loopdo.android.today.TodayScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import app.loopdo.android.onboarding.FirstSyncScreen
import app.loopdo.android.onboarding.OnboardingScreen
import app.loopdo.client.onboarding.StartState
import app.loopdo.client.onboarding.hasDaySettings
import app.loopdo.client.onboarding.isOnboarded
import app.loopdo.client.onboarding.localRowCount
import app.loopdo.client.onboarding.startState
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.map
import app.loopdo.android.ui.Bare
import app.loopdo.android.ui.Heading
import app.loopdo.android.ui.Mark
import app.loopdo.android.ui.Page
import app.loopdo.android.ui.Say
import app.loopdo.android.ui.Shell
import app.loopdo.android.ui.Tab
import app.loopdo.android.ui.theme.LoopDoTheme
import app.loopdo.look.Actions
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Txt
import app.loopdo.look.sentence
import kotlinx.coroutines.launch

class MainActivity : androidx.fragment.app.FragmentActivity() {
    companion object {
        /** Open on a tab ("journal" from the journal pop-up's Open app). */
        const val EXTRA_TAB = "tab"
        /** Open the habits tab on one habit's detail (its id). */
        const val EXTRA_HABIT = "habit"
        /** Open one task in the task editor (its id; the widget's task names). */
        const val EXTRA_TASK = "task"
        /** A tracker's key: opens its page (the widget's water row, a tracker's reminder). */
        const val EXTRA_TRACKER = "tracker"
        /** With EXTRA_TAB "journal": open today's writer at once (the journal reminder's Write, M7). */
        const val EXTRA_WRITE = "write"
        /** With EXTRA_TAB "stats": open the weekly review (the Sunday ping's Review, M8). */
        const val EXTRA_REVIEW = "review"
        private const val LOCK_AUTHENTICATORS =
            androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }

    /** Where a launch asked to go (tab, habit, task). Also set by onNewIntent: the app may already be open. */
    private val link = kotlinx.coroutines.flow.MutableStateFlow<Link?>(null)

    /** A link is handed to the signed-in app once: after the app lock it must not open the same writer again (M7 review). */
    fun linkHandedOver(l: Link) { link.compareAndSet(l, null) }

    /** Fingerprint or the phone's PIN/pattern (BiometricPrompt); success opens the app. */
    fun askToUnlock(graph: AppGraph) {
        // The phone can't ask any more (its screen lock was removed): switch the lock off rather than trap the
        // user, who might clear the app's data and lose what isn't uploaded (review of M6).
        if (!canLock()) return noWayToUnlock(graph)
        val prompt = androidx.biometric.BiometricPrompt(
            this, androidx.core.content.ContextCompat.getMainExecutor(this),
            object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) = graph.appLock.unlocked()
                override fun onAuthenticationError(code: Int, message: CharSequence) {
                    if (code == androidx.biometric.BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL || code == androidx.biometric.BiometricPrompt.ERROR_HW_NOT_PRESENT) noWayToUnlock(graph)
                }
            },
        )
        prompt.authenticate(
            androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock loopdo_")
                .setAllowedAuthenticators(LOCK_AUTHENTICATORS)
                .build(),
        )
    }

    private fun noWayToUnlock(graph: AppGraph) {
        graph.appLock.cannotAuthenticate()
        setRecentsScreenshotEnabled(true)
        android.widget.Toast.makeText(this, "The phone has no screen lock any more, so the app lock is off.", android.widget.Toast.LENGTH_LONG).show()
    }

    /** Whether this phone can ask for fingerprint or its screen lock (needed before the switch turns on). */
    fun canLock(): Boolean =
        androidx.biometric.BiometricManager.from(this).canAuthenticate(LOCK_AUTHENTICATORS) == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS

    /** M7: Android's "allow notifications?" prompt; afterwards the reminders are planned again. */
    private val notificationPermission = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        val graph = (application as LoopDoApp).graph
        graph.scope.launch { runCatching { graph.reminders.replan() } }
    }

    /** M9: Android's "save as" for the export ZIP; [onExportFile] gets the place the owner picked. */
    private var onExportFile: ((android.net.Uri) -> Unit)? = null
    private val exportDocument = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let { onExportFile?.invoke(it) }
    }
    fun pickExportFile(today: java.time.LocalDate, onPicked: (android.net.Uri) -> Unit) {
        onExportFile = onPicked
        exportDocument.launch("loopdo-export-$today.zip")
    }

    /** Asks for notifications once ever (M7, spec §5.2); later only the row in Settings offers Android's settings. */
    fun askNotificationsOnce(): Boolean {
        val prefs = getSharedPreferences("reminders-ui", MODE_PRIVATE)
        if (prefs.getBoolean("notif_asked", false) || notificationsAllowed()) return false
        prefs.edit().putBoolean("notif_asked", true).apply()
        notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        return true
    }

    /** Asks once ever for "Unrestricted" battery (owner, 2026-11-19); later only the row in Settings offers it. */
    fun askBatteryOnce(otherAskShowing: Boolean): Boolean {
        val prefs = getSharedPreferences("reminders-ui", MODE_PRIVATE)
        if (!app.loopdo.android.notify.shouldAskBattery(batteryUnrestricted(), prefs.getBoolean("battery_asked", false), otherAskShowing)) return false
        prefs.edit().putBoolean("battery_asked", true).apply()
        runCatching { startActivity(app.loopdo.android.notify.batteryAskIntent(this)) }
        return true
    }

    fun batteryUnrestricted(): Boolean = app.loopdo.android.notify.batteryUnrestricted(this)
    fun openBatteryAsk() { runCatching { startActivity(app.loopdo.android.notify.batteryAskIntent(this)) } }

    fun notificationsAllowed(): Boolean =
        checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED &&
            androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled()

    fun openNotificationSettings() = startActivity(
        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName),
    )

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        link.value = linkOf(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(AndroidColor.TRANSPARENT), SystemBarStyle.dark(AndroidColor.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val graph = (application as LoopDoApp).graph
        if (savedInstanceState == null) link.value = linkOf(intent)
        // With the app lock on, the recents screen shows no picture of the journal (review of M6).
        setRecentsScreenshotEnabled(!graph.appLock.enabled)
        val demo = BuildConfig.DEBUG && intent.getBooleanExtra("demo", false)
        // Debug builds only: `am start ... --ez pinWidget true` asks the launcher to add the widget (the owner confirms).
        if (BuildConfig.DEBUG && intent.getBooleanExtra("pinWidget", false)) {
            getSystemService(android.appwidget.AppWidgetManager::class.java).requestPinAppWidget(
                android.content.ComponentName(this, app.loopdo.android.widget.LoopDoWidgetReceiver::class.java), null, null,
            )
        }
        setContent {
            LoopDoTheme {
                val session by graph.auth.session.collectAsStateWithLifecycle()
                val hasSynced by remember { graph.sync.db.currentStatus.asFlow().map { it.hasSynced } }.collectAsStateWithLifecycle(null)
                val hasSettings by remember { graph.sync.db.hasDaySettings() }.collectAsStateWithLifecycle(false)
                val onboarded by remember { graph.sync.db.isOnboarded() }.collectAsStateWithLifecycle(false)
                val rows by remember { graph.sync.db.localRowCount() }.collectAsStateWithLifecycle(0L)
                if (demo) {
                    DemoApp()
                    return@LoopDoTheme
                }
                val blocked by graph.sync.blocked.collectAsStateWithLifecycle()
                blocked?.let { message ->
                    SwitchRefused(message) { graph.scope.launch { graph.auth.signOut() } }
                    return@LoopDoTheme
                }
                when (startState(session, hasSynced, hasSettings, onboarded)) {
                    StartState.Loading -> Unit // the bare plate for a moment while the saved session loads
                    StartState.SignedOut -> AuthFlow(graph.auth, graph.google)
                    StartState.SyncingFirstTime -> FirstSyncScreen(rows)
                    StartState.NeedsOnboarding -> OnboardingScreen(graph.onboarding, settingsAlreadySaved = hasSettings)
                    StartState.Ready -> {
                        val l by link.collectAsStateWithLifecycle()
                        val locked by graph.appLock.locked.collectAsStateWithLifecycle()
                        // M6: the optional app lock covers the whole signed-in app until fingerprint / PIN.
                        if (locked) app.loopdo.android.lock.LockScreen { askToUnlock(graph) } else SignedInApp(graph, l, this@MainActivity)
                    }
                }
            }
        }
    }
}

/** A launch's destination; [nonce] makes the same link work again later. */
/** [write]: open today's journal writer (the journal reminder's Write, M7). */
data class Link(val tab: Tab?, val habit: String?, val task: String?, val write: Boolean = false, val review: Boolean = false, val tracker: Tracker? = null, val nonce: Long = System.nanoTime())

private fun linkOf(intent: android.content.Intent?): Link? = intent?.let {
    linkFrom(
        it.getStringExtra(MainActivity.EXTRA_TAB), it.getStringExtra(MainActivity.EXTRA_HABIT), it.getStringExtra(MainActivity.EXTRA_TASK),
        it.getBooleanExtra(MainActivity.EXTRA_WRITE, false), it.getBooleanExtra(MainActivity.EXTRA_REVIEW, false),
        it.getStringExtra(MainActivity.EXTRA_TRACKER),
    )
}

/** Where a launch goes; [write] only means something on the journal tab. */
internal fun linkFrom(tabName: String?, habit: String?, task: String?, write: Boolean, review: Boolean = false, tracker: String? = null): Link? {
    val page = Tracker.of(tracker)
    val tab = when {
        habit != null -> Tab.HABITS
        task != null || page != null -> Tab.TODAY
        else -> Tab.entries.firstOrNull { it.name.equals(tabName, ignoreCase = true) }
    }
    return if (tab == null) null else Link(tab, habit, task, write = write && tab == Tab.JOURNAL, review = review && tab == Tab.STATS, tracker = page)
}

@Composable
private fun SignedInApp(graph: AppGraph, link: Link?, activity: MainActivity) {
    var tab by rememberSaveable { mutableStateOf(link?.tab ?: Tab.TODAY) }
    // A link is handed to its tab once; the tab clears it when it has opened it, so switching tabs
    // and coming back doesn't open the same task or habit again.
    var pending by remember { mutableStateOf<Link?>(null) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    // A tab keeps its place (an open editor, a scrolled feed) while another one is looked at.
    val places = rememberSaveableStateHolder()
    /** The pages open over each tab (a tracker, a goal), the last one on top. */
    var over by rememberSaveable { mutableStateOf(hashMapOf<String, ArrayList<String>>()) }
    fun stack(t: Tab, pages: (List<String>) -> List<String>) {
        val was = over[t.name].orEmpty(); val now = pages(was)
        // A page that is left starts afresh the next time.
        (was - now.toSet()).forEach { places.removeState("${t.name}/$it") }
        over = HashMap(over).apply { put(t.name, ArrayList(now)) }
    }
    androidx.compose.runtime.LaunchedEffect(link) { 
        link?.let { l ->
            tab = l.tab ?: tab; stack(tab) { listOfNotNull(l.tracker?.let(LifePlaces::of)) }; if (l.tab == Tab.TODAY) settingsOpen = false
            // A tracker's page is open now, so this link is spent (turning the phone must not open it again).
            if (l.tracker == null) pending = l else activity.linkHandedOver(l)
        }
    }
    // A link is dropped only once its screen has used it: the signed-in app can be built twice on a cold start
    // (M8: a review link opened Today), and after the app lock it must not open the same thing again (M7 review).
    val handled = { pending?.let(activity::linkHandedOver); pending = null }
    val todayVm = viewModel { graph.todayViewModel() }
    val habitsVm = viewModel { graph.habitsViewModel() }
    val tasksVm = viewModel { graph.tasksViewModel() }
    val journalVm = viewModel { graph.journalViewModel() }
    val statsVm = viewModel { graph.statsViewModel() }
    val settingsVm = viewModel { graph.settingsViewModel() }
    val lifeVm = viewModel { graph.lifeViewModel() }
    val lifeUi by lifeVm.state.collectAsStateWithLifecycle()
    val habitsReady by habitsVm.data.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(habitsReady != null) { if (habitsReady != null) habitsVm.giveColors() }
    // M9: today's line about waiting changes, checked every minute, since it appears once something has waited 10 minutes.
    val waiting by remember { graph.dataSafety.waiting() }.collectAsStateWithLifecycle(null)
    var minute by remember { mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); minute++ } }
    val waitingCount = remember(waiting, minute) { waiting?.let { app.loopdo.client.settings.todayMark(it, graph.trustedClock.now().instant) } }
    /** What the activity itself has to say; shown in Settings, where it was asked for. */
    var said by remember { mutableStateOf<Say?>(null) }
    fun tell(text: String, bad: Boolean = false) { said = Say(text, System.nanoTime(), bad) { said = null } }
    var lockOn by remember { mutableStateOf(graph.appLock.enabled) }
    val toggleLock = {
        when {
            lockOn -> { graph.appLock.setEnabled(false); lockOn = false; activity.setRecentsScreenshotEnabled(true); tell("app lock off") }
            activity.canLock() -> { graph.appLock.setEnabled(true); lockOn = true; activity.setRecentsScreenshotEnabled(false); tell("app lock on. it asks after a minute away.") }
            else -> tell("set a screen lock or fingerprint on the phone first.", bad = true)
        }
    }
    // M7: notifications are asked for once, with one line first; if refused, Settings shows a row to Android's settings.
    var notificationsOff by remember { mutableStateOf(!activity.notificationsAllowed()) }
    var batteryUnrestricted by remember { mutableStateOf(activity.batteryUnrestricted()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        notificationsOff = !activity.notificationsAllowed()
        batteryUnrestricted = activity.batteryUnrestricted()
        onPauseOrDispose { }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val asked = activity.askNotificationsOnce()
        if (asked) todayVm.showMessage("loopdo_ reminds you of habits, tasks and the journal.")
        // Owner, 2026-11-19: then (on a later open, never on top of that one) "Unrestricted" battery, once.
        if (activity.askBatteryOnce(otherAskShowing = asked)) todayVm.showMessage("so reminders and the laptop's handover work with the screen off.")
    }
    val exportNow = {
        activity.pickExportFile(todayVm.state.value?.date ?: java.time.LocalDate.now()) { uri ->
            settingsVm.exportTo(
                open = { activity.contentResolver.openOutputStream(uri) },
                discard = { runCatching { android.provider.DocumentsContract.deleteDocument(activity.contentResolver, uri) } },
            )
        }
    }
    val signOut = { graph.scope.launch { graph.auth.signOut().onFailure { tell(it.message ?: "couldn't sign out. try again.", bad = true) } }; Unit }
    // M9: an account waiting to be deleted shows only this, on every phone.
    val deleting by settingsVm.deleting.collectAsStateWithLifecycle()
    deleting?.let { d ->
        val message by settingsVm.message.collectAsStateWithLifecycle()
        return app.loopdo.android.settings.DeletingPage(d, message ?: said?.text, onKeep = { settingsVm.keepAccount() }, onExport = exportNow, onSignOut = signOut)
    }
    val go = { t: Tab ->
        // The tab you are on goes back a step, like Back, so an editor still asks before it drops anything.
        if (t != tab) tab = t else if (activity.onBackPressedDispatcher.hasEnabledCallbacks()) activity.onBackPressedDispatcher.onBackPressed()
    }
    val ways = remember {
        LifeWays(
            goal = { id -> stack(tab) { it + LifePlaces.goal(id) } }, tracker = { t -> stack(tab) { it + LifePlaces.of(t) } },
            habit = { stack(Tab.HABITS) { emptyList() }; pending = Link(Tab.HABITS, it, null); tab = Tab.HABITS },
            task = { stack(Tab.TODAY) { emptyList() }; settingsOpen = false; pending = Link(Tab.TODAY, null, it); tab = Tab.TODAY },
            tickHabit = { tapHabit(it, todayVm) }, tickTask = { todayVm.toggleTask(it) },
        )
    }
    val lifeSnack by lifeVm.snack.collectAsStateWithLifecycle(); val habitSnack by habitsVm.message.collectAsStateWithLifecycle(); val todaySnack by todayVm.snack.collectAsStateWithLifecycle()
    val lifeSay = lifeSnack?.let { s -> Say(s.text, s.id, s.bad, s.undo?.let { { lifeVm.undo(s) } }) { lifeVm.dismissSnack(s.id) } }
    val habitSay = habitSnack?.let(habitsVm::say)
    Shell(tab, go) {
        places.SaveableStateProvider(tab.name) {
            val top = over[tab.name].orEmpty().lastOrNull()
            val lifeState = androidx.compose.runtime.key(top) { rememberLifeState() }
            val life = lifeUi?.let { LifeScope(it, lifeVm, lifeState, ways) }
            if (top != null) {
                // A habit ticked in a goal's graph speaks here too.
                val say = listOfNotNull(lifeSay, habitSay, todaySnack?.let { s -> Say(s.text, s.id, s.bad, s.undo?.let { { todayVm.undo(s) } }) { todayVm.dismissSnack(s.id) } }).maxByOrNull { it.id }
                if (life != null) places.SaveableStateProvider("${tab.name}/$top") { LifePlace(life, top, say) { stack(tab) { it.dropLast(1) } } }
            } else places.SaveableStateProvider("${tab.name}/") { when (tab) { // so the tab is as it was when the page over it closes
                Tab.TODAY -> if (settingsOpen) app.loopdo.android.settings.SettingsPages(
                    settingsVm,
                    app.loopdo.android.settings.SettingsHost(
                        lockOn = lockOn, onToggleLock = toggleLock,
                        notificationsOff = notificationsOff, onAllowNotifications = { activity.openNotificationSettings() },
                        batteryUnrestricted = batteryUnrestricted, onAllowBattery = { activity.openBatteryAsk() },
                        onSignOut = signOut, onExport = exportNow, said = said,
                    ),
                    life, lifeSay, onClose = { settingsOpen = false },
                ) else TodayScreen(
                    todayVm, tasksVm, pending?.task?.let { app.loopdo.android.today.OpenTask(it, pending!!.nonce) }, handled, waitingCount,
                    onHabit = { pending = Link(Tab.HABITS, it, null); tab = Tab.HABITS }, onTasks = { tab = Tab.TASKS }, onSettings = { settingsOpen = true },
                    life = life, onPower = { habitsVm.power(it) }, other = listOfNotNull(lifeSay, habitSay).maxByOrNull { it.id },
                )
                Tab.TASKS -> app.loopdo.android.tasks.TasksTab(todayVm, tasksVm)
                Tab.HABITS -> app.loopdo.android.habits.HabitsTab(habitsVm, pending?.habit, pending?.nonce ?: 0L, life, lifeSay, { stack(tab) { it + LifePlaces.NEW } }) { handled() }
                Tab.JOURNAL -> app.loopdo.android.journal.JournalTab(journalVm, openWriter = pending?.write == true) { handled() }
                Tab.STATS -> app.loopdo.android.stats.StatsTab(statsVm, openReview = pending?.review == true, life, lifeSay) { handled() }
            } }
            life?.let { app.loopdo.android.ui.InPageLight { it.LifeSheets() } }
        }
    }
}

/** Debug-only look check: the mockup's sample day, no data access. */
@Composable
private fun DemoApp() {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    Shell(tab, { tab = it }) {
        if (tab == Tab.TODAY) app.loopdo.android.today.TodayContent(
            remember { app.loopdo.client.today.demoToday() }, remember { app.loopdo.client.today.demoLine() }, null, app.loopdo.client.today.DemoUi, app.loopdo.android.today.TodayLinks(), elsewhere = 6,
        ) else Page({ Heading(tab.label) }) { Note("The demo shows Today only.") }
    }
}

/**
 * A different account signed in while the previous one still has changes the server hasn't got.
 * Nothing of the previous account is shown or uploaded under the new one; it waits until that
 * account signs in again and syncs (review finding I1).
 */
@Composable
private fun SwitchRefused(message: String, onSignOut: () -> Unit) = Bare(center = true) {
    Mark()
    Txt(message.sentence(), Modifier.padding(top = 10.dp), color = Look.hot)
    Actions { Key("Sign out", kind = Kind.PALE, onClick = onSignOut) }
}
