package app.loopdo.android.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.loopdo.android.ui.theme.LoopDoColors
import app.loopdo.android.ui.theme.LoopDoType

enum class Tab(val label: String) { TODAY("today"), HABITS("habits"), TASKS("tasks"), JOURNAL("journal"), STATS("stats") }

/** `[today] | [habits] | [tasks] | [journal] | [stats]`, the current tab in accent (five since M11: smaller, each as wide as its word). */
@Composable
fun LoopDoNavBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(LoopDoColors.navBar).navigationBarsPadding().padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEachIndexed { i, tab ->
            if (i > 0) Text("|", style = LoopDoType.small.copy(color = LoopDoColors.separator))
            val on = tab == selected
            Box(
                Modifier.weight(tab.label.length + 3f).height(48.dp).clickable(role = Role.Tab) { onSelect(tab) }.semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "[${tab.label}]", maxLines = 1, softWrap = false,
                    style = LoopDoType.control.copy(fontSize = 12.5.sp, color = if (on) LoopDoColors.accent else LoopDoColors.dim, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                )
            }
        }
    }
}
