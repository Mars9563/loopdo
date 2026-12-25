package app.loopdo.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import app.loopdo.client.settings.SettingsUi
import app.loopdo.shared.remind.ReminderPrefs
import app.loopdo.desktop.ui.LaptopSettings
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.desktop.ui.SettingsActions
import app.loopdo.desktop.ui.SettingsPane
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SettingsPaneTest {
    private val ui = SettingsUi(
        data = "all saved" to "last synced 20:15", waitingNow = false, dayEnd = LocalTime.of(4, 0), zone = ZoneId.of("Asia/Kolkata"),
        pending = null, keep = null, name = "kaze", prefs = ReminderPrefs(), admin = null, version = "1.0.0",
    )

    private class Acts : SettingsActions {
        val log = mutableListOf<String>()
        var stored: String? = null
        override fun rename(name: String) { log += "name $name" }
        override fun setPrefs(p: ReminderPrefs) { log += "prefs habits=${p.habits} tasks=${p.tasks} journal=${p.journal}" }
        override fun setPings(on: Boolean) { log += "pings $on" }
        override fun setAutostart(on: Boolean) { log += "autostart $on" }
        override fun setPin(pin: String) { stored = pin; log += "pin set" }
        override fun checkPin(pin: String) = pin == stored
        override fun clearPin() { stored = null; log += "pin off" }
        override fun signOut() { log += "sign out" }
    }

    private fun laptop(pings: Boolean = true, autostart: Boolean = true, pin: Boolean = false) = LaptopSettings(pings, autostart, pin, "you@example.com")

    @Test
    fun `every row is there, with the phone-only ones read-only`() = runComposeUiTest {
        setContent { LoopDoTheme { SettingsPane(ui, laptop(), Acts(), NoAdmin) } }
        listOf("Settings", "You", "Name", "Reminders", "shared with the phone", "Habits", "Tasks", "Journal", "Before the day ends", "Weekly review",
            "This laptop", "Reminders here", "Start at login", "Quick add", "Pin lock", "Day", "change it on the phone", "Ends at", "04:00",
            "Time zone", "Asia/Kolkata", "Data", "Export, delete account", "on the phone", "Account", "you@example.com", "Sign out",
        ).forEach { onAllNodesWithText(it).onFirst().assertExists() }
    }

    @Test
    fun `this laptop's switches and the shared reminders call through`() = runComposeUiTest {
        val a = Acts()
        setContent { LoopDoTheme { SettingsPane(ui, laptop(autostart = false), a, NoAdmin) } }
        listOf("Reminders on this laptop", "Start at login", "Habit reminders").forEach { onNodeWithContentDescription(it).performScrollTo().performClick() }
        waitForIdle()
        assertEquals(listOf("pings false", "autostart true", "prefs habits=false tasks=true journal=true"), a.log)
    }

    @Test
    fun `pin lock on asks twice, a wrong second one starts over`() = runComposeUiTest {
        val a = Acts()
        setContent { LoopDoTheme { SettingsPane(ui, laptop(), a, NoAdmin) } }
        onNodeWithContentDescription("Pin lock").performScrollTo().performClick(); waitForIdle()
        fun type(pin: String) { onNode(hasSetTextAction()).performTextInput(pin); waitForIdle() }
        onNodeWithText("New pin").assertExists(); type("4821")
        onNodeWithText("Once more").assertExists(); type("4822")
        onNodeWithText("They didn't match. Once more from the start.").assertExists()
        assertEquals(null, a.stored)
        type("4821"); type("4821")
        assertEquals("4821", a.stored)
        onNodeWithText("Once more").assertDoesNotExist()
    }

    @Test
    fun `turning the pin lock off asks for the pin`() = runComposeUiTest {
        val a = Acts().apply { stored = "4821" }
        setContent { LoopDoTheme { SettingsPane(ui, laptop(pin = true), a, NoAdmin) } }
        onNodeWithContentDescription("Pin lock").performScrollTo().performClick(); waitForIdle()
        onNode(hasSetTextAction()).performTextInput("1111"); waitForIdle()
        onNodeWithText("That's not the pin.").assertExists()
        assertEquals("4821", a.stored)
        onNode(hasSetTextAction()).performTextInput("4821"); waitForIdle()
        assertEquals(null, a.stored)
    }

    @Test
    fun `sign out asks once more first`() = runComposeUiTest {
        val a = Acts()
        setContent { LoopDoTheme { SettingsPane(ui, laptop(), a, NoAdmin) } }
        onNodeWithText("Sign out").performScrollTo().performClick(); waitForIdle()
        assertTrue("sign out" !in a.log, "not on the first click")
        onNodeWithText("Sure? Sign out").performClick(); waitForIdle()
        assertEquals("sign out", a.log.last())
    }
}
