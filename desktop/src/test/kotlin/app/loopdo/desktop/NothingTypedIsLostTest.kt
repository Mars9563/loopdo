package app.loopdo.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.loopdo.client.tasks.SaveScope
import app.loopdo.client.tasks.TaskDetail
import app.loopdo.client.tasks.TaskDraft
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.screens.TaskEditor
import app.loopdo.screens.TaskEditorUi
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The fresh review, 2026-12-23: a checklist item typed but not added was dropped on Save, and "no title" was said out of sight. */
@OptIn(ExperimentalTestApi::class)
class NothingTypedIsLostTest {
    private val today = LocalDate.of(2026, 11, 14)

    private class Rec(val refuse: Boolean = false) : TaskEditorUi {
        val calls = mutableListOf<String>()
        override fun saveNew(draft: TaskDraft, onSaved: () -> Unit, onError: (String) -> Unit) { calls += "new in ${draft.listId}" }
        override fun save(id: String, seriesId: String?, draft: TaskDraft, scope: SaveScope, onSaved: () -> Unit, onError: (String) -> Unit) { calls += "save" }
        override fun delete(id: String, onDone: () -> Unit) {}
        override fun stopRepeating(templateId: String, onDone: () -> Unit) {}
        override fun addStep(taskId: String, title: String, onDone: () -> Unit, onError: (String) -> Unit) { calls += "step $title"; if (refuse) onError("no room.") else onDone() }
        override fun toggleStep(id: String) {}
        override fun deleteStep(id: String) {}
        override fun newList(name: String, onDone: (String) -> Unit, onError: (String) -> Unit) { calls += "list $name"; onDone(LIST) }
    }

    private fun ComposeUiTest.open(detail: TaskDetail?, ui: Rec) = setContent {
        LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { TaskEditor(detail, null, emptyList(), emptyList(), today, ui) {} } }
    }

    private fun ComposeUiTest.typeItemAndSave(ui: Rec) {
        open(TaskDetail("t1", "pack", null, today, null, null, null, null, null, null, null), ui)
        onAllNodes(hasSetTextAction())[1].performScrollTo().performTextInput("passport")
        onNodeWithText("Save").performScrollTo().performClick(); waitForIdle()
    }

    @Test
    fun `a checklist item still in its field is saved with the task`() = runComposeUiTest { val ui = Rec(); typeItemAndSave(ui); assertEquals(listOf("step passport", "save"), ui.calls) }

    @Test
    fun `when the item is refused the task stays open with its words`() = runComposeUiTest { val ui = Rec(refuse = true); typeItemAndSave(ui); assertEquals(listOf("step passport"), ui.calls); onNodeWithText("passport").assertExists() }

    @Test
    fun `a list name still in its field is made and used`() = runComposeUiTest {
        val ui = Rec(); open(null, ui)
        onAllNodes(hasSetTextAction())[0].performTextInput("pack")
        onAllNodes(hasClickAction() and hasText("List"))[0].performScrollTo().performClick(); waitForIdle()
        onAllNodes(hasSetTextAction())[1].performTextInput("trip")
        onAllNodes(hasClickAction() and hasText("Add"))[onAllNodes(hasClickAction() and hasText("Add")).fetchSemanticsNodes().lastIndex].performScrollTo().performClick(); waitForIdle()
        assertEquals(listOf("list trip", "new in $LIST"), ui.calls)
    }

    @Test
    fun `a missing title is said where it is missing, in a small window too`() = runDesktopComposeUiTest(width = 420, height = 420) {
        val ui = Rec(); open(null, ui)
        onNodeWithText("Add").performScrollTo().performClick(); waitForIdle()
        onNodeWithText("Why don't you give the task a title.").assertIsDisplayed()
        assertEquals(emptyList(), ui.calls)
    }

    private companion object { const val LIST = "5d3f0c86-0d8e-4d55-9a51-0c7a7c0b8f11" }
}
