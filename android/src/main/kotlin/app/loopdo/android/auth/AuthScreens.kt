package app.loopdo.android.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.loopdo.android.ui.Bare
import app.loopdo.android.ui.Mark
import app.loopdo.client.auth.AuthProblem
import app.loopdo.client.auth.AuthRepository
import app.loopdo.look.Actions
import app.loopdo.look.Field
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.sentence
import app.loopdo.look.type
import app.loopdo.screens.CodeWells
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class CodeMode { SIGNUP, RESET }

/** Sign in, make an account or reset the password; the last two ask for an emailed code. */
@Composable
fun AuthFlow(auth: AuthRepository, google: GoogleSignIn) {
    var email by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf<CodeMode?>(null) }
    val m = mode
    if (m == null) SignInScreen(auth, google, email, { email = it }) { mode = it } else CodeScreen(auth, email, m) { mode = null }
}

@Composable
private fun Password(value: String, label: String, onDone: () -> Unit, onChange: (String) -> Unit) = Field(label) {
    Well(value, onChange, "", label = label, hidden = PasswordVisualTransformation(), keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), onDone = onDone)
}

@Composable
private fun SignInScreen(auth: AuthRepository, google: GoogleSignIn, email: String, onEmail: (String) -> Unit, onCodeSent: (CodeMode) -> Unit) {
    var password by remember { mutableStateOf("") } // never written to the saved state
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val activity = LocalContext.current
    fun run(then: () -> Unit = {}, block: suspend () -> Result<Unit>) {
        if (busy) return
        busy = true; error = null
        scope.launch { block().onSuccess { then() }.onFailure { error = it.message }; busy = false }
    }
    val signIn = { run { auth.signIn(email, password) } }
    Bare {
        Mark()
        Note("A day can only be ticked while it is that day.", Modifier.padding(bottom = 34.dp))
        Field("Email") { Well(email, onEmail, "", label = "Email", keyboard = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)) }
        Password(password, "Password", signIn) { password = it }
        error?.let { Note(it.sentence(), Modifier.padding(bottom = 14.dp), Look.hot) }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val wide = Modifier.fillMaxWidth()
            Key(if (busy) "One moment" else "Sign in", wide, Kind.PALE, enabled = !busy, onClick = signIn)
            Key("Create account", wide, enabled = !busy) { run({ onCodeSent(CodeMode.SIGNUP) }) { auth.signUp(email, password) } }
            Key("Continue with Google", wide, enabled = !busy) {
                run {
                    google.idToken(activity).mapCatching { pair -> if (pair != null) auth.signInWithGoogle(pair.first, pair.second).getOrThrow() }
                        .recoverCatching { throw AuthProblem("google sign-in didn't work: ${it.message ?: "try again"}") }
                }
            }
            Key("Forgot the password?", wide, Kind.TEXT, enabled = !busy) { run({ onCodeSent(CodeMode.RESET) }) { auth.sendReset(email) } }
        }
        Note("Your data lives on this phone first and is backed up to your own server.", Modifier.padding(top = 30.dp))
    }
}

@Composable
private fun CodeScreen(auth: AuthRepository, email: String, mode: CodeMode, onBack: () -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var resendIn by remember { mutableIntStateOf(60) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(resendIn) { if (resendIn > 0) { delay(1000); resendIn -= 1 } }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun verify() {
        if (busy || code.length != 6) return
        busy = true; error = null
        scope.launch {
            (if (mode == CodeMode.SIGNUP) auth.verifyCode(email, code) else auth.resetWithCode(email, code, password)).onFailure { error = it.message }
            busy = false
        }
    }
    Bare(onBack = onBack) {
        Txt("Enter the code", Modifier.semantics { heading() }, type.title)
        Note("We sent 6 digits to ${email.trim()}. It works for one hour. Check spam if it isn't there.", Modifier.padding(top = 5.dp, bottom = 22.dp))
        // A new account goes on after the sixth digit; a reset still needs the new password.
        CodeWells(code, { v -> val typed = v != code; code = v; if (typed && v.length == 6 && mode == CodeMode.SIGNUP) verify() }, Modifier.focusRequester(focus).padding(bottom = 22.dp))
        if (mode == CodeMode.RESET) Password(password, "New password", ::verify) { password = it }
        error?.let { Note(it.sentence(), color = Look.hot) }
        Actions {
            Key(if (busy) "One moment" else if (mode == CodeMode.SIGNUP) "Verify" else "Set password", kind = Kind.PALE, enabled = !busy && code.length == 6, onClick = ::verify)
            Key(if (resendIn > 0) "Resend in 0:%02d".format(java.util.Locale.ROOT, resendIn) else "Resend", kind = Kind.TEXT, enabled = resendIn == 0 && !busy) {
                scope.launch { (if (mode == CodeMode.SIGNUP) auth.resendCode(email) else auth.sendReset(email)).onFailure { error = it.message }; resendIn = 60 }
            }
        }
    }
}
