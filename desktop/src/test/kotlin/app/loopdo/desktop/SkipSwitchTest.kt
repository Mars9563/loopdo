package app.loopdo.desktop

import androidx.compose.ui.Modifier
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import app.loopdo.client.tasks.SaveScope
import app.loopdo.client.tasks.TaskDetail
import app.loopdo.client.tasks.TaskDraft
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.screens.TaskEditor
import app.loopdo.screens.TaskEditorUi
import app.loopdo.shared.task.RepeatRule
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** M12 #1: "Skip if missed" in the task editor, shown only with a repeat. */
@OptIn(ExperimentalTestApi::class)
class SkipSwitchTest {
    private val today = LocalDate.of(2026, 12, 12)

    private fun ComposeUiTest.skip() = onNode(hasContentDescription("Skip if missed"))

    private class Rec : TaskEditorUi {
        val drafts = mutableListOf<TaskDraft>()
        override fun saveNew(draft: TaskDraft, onSaved: () -> Unit, onError: (String) -> Unit) { drafts += draft; onSaved() }
        override fun save(id: String, seriesId: String?, draft: TaskDraft, scope: SaveScope, onSaved: () -> Unit, onError: (String) -> Unit) { drafts += draft; onSaved() }
        override fun delete(id: String, onDone: () -> Unit) {}
        override fun stopRepeating(templateId: String, onDone: () -> Unit) {}
        override fun addStep(taskId: String, title: String, onDone: () -> Unit, onError: (String) -> Unit) {}
        override fun toggleStep(id: String) {}
        override fun deleteStep(id: String) {}
        override fun newList(name: String, onDone: (String) -> Unit, onError: (String) -> Unit) {}
    }

    private fun series(skip: Boolean) = TaskDetail("s1", "lipoma drops", null, today, null, null, RepeatRule.Daily, null, null, null, null, skipIfMissed = skip)
    private val oneOff = TaskDetail("t1", "pay rent", null, today, null, null, null, null, null, null, null)

    @Test
    fun `no line for a one-off task, the line appears once a repeat is chosen`() = runComposeUiTest {
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { TaskEditor(oneOff, null, emptyList(), emptyList(), today, Rec()) {} } } }
        skip().assertDoesNotExist()
        onNodeWithText("Daily").performScrollTo().performClick()
        skip().assert(hasStateDescription("Off"))
    }

    @Test
    fun `ticking the line saves skipIfMissed on the draft`() = runComposeUiTest {
        val rec = Rec()
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { TaskEditor(series(false), null, emptyList(), emptyList(), today, rec) {} } } }
        skip().performScrollTo().performClick()
        skip().assert(hasStateDescription("On"))
        onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(listOf(true), rec.drafts.map { it.skipIfMissed })
    }

    @Test
    fun `an opened series shows its stored state and saving untouched keeps it`() = runComposeUiTest {
        val rec = Rec()
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { TaskEditor(series(true), null, emptyList(), emptyList(), today, rec) {} } } }
        skip().assert(hasStateDescription("On"))
        onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(listOf(true), rec.drafts.map { it.skipIfMissed })
    }

    @Test
    fun `a copy shows its series' switch`() = runComposeUiTest {
        val copy = TaskDetail("c1", "lipoma drops", null, today, null, null, null, templateId = "s1", completedOn = null, lateSince = null, generatedThrough = null)
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { TaskEditor(copy, RepeatRule.Daily, emptyList(), emptyList(), today, Rec(), seriesSkip = true) {} } } }
        skip().assert(hasStateDescription("On"))
    }
}
