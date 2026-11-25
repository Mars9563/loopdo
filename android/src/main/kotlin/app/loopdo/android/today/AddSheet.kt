package app.loopdo.android.today

import app.loopdo.client.today.short
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState

import app.loopdo.shared.task.parseRepeatRule
import app.loopdo.shared.task.toJson

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.loopdo.android.ui.theme.Bracket
import app.loopdo.android.ui.theme.BracketItem
import app.loopdo.android.ui.theme.BracketRow
import app.loopdo.android.ui.theme.DashedRule
import app.loopdo.android.ui.theme.LoopDoColors
import app.loopdo.android.ui.theme.LoopDoType
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

private enum class When { TODAY, TOMORROW, PICKED, NONE }

/** The widget's `[+ add]` card (locked widget-v4, pop-up 1), over the dimmed app; `[↻ repeat]` cycles a repeat (M5, locked habits-tasks-v1 screen 8). */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AddSheet(
    today: LocalDate,
    lists: List<Pair<String, String>>,
    text: String,
    onText: (String) -> Unit,
    journal: Boolean,
    onJournal: (Boolean) -> Unit,
    error: String? = null,
    onDismiss: () -> Unit,
    onAddTask: (title: String, due: LocalDate?, time: LocalTime?, listId: String?, listName: String?, repeat: app.loopdo.shared.task.RepeatRule?) -> Unit,
    onAddJournal: (String) -> Unit,
    /** `[+ list]` in the list chips. */
    onNewList: app.loopdo.android.tasks.NewList,
    /** The list it opens with (from a list's page); the task then starts without a date. */
    startList: String? = null,
) {
    var whenChoice by rememberSaveable { mutableStateOf(if (startList == null) When.TODAY else When.NONE) }
    var picked by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var time by rememberSaveable { mutableStateOf<LocalTime?>(null) }
    var listId by rememberSaveable { mutableStateOf(startList) }
    /** A list made here, until [lists] has it: "id\nname". */
    var madeList by rememberSaveable { mutableStateOf<String?>(null) }
    val allLists = lists + listOfNotNull(madeList?.split('\n', limit = 2)?.let { it[0] to it[1] }).filter { m -> lists.none { it.first == m.first } }
    /** The name being typed after [+ list]; null = closed. */
    var newList by rememberSaveable { mutableStateOf<String?>(null) }
    var listError by rememberSaveable { mutableStateOf<String?>(null) }
    var makingList by remember { mutableStateOf(false) }
    /** The repeat as its JSON (rotation-safe), or null = once. */
    var repeatJson by rememberSaveable { mutableStateOf<String?>(null) }
    val repeat = repeatJson?.let(::parseRepeatRule)
    var pickingDate by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    var pickingList by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    BackHandler(onBack = onDismiss)
    LaunchedEffect(Unit) { focus.requestFocus() }

    val due = when (whenChoice) {
        When.TODAY -> today
        When.TOMORROW -> today.plusDays(1)
        When.PICKED -> picked
        When.NONE -> null
    }
    val canAdd = text.isNotBlank()
    fun makeList(then: (String, String) -> Unit = { _, _ -> }) {
        val name = newList?.trim().orEmpty()
        if (name.isEmpty() || makingList) return
        makingList = true
        onNewList(name, { id -> makingList = false; madeList = "$id\n$name"; listId = id; newList = null; listError = null; pickingList = false; then(id, name) }, { makingList = false; listError = it })
    }
    fun submit() {
        if (!canAdd) return
        fun add(list: String?, name: String?) = onAddTask(text, due, time.takeIf { due != null }, list, name, repeat)
        when {
            journal -> onAddJournal(text)
            !newList.isNullOrBlank() -> makeList { id, name -> add(id, name) } // a list name typed but not sent yet: make it first
            else -> add(listId, allLists.firstOrNull { it.first == listId }?.second)
        }
    }

    val none = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxSize().background(Color(0x8C000000)).clickable(none, indication = null, onClick = onDismiss)
            .navigationBarsPadding().imePadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier.padding(14.dp).fillMaxWidth().shadow(20.dp, shape)
                .background(Brush.linearGradient(listOf(Color(0xEB162032), Color(0xEB080C14))), shape)
                .border(1.dp, Color(0x33BED7FF), shape)
                .clickable(none, indication = null) {} // taps on the card don't close it
                // Scrolls when the keyboard leaves less room than the card needs (e.g. with the weekday row), never cut off.
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            BracketRow(
                BracketItem("task", primary = !journal, idle = journal) { onJournal(false) },
                BracketItem("journal line", primary = journal, idle = !journal) { onJournal(true) },
            )
            DashedRule(Modifier.padding(bottom = 10.dp))
            Box(
                Modifier.fillMaxWidth().background(Color(0x40000000), RoundedCornerShape(12.dp))
                    .border(1.dp, LoopDoColors.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                if (text.isEmpty()) Text(
                    if (journal) "a line for today's entry" else "what needs doing?",
                    style = LoopDoType.body.copy(color = LoopDoColors.done),
                )
                BasicTextField(
                    value = text, onValueChange = onText, singleLine = true,
                    textStyle = LoopDoType.body, cursorBrush = SolidColor(LoopDoColors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            // Refusals in red under the field, in plain words (locked style); the text stays.
            error?.let { Text(it, style = LoopDoType.small.copy(color = LoopDoColors.warn), modifier = Modifier.padding(top = 6.dp)) }
            if (!journal) {
                Text("WHEN", style = LoopDoType.label, modifier = Modifier.padding(top = 12.dp))
                FlowRow {
                    Chip("today", whenChoice == When.TODAY) { whenChoice = When.TODAY }
                    Chip("tomorrow", whenChoice == When.TOMORROW) { whenChoice = When.TOMORROW }
                    Chip(picked?.takeIf { whenChoice == When.PICKED }?.short() ?: "pick date", whenChoice == When.PICKED) { pickingDate = true }
                    Chip("no date", whenChoice == When.NONE) { whenChoice = When.NONE; time = null }
                }
                Text("EXTRAS", style = LoopDoType.label, modifier = Modifier.padding(top = 4.dp))
                FlowRow {
                    // A time needs a date; tapping a set time clears it.
                    Chip(time?.let { "@ $it" } ?: "@ time", time != null, enabled = due != null) { if (time != null) time = null else pickingTime = true }
                    Chip("# " + (allLists.firstOrNull { it.first == listId }?.second ?: "inbox"), listId != null) { pickingList = !pickingList }
                    Chip(app.loopdo.client.tasks.repeatChipLabel(repeat), repeat != null) {
                        repeatJson = app.loopdo.client.tasks.repeatChipCycle(repeat, due ?: today)?.toJson()
                    }
                }
                if (pickingList) {
                    app.loopdo.android.tasks.ListPicker(allLists, listId, { listId = it; pickingList = false; newList = null }, newList, { newList = it; listError = null }, { makeList() })
                    listError?.let { Text(it, style = LoopDoType.small.copy(color = LoopDoColors.warn), modifier = Modifier.padding(top = 6.dp)) }
                }
                repeat?.let { r ->
                    if (r is app.loopdo.shared.task.RepeatRule.Weekly) app.loopdo.android.tasks.RepeatDetails(r, due ?: today, showNext = false) { repeatJson = it.toJson() }
                    Text("· " + app.loopdo.client.tasks.repeatLine(r, due ?: today), style = LoopDoType.small.copy(color = LoopDoColors.dim), modifier = Modifier.padding(bottom = 4.dp))
                }
            }
            BracketRow(
                BracketItem("cancel", idle = true, onClick = onDismiss),
                BracketItem("add ↵", primary = true, enabled = canAdd) { submit() },
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }

    if (pickingDate) {
        val todayMs = today.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (picked ?: today.plusDays(2)).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= todayMs
                override fun isSelectableYear(year: Int) = year >= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                Bracket("ok", primary = true) {
                    state.selectedDateMillis?.let {
                        picked = java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        whenChoice = When.PICKED
                    }
                    pickingDate = false
                }
            },
            dismissButton = { Bracket("cancel", idle = true) { pickingDate = false } },
        ) { DatePicker(state) }
    }
    if (pickingTime) {
        val state = rememberTimePickerState(initialHour = time?.hour ?: 18, initialMinute = time?.minute ?: 0, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            confirmButton = { Bracket("ok", primary = true) { time = LocalTime.of(state.hour, state.minute); pickingTime = false } },
            dismissButton = { Bracket("cancel", idle = true) { pickingTime = false } },
            text = { TimePicker(state) },
        )
    }
}

@Composable
private fun Chip(label: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) =
    Bracket(label, primary = on, idle = !on, enabled = enabled, onClick = onClick)
