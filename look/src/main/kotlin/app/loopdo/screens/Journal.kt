package app.loopdo.screens

import androidx.compose.ui.platform.LocalDensity
import app.loopdo.look.Steady
import app.loopdo.look.LocalDesk
import app.loopdo.look.rightClick
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.loopdo.client.journal.DayView
import app.loopdo.client.journal.JournalModel
import app.loopdo.client.journal.LogItem
import app.loopdo.client.journal.canGoBack
import app.loopdo.client.journal.canGoForward
import app.loopdo.client.journal.journalMonth
import app.loopdo.client.journal.preview
import app.loopdo.client.today.short
import app.loopdo.look.Actions
import app.loopdo.look.Confirm
import app.loopdo.look.DayFace
import app.loopdo.look.DayTile
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Look
import app.loopdo.look.MOOD_WORDS
import app.loopdo.look.MonthGrid
import app.loopdo.look.MonthHead
import app.loopdo.look.MoodKeys
import app.loopdo.look.Note
import app.loopdo.look.RoundKey
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Txt
import app.loopdo.look.WeekHead
import app.loopdo.look.Well
import app.loopdo.look.plate
import app.loopdo.look.sentence
import app.loopdo.look.sunk
import app.loopdo.look.type
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** What a journal day can be asked to do. */
interface JournalUi {
    fun setMood(date: LocalDate, mood: Int?)
    fun editLine(date: LocalDate, id: String, text: String, onSaved: () -> Unit, onError: (String) -> Unit)
    fun deleteLine(date: LocalDate, id: String)
    fun deletePhoto(id: String)
}

/** Reads a photo at about [px] on its short edge; null while it isn't on this device and can't be fetched. */
fun interface Photos { suspend fun image(id: String, localPath: String?, px: Int): ImageBitmap? }

val LocalPhotos = staticCompositionLocalOf { Photos { _, _, _ -> null } }

fun LocalTime.stamp(): String = "%02d:%02d".format(java.util.Locale.ROOT, hour, minute)

/** Which sheet lies over the journal, as text so that it survives a rotation; null = none. */
class LogHands(val open: String?, private val set: (String?) -> Unit) {
    fun close() = set(null)
    fun edit(date: LocalDate, l: LogItem.Line) = set("edit|$date|${l.id}|${l.line.time?.stamp().orEmpty()}|${l.line.text}")
    fun delete(date: LocalDate, l: LogItem.Line) = set("line|$date|${l.id}|${l.line.time?.stamp().orEmpty()}|${l.line.text}")
    fun photo(id: String) = set("photo|$id")
    fun deletePhoto(id: String) = set("delphoto|$id")
    fun mood(date: LocalDate) = set("mood|$date")
}

@Composable
fun rememberLogHands(): LogHands { var open by rememberSaveable { mutableStateOf<String?>(null) }; return LogHands(open) { open = it } }

/** The day's name, whether it is today or yesterday, and its mood, which opens the mood sheet. */
@Composable
fun DayHead(day: DayView, today: LocalDate, hands: LogHands, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().padding(bottom = 4.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
) {
    Txt(day.label, Modifier.semantics { heading() }, type.label)
    Txt(when (day.date) { today -> "Today"; today.minusDays(1) -> "Yesterday"; else -> if (day.date.year != today.year) day.date.year.toString() else "" }, Modifier.weight(1f), type.meta)
    val mood = day.mood
    RoundKey(Icons.face(mood ?: 3), "Mood for ${day.label}: ${mood?.let { MOOD_WORDS[it - 1] } ?: "not set"}", color = if (mood == null) Look.dim else Look.ink) { hands.mood(day.date) }
}

/** A day's lines and photos in the order they happened; [hands] null = only to read. A tap edits a line, holding deletes it. */
@Composable
fun DayLogView(day: DayView, hands: LogHands?, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth()) {
    day.blocks.forEachIndexed { i, block ->
        if (i > 0) Spacer(Modifier.size(12.dp))
        var n = 0
        while (n < block.items.size) when (val item = block.items[n]) {
            is LogItem.Line -> { LineOf(item, hands?.let { { it.edit(day.date, item) } }, hands?.let { { it.delete(day.date, item) } }); n++ }
            is LogItem.Photo -> {
                val row = block.items.drop(n).takeWhile { it is LogItem.Photo }.map { it as LogItem.Photo }
                n += row.size
                FlowRow(Modifier.padding(start = TIME, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
                    row.forEach { p ->
                        Picture(p.id, day.localPaths[p.id], "Photo" + (p.time?.let { ", ${it.stamp()}" } ?: ""), Modifier.width(118.dp).aspectRatio(4 / 3f).then(
                            if (hands == null) Modifier else Modifier.rightClick { hands.deletePhoto(p.id) }.combinedClickable(role = Role.Button, onClickLabel = "Open", onLongClickLabel = "Delete", onLongClick = { hands.deletePhoto(p.id) }, onClick = { hands.photo(p.id) }, indication = null, interactionSource = null),
                        ))
                    }
                }
            }
        }
    }
}

/** The times' column: as wide as "23:55" is at the phone's text size, which it follows up to 1.3. */
private val TIME @Composable get() = 56.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.3f)

@Composable
private fun LineOf(item: LogItem.Line, onEdit: (() -> Unit)?, onDelete: (() -> Unit)?) = Row(
    Modifier.fillMaxWidth().then(
        if (onEdit == null) Modifier else Modifier.rightClick(onDelete).combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClickLabel = "Edit", onClick = onEdit, onLongClickLabel = "Delete", onLongClick = onDelete),
    ).heightIn(min = 40.dp).padding(vertical = 7.dp),
) {
    val wide = TIME
    Steady { Txt(item.line.time?.stamp().orEmpty(), Modifier.width(wide).padding(top = 2.dp), type.meta) }
    Txt(item.line.text, Modifier.weight(1f))
}

/** A photo let into the plate; [whole] shows all of it in its own shape. */
@Composable
fun Picture(id: String, localPath: String?, label: String, modifier: Modifier = Modifier, whole: Boolean = false) {
    val photos = LocalPhotos.current
    var tried by remember(id, localPath) { mutableStateOf(false) }
    val image by produceState<ImageBitmap?>(null, id, localPath) { value = photos.image(id, localPath, if (whole) 1080 else 360); tried = true }
    val shape = RoundedCornerShape(7.dp)
    val shown = image
    Box(
        modifier.then(if (whole) Modifier.fillMaxWidth().then(if (shown == null) Modifier.aspectRatio(4 / 3f) else Modifier.aspectRatio(shown.width.toFloat() / shown.height.coerceAtLeast(1), matchHeightConstraintsFirst = false)) else Modifier)
            .sunk(7.dp).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (shown != null) Image(shown, null, Modifier.fillMaxSize().padding(1.dp).clip(shape), contentScale = if (whole) ContentScale.Fit else ContentScale.Crop)
        else Txt(if (!tried) "Loading" else if (whole) "This photo isn't here yet. It loads when you're online." else "Not here yet", Modifier.padding(8.dp), type.tiny, align = TextAlign.Center)
    }
}

/** The same date in earlier years, on a plate of its own. */
@Composable
fun OnThisDay(day: DayView, today: LocalDate, modifier: Modifier = Modifier) {
    val years = today.year - day.date.year
    Column(modifier.fillMaxWidth().plate(14.dp).padding(horizontal = 16.dp, vertical = 13.dp)) {
        Txt("On this day, " + if (years == 1) "one year ago" else "$years years ago", Modifier.padding(bottom = 4.dp).semantics { heading() }, type.meta)
        DayLogView(day.preview(), null)
    }
}

/** A month of written days, brighter for a better mood. */
@Composable
fun JournalMonth(m: JournalModel, month: YearMonth, onMonth: (YearMonth) -> Unit, onDay: (LocalDate) -> Unit) = Column(Modifier.fillMaxWidth()) {
    val today = m.today.date
    val written = m.feed.associate { it.date to it.mood }
    val first = (written.keys + m.moods.keys).minOrNull()
    MonthHead(month.name(), "Month before", "Month after", canGoBack(month, first), canGoForward(month, today), { onMonth(month.minusMonths(1)) }, { onMonth(month.plusMonths(1)) })
    WeekHead()
    MonthGrid(month.atDay(1).dayOfWeek.value - 1, journalMonth(m.moods + written, month, today)) { d ->
        DayTile(
            d.date.dayOfMonth, if (d.hasEntry) DayFace.WRITTEN else DayFace.PLAIN, d.today, d.future, Modifier.weight(1f), mood = d.mood,
            words = d.date.short() + when { d.future -> ""; !d.hasEntry -> ", nothing written"; d.mood == null -> ", written"; else -> ", mood ${MOOD_WORDS[d.mood!! - 1].lowercase()}" },
            onClick = if (d.hasEntry) ({ onDay(d.date) }) else null,
        )
    }
    Note("Brighter is a better mood. ${if (LocalDesk.current) "Click" else "Tap"} a day to read it.", Modifier.padding(top = 16.dp))
}

/** The sheets a journal day opens: edit or delete a line, a photo in full, its mood. */
@Composable
fun LogSheets(hands: LogHands, m: JournalModel, ui: JournalUi) {
    val open = hands.open ?: return
    val kind = open.substringBefore('|'); val rest = open.substringAfter('|')
    when (kind) {
        "edit" -> {
            val (date, id, time, was) = rest.split("|", limit = 4)
            var text by rememberSaveable(open) { mutableStateOf(was) }
            var error by rememberSaveable(open) { mutableStateOf<String?>(null) }
            val save = { if (text.isNotBlank()) ui.editLine(LocalDate.parse(date), id, text, hands::close) { error = it } }
            Sheet("Edit line", hands::close) {
                SheetTitle("Edit line", if (time.isEmpty()) null else "$time, the time stays")
                Well(text, { text = it; error = null }, "", lines = 3, label = "Line", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), onDone = save)
                error?.let { Note(it.sentence(), Modifier.padding(top = 8.dp), Look.hot) }
                Actions {
                    Key("Delete", kind = Kind.HOT_TEXT) { m.line(LocalDate.parse(date), id)?.let { hands.delete(LocalDate.parse(date), it) } ?: hands.close() }
                    Spacer(Modifier.weight(1f))
                    Key("Cancel", kind = Kind.TEXT, onClick = hands::close)
                    Key("Save", kind = Kind.PALE, enabled = text.isNotBlank(), onClick = save)
                }
            }
        }
        "line" -> {
            val (date, id, time, text) = rest.split("|", limit = 4)
            Confirm("Delete this line?", listOf(time, text).filter { it.isNotEmpty() }.joinToString(" "), "Delete", { hands.close(); ui.deleteLine(LocalDate.parse(date), id) }, hands::close)
        }
        "photo" -> Sheet("Photo", hands::close) {
            val path = (m.feed + m.today).firstNotNullOfOrNull { it.localPaths[rest] }
            Picture(rest, path, "Photo", whole = true)
            Actions { Key("Delete", kind = Kind.HOT_TEXT) { hands.deletePhoto(rest) }; Spacer(Modifier.weight(1f)); Key("Close", onClick = hands::close) }
        }
        "delphoto" -> Confirm("Delete this photo?", "It leaves this day.", "Delete", { hands.close(); ui.deletePhoto(rest) }, hands::close)
        "mood" -> {
            val date = LocalDate.parse(rest)
            val mood = if (date == m.today.date) m.today.mood else m.moods[date]
            Sheet("Mood", hands::close) {
                SheetTitle("Mood", date.short())
                MoodKeys(mood) { ui.setMood(date, it) }
                Actions { Key("Clear", kind = Kind.TEXT, enabled = mood != null) { ui.setMood(date, null) }; Spacer(Modifier.weight(1f)); Key("Done", kind = Kind.PALE, onClick = hands::close) }
            }
        }
    }
}

private fun JournalModel.line(date: LocalDate, id: String): LogItem.Line? =
    (listOf(today) + feed).firstOrNull { it.date == date }?.blocks?.flatMap { it.items }?.firstNotNullOfOrNull { i -> (i as? LogItem.Line)?.takeIf { it.id == id } }
