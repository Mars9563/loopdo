package app.loopdo.android.settings

import androidx.compose.ui.text.input.ImeAction
import app.loopdo.screens.life.LifeScope
import app.loopdo.screens.life.WhatYouTrack
import app.loopdo.screens.life.TrackerReminders
import app.loopdo.screens.AdminBlock
import app.loopdo.screens.AdminActions
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.loopdo.android.notify.batteryLine
import app.loopdo.android.ui.Bare
import app.loopdo.android.ui.Gap
import app.loopdo.android.ui.Heading
import app.loopdo.android.ui.Mark
import app.loopdo.android.ui.Page
import app.loopdo.android.ui.Say
import app.loopdo.client.settings.Deleting
import app.loopdo.client.settings.SettingsViewModel
import app.loopdo.client.settings.deleteEnabled
import app.loopdo.client.settings.isGoodNews
import app.loopdo.look.Actions
import app.loopdo.look.Confirm
import app.loopdo.look.Field
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.Label
import app.loopdo.look.Line
import app.loopdo.look.Look
import app.loopdo.look.Note
import app.loopdo.look.Switch
import app.loopdo.look.Txt
import app.loopdo.look.Well
import app.loopdo.look.sentence
import app.loopdo.look.type
import app.loopdo.screens.DataRow
import app.loopdo.screens.HourKeys
import app.loopdo.screens.NameSheet
import app.loopdo.screens.ReminderRows
import app.loopdo.screens.ZoneRow
import app.loopdo.screens.zoneCity
import app.loopdo.client.onboarding.Zones

/** What the pages need from the activity (lock, notifications, sign out and the "save as" picker live there). */
class SettingsHost(
    val lockOn: Boolean, val onToggleLock: () -> Unit,
    val notificationsOff: Boolean, val onAllowNotifications: () -> Unit,
    val batteryUnrestricted: Boolean, val onAllowBattery: () -> Unit,
    val onSignOut: () -> Unit, val onExport: () -> Unit,
    /** Something the activity has to say (the lock switched, a failed sign-out). */
    val said: Say?,
)

@Composable
fun SettingsPages(vm: SettingsViewModel, host: SettingsHost, life: LifeScope? = null, other: Say? = null, onClose: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    /** null = the list, else "zone" or "delete". */
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var hours by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) { vm.refreshAdmin() }
    val say = message?.let { Say(it, it.hashCode().toLong(), !isGoodNews(it)) { vm.dismiss() } } ?: host.said ?: other
    if (page == "delete") return DeletePage(vm, host, say) { page = null }
    if (page == "zone") return ZonePage({ vm.setZone(it); page = null }) { page = null }
    val ui = state ?: return Page({ Heading("Settings", onBack = onClose) }, onBack = onClose) {}
    Page({ Heading("Settings", onBack = onClose, right = { Txt(ui.version, style = type.meta) }) }, onBack = onClose, say = say, scroll = scroll) {
        Label("Data", first = true); DataRow(ui, host.onExport)
        Label("Day")
        Line("Ends at", first = true) { Key(ui.dayEnd.toString(), on = hours, say = "The day ends at ${ui.dayEnd}") { hours = !hours } }
        if (hours) HourKeys(ui.dayEnd.hour, Modifier.padding(top = 4.dp, bottom = 14.dp)) { hours = false; if (it != ui.dayEnd.hour || ui.keep != null) vm.setDayEnd(it) }
        Line("Time zone") { Key(zoneCity(ui.zone.id), say = "Time zone ${ui.zone.id}") { page = "zone" } }
        ui.pending?.let { p -> Line(p) { ui.keep?.let { Key(it) { vm.keepCurrent() } } } }
        Note("A change starts when today ends, so today is never cut short.", Modifier.padding(top = 6.dp))
        Label("You")
        Line("Name", first = true) { Key(ui.name.ifEmpty { "Add" }, say = "Name: ${ui.name}") { naming = true } }
        life?.WhatYouTrack()
        Label("Reminders"); ReminderRows(ui.prefs) { vm.setPrefs(it) }; life?.TrackerReminders()
        Label("App")
        Line("App lock", first = true) { Switch(host.lockOn, "App lock") { host.onToggleLock() } }
        if (host.notificationsOff) Line("Notifications") { Txt("off", style = type.meta); Key("Allow", say = "Allow notifications", onClick = host.onAllowNotifications) }
        Line("Battery") { Txt(batteryLine(host.batteryUnrestricted), style = type.meta); if (!host.batteryUnrestricted) Key("Allow", say = "Allow unrestricted battery", onClick = host.onAllowBattery) }
        ui.admin?.let { AdminBlock(it, AdminActions({ on -> vm.setSignups(on) }, { e -> vm.invite(e) }, { e -> vm.uninvite(e) }) { vm.refreshAdmin() }) }
        Label("Account")
        Actions(Modifier.padding(top = 0.dp)) {
            Key("Sign out") { leaving = true }
            Spacer(Modifier.weight(1f))
            Key("Delete account", kind = Kind.HOT_TEXT) { vm.dismiss(); page = "delete" }
        }
    }
    if (naming) NameSheet(ui.name, { vm.setName(it) }) { naming = false }
    if (leaving) Confirm("Sign out?", if (ui.waitingNow) "${ui.data.first}. They must reach the server first." else "Everything is on the server. It comes back when you sign in.", "Sign out", { leaving = false; host.onSignOut() }) { leaving = false }
}

/** Every time zone, with a search. */
@Composable
fun ZonePage(onPick: (String) -> Unit, onBack: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val zones = remember(q) { if (q.isBlank()) Zones.all() else Zones.search(q) }
    Page({ Heading("Time zone", onBack = onBack, under = { Well(q, { q = it }, "Search a city", keyboard = KeyboardOptions(imeAction = ImeAction.Done)) }) }, onBack = onBack, scroll = null) {
        if (zones.isEmpty()) Note("No city by that name. Try a bigger one nearby.")
        LazyColumn(Modifier.fillMaxSize()) { itemsIndexed(zones, key = { _, z -> z }) { i, z -> ZoneRow(z, i == 0) { onPick(z) } } }
    }
}

/** What deleting means, a copy first, then the word typed out. */
@Composable
private fun DeletePage(vm: SettingsViewModel, host: SettingsHost, say: Say?, onBack: () -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    val busy by vm.busy.collectAsStateWithLifecycle()
    Page({ Heading("Delete account", onBack = onBack) }, onBack = onBack, say = say) {
        Txt("This deletes everything.", color = Look.hot)
        Note(
            "Every habit, tick, task, journal line, mood and photo, on the server and on every phone, and your sign-in. You have 7 days to change your mind. Encrypted backups keep it for up to 13 months.",
            Modifier.padding(top = 8.dp, bottom = 22.dp),
        )
        Field("First, keep a copy") { Row { Key("Export", onClick = host.onExport) } }
        Field("Type \"delete\" to confirm") { Well(typed, { typed = it.take(20) }, "", label = "Type delete to confirm", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false)) }
        Actions { Key("Delete in 7 days", kind = Kind.HOT, enabled = deleteEnabled(typed) && !busy) { vm.deleteAccount() } }
    }
}

/** For 7 days, on every phone, only this. */
@Composable
fun DeletingPage(state: Deleting, message: String?, onKeep: () -> Unit, onExport: () -> Unit, onSignOut: () -> Unit) = Bare {
    Mark(); Gap(20.dp)
    Txt(if (state.canKeep) "This account will be deleted on ${state.deleteOnLabel}." else "This account is being deleted.", color = Look.hot)
    if (state.canKeep) {
        Note("Until then nothing is lost. Sign in on any phone to change your mind.", Modifier.padding(top = 6.dp))
        Actions { Key("Keep my account", kind = Kind.PALE, onClick = onKeep) }
    }
    Actions { Key("Export", onClick = onExport); Key("Sign out", onClick = onSignOut) }
    message?.let { Note(it.sentence(), Modifier.padding(top = 16.dp), if (isGoodNews(it)) Look.green else Look.hot) }
}
