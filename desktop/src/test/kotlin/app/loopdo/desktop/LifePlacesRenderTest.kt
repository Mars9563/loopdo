package app.loopdo.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.loopdo.client.habits.habitDetail
import app.loopdo.client.settings.SettingsUi
import app.loopdo.client.today.DemoUi
import app.loopdo.client.today.TodayModel
import app.loopdo.client.today.demoLine
import app.loopdo.desktop.ui.*
import app.loopdo.look.Hue
import app.loopdo.look.LocalAccent
import app.loopdo.look.LocalDesk
import app.loopdo.look.Selector
import app.loopdo.look.Sheet
import app.loopdo.look.pocket
import app.loopdo.screens.HabitDetailView
import app.loopdo.screens.HabitEditor
import app.loopdo.screens.HabitEditorUi
import app.loopdo.screens.HabitPad
import app.loopdo.screens.HabitWays
import app.loopdo.screens.HabitsOverview
import app.loopdo.look.PadGrid
import app.loopdo.screens.life.*
import app.loopdo.screens.rememberLogHands
import app.loopdo.shared.remind.ReminderPrefs
import java.time.LocalTime
import java.time.YearMonth
import kotlin.test.Test

/** Today, Habits, Stats and Settings with what you track in them, to be laid next to the locked pictures. */
class LifePlacesLaptopRenderTest {
    private fun shell(name: String, place: Place, w: Int = 1520, h: Int = 860, body: @Composable () -> Unit) = LifeRender.check("place-$name", w, h) { Shell(place, {}, Saved("All saved", "just now"), "7h 20m left today") { body() } }
    private val model: TodayModel get() = LifeRender.scope().ui.goals.model
    @Test fun `today with its tiles`() = listOf(Triple("today", 1520, 860), Triple("today-small", 1000, 640)).forEach { (n, w, h) ->
        shell(n, Place.TODAY, w, h) { TodayPane(model, demoLine(), DemoUi, TodayLinks(), elsewhere = 7, hands = rememberLogHands(), life = LifeRender.scope()) { Writer(model.date, model.date, LocalTime.of(20, 40), JournalPaneRenderTest.FakeUi, { null }) } }
    }
    @Test fun `habits with their keys`() = listOf("vocab", "read").forEach { id -> shell("habits-$id", Place.HABITS) { HabitsPane(LifeSample.habitsData, id, HabitsPaneRenderTest.NoList, {}, {}, { HabitWays(listOf("g" to "JLPT N5")) }) {} } }
    @Test fun `a month in stats`() = shell("month", Place.STATS) { MonthPane(LifeRender.scope(), LifeSample.input) {} }
    @Test fun `settings with what you track`() = shell("settings", Place.SETTINGS, h = 1500) {
        val ui = SettingsUi("all saved" to "last synced 20:15", false, LocalTime.of(4, 0), LifeSample.zone, null, null, "kaze", ReminderPrefs(), null, "1.2.0")
        val act = object : SettingsActions {
            override fun rename(name: String) {}; override fun setPrefs(p: ReminderPrefs) {}; override fun setPings(on: Boolean) {}; override fun setAutostart(on: Boolean) {}; override fun setPin(pin: String) {}
            override fun checkPin(pin: String) = false; override fun clearPin() {}; override fun signOut() {}
        }
        SettingsPane(ui, LaptopSettings(pingsOn = true, autostartOn = true, pinOn = true, email = "you@example.com"), act, NoAdmin, LifeRender.scope())
    }
}

class LifePlacesPhoneRenderTest {
    private val s get() = LifeRender.scope()
    @Test fun `today on the phone`() = LifeRender.small("today", 980, Hue.ICE) { s.Tiles(); val m = s.ui.goals.model; PadGrid(m.habits) { h, mod -> HabitPad(h, DemoUi, {}, mod) }; m.off.forEach { OffRow(it, {}) {} } }
    @Test fun `the add sheet's forms`() = AddMode.entries.filter { it.tracks }.forEach { mode -> LifeRender.small("add-${mode.words}", 760, Hue.ICE) { val l = s; Sheet("Add", {}) { Selector(l.addModes().map { it to it.words }, mode) {}; l.AddForm(mode) {} } } }
    @Test fun `habits on the phone`() {
        val d = LifeSample.habitsData
        LifeRender.small("habits", 700, Hue.CYAN) { HabitsOverview(d.list, HabitsPaneRenderTest.NoList) {} }
        for (id in listOf("kanji", "read")) LifeRender.small("habit-$id", 1150, Hue.CYAN) { HabitDetailView(habitDetail(d.habit(id)!!, d.schedules, d.logs, d.today, YearMonth.from(d.today), d.colors.getValue(id))!!, d.today, HabitWays(listOf("g" to "JLPT N5"))) {} }
        LifeRender.small("habit-new", 1100, Hue.CYAN) { HabitEditor(null, d.today, NoSave, "teal") {} }
    }
    @Test fun `a month in stats, and settings`() {
        LifeRender.small("month", 2000, Hue.MAGENTA) { val l = s; l.monthBlocks(l.life.month).forEachIndexed { i, b -> b(i == 0) }; l.WorthKnowing(LifeSample.input, l.life.month) }
        LifeRender.small("settings", 760, Hue.ICE) { val l = s; l.WhatYouTrack(first = true); l.TrackerReminders() }
    }
    private object NoSave : HabitEditorUi { override fun save(draft: app.loopdo.client.habits.HabitDraft, onSaved: () -> Unit, onError: (String) -> Unit) {}; override fun archive() {} }
}
