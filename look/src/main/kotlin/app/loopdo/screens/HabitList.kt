package app.loopdo.screens

import androidx.compose.foundation.layout.Column
import app.loopdo.look.LocalNarrow
import app.loopdo.look.Steady
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.loopdo.client.habits.HabitDraft
import app.loopdo.client.habits.HabitLine
import app.loopdo.client.habits.HabitsList
import app.loopdo.client.habits.HabitsViewModel
import app.loopdo.client.habits.short
import app.loopdo.look.Confirm
import app.loopdo.look.Fold
import app.loopdo.look.Key
import app.loopdo.look.Keys
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Lamp
import app.loopdo.look.Lamps
import app.loopdo.look.Legend
import app.loopdo.look.LocalDesk
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Txt
import app.loopdo.look.cap
import app.loopdo.look.groove
import app.loopdo.look.type
import java.time.LocalDate
import java.util.UUID

/** Connects the shared habit editor to the view model. [id] null = a new habit. */
class HabitBinding(private val vm: HabitsViewModel, private val id: UUID?, private val onSavedAs: (UUID) -> Unit = {}, private val onArchived: () -> Unit) : HabitEditorUi {
    override fun save(draft: HabitDraft, pause: ClosedRange<LocalDate>?, onSaved: () -> Unit, onError: (String) -> Unit) = vm.save(id, draft, pause, { onSavedAs(it); onSaved() }, onError)
    override fun endPause() { id?.let(vm::endPause) }
    override fun cancelPause() { id?.let(vm::cancelPause) }
    override fun archive() { id?.let { vm.archive(it, onArchived) } }
}

/** What the list of habits asks for. */
interface HabitListUi {
    fun reorder(ids: List<String>)
    fun restore(id: String)
    fun deleteForever(id: String)
}

fun habitListUi(vm: HabitsViewModel) = object : HabitListUi {
    override fun reorder(ids: List<String>) = vm.reorder(ids.map(UUID::fromString))
    override fun restore(id: String) = vm.restore(UUID.fromString(id))
    override fun deleteForever(id: String) = vm.deleteForever(UUID.fromString(id))
}

/** Every habit: the active ones with their week, the paused and the archived. [open] = the one shown beside the list (laptop). */
@Composable
fun HabitsOverview(list: HabitsList, vm: HabitListUi, open: String? = null, onOpen: (String) -> Unit) {
    var archivedOpen by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    if (list.active.isEmpty() && list.paused.isEmpty() && list.archived.isEmpty()) return Note("No habits yet. ${if (LocalDesk.current) "The key at the top" else "The round key"} makes one.", Modifier.padding(vertical = 6.dp))
    if (list.active.isNotEmpty()) {
        // One letter over each lamp; the last one is today.
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}.padding(end = STREAK + 13.dp), Arrangement.spacedBy(5.dp, Alignment.End)) {
            list.stripDays.forEach { day ->
                val now = day == list.today
                Steady(1.2f) { Txt(day.dayOfWeek.short().take(1), Modifier.width(12.dp), type.tiny.copy(fontSize = type.tiny.fontSize * .92f, fontWeight = if (now) FontWeight.Bold else FontWeight.Normal), if (now) Look.lit else Look.dim, TextAlign.Center) }
            }
        }
        Movable(list.active, open, onOpen, vm::reorder)
        Legend(Lamp.DONE, Lamp.MISSED, Lamp.FROZEN, Lamp.NOT_DUE, Lamp.OPEN)
        Note(if (LocalDesk.current) "Hold a habit and drag it to move it." else "Hold a habit to move it.", Modifier.padding(top = 10.dp))
    }
    if (list.paused.isNotEmpty()) {
        Label("Paused", "${list.paused.size}")
        list.paused.forEachIndexed { i, h -> Quiet(h, i == 0, h.id == open) { onOpen(h.id) } }
    }
    if (list.archived.isNotEmpty()) Fold("Archived ${list.archived.size}", archivedOpen, { archivedOpen = !archivedOpen }) {
        list.archived.forEachIndexed { i, h ->
            Quiet(h, i == 0, h.id == open) { onOpen(h.id) }
            Keys(Modifier.fillMaxWidth().padding(bottom = 10.dp), end = true) {
                Key("Delete forever", kind = Kind.HOT_TEXT, say = "Delete ${h.title} forever") { deleting = h.id }
                Key("Restore", say = "Restore ${h.title}") { vm.restore(h.id) }
            }
        }
    }
    deleting?.let { id ->
        val name = list.archived.firstOrNull { it.id == id }?.title ?: return@let
        Confirm("Delete $name forever?", "It disappears everywhere. Its past days still count in your streaks.", "Delete forever", { deleting = null; vm.deleteForever(id) }) { deleting = null }
    }
}

/** A paused or archived habit: its name and since or until when. */
@Composable
private fun Quiet(h: HabitLine, first: Boolean, open: Boolean, onOpen: () -> Unit) = Row(
    Modifier.fillMaxWidth().groove(!first).combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onOpen).heightIn(min = 52.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) { Txt(h.title, Modifier.weight(1f).padding(vertical = 6.dp), color = if (open) Look.lit else Look.dim); h.note?.let { Txt(it, style = type.meta) } }

/** The active habits: a tap opens one; holding and dragging changes the order, also on Today and the widget. */
@Composable
private fun Movable(habits: List<HabitLine>, open: String?, onOpen: (String) -> Unit, onOrder: (List<String>) -> Unit) {
    val haptics = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    /** Rows differ in height (long names, large text), so each one's own height decides where a dragged row lands. */
    val heights = remember { mutableStateMapOf<String, Int>() }
    /** The new order shows at once, until the database answers with it. */
    var order by remember(habits.map { it.id }) { mutableStateOf(habits.map { it.id }) }
    val rows = order.mapNotNull { id -> habits.firstOrNull { it.id == id } }
    val current by rememberUpdatedState(rows)
    fun target(): Int {
        val list = current; val from = list.indexOfFirst { it.id == dragging }
        if (from < 0) return -1
        var left = offset; var at = from
        while (left > 0 && at < list.lastIndex) { val h = heights[list[at + 1].id] ?: 0; if (left < h / 2f) break; left -= h; at++ }
        while (left < 0 && at > 0) { val h = heights[list[at - 1].id] ?: 0; if (-left < h / 2f) break; left += h; at-- }
        return at
    }
    fun move(from: Int, to: Int) {
        if (from == to || from < 0 || to !in current.indices) return
        val ids = current.map { it.id }.toMutableList(); ids.add(to, ids.removeAt(from)); order = ids; onOrder(ids)
    }
    val from = rows.indexOfFirst { it.id == dragging }; val to = target()
    rows.forEachIndexed { i, h -> key(h.id) {
        val lifted = i == from
        val room = (heights[dragging] ?: 0).toFloat()
        val shift = when { from < 0 || lifted -> 0f; i in (from + 1)..to -> -room; i in to until from -> room; else -> 0f }
        Row(
            Modifier.zIndex(if (lifted) 1f else 0f).onSizeChanged { heights[h.id] = it.height }.graphicsLayer { translationY = if (lifted) offset else shift }
                .fillMaxWidth().then(if (lifted) Modifier.cap(12.dp, tall = true) else Modifier.groove(i > 0))
                .pointerInput(h.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); dragging = h.id; offset = 0f },
                        onDrag = { change, amount -> change.consume(); offset += amount.y },
                        onDragEnd = { val a = current.indexOfFirst { it.id == dragging }; val b = target(); dragging = null; offset = 0f; move(a, b) },
                        onDragCancel = { dragging = null; offset = 0f },
                    )
                }
                .combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = { onOpen(h.id) })
                .semantics {
                    customActions = listOfNotNull(
                        CustomAccessibilityAction("Move up") { move(i, i - 1); true }.takeIf { i > 0 },
                        CustomAccessibilityAction("Move down") { move(i, i + 1); true }.takeIf { i < rows.lastIndex },
                    )
                }
                .heightIn(min = 54.dp).padding(horizontal = if (lifted) 10.dp else 0.dp),
            Arrangement.spacedBy(13.dp), Alignment.CenterVertically,
        ) {
            val name = @Composable { m: Modifier -> Txt(h.title, m, color = if (h.id == open) Look.lit else Look.ink, maxLines = 3) }
            val week = @Composable {
                Lamps(h.strip.map(::lamp))
                Txt(h.streak.toString(), Modifier.width(STREAK), type.small.copy(fontWeight = FontWeight.SemiBold), align = TextAlign.End, maxLines = 1)
            }
            if (LocalNarrow.current) Column(Modifier.weight(1f).padding(vertical = 9.dp), Arrangement.spacedBy(5.dp)) {
                name(Modifier)
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(13.dp, Alignment.End), Alignment.CenterVertically) { week() }
            } else { name(Modifier.weight(1f).padding(vertical = 6.dp)); week() }
        }
    } }
}

private val STREAK = 34.dp
