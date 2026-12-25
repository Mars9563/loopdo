package app.loopdo.desktop.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.loopdo.look.Hue
import app.loopdo.look.Icon
import app.loopdo.look.Icons
import app.loopdo.look.LocalAccent
import app.loopdo.look.LocalNarrow
import app.loopdo.look.Look
import app.loopdo.look.RoundKey
import app.loopdo.look.Tell
import app.loopdo.look.Txt
import app.loopdo.look.cap
import app.loopdo.look.focusRing
import app.loopdo.look.glow
import app.loopdo.look.keyFocus
import app.loopdo.look.litWell
import app.loopdo.look.pale
import app.loopdo.look.plate
import app.loopdo.look.pocket
import app.loopdo.look.pressed
import app.loopdo.look.sentence
import app.loopdo.look.sinks
import app.loopdo.look.stamped
import app.loopdo.look.type
import app.loopdo.shared.life.Tracker
import kotlinx.coroutines.delay

/** The rail's places, with their keys. */
enum class Place(val title: String, val key: Char, val icon: ImageVector, val hue: Hue = Hue.ICE, /** Room below it: a group ends. */ val last: Boolean = false, val tracker: Tracker? = null) {
    TODAY("Today", 't', Icons.today), HABITS("Habits", 'h', Icons.habits, Hue.CYAN), GOALS("Goals", 'g', Icons.goals, Hue.YELLOW), TASKS("Tasks", 'l', Icons.tasks, Hue.GREEN), JOURNAL("Journal", 'j', Icons.journal, last = true),
    WATER("Water", 'd', Icons.drop, Hue.BLUE, tracker = Tracker.WATER), SLEEP("Sleep", 'z', Icons.moon, Hue.VIOLET, tracker = Tracker.SLEEP), FOOD("Food", 'f', Icons.food, Hue.ORANGE, tracker = Tracker.FOOD),
    LIBRARY("Library", 'b', Icons.library, Hue.PINK, tracker = Tracker.READING), MONEY("Money", 'm', Icons.money, Hue.TEAL, last = true, tracker = Tracker.MONEY),
    STATS("Stats", 's', Icons.stats, Hue.MAGENTA), SETTINGS("Settings", ',', Icons.gear)
}

/** Whether everything has reached the server: "All saved", "just now". */
data class Saved(val text: String, val note: String? = null, val ok: Boolean = true)

/** Something that just happened, with a way back when there is one. */
data class Said(val text: String, val id: Long, val bad: Boolean = false, val undo: (() -> Unit)? = null, val gone: () -> Unit)

/** The window: the rail with its places on the left, the place itself on the right, two dark lines between the plates. */
@Composable
fun Shell(
    place: Place, onPlace: (Place) -> Unit, saved: Saved, left: String? = null, /** The rail shows only these. */ places: List<Place> = Place.entries,
    railExtra: @Composable ColumnScope.() -> Unit = {}, content: @Composable BoxScope.() -> Unit,
) = Row(Modifier.fillMaxSize().background(Color.Black), Arrangement.spacedBy(2.dp)) {
    Column(Modifier.width(232.dp).fillMaxHeight().plate().padding(start = 12.dp, end = 12.dp, top = 17.dp, bottom = 16.dp)) {
        Txt("loopdo_", Modifier.padding(start = 9.dp, bottom = 11.dp), type.mark.copy(fontSize = type.mark.fontSize * .76f, lineHeight = type.mark.lineHeight * .8f))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(2.dp)) {
            places.forEachIndexed { i, p -> RailKey(p, p == place, gap = p != places.last() && (p.last || p.tracker != null && places[i + 1].tracker == null)) { onPlace(p) } }
            railExtra()
        }
        Column(Modifier.padding(start = 4.dp, top = 12.dp)) {
            Txt(saved.text, style = type.tiny.copy(fontWeight = FontWeight.SemiBold), color = if (saved.ok) Look.green else Look.amber)
            saved.note?.let { Txt(it, style = type.tiny) }
            left?.let { Txt(it, style = type.tiny) }
        }
    }
    CompositionLocalProvider(LocalAccent provides place.hue) { Box(Modifier.weight(1f).fillMaxHeight(), content = content) }
}

@Composable
private fun RailKey(p: Place, on: Boolean, gap: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val color = if (on) Look.lit else Look.dim
    Row(
        Modifier.fillMaxWidth().padding(bottom = if (gap) 16.dp else 8.dp).then(if (on) Modifier.litWell(p.hue.from) else Modifier.sinks(pressed(source)).cap(22.dp, pill = true)).focusRing(keyFocus(source), 22.dp, pill = true)
            .combinedClickable(source, indication = null, role = Role.Tab, onClick = onClick).semantics { selected = on }.height(45.dp).padding(horizontal = 19.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(p.icon, if (on) p.hue.from.pale(.3f) else color, size = 20.dp)
        Txt(p.title, Modifier.weight(1f), type.label.copy(shadow = if (on) glow(1f, p.hue.from) else stamped()), color)
        Txt(p.key.uppercase(), style = type.tiny, color = color.copy(alpha = .75f))
    }
}

/** A place's header plate: its name, a quiet word, and its keys at the right. */
@Composable
fun PageTop(title: String, sub: String? = null, onBack: (() -> Unit)? = null, right: @Composable RowScope.() -> Unit = {}) = Row(
    Modifier.fillMaxWidth().height(77.dp).plate().padding(horizontal = 24.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    onBack?.let { RoundKey(Icons.back, "Back", onClick = it) }
    Column(Modifier.weight(1f)) {
        Txt(title, Modifier.semantics { heading() }, type.title, maxLines = 1)
        sub?.let { Txt(it, style = type.meta, maxLines = 1) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically, content = right)
}

/** A header and its columns. */
@Composable
fun Page(top: @Composable () -> Unit, columns: @Composable RowScope.() -> Unit) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(2.dp)) {
    top()
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(2.dp), content = columns)
}

/** One sunken column in its own plate; it scrolls by itself. [scroll] null = its content brings its own scrolling. */
@Composable
fun RowScope.Pocket(share: Float, scroll: ScrollState? = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) = PocketBox(Modifier.weight(share).fillMaxHeight(), scroll, content)

@Composable
fun PocketBox(modifier: Modifier, scroll: ScrollState? = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(modifier.plate().padding(6.dp)) {
    val narrow = maxWidth < 300.dp
    CompositionLocalProvider(LocalNarrow provides narrow) { Column(
        Modifier.fillMaxSize().pocket(14.dp).clip(RoundedCornerShape(14.dp)).then(if (scroll == null) Modifier.padding(horizontal = 19.dp) else Modifier.verticalScroll(scroll).padding(19.dp, 19.dp, 19.dp, 22.dp)),
        content = content,
    ) }
}

/** Room between two parts. */
@Composable
fun Gap(h: Int) = Spacer(Modifier.height(h.dp))

/** A message at the bottom right ([above] a bar that is there); it goes by itself, later when there is something to undo or to read twice. */
@Composable
fun BoxScope.Message(s: Said?, above: Dp = 0.dp) {
    LaunchedEffect(s?.id) { s?.let { delay(if (it.undo != null || it.bad) 7_000 else 4_000); it.gone() } }
    s?.let { Tell(if (it.undo == null) it.text.sentence() else it.text, Modifier.align(Alignment.BottomEnd).padding(bottom = above).padding(22.dp).widthIn(min = 304.dp, max = 460.dp).width(androidx.compose.foundation.layout.IntrinsicSize.Max), it.bad, "Undo".takeIf { _ -> it.undo != null }) { it.undo?.invoke() } }
}
