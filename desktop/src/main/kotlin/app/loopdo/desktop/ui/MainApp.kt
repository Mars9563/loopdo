package app.loopdo.desktop.ui

import androidx.compose.runtime.saveable.rememberSaveable
import app.loopdo.shared.habit.nextHabitColor
import app.loopdo.screens.tapHabit
import app.loopdo.screens.HabitWays
import app.loopdo.screens.life.LifeSheets
import app.loopdo.screens.life.LifeWays
import app.loopdo.screens.life.LifeState
import app.loopdo.screens.life.LifeScope
import app.loopdo.client.life.Feed
import app.loopdo.client.life.LifeViewModel
import app.loopdo.screens.AdminActions
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.loopdo.client.habits.editorStart
import app.loopdo.client.journal.DayView
import app.loopdo.client.journal.LogItem
import app.loopdo.client.log.logW
import app.loopdo.client.stats.PickItem
import app.loopdo.client.tasks.ListInfo
import app.loopdo.client.tasks.TaskView
import app.loopdo.client.tasks.TasksViewModel
import app.loopdo.client.tasks.repeatingRows
import app.loopdo.client.today.countdown
import app.loopdo.client.today.lateName
import app.loopdo.desktop.DesktopGraph
import app.loopdo.look.Confirm
import app.loopdo.look.Icons
import app.loopdo.look.RoundKey
import app.loopdo.look.Sheet
import app.loopdo.look.Spot
import app.loopdo.look.Txt
import app.loopdo.look.Typing
import app.loopdo.look.sheetsOpen
import app.loopdo.look.sunk
import app.loopdo.look.type
import app.loopdo.screens.HabitBinding
import app.loopdo.screens.HabitEditor
import app.loopdo.screens.LocalPhotos
import app.loopdo.screens.LogSheets
import app.loopdo.screens.TaskBinding
import app.loopdo.screens.TaskEditor
import app.loopdo.screens.TaskEditorUi
import app.loopdo.screens.TaskMenu
import app.loopdo.screens.count
import app.loopdo.screens.habitListUi
import app.loopdo.screens.rememberLogHands
import app.loopdo.screens.storedTask
import app.loopdo.shared.remind.ReminderPrefs
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** The signed-in app: the rail, its places, and what opens over them. */
@Composable
fun MainApp(g: DesktopGraph) {
    val today = remember { g.todayViewModel() }
    val journal = remember { g.journalViewModel() }
    val habits = remember { g.habitsViewModel() }
    val tasks = remember { g.tasksViewModel() }
    val stats = remember { g.statsViewModel() }
    val lifeVm = remember { g.lifeViewModel() }
    val scope = rememberCoroutineScope()

    val model by today.state.collectAsState()
    val line by today.dayLine.collectAsState()
    val page by today.page.collectAsState()
    val jm by journal.state.collectAsState()
    val hdata by habits.data.collectAsState()
    val lists by tasks.lists.collectAsState()
    val templates by tasks.templates.collectAsState()
    val review by stats.review.collectAsState()
    val lifeUi by lifeVm.state.collectAsState()

    var place by remember { mutableStateOf(Place.TODAY) }
    /** The open goal: its id, "year:books", or null = the list with the first chain. */
    var goalOpen by remember { mutableStateOf<String?>(null) }
    var habitPick by remember { mutableStateOf<String?>(null) }
    /** null = closed, "" = new, else the habit's id. */
    var habitEditor by remember { mutableStateOf<String?>(null) }
    /** null = closed, "" = new, else the task's id: beside the lists on Tasks, a side panel on Today. */
    var taskEditor by remember { mutableStateOf<String?>(null) }
    var taskView by remember { mutableStateOf<TaskView>(TaskView.All) }
    var menu by remember { mutableStateOf<String?>(null) }
    var journalDay by remember { mutableStateOf<LocalDate?>(null) }
    /** Moves when `w` asks for the writer. */
    var writeAsked by remember { mutableStateOf(0) }
    /** The open task has words that aren't saved; [pending] = where the user wanted to go meanwhile. */
    var dirty by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }

    val taskKeys = remember { TasksKeys() }
    val hands = rememberLogHands()
    val journalUi = remember { JournalBinding(journal, g.photoDir, g.popupDrafts, g.drafts) }
    val photos = remember { DeskPhotos { id, path -> journal.photo(id, path) } }
    val writerFocus = remember { FocusRequester() }
    val rootFocus = remember { FocusRequester() }
    val taskUi = remember { newTaskBinding(g, tasks, scope) }
    val paneUi = remember { ListsBinding(tasks) }

    fun closeTask() { taskEditor = null; dirty = false }
    /** Runs [go], unless that would drop typed words: then it asks first. */
    fun leaving(go: () -> Unit) { if (taskEditor != null && dirty) pending = { closeTask(); go() } else go() }
    /** The rail without what isn't tracked. */
    val places = Place.entries.filter { p -> p.tracker == null || lifeUi?.life?.prefs?.on(p.tracker) != false }
    fun goTo(p: Place) = leaving { if (p != place) { closeTask(); journalDay = null }; place = p }
    fun openTask(id: String) { if (id != taskEditor) leaving { dirty = false; taskEditor = id } }
    fun write() = leaving { closeTask(); place = Place.JOURNAL; writeAsked++ }
    fun onChar(c: Char) {
        when (c) {
            'n' -> if (place == Place.TASKS) openTask("") else { goTo(Place.TODAY); openTask("") }
            'w' -> write()
            'r' -> if (place == Place.TASKS) taskKeys.rename(taskView)
            '\b' -> if (place == Place.TASKS) taskKeys.delete(taskView)
            else -> placeForKey(c)?.takeIf { it in places }?.let { goTo(it) }
        }
    }
    val escOpen = (taskEditor != null && place == Place.TASKS) || (place == Place.STATS && review != null) || (place == Place.JOURNAL && journalDay != null)
    fun esc() = when {
        taskEditor != null -> leaving { closeTask() }
        place == Place.STATS -> stats.closeReview()
        else -> journalDay = null
    }

    val sheets = sheetsOpen()
    LaunchedEffect(place, sheets, taskEditor) { if (!sheets && !Typing.active && taskEditor == null) runCatching { rootFocus.requestFocus() } }
    LaunchedEffect(place) { if (place != Place.STATS) stats.closeReview() }
    LaunchedEffect(writeAsked) { if (writeAsked > 0) { delay(80); runCatching { writerFocus.requestFocus() } } }
    val lastWord by rememberUpdatedState { e: androidx.compose.ui.input.key.KeyEvent ->
        if (sheets || g.pinLock.needed.value) false else if (escOpen && e.isEsc) { esc(); true } else letter(e, false, ::onChar)
    }
    DisposableEffect(Unit) { WindowKeys.handler = { lastWord(it) }; onDispose { WindowKeys.handler = null } }

    LaunchedEffect(hdata != null) { if (hdata != null) habits.giveColors() }
    val lifeState = remember(place) { LifeState() }
    val ways = remember {
        LifeWays(
            goal = { goalOpen = it; goTo(Place.GOALS) }, tracker = { t -> goTo(Place.entries.first { it.tracker == t }) }, habit = { habitPick = it; goTo(Place.HABITS) },
            task = { id -> goTo(Place.TASKS); openTask(id) }, tickHabit = { tapHabit(it, today) }, tickTask = { today.toggleTask(it) },
        )
    }
    val life = lifeUi?.let { LifeScope(it, lifeVm, lifeState, ways) }
    val wanted by g.openTracker.collectAsState()
    LaunchedEffect(wanted) { wanted?.let { ways.tracker(it); g.openTracker.value = null } }
    val asked by g.openPlace.collectAsState()
    LaunchedEffect(asked) {
        val p = asked ?: return@LaunchedEffect; g.openPlace.value = null
        val id = p.substringAfter(':', "")
        when (p.substringBefore(':')) {
            "habit" -> ways.habit(id); "task" -> ways.task(id); "goal" -> ways.goal(id); "year" -> ways.goal(p)
            "tasks" -> goTo(Place.TASKS); "goals" -> { goalOpen = null; goTo(Place.GOALS) }; "journal" -> goTo(Place.JOURNAL); "habits" -> goTo(Place.HABITS); "today" -> goTo(Place.TODAY)
            else -> app.loopdo.shared.life.Tracker.entries.firstOrNull { it.key == p }?.let(ways.tracker)
        }
    }

    val writer = @Composable {
        jm?.let { j ->
            val v by journalUi.draftVersion.collectAsState()
            val on = remember(v, j.today.date) { writerDate(j.today.date, journalUi) }
            Writer(on, j.today.date, j.now, journalUi, ::pickPhotoFile, writerFocus)
        }
        Unit
    }
    CompositionLocalProvider(LocalPhotos provides photos) {
        Box(Modifier.fillMaxSize().sheetEsc(escOpen) { esc() }.rootKeys(rootFocus, blocked = false) { onChar(it) }) {
            Shell(place, { goTo(it) }, saved(g), left = model?.takeIf { place != Place.TODAY }?.let { it.endsIn.countdown() + " left today" }, places = places,
                railExtra = { if (place == Place.JOURNAL) jm?.let { j -> j.onThisDay.firstOrNull()?.let { d -> OnceBox(d) { journalDay = d.date } } } }) {
                when (place) {
                    Place.TODAY -> model?.let { m ->
                        TodayPane(
                            m, line, today, TodayLinks(
                                onHabit = { habitPick = it; goTo(Place.HABITS) }, onTask = { openTask(it) }, onMenu = { menu = it.id }, onTasks = { taskView = TaskView.All; goTo(Place.TASKS) }, onAdd = { openTask("") }, onPower = { habits.power(it) },
                            ),
                            elsewhere = page?.let { it.upcoming.size + it.noDate.size } ?: 0, journal = jm?.today, hands = hands, onMood = { mood -> jm?.let { journalUi.setMood(it.today.date, mood) } }, life = life, writer = writer,
                        )
                        life?.LifeSheets()
                    }
                    Place.HABITS -> hdata?.let { d -> HabitsPane(d, habitPick, remember { habitListUi(habits) }, { habitPick = it }, { habitEditor = "" }, ways = { id ->
                        HabitWays(lifeUi?.goals?.fedBy(Feed.OfHabit(id)).orEmpty().map { it.id to it.title }, ways.goal) { until -> habits.offUntil(UUID.fromString(id), until) }
                    }) { habitEditor = it } }
                    Place.GOALS -> life?.let { GoalsPane(it, goalOpen) { goalOpen = null } }
                    Place.WATER, Place.SLEEP, Place.FOOD, Place.LIBRARY, Place.MONEY -> life?.let { LifePane(it, place.tracker!!) }
                    Place.TASKS -> page?.let { p ->
                        val v = p.valid(taskView)
                        TasksPane(p, v, { nv -> leaving { closeTask(); taskView = nv } }, today, paneUi, taskKeys, repeatingRows(templates, p.today), taskEditor, { openTask(it) }, { menu = it.id }, { openTask("") },
                            editor = taskEditor?.let { id -> { OpenTask(id, tasks, lists, p.today, taskUi, (v as? TaskView.OneList)?.id, { dirty = it }, { esc() }, ::closeTask) } })
                    }
                    Place.JOURNAL -> jm?.let { JournalPane(it, journalUi, hands, journalDay, { d -> journalDay = d }, writer) }
                    Place.STATS -> StatsPlace(g, stats, life)
                    Place.SETTINGS -> SettingsPlace(g, life)
                }
            }
            Messages(today, journal, habits, tasks, stats, lifeVm, above = if (place == Place.TODAY) 83.dp else 0.dp)
        }

        // What lies over the place.
        val openId = taskEditor
        if (place == Place.TODAY && openId != null) model?.let { m ->
            Sheet("Task", { leaving { closeTask() } }, Spot.SIDE, 496.dp) { OpenTask(openId, tasks, lists, m.date, taskUi, null, { dirty = it }, { leaving { closeTask() } }, ::closeTask) }
        }
        val editing = habitEditor
        if (editing != null) hdata?.let { d ->
            val row = editing.takeIf { it.isNotEmpty() }?.let(d::habit)
            val close = { habitEditor = null }
            Sheet(if (row == null) "New habit" else "Edit habit", close, Spot.SIDE, 496.dp) {
                PanelTop(if (row == null) "New habit" else "Edit habit", null, close)
                val live = row?.let { editorStart(it, d.schedules, d.logs, d.today) }
                // What it opened with stays while typing; the pause shows as it is now.
                val start = remember(editing) { live }
                HabitEditor(start, d.today, remember(editing) { HabitBinding(habits, row?.id?.let(UUID::fromString), { habitPick = it.toString() }, close) }, d.colors[editing] ?: nextHabitColor(d.colors.values.toList()), close)
            }
        }
        jm?.let { LogSheets(hands, it, journalUi) }
        menu?.let { id -> page?.let { p ->
            (p.late + p.dueToday + p.upcoming.filter { !it.series }.map { it.item } + p.noDate + p.done).firstOrNull { it.id == id }
                ?.let { t -> TaskMenu(t, p.today, lists, tasks, onEdit = { openTask(t.id) }) { menu = null } }
        } }
        pending?.let { go -> Confirm("Leave without saving?", "What you changed here isn't saved yet.", "Leave", { pending = null; go() }) { pending = null } }
    }
}

/** A side panel's title and the key that closes it. */
@Composable
private fun PanelTop(title: String, late: String?, onClose: () -> Unit) = Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Txt(title, Modifier.weight(1f), type.h2)
    late?.let { Txt(it, style = type.meta, color = app.loopdo.look.Look.hot) }
    RoundKey(Icons.x, "Close", flat = true, onClick = onClose)
}

/** The task editor for [id] ("" = a new task), once its row is read. [onClose] = the close key (asks when something typed isn't saved); [onDone] = it was saved or is gone. */
@Composable
private fun OpenTask(id: String, tasks: TasksViewModel, lists: List<ListInfo>, today: LocalDate, ui: TaskEditorUi, startList: String?, onDirty: (Boolean) -> Unit, onClose: () -> Unit, onDone: () -> Unit) = key(id) {
    if (id.isEmpty()) Column { PanelTop("New task", null, onClose); TaskEditor(null, null, emptyList(), lists, today, ui, startList = startList, onDirty = onDirty, onClose = onDone) }
    else storedTask(tasks, id, onDone)?.let { t ->
        Column {
            PanelTop(if (t.detail.isTemplate) "Repeating task" else "Edit task", t.lateSince(today)?.let { "Late since ${it.lateName(today)}" }, onClose)
            TaskEditor(t.detail, t.rule, t.steps, lists, today, ui, t.stopped, onDirty = onDirty, seriesSkip = t.skip, onClose = onDone)
        }
    }
}

/** A new task keeps its notes, list and repeat, and a refusal shows in the editor. */
private fun newTaskBinding(g: DesktopGraph, tasks: TasksViewModel, scope: kotlinx.coroutines.CoroutineScope) = TaskBinding(tasks) { d, ok, err ->
    scope.launch {
        try { g.taskActions.saveTask(null, d); ok() }
        catch (e: IllegalArgumentException) { err(e.message ?: "that didn't work.") }
        catch (e: IllegalStateException) { if (e is CancellationException) throw e; err(e.message ?: "that didn't work.") }
        catch (e: Exception) { logW("loopdo_tasks", "new task failed", e); err("couldn't save that. try again.") }
    }
}

private class ListsBinding(private val tasks: TasksViewModel) : TasksPaneUi {
    override fun addTo(listId: String?, title: String, onDone: () -> Unit, onError: () -> Unit) { tasks.addTo(listId, title, onDone) { onError(); tasks.showMessage(it) } }
    override fun newList(name: String, onMade: (String) -> Unit, onError: (String) -> Unit) = tasks.newList(name, onMade, onError)
    override fun rename(id: String, name: String, onDone: () -> Unit, onError: (String) -> Unit) { tasks.saveList(id, name, onDone, onError) }
    override fun delete(id: String) { tasks.deleteList(id) {} }
}

/** The newest message of any part of the app; each goes by its own clock. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.Messages(
    today: app.loopdo.client.today.TodayViewModel, journal: app.loopdo.client.journal.JournalViewModel, habits: app.loopdo.client.habits.HabitsViewModel, tasks: TasksViewModel, stats: app.loopdo.client.stats.StatsViewModel, life: LifeViewModel, above: androidx.compose.ui.unit.Dp,
) {
    val a by today.snack.collectAsState(); val b by journal.snack.collectAsState(); val c by habits.message.collectAsState(); val d by tasks.message.collectAsState(); val e by stats.message.collectAsState(); val f by life.snack.collectAsState()
    Message(listOfNotNull(
        a?.let { s -> Said(s.text, s.id, s.bad, s.undo?.let { { today.undo(s) } }) { today.dismissSnack(s.id) } },
        b?.let { s -> Said(s.text, s.id, s.bad) { journal.dismiss(s.id) } }, c?.let { s -> Said(s.text, s.id, s.bad, s.undo?.let { { habits.undo(s) } }) { habits.dismiss(s.id) } }, f?.let { s -> Said(s.text, s.id, s.bad, s.undo?.let { { life.undo(s) } }) { life.dismissSnack(s.id) } },
        d?.let { s -> Said(s.text, s.id, s.bad) { tasks.dismiss(s.id) } },
    ).maxByOrNull { it.id } ?: e?.let { Said(it, it.hashCode().toLong(), bad = true) { stats.dismissMessage() } }, above)
}

@Composable
private fun StatsPlace(g: DesktopGraph, vm: app.loopdo.client.stats.StatsViewModel, life: LifeScope?) {
    var month by rememberSaveable { mutableStateOf(false) }
    val stats by vm.stats.collectAsState()
    val review by vm.review.collectAsState()
    val thisWeek by remember { g.thisWeek() }.collectAsState(null)
    val act = remember { object : StatsActions, ReviewActions {
        override fun show(what: String?) = vm.show(what)
        override fun shiftYear(by: Int) = vm.shiftYear(by)
        override fun setLast30(on: Boolean) = vm.setLast30(on)
        override fun openReview() = vm.openReview()
        override fun page(by: Int) = vm.page(by)
        override fun close() = vm.closeReview()
        override fun addFocus(item: PickItem, goal: Int?) { vm.addFocus(item, goal) }
        override fun removeFocus(id: String) { vm.removeFocus(id) }
    } }
    review?.let { ReviewPane(it, act) } ?: stats?.let { s -> if (month && life != null) MonthPane(life, s.input) { month = false } else StatsPane(s, thisWeek, act) { month = true } }
}

/** Whether everything reached the server, and when; or how much still waits. */
@Composable
fun saved(g: DesktopGraph): Saved {
    val queue by remember { g.sync.db.watch("SELECT count(*) FROM ps_crud") { it.getLong(0) ?: 0L } }.collectAsState(emptyList())
    val st by remember { g.sync.db.currentStatus.asFlow() }.collectAsState(g.sync.db.currentStatus)
    val waiting = queue.firstOrNull() ?: 0L
    val ago = st.lastSyncedAt?.let { Duration.between(Instant.ofEpochMilli(it.toEpochMilliseconds()), Instant.now()).toMinutes() }
    return when {
        waiting > 0 -> Saved("${count(waiting.toInt(), "change")} waiting", if (st.connected) "uploading" else "no connection", ok = false)
        ago == null -> Saved("All saved")
        ago < 1 -> Saved("All saved", "just now")
        ago < 60 -> Saved("All saved", "$ago min ago")
        else -> Saved("All saved", "${ago / 60}h ago")
    }
}

/** The rail's "On this day": the same date in an earlier year. A click opens it. */
@Composable
private fun OnceBox(d: DayView, onOpen: () -> Unit) {
    val first = d.blocks.flatMap { it.items }.filterIsInstance<LogItem.Line>().firstOrNull()?.line?.text ?: return
    Column(Modifier.fillMaxWidth().padding(top = 6.dp).sunk(12.dp).combinedClickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Open this day", onClick = onOpen).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Txt("On this day, ${d.date.year}", Modifier.padding(bottom = 3.dp), type.tiny)
        Txt(first, style = type.meta, color = app.loopdo.look.Look.ink, maxLines = 5)
    }
}

/** Quick add opens only when the main app would show its screens (D3 review): signed in, not blocked on another
 *  account's unsent changes, and with day settings (else "today" can't be worked out). Otherwise the main window shows. */
fun quickAllowed(signedIn: Boolean, blocked: String?, hasSettings: Boolean): Boolean = signedIn && blocked == null && hasSettings

/** The settings with this laptop's own state: the shared view model, reminders here, autostart, the pin lock and sign-out. */
@Composable
private fun SettingsPlace(g: DesktopGraph, life: LifeScope?) {
    val vm = remember { g.settingsViewModel() }
    val ui by vm.state.collectAsState()
    val pingsOn = g.pings?.on?.collectAsState()?.value ?: false
    var autostartOn by remember { mutableStateOf(g.autostart.on) }
    var pinOn by remember { mutableStateOf(g.pinLock.isSet) }
    val scope = rememberCoroutineScope()
    val email = remember { runCatching { g.supabase.auth.currentUserOrNull()?.email }.getOrNull() ?: "This account" }
    var said by remember { mutableStateOf<Said?>(null) }
    fun say(text: String, bad: Boolean = false) { said = Said(text, System.nanoTime(), bad) { said = null } }
    val act = remember {
        object : SettingsActions {
            override fun rename(name: String) { vm.setName(name) }
            override fun setPrefs(p: ReminderPrefs) { vm.setPrefs(p) }
            override fun setPings(on: Boolean) { g.pings?.enabled = on }
            override fun setAutostart(on: Boolean) { runCatching { g.autostart.set(on) }.onFailure { say("couldn't change that. try again.", bad = true) }; autostartOn = g.autostart.on }
            override fun setPin(pin: String) { g.pinLock.set(pin); pinOn = true; say("the pin lock is on. it asks after an hour away.") }
            override fun checkPin(pin: String) = g.pinLock.check(pin)
            override fun clearPin() { g.pinLock.clear(); pinOn = false; say("the pin lock is off.") }
            override fun signOut() { scope.launch { g.signOut().onFailure { say("signing out needs the internet. nothing changed; try again when you're online.", bad = true) } } }
        }
    }
    val admin = remember { AdminActions({ vm.setSignups(it) }, { vm.invite(it) }, { vm.uninvite(it) }) { vm.refreshAdmin() } }
    LaunchedEffect(Unit) { vm.refreshAdmin() }
    Box(Modifier.fillMaxSize()) { ui?.let { SettingsPane(it, LaptopSettings(pingsOn, autostartOn, pinOn, email), act, admin, life) }; life?.LifeSheets(); Message(said) }
}
