package app.loopdo.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.loopdo.client.settings.AccountLine
import app.loopdo.client.settings.AdminUi
import app.loopdo.client.settings.ago
import app.loopdo.client.settings.backupLine
import app.loopdo.look.Actions
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Line
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.RoundKey
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Switch
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.groove
import app.loopdo.look.type
import java.time.Duration
import java.time.Instant

/** What the admin's part of Settings can do. */
class AdminActions(val signups: (Boolean) -> Unit, val invite: (String) -> Unit, val uninvite: (String) -> Unit, val again: () -> Unit)

/** Only the admin sees this (owner, 2026-12-25): who may join, who is here, and whether the server is well. Never what anyone wrote. */
@Composable
fun AdminBlock(a: AdminUi, act: AdminActions) = Column(Modifier.fillMaxWidth()) {
    var inviting by rememberSaveable { mutableStateOf(false) }
    val signups = a.signups; val health = a.health; val accounts = a.accounts
    Label("Admin", "only you see this")
    if (a.failed) Line(if (signups == null && accounts == null) "No answer from the server" else "The server answered only in part", first = true) { Key("Try again", onClick = act.again) }
    if (signups == null && accounts == null) return@Column if (a.failed) Unit else Note("Asking the server", Modifier.padding(vertical = 14.dp))
    signups?.let { on -> Line("New sign-ups", first = !a.failed, note = if (on) "anyone can join" else "only invited people") { Switch(on, "New sign-ups", onChange = act.signups) } }
    Line("Invite one person") { Key("Invite", say = "Invite one person by email") { inviting = true } }
    a.invites.orEmpty().forEach { i -> Person(i.email, "invited, not here yet") { RoundKey(Icons.x, "Take back the invite for ${i.email}", flat = true) { act.uninvite(i.email) } } }
    accounts?.let { Label("Accounts", "${it.size}") }
    accounts?.forEachIndexed { i, x -> Person(x.email, synced(x, health?.serverTime), first = i == 0) { if (x.admin) Txt("Admin", style = type.meta) } }
    health?.let { h ->
        val (words, late) = backupLine(h)
        Label("Server"); Line("Working", first = true) { Txt(words, style = type.meta, color = if (late) Look.amber else Look.green) }
    }
    if (inviting) InviteSheet({ act.invite(it); inviting = false }) { inviting = false }
}

private fun synced(a: AccountLine, now: Instant?): String = a.lastSync?.let { "Synced " + ago(Duration.between(it, now ?: Instant.now()).coerceAtLeast(Duration.ZERO)) } ?: "Never synced"

@Composable
private fun Person(email: String, note: String, first: Boolean = false, right: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().groove(!first).heightIn(min = 54.dp).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Txt(email, style = type.small, maxLines = 1); Txt(note, style = type.tiny) }
        right()
    }

@Composable
private fun InviteSheet(onInvite: (String) -> Unit, onClose: () -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    val good = Regex("""[^@\s]+@[^@\s]+\.[^@\s]+""").matches(email.trim())
    val save = { if (good) onInvite(email.trim()) }
    Sheet("Invite one person", onClose) {
        SheetTitle("Invite one person")
        Well(email, { email = it.take(120) }, "Their email", onDone = save, keyboard = KeyboardOptions(KeyboardCapitalization.None, false, KeyboardType.Email, ImeAction.Done))
        Note("This email can make an account even while sign-ups are off. No message is sent, so tell them yourself.", Modifier.padding(top = 12.dp))
        Actions { Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose); Key("Invite", kind = Kind.PALE, enabled = good, onClick = save) }
    }
}
