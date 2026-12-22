package app.loopdo.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.loopdo.look.Field
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.plate
import app.loopdo.look.pocket
import app.loopdo.look.sentence
import app.loopdo.look.type
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A plate in the middle of the dark window: sign-in, the lock, the start-up lines. */
@Composable
fun Middle(width: Dp, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().background(Color.Black).pocket().verticalScroll(rememberScrollState()).padding(24.dp), Alignment.Center) {
    Column(Modifier.width(width).plate(18.dp).padding(horizontal = 30.dp, vertical = 28.dp), content = content)
}

/** The first start: the same account as the phone. */
@Composable
fun SignInScreen(signIn: suspend (String, String) -> Result<Unit>, google: (suspend () -> Result<Unit>)? = null) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf(false) }
    var googleJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    // One at a time: a Google attempt waits for the browser; however it ends (even cancelled) the form works again.
    val goGoogle = {
        if (google != null && !busy && !waiting) googleJob = scope.launch {
            waiting = true; error = null
            try { google().onFailure { error = it.message ?: "that didn't work. try again." } } finally { waiting = false }
        }
    }
    val go: () -> Unit = {
        if (!busy && !waiting && email.isNotBlank() && password.isNotEmpty()) scope.launch {
            busy = true; error = null
            signIn(email, password).onFailure { error = it.message ?: "that didn't work. try again." }
            busy = false
        }
    }
    Middle(440.dp) {
        Txt("loopdo_", style = type.mark)
        Note("Sign in with the same account as your phone.", Modifier.padding(bottom = 26.dp))
        Field("Email") { Well(email, { email = it; error = null }, "", label = "Email", onDone = go) }
        Field("Password") { Well(password, { password = it; error = null }, "", label = "Password", hidden = PasswordVisualTransformation(), onDone = go) }
        error?.let { Note(it.sentence(), Modifier.padding(bottom = 14.dp), Look.hot) }
        Key(if (busy) "One moment" else "Sign in", Modifier.fillMaxWidth(), Kind.PALE, enabled = !busy && !waiting, onClick = go)
        if (google != null) Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (waiting) {
                Note("Finish in your browser.", Modifier.weight(1f))
                // Stops the wait (supabase-kt stops its callback server), so email sign-in works at once (review I3).
                Key("Cancel", kind = Kind.TEXT) { googleJob?.cancel() }
            } else Key("Continue with Google", Modifier.fillMaxWidth(), enabled = !busy, onClick = { goGoogle() })
        }
        Note("No account yet? Make one on the phone first. Your data stays on this laptop too, so it works offline.", Modifier.padding(top = 24.dp))
    }
}

/** One quiet line while the app starts ("Restoring your data"). */
@Composable
fun CenterLine(text: String) = Middle(440.dp) { Txt("loopdo_", style = type.mark); Note(text, Modifier.padding(top = 4.dp)) }

/** Another account's changes are still on this laptop: the message and a way out. */
@Composable
fun BlockedScreen(message: String, onSignOut: () -> Unit) = Middle(520.dp) {
    Txt("loopdo_", style = type.mark)
    Txt(message.sentence(), Modifier.padding(top = 8.dp, bottom = 20.dp), color = Look.hot)
    Key("Sign out", onClick = onSignOut)
}
