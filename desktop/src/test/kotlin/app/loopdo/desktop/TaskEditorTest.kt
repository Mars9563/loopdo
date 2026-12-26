package app.loopdo.desktop

import androidx.compose.ui.Modifier
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import app.loopdo.client.tasks.SaveScope
import app.loopdo.client.tasks.TaskDetail
import app.loopdo.client.tasks.TaskDraft
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.screens.TaskEditor
import app.loopdo.screens.TaskEditorUi
import app.loopdo.screens.parseDay
import app.loopdo.shared.task.RepeatRule
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TaskEditorTest {
    private val today = LocalDate.of(2026, 11, 19)

    class Rec : TaskEditorUi {
        val saves = mutableListOf<Pair<SaveScope, String?>>(); val drafts = mutableListOf<TaskDraft>()
        override fun saveNew(draft: TaskDraft, onSaved: () -> Unit, onError: (String) -> Unit) { saves += SaveScope.ONE to null; onSaved() }
        override fun save(id: String, seriesId: String?, draft: TaskDraft, scope: SaveScope, onSaved: () -> Unit, onError: (String) -> Unit) { saves += scope to seriesId; drafts += draft; onSaved() }
        override fun delete(id: String, onDone: () -> Unit) {}
        override fun stopRepeating(templateId: String, onDone: () -> Unit) {}
        override fun addStep(taskId: String, title: String, onDone: () -> Unit, onError: (String) -> Unit) {}
        override fun toggleStep(id: String) {}
        override fun deleteStep(id: String) {}
        override fun newList(name: String, onDone: (String) -> Unit, onError: (String) -> Unit) {}
    }

    private val copy = TaskDetail("c1", "gym bag", null, today, null, null, null, templateId = "s1", completedOn = null, lateSince = null, generatedThrough = null)

    @Test
    fun `a copy of a series asks, and each answer maps to the phone's scope`() {
        for ((answer, scope) in listOf("Only this one" to SaveScope.ONE, "This and the next ones" to SaveScope.SERIES)) runComposeUiTest {
            val rec = Rec()
            setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { TaskEditor(copy, RepeatRule.Weekly(setOf(DayOfWeek.THURSDAY)), emptyList(), emptyList(), today, rec) {} } } }
            onNodeWithText("Save").performScrollTo().performClick()
            assertEquals(0, rec.saves.size, "asks first")
            onNodeWithText(answer).performClick()
            assertEquals<List<Pair<SaveScope, String?>>>(listOf(scope to "s1"), rec.saves)
        }
    }

    /** Review of 2026-12: the phone's open form put its old, empty date over the one just set on the laptop. */
    @Test
    fun `a change from the other device shows in the open form, and what was typed here stays`() = runComposeUiTest {
        val rec = Rec(); var stored by mutableStateOf(TaskDetail("t1", "dentist", null, null, null, null, null, templateId = null, completedOn = null, lateSince = null, generatedThrough = null))
        var dirty = false
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { TaskEditor(stored, null, emptyList(), emptyList(), today, rec, onDirty = { dirty = it }) {} } } }
        onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("dentist, 2nd floor"); waitForIdle()
        stored = stored.copy(title = "dentist!", due = today.plusDays(1), notes = "bring the card"); waitForIdle()
        onNodeWithText("Save").performScrollTo().performClick()
        val d = rec.drafts.single()
        assertEquals("dentist, 2nd floor", d.title, "typed here: stays")
        assertEquals(today.plusDays(1), d.due, "set there, untouched here"); assertEquals("bring the card", d.notes)
    }

    @Test
    fun `a change from the other device alone is nothing unsaved`() = runComposeUiTest {
        var stored by mutableStateOf(copy); var dirty = false
        setContent { LoopDoTheme { Column(Modifier.verticalScroll(rememberScrollState())) { TaskEditor(stored, null, emptyList(), emptyList(), today, Rec(), onDirty = { dirty = it }) {} } } }
        stored = stored.copy(title = "gym bag, blue", due = today.plusDays(2)); waitForIdle()
        assertEquals(false, dirty)
    }

    @Test
    fun `typed days are understood`() {
        assertEquals(LocalDate.of(2026, 11, 21), parseDay("2026-11-21", today))
        assertEquals(LocalDate.of(2026, 11, 21), parseDay("21 nov", today))
        assertEquals(LocalDate.of(2027, 1, 3), parseDay("3 january", today))
        assertEquals(today.plusDays(1), parseDay("tomorrow", today))
        assertEquals(null, parseDay("someday", today))
    }
}
