package app.loopdo.android.journal

import android.graphics.ImageDecoder
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.loopdo.android.ui.Gap
import app.loopdo.android.ui.Heading
import app.loopdo.android.ui.Page
import app.loopdo.android.ui.Say
import app.loopdo.client.journal.JournalViewModel
import app.loopdo.client.journal.canAddPhoto
import app.loopdo.client.today.short
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Look
import app.loopdo.look.MoodKeys
import app.loopdo.look.Note
import app.loopdo.look.Odometer
import app.loopdo.look.RoundKey
import app.loopdo.look.Selector
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.sentence
import app.loopdo.look.type
import app.loopdo.screens.DayHead
import app.loopdo.screens.DayLogView
import app.loopdo.screens.JournalMonth
import app.loopdo.screens.JournalUi
import app.loopdo.screens.LocalPhotos
import app.loopdo.screens.LogSheets
import app.loopdo.screens.OnThisDay
import app.loopdo.screens.rememberLogHands
import app.loopdo.screens.stamp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

class JournalBinding(private val vm: JournalViewModel) : JournalUi {
    override fun setMood(date: LocalDate, mood: Int?) = vm.setMood(date, mood)
    override fun editLine(date: LocalDate, id: String, text: String, onSaved: () -> Unit, onError: (String) -> Unit) = vm.editLine(date, id, text, onSaved, onError)
    override fun deleteLine(date: LocalDate, id: String) = vm.deleteLine(date, id)
    override fun deletePhoto(id: String) = vm.deletePhoto(id)
}

/** The journal: Today, the whole Feed, or a month. [openWriter]: put the cursor in the writer (the journal reminder's Write). */
@Composable
fun JournalTab(vm: JournalViewModel, openWriter: Boolean, onWriterOpened: () -> Unit) {
    val model by vm.state.collectAsStateWithLifecycle()
    val snack by vm.snack.collectAsStateWithLifecycle()
    var view by rememberSaveable { mutableStateOf("today") }
    var month by rememberSaveable { mutableStateOf<String?>(null) }
    /** A day opened from the month. */
    var day by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var camera by rememberSaveable { mutableStateOf<String?>(null) }
    var typing by remember { mutableStateOf(false) }
    val hands = rememberLogHands()
    val ui = remember(vm) { JournalBinding(vm) }
    val photos = remember(vm) { PhonePhotos(vm) }
    val scroll = rememberScrollState()
    val feed = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val ctx = LocalContext.current
    val m = model ?: return Page({ Heading("Journal", " ") }) {}
    val today = m.today.date
    // The writer's line lives in the shared draft store (also the widget pop-up's), so it survives a tab switch, the app
    // lock and a restart. Read again on every return: the pop-up may have saved or changed it meanwhile.
    var draft by remember(today) { mutableStateOf(vm.draftFor(today)) }
    LifecycleResumeEffect(today) { draft = vm.draftFor(today); onPauseOrDispose { } }
    LaunchedEffect(openWriter) { if (openWriter) { view = "today"; day = null; onWriterOpened(); kotlinx.coroutines.delay(150); runCatching { focus.requestFocus() }; keyboard?.show() } }

    fun add(source: () -> ImageDecoder.Source, afterSaved: () -> Unit = {}) {
        val id = UUID.randomUUID()
        vm.addPhoto(today, afterSaved) { compress(source(), photoFile(ctx, id), id) }
    }
    val fromGallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { u -> add({ ImageDecoder.createSource(ctx.contentResolver, u) }) } }
    val fromCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = camera?.let(::File)
        if (ok && f != null && f.length() > 0) add({ ImageDecoder.createSource(f) }, afterSaved = { f.delete() }) else f?.delete()
        camera = null
    }
    fun save() {
        if (draft.isBlank()) return
        vm.addLines(today, draft, { draft = ""; error = null; if (view == "feed") scope.launch { feed.animateScrollToItem(m.onThisDay.size) } }, { error = it })
    }
    val say = snack?.let { s -> Say(s.text, s.id, s.bad) { vm.dismiss(s.id) } }

    CompositionLocalProvider(LocalPhotos provides photos) {
        val open = day?.let(LocalDate::parse)
        if (open != null) {
            val d = (m.feed + m.today).firstOrNull { it.date == open }
            val back = { day = null }
            Page({ Heading(open.short(), when (open) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> open.year.toString() }, onBack = back) }, onBack = back, say = say) {
                MoodKeys(if (open == today) m.today.mood else m.moods[open]) { vm.setMood(open, it) }
                Gap(19.dp)
                if (d == null || d.blocks.isEmpty()) Note("Nothing written on this day.") else DayLogView(d, hands)
            }
        } else {
            BackHandler(enabled = view != "today") { view = "today" }
            Page(
                header = {
                    Heading(
                        "Journal", when (view) { "feed" -> "Every day, newest first"; "calendar" -> "Your month by mood"; else -> today.short() },
                        right = { Odometer(m.streak.toString(), 0); Txt(if (m.streak == 1) "day" else "days", style = type.meta) },
                        under = { Selector(listOf("today" to "Today", "feed" to "Feed", "calendar" to "Calendar"), view) { view = it } },
                    )
                },
                scroll = if (view == "feed") null else scroll, say = say,
                foot = if (view == "calendar") null else ({
                    androidx.compose.foundation.layout.Column {
                        error?.let { Note(it.sentence(), Modifier.padding(start = 4.dp, bottom = 8.dp), Look.hot) }
                        Well(
                            draft, { draft = it; error = null; vm.keepDraft(today, it) }, "What's happening?", field = Modifier.focusRequester(focus).onFocusChanged { typing = it.isFocused },
                            label = "Write in the journal", grow = 5, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            before = { Txt(m.now.stamp(), style = type.meta) },
                            after = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (draft.isBlank()) RoundKey(Icons.photo, "Add a photo", flat = true) { if (canAddPhoto(m.today)) adding = true else error = "a day holds 4 photos." }
                                    else Key("Save", kind = Kind.PALE, modifier = Modifier.padding(3.dp), onClick = ::save)
                                }
                            },
                        )
                    }
                }),
            ) {
                when (view) {
                    "feed" -> LazyColumn(Modifier.fillMaxSize(), feed, PaddingValues(bottom = 24.dp)) {
                        items(m.onThisDay, key = { "once-${it.date}" }) { OnThisDay(it, today, Modifier.padding(bottom = 22.dp)) }
                        if (m.feed.isEmpty()) item { Note("Nothing written yet. Your first line goes below.") }
                        items(m.feed, key = { it.date.toString() }) { d ->
                            androidx.compose.foundation.layout.Column(Modifier.padding(bottom = 22.dp)) { DayHead(d, today, hands); DayLogView(d, hands) }
                        }
                    }
                    "calendar" -> JournalMonth(m, month?.let(YearMonth::parse) ?: YearMonth.from(today), { month = it.toString() }) { day = it.toString() }
                    else -> {
                        // The newest line is the last one: keep it in sight while writing and when one is added.
                        LaunchedEffect(typing) { if (typing) snapshotFlow { scroll.maxValue }.collectLatest { scroll.scrollTo(it) } }
                        MoodKeys(m.today.mood) { vm.setMood(today, it) }
                        Gap(19.dp)
                        if (m.today.blocks.isEmpty()) Note("Nothing yet today. Your first line goes below.") else DayLogView(m.today, hands)
                    }
                }
            }
        }
        LogSheets(hands, m, ui)
        if (adding) Sheet("Add a photo", { adding = false }) {
            val n = m.today.localPaths.size
            SheetTitle("Add a photo", if (n == 0) "up to 4 a day" else "$n of 4 today")
            Keys {
                Key("Camera") {
                    adding = false
                    val f = File(File(ctx.cacheDir, "camera").apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
                    camera = f.path
                    fromCamera.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f))
                }
                Key("Gallery") { adding = false; fromGallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            }
            Note("It stays on this phone until it is uploaded.", Modifier.padding(top = 14.dp))
        }
    }
}
