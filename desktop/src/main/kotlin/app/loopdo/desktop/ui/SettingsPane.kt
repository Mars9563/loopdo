package app.loopdo.desktop.ui

import app.loopdo.screens.life.WhatYouTrack
import app.loopdo.screens.life.TrackerReminders
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.loopdo.client.settings.SettingsUi
import app.loopdo.look.Actions
import app.loopdo.look.Fact
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Line
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import app.loopdo.look.Switch
import app.loopdo.look.Txt
import app.loopdo.look.sentence
import app.loopdo.look.type
import app.loopdo.screens.AdminActions
import app.loopdo.screens.AdminBlock
import app.loopdo.screens.NameSheet
import app.loopdo.screens.ReminderRows
import app.loopdo.screens.life.LifeScope
import app.loopdo.screens.name
import app.loopdo.shared.remind.ReminderPrefs

/** This laptop's own switches (not synced). */
data class LaptopSettings(val pingsOn: Boolean, val autostartOn: Boolean, val pinOn: Boolean, val email: String)

interface SettingsActions {
    fun rename(name: String)
    fun setPrefs(p: ReminderPrefs)
    fun setPings(on: Boolean)
    fun setAutostart(on: Boolean)
    fun setPin(pin: String)
    fun checkPin(pin: String): Boolean
    fun clearPin()
    fun signOut()
}

/** What is shared with the phone on the left, what belongs to this laptop on the right. */
@Composable
fun SettingsPane(s: SettingsUi, laptop: LaptopSettings, act: SettingsActions, admin: AdminActions, life: LifeScope? = null) {
    var naming by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf<PinStep?>(null) }
    var how by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    Page({ PageTop("Settings") { Txt(s.version, style = type.meta) } }) {
        Pocket(1f) {
            Label("You", first = true)
            Line("Name", first = true) { Key(s.name.ifBlank { "Not set" }, say = "Name: ${s.name.ifBlank { "not set" }}. Changes it.") { naming = true } }
            life?.WhatYouTrack()
            Label("Reminders", "shared with the phone")
            ReminderRows(s.prefs, act::setPrefs); life?.TrackerReminders()
            Label("Day", "change it on the phone")
            Fact("Ends at", s.dayEnd.toString(), first = true)
            Fact("Time zone", s.zone.id.replace('_', ' '))
            s.pending?.let { Note(it.sentence(), Modifier.padding(top = 6.dp), Look.amber) }
        }
        Pocket(1f) {
            Label("This laptop", first = true)
            Line("Reminders here", first = true) { Switch(laptop.pingsOn, "Reminders on this laptop", onChange = act::setPings) }
            Line("Start at login") { Switch(laptop.autostartOn, "Start at login", onChange = act::setAutostart) }
            Line("Quick add", note = "Meta + J") { Key("How", on = how, say = "How to set up quick add") { how = !how } }
            if (how) Note("System Settings, Keyboard, Shortcuts, Add new, Command. Use ~/.local/bin/loopdo --quick, then press Meta + J.", Modifier.padding(bottom = 12.dp))
            Line("Pin lock", note = "after an hour") {
                if (laptop.pinOn) Key("Change pin") { pin = PinStep.OLD_FOR_CHANGE }
                Switch(laptop.pinOn, "Pin lock") { pin = if (laptop.pinOn) PinStep.OLD_FOR_OFF else PinStep.NEW }
            }
            Label("Data")
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) { Txt(s.data.first.sentence(), Modifier.weight(1f), type.small, if (s.waitingNow) Look.amber else Look.green); s.data.second?.let { Txt(it.sentence(), style = type.small) } }
            Fact("Export, delete account", "on the phone")
            Label("Account")
            Line(laptop.email, first = true) { Key(if (sure) "Sure? Sign out" else "Sign out", kind = Kind.HOT) { if (sure) { sure = false; act.signOut() } else sure = true } }
            Note("Signing out keeps everything that is waiting to upload.", Modifier.padding(top = 4.dp))
        }
        s.admin?.let { a -> Pocket(1f) { AdminBlock(a, admin) } }
    }
    if (naming) NameSheet(s.name, { act.rename(it.trim()) }) { naming = false }
    pin?.let { PinSheet(it, act) { pin = null } }
}

/** Turning the pin lock on, changing it, or turning it off. */
private enum class PinStep(val title: String, val note: String) {
    NEW("New pin", "4 digits, for this laptop only. The phone keeps its own lock."), AGAIN("Once more", "Type the same 4 digits again."),
    OLD_FOR_CHANGE("Your pin now", "Then you type the new one twice."), OLD_FOR_OFF("Your pin", "Then the lock is off."),
}

@Composable
private fun PinSheet(start: PinStep, act: SettingsActions, onClose: () -> Unit) = Sheet("Pin lock", onClose) {
    var step by remember { mutableStateOf(start) }
    var chosen by remember { mutableStateOf("") }
    var line by remember { mutableStateOf<String?>(null) }
    fun typed(pin: String) {
        line = null
        when (step) {
            PinStep.NEW -> { chosen = pin; step = PinStep.AGAIN }
            PinStep.AGAIN -> if (pin == chosen) { act.setPin(pin); onClose() } else { step = PinStep.NEW; line = "They didn't match. Once more from the start." }
            PinStep.OLD_FOR_CHANGE -> if (act.checkPin(pin)) step = PinStep.NEW else line = "That's not the pin."
            PinStep.OLD_FOR_OFF -> if (act.checkPin(pin)) { act.clearPin(); onClose() } else line = "That's not the pin."
        }
    }
    SheetTitle(step.title)
    // A fresh field for each step (one used again kept the last step's digits).
    key(step) {
        var digits by remember { mutableStateOf("") }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        PinWells(digits, focus) { digits = it; if (it.length == 4) { digits = ""; typed(it) } }
    }
    Note(line ?: step.note, Modifier.padding(top = 14.dp), if (line == null) Look.dim else Look.hot)
    Actions { Spacer(Modifier.weight(1f)); Key("Cancel", kind = Kind.TEXT, onClick = onClose) }
}
