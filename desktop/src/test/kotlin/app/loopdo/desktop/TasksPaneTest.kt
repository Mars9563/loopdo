package app.loopdo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import app.loopdo.client.tasks.TaskView
import app.loopdo.client.tasks.TasksPage
import app.loopdo.client.tasks.TemplateRow
import app.loopdo.client.tasks.tasksPage
import app.loopdo.client.tasks.ListInfo
import app.loopdo.client.tasks.TaskDetail
import app.loopdo.client.today.DemoUi
import app.loopdo.client.today.ListRow
import app.loopdo.client.today.TaskRow
import app.loopdo.client.today.TodayRows
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.desktop.ui.Place
import app.loopdo.desktop.ui.Shell
import app.loopdo.desktop.ui.TaskEditor
import app.loopdo.desktop.ui.TasksKeys
import app.loopdo.desktop.ui.TasksPane
import app.loopdo.desktop.ui.TasksPaneUi
import app.loopdo.desktop.ui.placeForKey
import app.loopdo.desktop.ui.savedStatus
import app.loopdo.shared.task.RepeatRule
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** M11: ~/tasks on the laptop (locked lists-tasks-v1). Today = sat 21 nov 2026, the mockup's sample tasks. */
class TasksPaneTest {
    private val today = LocalDate.of(2026, 11, 21)
    private fun t(id: String, due: LocalDate?, list: String?, done: LocalDate? = null) = TaskRow(id, list, id, due, null, done, 0)
    private val page: TasksPage = tasksPage(
        TodayRows(
            emptyList(), null, emptyList(), emptyList(), emptyList(),
            listOf(
                t("fix bike brake", today.minusDays(3), "H"), t("call bank", today, "E"), t("apply: 2 jobs", today.plusDays(1), "J"), t("renew passport", today.plusDays(5), "E"),
                t("dentist", LocalDate.of(2026, 11, 30), null), t("file taxes", LocalDate.of(2026, 12, 15), "H"), t("buy milk", null, "E"), t("read compose docs", null, null), t("post parcel", today.minusDays(2), "E", today.minusDays(2)),
            ),
            listOf(ListRow("E", "errands", 0), ListRow("H", "home", 1), ListRow("J", "job hunt", 2)), emptySet(), emptySet(),
        ),
        listOf(TemplateRow("gym", "gym", RepeatRule.Daily, today, today, "H")), today,
    )
    private class Rec : TasksPaneUi {
        val calls = mutableListOf<String>()
        override fun addTo(listId: String?, title: String, onDone: () -> Unit) { calls += "add $listId $title"; onDone() }
        override fun newList(name: String, onMade: (String) -> Unit, onError: (String) -> Unit) { calls += "new $name" }
        override fun rename(id: String, name: String, onDone: () -> Unit, onError: (String) -> Unit) { calls += "rename $id $name" }
        override fun delete(id: String) { calls += "delete $id" }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun `a list shows all its tasks, a series opens, deleting asks first`() = runComposeUiTest {
        var view by mutableStateOf<TaskView>(TaskView.All)
        val opened = mutableListOf<String>(); val rec = Rec(); val keys = TasksKeys()
        setContent { LoopDoTheme { TasksPane(page, view, { view = it }, DemoUi, rec, keys, null, { opened += it }, {}, null) } }
        onNodeWithText("gym").performClick()
        assertEquals(listOf("gym"), opened, "a series is reachable without a copy today")
        onAllNodesWithText("# errands")[0].performClick(); waitForIdle() // the list column (the rows carry it as a tag)
        listOf("call bank", "renew passport", "buy milk").forEach { onNodeWithText(it).assertExists() }
        onAllNodesWithText("fix bike brake").assertCountEqualsZero()
        assertEquals(false, keys.delete(view)); waitForIdle()
        onNodeWithText("delete this list? its tasks go to the inbox.").assertExists()
        assertEquals(emptyList(), rec.calls)
        onNodeWithText("[delete ⌫]").performClick()
        assertEquals(listOf("delete E"), rec.calls)
        assertEquals(Place.TASKS, placeForKey('l'))
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun `an unsaved change is reported`() = runComposeUiTest {
        val dirty = mutableListOf<Boolean>()
        setContent { LoopDoTheme { TaskEditor(TaskDetail("x", "x", null, null, null, "E", null, null, null, null, null), null, emptyList(), listOf(ListInfo("E", "errands", 1)), today, TaskEditorTest.Rec(), pane = true, onDirty = { dirty += it }) {} } }
        waitForIdle(); assertEquals(false, dirty.last())
        onNodeWithText("[today]").performClick(); waitForIdle()
        assertEquals(true, dirty.last())
    }

    @Test fun `renders like the mockup`() {
        listOf("tasks-errands" to TaskView.OneList("E"), "tasks-upcoming" to TaskView.Upcoming, "tasks-all" to TaskView.All).forEach { (name, v) ->
            val out = File("build/renders/$name.png")
            selfCheck(out) {
                Shell(Place.TASKS, {}, savedStatus("all saved · just now")) {
                    val detail = TaskDetail("renew passport", "renew passport", null, today.plusDays(5), null, "E", null, null, null, null, null)
                    val ed: (@androidx.compose.runtime.Composable () -> Unit)? = if (v is TaskView.OneList) ({ TaskEditor(detail, null, emptyList(), listOf(ListInfo("E", "errands", 3), ListInfo("H", "home", 3), ListInfo("J", "job hunt", 1)), today, TaskEditorTest.Rec(), pane = true) {} }) else null
                    TasksPane(page, v, {}, DemoUi, Rec(), TasksKeys(), detail.id, {}, {}, ed)
                }
            }
            assertTrue(out.length() > 10_000)
        }
    }
}

@OptIn(ExperimentalTestApi::class)
private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.assertCountEqualsZero() = assertEquals(0, fetchSemanticsNodes().size)
