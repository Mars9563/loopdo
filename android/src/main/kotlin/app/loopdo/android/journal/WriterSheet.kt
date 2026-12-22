package app.loopdo.android.journal

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.loopdo.look.Actions
import app.loopdo.look.Foot
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Look
import app.loopdo.look.MoodKeys
import app.loopdo.look.Note
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Well
import app.loopdo.look.sentence

/**
 * The widget's journal pop-up: the day, the time a line saved now gets, one mood and the line. Tapping outside or Back
 * calls [onCancel]; the caller keeps what was typed (a draft is never thrown away).
 */
@Composable
fun WriterSheet(
    title: String, stamp: String, text: String, onText: (String) -> Unit, mood: Int?, onMood: (Int?) -> Unit, error: String?, notice: String?,
    onOpenApp: () -> Unit, onCancel: () -> Unit, onSave: () -> Unit,
) = Sheet("Journal", onCancel) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    SheetTitle(title, stamp)
    MoodKeys(mood, onMood = onMood)
    notice?.let { Note(it.sentence(), Modifier.padding(top = 14.dp), Look.amber) }
    Well(text, onText, "What's happening?", Modifier.padding(top = 17.dp), Modifier.focusRequester(focus), lines = 2, label = "Journal line", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
    error?.let { Note(it.sentence(), Modifier.padding(top = 8.dp), Look.hot) }
    Foot {
        Actions {
            Key("Open app", kind = Kind.TEXT, onClick = onOpenApp)
            Spacer(Modifier.weight(1f))
            Key("Cancel", kind = Kind.TEXT, onClick = onCancel)
            Key("Save", kind = Kind.PALE, enabled = text.isNotBlank(), onClick = onSave)
        }
    }
}
