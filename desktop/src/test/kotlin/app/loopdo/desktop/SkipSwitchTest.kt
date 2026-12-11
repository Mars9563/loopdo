package app.loopdo.desktop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import app.loopdo.client.tasks.SaveScope
import app.loopdo.client.tasks.TaskDetail
import app.loopdo.client.tasks.TaskDraft
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.desktop.ui.TaskEditor
import app.loopdo.desktop.ui.TaskEditorUi
import app.loopdo.shared.task.RepeatRule
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** M12 #1: the one dim line `[ ] skip if missed · no carry-over` in the laptop's task editor, shown only with a repeat. */
@OptIn(ExperimentalTestApi::class)
class SkipSwitchTest {
    private val today = LocalDate.of(2026, 12, 12)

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
        setContent { LoopDoTheme { TaskEditor(oneOff, null, emptyList(), emptyList(), today, Rec()) {} } }
        onNodeWithText("skip if missed", substring = true).assertDoesNotExist()
        onNodeWithText("[daily]").performClick()
        onNodeWithText("[ ] skip if missed · no carry-over").assertExists()
    }

    @Test
    fun `ticking the line saves skipIfMissed on the draft`() = runComposeUiTest {
        val rec = Rec()
        setContent { LoopDoTheme { TaskEditor(series(false), null, emptyList(), emptyList(), today, rec) {} } }
        onNodeWithText("[ ] skip if missed · no carry-over").performClick()
        onNodeWithText("[x] skip if missed · no carry-over").assertExists()
        onNodeWithText("[save ↵]").performClick()
        assertEquals(listOf(true), rec.drafts.map { it.skipIfMissed })
    }

    @Test
    fun `an opened series shows its stored state and saving untouched keeps it`() = runComposeUiTest {
        val rec = Rec()
        setContent { LoopDoTheme { TaskEditor(series(true), null, emptyList(), emptyList(), today, rec) {} } }
        onNodeWithText("[x] skip if missed · no carry-over").assertExists()
        onNodeWithText("[save ↵]").performClick()
        assertEquals(listOf(true), rec.drafts.map { it.skipIfMissed })
    }

    @Test
    fun `a copy shows its series' switch`() = runComposeUiTest {
        val copy = TaskDetail("c1", "lipoma drops", null, today, null, null, null, templateId = "s1", completedOn = null, lateSince = null, generatedThrough = null)
        setContent { LoopDoTheme { TaskEditor(copy, RepeatRule.Daily, emptyList(), emptyList(), today, Rec(), seriesSkip = true) {} } }
        onNodeWithText("[x] skip if missed · no carry-over").assertExists()
    }
}
