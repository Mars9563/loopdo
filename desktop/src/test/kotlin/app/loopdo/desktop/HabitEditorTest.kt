package app.loopdo.desktop

import androidx.compose.ui.Modifier
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import app.loopdo.client.habits.EditorStart
import app.loopdo.client.habits.HabitDraft
import app.loopdo.screens.HabitEditor
import app.loopdo.screens.HabitEditorUi
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.Recurrence
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class HabitEditorTest {
    private val today = LocalDate.of(2026, 11, 19)

    private class Rec : HabitEditorUi {
        val saved = mutableListOf<HabitDraft>()
        override fun save(draft: HabitDraft, onSaved: () -> Unit, onError: (String) -> Unit) { saved += draft }
        override fun archive() {}
    }

    @Test
    fun `a too-short title shows the phone's message and saves nothing`() = runComposeUiTest {
        val rec = Rec()
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { HabitEditor(null, today, rec) {} } } }
        onAllNodes(hasSetTextAction()).onFirst().performTextInput("ab")
        onNodeWithText("Create").performScrollTo().performClick()
        onNodeWithText("That title is too short. Use at least 3 characters.").assertExists()
        assertTrue(rec.saved.isEmpty())
    }

    @Test
    fun `a habit with ticks keeps its kind, and a valid edit is saved`() = runComposeUiTest {
        val rec = Rec()
        val start = EditorStart(HabitDraft("water", HabitKind.COUNT, 8, "glasses", 1, Recurrence.DAILY, emptySet(), null), todayTarget = 8, hasHistory = true)
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { HabitEditor(start, today, rec) {} } } }
        onNodeWithText("The type stays once a habit has history", substring = true).assertExists()
        onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(HabitKind.COUNT, rec.saved.single().kind)
        assertEquals(8, rec.saved.single().target)
    }

    @Test
    fun `a colour that is picked is saved with the habit`() = runComposeUiTest {
        val rec = Rec()
        val start = EditorStart(HabitDraft("water", HabitKind.YES_NO, 1, null, 1, Recurrence.DAILY, emptySet(), null, "blue"), todayTarget = 1, hasHistory = true)
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { HabitEditor(start, today, rec) {} } } }
        onNodeWithContentDescription("Pink").performScrollTo().performClick()
        onNodeWithText("Save").performScrollTo().performClick()
        assertEquals("pink", rec.saved.single().color)
    }

    @Test
    fun `a change from the other device shows in the open form, and what was typed here stays`() = runComposeUiTest {
        val rec = Rec()
        var start by mutableStateOf(EditorStart(HabitDraft("water", HabitKind.COUNT, 8, "glasses", 1, Recurrence.DAILY, emptySet(), null, "blue"), todayTarget = 8, hasHistory = true))
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { HabitEditor(start, today, rec) {} } } }
        onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("water, cold"); waitForIdle()
        start = start.copy(draft = start.draft.copy(title = "aqua", target = 10, reminderTime = java.time.LocalTime.of(9, 0), color = "pink")); waitForIdle()
        onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(HabitDraft("water, cold", HabitKind.COUNT, 10, "glasses", 1, Recurrence.DAILY, emptySet(), java.time.LocalTime.of(9, 0), "pink"), rec.saved.single())
    }
}
