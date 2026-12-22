package app.loopdo.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import app.loopdo.client.popup.PopupViewModel
import app.loopdo.client.popup.journalDateToOpen
import app.loopdo.client.today.short
import app.loopdo.desktop.DesktopGraph
import app.loopdo.desktop.quick.QuickItem
import app.loopdo.desktop.quick.parseQuick
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.plate
import app.loopdo.look.sentence
import app.loopdo.look.type as words
import java.time.LocalDate

/**
 * Quick add: one line over whatever you are doing. Words → a journal line with the time of now; `t …` → a task in the
 * inbox. Enter saves and closes; Esc closes and keeps the words. A line started before the day ended opens on its own
 * day and is saved there (the phone pop-up's rule, `journalDateToOpen`).
 */
@Composable
fun QuickAdd(g: DesktopGraph, vm: PopupViewModel, onClose: () -> Unit) {
    val setup by produceState<Triple<LocalDate, LocalDate, String>?>(null) {
        val today = g.today()
        value = Triple(today, journalDateToOpen(today, g.drafts.dates().filter { g.drafts.line(it).first.isNotEmpty() }.toSet()), g.stampNow())
    }
    val (today, date, stamp) = setup ?: return
    val earlier = date != today
    var text by remember(date) { mutableStateOf(vm.lineDraft(date).first) }
    val error by vm.error.collectAsState()
    val save = {
        when (val q = parseQuick(text)) {
            is QuickItem.Journal -> vm.saveLine(date, q.text, earlier) { onClose() }
            is QuickItem.Task -> vm.addTask(q.title, null, null, null) { vm.keepLineDraft(date, "", g.trustedClock.now().instant, earlier); onClose() }
            null -> Unit
        }
    }
    QuickPlate(date.short() + if (earlier) ", not saved before the day ended" else "", stamp.takeIf { !earlier }, text, { text = it; vm.keepLineDraft(date, it, g.trustedClock.now().instant, earlier) }, error, save, onClose)
}

@Composable
fun QuickPlate(day: String, stamp: String?, text: String, onText: (String) -> Unit, error: String?, onSave: () -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxSize().padding(1.dp).plate(16.dp).padding(horizontal = 19.dp, vertical = 16.dp), Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Txt(day, style = words.meta); Txt("Esc closes, your words are kept", style = words.meta) }
        Well(
            text, onText, "What's happening?", label = "Quick add", onDone = onSave, before = stamp?.let { { Txt(it, style = words.meta) } },
            field = Modifier.focusRequester(focus).onPreviewKeyEvent { e -> (e.key == Key.Escape && e.type == KeyEventType.KeyDown).also { if (it) onClose() } },
        )
        if (error != null) Note(error.sentence(), color = Look.hot) else Note("Enter saves a journal line. Start with t and a space for a task in the inbox.")
    }
}
