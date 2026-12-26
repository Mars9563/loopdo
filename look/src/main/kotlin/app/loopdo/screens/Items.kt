package app.loopdo.screens

import androidx.compose.foundation.layout.Column
import app.loopdo.look.LocalNarrow
import app.loopdo.look.rightClick
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.loopdo.client.today.HabitItem
import app.loopdo.client.today.TaskItem
import app.loopdo.client.today.TodayUi
import app.loopdo.client.today.lateName
import app.loopdo.look.FocusLamp
import app.loopdo.look.Hue
import app.loopdo.look.Icon
import app.loopdo.look.Icons
import app.loopdo.look.Look
import app.loopdo.look.Pad
import app.loopdo.look.Socket
import app.loopdo.look.Txt
import app.loopdo.look.groove
import app.loopdo.look.type
import app.loopdo.shared.habit.HabitKind
import java.time.LocalDate

// What the phone and the laptop show alike: a habit's pad and a task's row.

fun days(n: Int): String = if (n == 1) "1 day" else "$n days"
fun count(n: Int, one: String): String = if (n == 1) "1 $one" else "$n ${one}s"

val HabitItem.isDone: Boolean get() = count >= target

/** The pad's quiet line: how far, this week's focus, the reminder, or how long it has held. */
fun habitMeta(h: HabitItem): String = when {
    h.kind == HabitKind.COUNT -> h.unit ?: h.reminderTime?.takeIf { !h.isDone }?.toString() ?: held(h)
    h.focus != null -> h.focus!!.let { "${it.done} of ${it.goal} this week" }
    h.isDone || h.reminderTime == null -> held(h)
    else -> h.reminderTime.toString()
}

private fun held(h: HabitItem) = if (h.streak > 0) days(h.streak) else if (h.firstDay) "Starts today" else "No streak yet"

/** A tap adds a step or ticks; a finished yes/no habit is unticked by the next tap, a count just goes on. */
fun tapHabit(h: HabitItem, ui: TodayUi) = if (h.kind == HabitKind.COUNT || !h.isDone) ui.tick(h) else ui.untick(h)

@Composable
fun HabitPad(h: HabitItem, ui: TodayUi, onHold: () -> Unit, modifier: Modifier = Modifier, minHeight: Dp = 109.dp, aside: Boolean = false) = Pad(
    title = h.title, meta = habitMeta(h), hue = Hue.of(h.color), count = h.count, target = h.target, yesNo = h.kind != HabitKind.COUNT, focus = h.focus != null,
    holdLabel = "More for ${h.title}", onHold = onHold, modifier = modifier, minHeight = minHeight, aside = aside,
) { tapHabit(h, ui) }

/** Late rows on Today: `since Sat, missed 2`. */
fun lateMeta(t: TaskItem, today: LocalDate): String = "since " + (t.due ?: t.lateSince!!).lateName(today) + if (t.missed > 0) ", missed ${t.missed}" else ""

/** Rows due today: the time, then focus or the list. */
fun todayMeta(t: TaskItem): String = listOfNotNull(t.dueTime?.toString(), if (t.focus) "focus" else t.listName).joinToString(", ")

/**
 * One task: its socket ticks, its name opens it, holding it opens the menu. A repeating one's next day ([series])
 * can't be ticked yet and shows the repeat mark instead.
 */
@Composable
fun TaskLine(
    t: TaskItem, meta: String, onTick: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier, onHold: (() -> Unit)? = null,
    late: Boolean = false, series: Boolean = false, first: Boolean = false, open: Boolean = false,
) = Row(modifier.fillMaxWidth().groove(!first).heightIn(min = 52.dp), Arrangement.Start, Alignment.CenterVertically) {
    if (series) Box(Modifier.size(46.dp, 48.dp), Alignment.CenterStart) { Icon(Icons.repeat, Look.dim, Modifier.padding(start = 3.dp), 20.dp, "Repeats") }
    else Socket(t.done, late, t.title, onTick = onTick)
    val narrow = LocalNarrow.current
    val details = @Composable { m: Modifier, align: TextAlign -> if (meta.isNotEmpty()) Txt(meta, m, type.meta, if (late) Look.hot else Look.dim, align, 3) }
    Row(
        Modifier.weight(1f).heightIn(min = 52.dp).rightClick(onHold).combinedClickable(
            remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClickLabel = "Edit", onClick = onOpen,
            onLongClickLabel = "Move or delete", onLongClick = onHold,
        ),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).padding(vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (t.focus) FocusLamp()
            Column(Modifier.weight(1f)) {
                Txt(t.title, color = if (t.done) Look.dim else if (open) Look.lit else Look.ink, maxLines = 4)
                if (narrow) details(Modifier, TextAlign.Start)
            }
        }
        if (!narrow) details(Modifier.widthIn(max = 168.dp), TextAlign.End)
    }
}
