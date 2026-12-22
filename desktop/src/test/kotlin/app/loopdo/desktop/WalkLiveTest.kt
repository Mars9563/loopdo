package app.loopdo.desktop

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.loopdo.client.auth.AuthState
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.desktop.ui.MainApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import java.nio.file.Files
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The whole window with real data (TEST USER). Each walk is a class of its own, so they run side by side. */
@OptIn(ExperimentalTestApi::class)
abstract class Walk {
    protected val tag = UUID.randomUUID().toString().take(5)
    protected lateinit var g: DesktopGraph
    protected fun n(sql: String, vararg a: Any) = runBlocking { g.sync.db.get(sql, a.toList()) { it.getLong(0)!! } }

    protected fun walk(steps: ComposeUiTest.() -> Unit) {
        LiveTestUser.assumeLive()
        g = DesktopGraph(Files.createTempDirectory("loopdo-walk").toFile())
        runBlocking {
            assertTrue(g.auth.signIn(LiveTestUser.email, LiveTestUser.password).isSuccess)
            withTimeout(20_000) { g.auth.session.first { it is AuthState.SignedIn } }
            withTimeout(60_000) { g.sync.db.currentStatus.asFlow().first { it.hasSynced == true } }
        }
        try {
            runDesktopComposeUiTest(width = 1440, height = 820) { setContent { LoopDoTheme { MainApp(g) } }; see("Add task"); steps() }
        } finally { runBlocking { cleanUp(); withTimeout(60_000) { while (g.sync.db.get("SELECT count(*) FROM ps_crud") { it.getLong(0)!! } > 0) delay(300) } } }
    }

    /** Whatever this or an earlier stopped walk left behind goes, by the app's own actions. */
    protected open suspend fun cleanUp() {}
    protected suspend fun ids(sql: String): List<UUID> = g.sync.db.getAll(sql) { UUID.fromString(it.getString(0)!!) }

    protected fun ComposeUiTest.press(k: Key) { onRoot().performKeyInput { pressKey(k) }; waitForIdle() }
    protected fun ComposeUiTest.any(text: String): Boolean = onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    protected fun ComposeUiTest.see(text: String) { runCatching { waitUntil(timeoutMillis = 8_000) { any(text) } }.onFailure { shot("missing"); throw AssertionError("not on screen: $text", it) } }
    protected fun ComposeUiTest.gone(text: String) { runCatching { waitUntil(timeoutMillis = 8_000) { !any(text) } }.onFailure { shot("missing"); throw AssertionError("still on screen: $text", it) } }
    protected fun ComposeUiTest.shot(name: String) {
        waitForIdle(); mainClock.advanceTimeBy(600); waitForIdle()
        val f = File("build/renders/walk/$name.png"); f.parentFile.mkdirs()
        val roots = onAllNodes(SemanticsMatcher("root") { it.isRoot }).onFirst()
        f.writeBytes(Image.makeFromBitmap(roots.captureToImage().asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }
}

/** Every place by its key. */
@OptIn(ExperimentalTestApi::class)
class WalkPlacesLiveTest : Walk() {
    @Test
    fun `every place opens by its key`() = walk {
            shot("today")
            for ((k, text) in listOf(Key.H to "Last 16 weeks", Key.L to "Views", Key.J to "Write", Key.S to "Completion", Key.Comma to "This laptop")) { press(k); see(text); shot(text.lowercase().replace(' ', '-')) }
    }
}

/** A task made, opened, left with unsaved words, and deleted. */
@OptIn(ExperimentalTestApi::class)
class WalkTaskLiveTest : Walk() {
    override suspend fun cleanUp() = ids("SELECT id FROM tasks WHERE title LIKE 'walk task %'").forEach { g.taskActions.deleteTask(it) }

    @Test
    fun `a task from the first key to the last click`() = walk {
            // A task: n, typed, Enter; then the question before typed words are dropped.
            press(Key.L); see("Views"); press(Key.N); see("New task")
            val task = "walk task $tag"
            onNode(hasSetTextAction() and hasContentDescription("Task")).performTextInput(task)
            onNode(hasSetTextAction() and hasContentDescription("Task")).performKeyInput { pressKey(Key.Enter) }
            see(task); assertEquals(1, n("SELECT count(*) FROM tasks WHERE title = ?", task))
            onAllNodesWithText(task).onFirst().performScrollTo().performClick(); see("Edit task"); shot("task-open")
            onNode(hasSetTextAction() and hasContentDescription("Task")).performTextInput("x")
            onAllNodesWithText("Habits").onFirst().performClick(); see("Leave without saving?"); shot("leave")
            onNode(hasText("Cancel")).performClick(); gone("Leave without saving?"); see("Edit task")
            onAllNodesWithText("Habits").onFirst().performClick(); see("Leave without saving?")
            onNode(hasText("Leave")).performClick(); see("Last 16 weeks")
            assertEquals(1, n("SELECT count(*) FROM tasks WHERE title = ?", task), "the unsaved letter was dropped")
            press(Key.L); see(task)
            onAllNodesWithText(task).onFirst().performScrollTo().performMouseInput { click(button = MouseButton.Secondary) }; waitForIdle(); shot("task-menu"); press(Key.Escape)
            onAllNodesWithText(task).onFirst().performScrollTo().performClick(); see("Edit task")
            onAllNodes(hasText("Delete", substring = true)).onLast().performScrollTo().performClick(); waitForIdle(); shot("task-delete")
            if (n("SELECT count(*) FROM tasks WHERE title = ?", task) > 0) onAllNodes(hasText("Delete", substring = true)).onLast().performClick()
            waitUntil(timeoutMillis = 8_000) { n("SELECT count(*) FROM tasks WHERE title = ?", task) == 0L }
    }
}

/** A journal line written, opened and deleted. */
@OptIn(ExperimentalTestApi::class)
class WalkJournalLiveTest : Walk() {
    @Test
    fun `a line written, opened and deleted`() = walk {
            // A line: w goes to the writer and types nothing itself.
            press(Key.W); see("Write"); mainClock.advanceTimeBy(200); waitForIdle()
            val writer = onNode(hasSetTextAction() and hasContentDescription("Write in the journal"))
            writer.performTextInput("walk line $tag"); writer.performKeyInput { pressKey(Key.Enter) }
            see("walk line $tag"); shot("journal-line")
            onAllNodesWithText("walk line $tag").onFirst().performClick(); see("Edit line"); shot("line-edit"); press(Key.Escape); gone("Edit line")
            onAllNodesWithText("walk line $tag").onFirst().performMouseInput { click(button = MouseButton.Secondary) }; waitForIdle(); shot("line-delete")
            onAllNodes(hasText("Delete", substring = true)).onLast().performClick()
            gone("walk line $tag")
            assertEquals(0, n("SELECT count(*) FROM journal_lines WHERE text = ? AND deleted_at IS NULL", "walk line $tag"))
    }
}

/** A habit made, ticked and taken back on Today. */
@OptIn(ExperimentalTestApi::class)
class WalkHabitLiveTest : Walk() {
    override suspend fun cleanUp() = ids("SELECT id FROM habits WHERE title LIKE 'walk habit %' AND deleted_at IS NULL").forEach { g.habitActions.archiveHabit(it); g.habitActions.hideHabit(it) }

    @Test
    fun `a habit made, ticked and taken back`() = walk {
            // A habit: made, ticked on Today, taken back, archived, gone.
            press(Key.H); see("Last 16 weeks"); onNode(hasContentDescription("New habit")).performClick(); see("Create"); shot("habit-new")
            val habit = "walk habit $tag"
            onAllNodes(hasSetTextAction()).onFirst().performTextInput(habit); onNode(hasText("Create")).performScrollTo().performClick(); gone("Create"); see(habit)
            press(Key.T); see(habit)
            onAllNodesWithText(habit).onFirst().performScrollTo().performClick()
            val logs = "SELECT count(*) FROM habit_logs l JOIN habits h ON h.id = l.habit_id WHERE h.title = ? AND l.count > 0"
            waitUntil(timeoutMillis = 8_000) { n(logs, habit) == 1L }; shot("today-ticked")
            onAllNodesWithText(habit).onFirst().performClick()
            waitUntil(timeoutMillis = 8_000) { n(logs, habit) == 0L }
            onAllNodesWithText(habit).onFirst().performMouseInput { click(button = MouseButton.Secondary) }; waitForIdle(); shot("habit-menu"); press(Key.Escape)
    }
}
