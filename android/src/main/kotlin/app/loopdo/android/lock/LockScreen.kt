package app.loopdo.android.lock

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.loopdo.android.ui.Bare
import app.loopdo.android.ui.Mark
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Note

/** The locked app. It asks for the fingerprint at once; the key asks again after a cancel. */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Bare(center = true) {
        Mark()
        Note("Locked. Your fingerprint or the phone's screen lock opens it. The widget keeps working.", Modifier.padding(top = 8.dp, bottom = 18.dp))
        Row { Key("Unlock", kind = Kind.PALE, onClick = onUnlock) }
    }
}
