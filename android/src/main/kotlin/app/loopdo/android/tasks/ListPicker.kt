package app.loopdo.android.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.loopdo.android.ui.theme.Bracket
import app.loopdo.android.ui.theme.LoopDoColors
import app.loopdo.android.ui.theme.LoopDoType

/** Makes a list: name, then its id once it is stored, or a refusal in plain words (what was typed stays). */
typealias NewList = (name: String, onMade: (String) -> Unit, onError: (String) -> Unit) -> Unit

/** `# errands`: a list chip (the locked lists have no brackets), with a full-size touch target. */
@Composable
fun ListChip(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp),
    contentAlignment = Alignment.Center,
) {
    Text(
        label, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = LoopDoType.small.copy(color = if (on) LoopDoColors.accent else LoopDoColors.dim, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
    )
}

/** A one-line terminal input: enter sends it. */
@Composable
fun LineInput(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, focus: Boolean = false, onEnter: () -> Unit) = Box(
    modifier.fillMaxWidth().heightIn(min = 48.dp).background(Color(0x40000000), RoundedCornerShape(12.dp))
        .border(1.dp, LoopDoColors.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 12.dp),
    contentAlignment = Alignment.CenterStart,
) {
    val requester = remember { FocusRequester() }
    // Focus also scrolls it above the keyboard.
    if (focus) LaunchedEffect(Unit) { requester.requestFocus() }
    if (value.isEmpty()) Text(placeholder, style = LoopDoType.body.copy(color = LoopDoColors.done))
    BasicTextField(
        value, onChange, singleLine = true, textStyle = LoopDoType.body, cursorBrush = SolidColor(LoopDoColors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onEnter() }),
        modifier = Modifier.fillMaxWidth().focusRequester(requester),
    )
}

/**
 * Every list as a chip, `[+ list]` at the end (locked lists-tasks-v1, phone 4): it opens a name field right here; the
 * new list is made and picked without leaving the sheet or losing what was typed. [newName] null = the field is closed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListPicker(
    lists: List<Pair<String, String>>, selected: String?, onPick: (String?) -> Unit,
    newName: String?, onNewName: (String?) -> Unit, onMake: () -> Unit,
) = Column {
    FlowRow {
        ListChip("# inbox", selected == null) { onPick(null) }
        lists.forEach { (id, name) -> ListChip("# $name", selected == id) { onPick(id) } }
        Bracket("+ list", primary = true) { onNewName(if (newName == null) "" else null) }
    }
    if (newName != null) LineInput(newName, { onNewName(it) }, "new list name", focus = true, onEnter = onMake)
}
