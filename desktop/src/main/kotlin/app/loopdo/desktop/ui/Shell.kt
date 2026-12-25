package app.loopdo.desktop.ui

import app.loopdo.look.accent
import app.loopdo.look.LocalNarrow
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.loopdo.look.Icon
import app.loopdo.look.Icons
import app.loopdo.look.Look
import app.loopdo.look.RoundKey
import app.loopdo.look.Tell
import app.loopdo.look.Txt
import app.loopdo.look.cap
import app.loopdo.look.focusRing
import app.loopdo.look.glow
import app.loopdo.look.keyFocus
import app.loopdo.look.plate
import app.loopdo.look.pocket
import app.loopdo.look.pressed
import app.loopdo.look.sentence
import app.loopdo.look.sinks
import app.loopdo.look.stamped
import app.loopdo.look.type
import kotlinx.coroutines.delay

/** The rail's places, with their keys. */
enum class Place(val title: String, val key: Char, val icon: ImageVector) {
    TODAY("Today", 't', Icons.today), HABITS("Habits", 'h', Icons.habits), TASKS("Tasks", 'l', Icons.tasks), JOURNAL("Journal", 'j', Icons.journal), STATS("Stats", 's', Icons.stats), SETTINGS("Settings", ',', Icons.gear)
}

/** Whether everything has reached the server: "All saved", "just now". */
data class Saved(val text: String, val note: String? = null, val ok: Boolean = true)

/** Something that just happened, with a way back when there is one. */
data class Said(val text: String, val id: Long, val bad: Boolean = false, val undo: (() -> Unit)? = null, val gone: () -> Unit)

/** The window: the rail with its places on the left, the place itself on the right, two dark lines between the plates. */
@Composable
fun Shell(
    place: Place, onPlace: (Place) -> Unit, saved: Saved, left: String? = null,
    railExtra: @Composable ColumnScope.() -> Unit = {}, content: @Composable BoxScope.() -> Unit,
) = Row(Modifier.fillMaxSize().background(Color.Black), Arrangement.spacedBy(2.dp)) {
    Column(Modifier.width(232.dp).fillMaxHeight().plate().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 19.dp)) {
        Txt("loopdo_", Modifier.padding(start = 6.dp, bottom = 20.dp), type.mark.copy(fontSize = type.mark.fontSize * .76f, lineHeight = type.mark.lineHeight * .8f))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(2.dp)) {
            Place.entries.forEach { p -> RailKey(p, p == place) { onPlace(p) } }
            railExtra()
        }
        Column(Modifier.padding(start = 4.dp, top = 12.dp)) {
            Txt(saved.text, style = type.tiny.copy(fontWeight = FontWeight.SemiBold), color = if (saved.ok) Look.green else Look.amber)
            saved.note?.let { Txt(it, style = type.tiny) }
            left?.let { Txt(it, style = type.tiny) }
        }
    }
    Box(Modifier.weight(1f).fillMaxHeight(), content = content)
}

@Composable
private fun RailKey(p: Place, on: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val press = pressed(source)
    val color = if (on) Look.lit else Look.dim
    val light = accent.from
    Row(
        Modifier.fillMaxWidth().padding(bottom = 13.dp).sinks(press).cap(13.dp, lift = if (on) .2f else 1f).focusRing(keyFocus(source), 13.dp)
            .drawBehind {
                if (!on) return@drawBehind
                val w = 3.dp.toPx(); val h = 26.dp.toPx(); val at = Offset(size.width - w, (size.height - h) / 2)
                for (i in 3 downTo 1) drawRoundRect(light.copy(alpha = .10f), Offset(at.x - i * w, at.y - i * w), Size(w + i * w, h + 2 * i * w), CornerRadius(4 * w))
                drawRoundRect(light, at, Size(w, h), CornerRadius(2.dp.toPx()))
            }
            .combinedClickable(source, indication = null, role = Role.Tab, onClick = onClick).semantics { selected = on }.height(54.dp).padding(horizontal = 16.dp),
        Arrangement.spacedBy(13.dp), Alignment.CenterVertically,
    ) {
        Icon(p.icon, color, size = 21.dp)
        Txt(p.title, Modifier.weight(1f), type.label.copy(shadow = if (on) glow() else stamped()), color)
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
