package app.loopdo.desktop.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import app.loopdo.client.journal.DayView
import app.loopdo.client.journal.JournalModel
import app.loopdo.client.popup.journalDateToOpen
import app.loopdo.client.today.short
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Look
import app.loopdo.look.opens
import app.loopdo.look.sunk
import app.loopdo.client.journal.LogItem
import app.loopdo.look.MoodKeys
import app.loopdo.look.Note
import app.loopdo.look.Odometer
import app.loopdo.look.RoundKey
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.focusRing
import app.loopdo.look.sentence
import app.loopdo.look.type
import app.loopdo.screens.DayHead
import app.loopdo.screens.DayLogView
import app.loopdo.screens.JournalMonth
import app.loopdo.screens.LogHands
import app.loopdo.screens.stamp
import java.io.File
import java.net.URI
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** The writer's day: today, or the day an unsent line was started before the day ended (the phone pop-up's rule). */
fun writerDate(today: LocalDate, ui: WriterUi): LocalDate = journalDateToOpen(today, ui.draftDates())

/** The feed on the left, the month and the writer on the right. [day] = one day picked from the month, null = all of them. */
@Composable
fun JournalPane(m: JournalModel, ui: WriterUi, hands: LogHands, day: LocalDate?, onDay: (LocalDate?) -> Unit, writer: @Composable () -> Unit) {
    val today = m.today.date
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    Page({
        PageTop("Journal", day?.let { it.short() + if (it.year != today.year) " ${it.year}" else "" } ?: "Every day, newest first") {
            if (day != null) Key("All days") { onDay(null) }
            Odometer(m.streak.toString(), 0); Txt(if (m.streak == 1) "day" else "days", style = type.meta)
        }
    }) {
        Pocket(1.35f, scroll = null) {
            val days = if (day == null) m.feed else (m.feed + m.today).filter { it.date == day }.take(1)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 15.dp, bottom = 6.dp)) {
                if (days.isEmpty()) item { Note(if (day == null) "Nothing written yet. Your first line goes in at the right." else "Nothing written on this day.") }
                items(days, key = { it.date.toString() }) { d -> Day(d, today, hands) }
            }
        }
        Pocket(1f) {
            JournalMonth(m, month, { month = it }) { onDay(it) }
            m.onThisDay.forEachIndexed { i, d -> OnceBox(d, first = i == 0) { onDay(d.date) } }
            Label("Write", today.short())
            MoodKeys(m.today.mood, Modifier.padding(bottom = 16.dp)) { ui.setMood(today, it) }
            writer()
            Note("Enter saves. You can drop photos here, up to 4 a day.", Modifier.padding(top = 11.dp))
        }
    }
}

/** "On this day": the same date in an earlier year. A click opens it. */
@Composable
private fun OnceBox(d: DayView, first: Boolean, onOpen: () -> Unit) {
    val words = d.blocks.flatMap { it.items }.filterIsInstance<LogItem.Line>().firstOrNull()?.line?.text ?: "Only photos"
    Label(if (first) "On this day" else "And before", "${d.date.year}")
    Txt(words, Modifier.fillMaxWidth().sunk(12.dp).opens("Open this day", onClick = onOpen).padding(horizontal = 15.dp, vertical = 13.dp), type.small, Look.ink, maxLines = 4)
}

@Composable
private fun Day(d: DayView, today: LocalDate, hands: LogHands) = Column(Modifier.padding(bottom = 22.dp)) { DayHead(d, today, hands); DayLogView(d, hands) }

/**
 * The writer: Enter saves the line with the time of now, Shift + Enter makes a new one; photos by the key or dropped on
 * it. Its words live in the drafts it shares with quick add. After the day end it stays on the day an unsent line was
 * started ([date] before [today]) and saves it there.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun Writer(date: LocalDate, today: LocalDate, now: LocalTime, ui: WriterUi, pickPhoto: () -> File?, focus: FocusRequester = remember { FocusRequester() }) {
    var text by remember(date) { mutableStateOf(ui.draftFor(date)) }
    // Quick add writes to the same drafts: follow its changes (our own read back equal, so they change nothing).
    LaunchedEffect(date) { ui.draftVersion.collect { text = ui.draftFor(date) } }
    val earlier = date != today
    var error by remember(date) { mutableStateOf<String?>(null) }
    var dropping by remember { mutableStateOf(false) }
    val save = { if (text.isNotBlank()) ui.addLines(date, text, { text = ""; error = null }, { error = it }, earlier) }
    val onDate by rememberUpdatedState(date)
    val drop = remember {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) { dropping = true }
            override fun onExited(event: DragAndDropEvent) { dropping = false }
            override fun onEnded(event: DragAndDropEvent) { dropping = false }
            override fun onDrop(event: DragAndDropEvent): Boolean {
                dropping = false
                val files = (event.dragData() as? DragData.FilesList)?.readFiles().orEmpty().map { File(URI(it)) }
                files.take(4).forEach { ui.addPhoto(onDate, it) }
                return files.isNotEmpty()
            }
        }
    }
    Column(Modifier.fillMaxWidth().dragAndDropTarget(shouldStartDragAndDrop = { it.dragData() is DragData.FilesList }, target = drop)) {
        if (earlier) Note("Not saved before ${date.short()} ended. Enter saves it on that day.", Modifier.padding(start = 4.dp, bottom = 8.dp), Look.amber)
        error?.let { Note(it.sentence(), Modifier.padding(start = 4.dp, bottom = 8.dp), Look.hot) }
        Well(
            text, { text = it; error = null; ui.keepDraft(date, it, earlier) }, if (dropping) "Drop it here" else "What's happening?", Modifier.focusRing(dropping, 12.dp), Modifier.focusRequester(focus),
            label = "Write in the journal", grow = 5, onDone = save,
            before = { if (!earlier) Txt(now.stamp(), style = type.meta) },
            after = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundKey(Icons.photo, "Add a photo", flat = true) { pickPhoto()?.let { ui.addPhoto(date, it) } }
                    if (text.isNotBlank()) Key("Save", Modifier.padding(3.dp), Kind.PALE, onClick = save)
                }
            },
        )
    }
}
