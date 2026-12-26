package app.loopdo.look

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.autoSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * One field of an edit form. It shows what is stored, also when that changes while the form is open (the other device);
 * from the moment someone changes it here, it is theirs. Without this, Save wrote the untouched fields back as they were
 * when the form opened, over the newer change (review of 2026-12). [keys] = which row the form is about.
 */
@Composable
fun <T> rememberStored(stored: T, vararg keys: Any?, saver: Saver<T, out Any> = autoSaver()): MutableState<T> {
    val field = rememberSaveable(*keys, stateSaver = saver) { mutableStateOf(stored) }
    var seen by rememberSaveable(*keys, stateSaver = saver) { mutableStateOf(stored) }
    if (seen != stored) { if (field.value == seen) field.value = stored; seen = stored }
    return field
}
