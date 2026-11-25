package app.loopdo.android.tasks

import app.loopdo.client.tasks.TasksViewModel

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.loopdo.android.ui.theme.Bracket
import app.loopdo.android.ui.theme.BracketItem
import app.loopdo.android.ui.theme.BracketRow
import app.loopdo.android.ui.theme.DashedRule
import app.loopdo.android.ui.theme.LoopDoColors
import app.loopdo.android.ui.theme.LoopDoType

/**
 * Manage lists (locked lists-tasks-v1, phone 3): every list with its open tasks and [rename], and NEW LIST. Rename opens a
 * card that can also delete it (its tasks go to the inbox; nothing is deleted with it). [open] = a list's open tasks.
 */
@Composable
fun ListsScreen(vm: TasksViewModel, open: ((String?) -> Int)? = null, onBack: () -> Unit) {
    val lists by vm.lists.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var newName by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var newError by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = editing != null) { editing = null }
    fun make() { if (newName.isNotBlank()) vm.saveList(null, newName, { newName = "" }) { newError = it } }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                Bracket("<", idle = true, onClick = onBack)
                Text("~/tasks/lists", style = LoopDoType.title.copy(color = LoopDoColors.accent))
            }
            lists.forEach { l ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("# ${l.name}", style = LoopDoType.body.copy(color = LoopDoColors.bright), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    val n = open?.invoke(l.id) ?: l.open
                    Text(if (l.id == null) "$n · default" else "$n", style = LoopDoType.small.copy(color = LoopDoColors.dim))
                    l.id?.let { id -> Bracket("rename", primary = true) { editing = id; name = l.name; error = null } }
                }
            }
            DashedRule(Modifier.padding(vertical = 8.dp))
            Text("NEW LIST", style = LoopDoType.label, modifier = Modifier.padding(bottom = 4.dp))
            LineInput(newName, { newName = it; newError = null }, "name", onEnter = { make() })
            newError?.let { Text(it, style = LoopDoType.small.copy(color = LoopDoColors.warn), modifier = Modifier.padding(top = 6.dp)) }
            BracketRow(
                BracketItem("cancel", idle = true) { newName = ""; newError = null; onBack() },
                BracketItem("save ↵", primary = true, enabled = newName.isNotBlank()) { make() },
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(40.dp))
        }
        val list = lists.firstOrNull { it.id != null && it.id == editing }
        if (list != null) {
            val none = remember { MutableInteractionSource() }
            val close = { editing = null; name = "" }
            fun save() = vm.saveList(list.id, name, close) { error = it }
            Box(Modifier.fillMaxSize().background(Color(0x8C000000)).clickable(none, indication = null, onClick = close).imePadding(), contentAlignment = Alignment.BottomCenter) {
                val shape = RoundedCornerShape(24.dp)
                Column(
                    Modifier.padding(14.dp).fillMaxWidth().background(Color(0xFA101826), shape).border(1.dp, Color(0x33BED7FF), shape)
                        .clickable(none, indication = null) {}.padding(16.dp),
                ) {
                    Text("# ${list.name}", style = LoopDoType.small.copy(color = LoopDoColors.dim), modifier = Modifier.padding(bottom = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    LineInput(name, { name = it; error = null }, "name", onEnter = { save() })
                    val n = open?.invoke(list.id) ?: list.open
                    Text(
                        "deleting a list moves its $n open ${if (n == 1) "task" else "tasks"} to the inbox. nothing is deleted with it.",
                        style = LoopDoType.small.copy(color = LoopDoColors.dim), modifier = Modifier.padding(top = 6.dp),
                    )
                    error?.let { Text(it, style = LoopDoType.small.copy(color = LoopDoColors.warn), modifier = Modifier.padding(top = 6.dp)) }
                    BracketRow(
                        BracketItem("delete list", danger = true) { vm.deleteList(list.id!!, close) },
                        BracketItem("save ↵", primary = true, enabled = name.isNotBlank()) { save() },
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}
