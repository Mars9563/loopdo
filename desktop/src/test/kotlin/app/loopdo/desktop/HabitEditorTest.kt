package app.loopdo.desktop

import androidx.compose.ui.Modifier
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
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
        override fun save(draft: HabitDraft, pause: ClosedRange<LocalDate>?, onSaved: () -> Unit, onError: (String) -> Unit) { saved += draft }
        override fun endPause() {}
        override fun cancelPause() {}
        override fun archive() {}
    }

    @Test
    fun `a too-short title shows the phone's message and saves nothing`() = runComposeUiTest {
        val rec = Rec()
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { HabitEditor(null, null, today, rec) {} } } }
        onAllNodes(hasSetTextAction()).onFirst().performTextInput("ab")
        onNodeWithText("Create").performScrollTo().performClick()
        onNodeWithText("That title is too short. Use at least 3 characters.").assertExists()
        assertTrue(rec.saved.isEmpty())
    }

    @Test
    fun `a habit with ticks keeps its kind, and a valid edit is saved`() = runComposeUiTest {
        val rec = Rec()
        val start = EditorStart(HabitDraft("water", HabitKind.COUNT, 8, "glasses", 1, Recurrence.DAILY, emptySet(), null), todayTarget = 8, hasHistory = true)
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { HabitEditor(start, null, today, rec) {} } } }
        onNodeWithText("The type stays once a habit has history", substring = true).assertExists()
        onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(HabitKind.COUNT, rec.saved.single().kind)
        assertEquals(8, rec.saved.single().target)
    }
}
