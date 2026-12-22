package app.loopdo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.look.Sheet
import app.loopdo.look.SheetTitle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import app.loopdo.look.Well
import kotlin.test.Test
import kotlin.test.assertEquals

/** Owner, 2026-11-19: a space typed in the task editor closed it (the backdrop took Space as "click outside"). */
@OptIn(ExperimentalTestApi::class)
class SheetKeysTest {
    @Test
    fun `space and enter typed in a sheet's field don't close the sheet, esc does`() = runComposeUiTest {
        var closed = 0
        setContent {
            LoopDoTheme {
                Sheet("new task", onClose = { closed++ }) {
                    SheetTitle("New task")
                    var text by remember { mutableStateOf("") }
                    Well(text, { text = it }, "")
                }
            }
        }
        val field = onAllNodes(hasSetTextAction()).onFirst()
        field.performClick()
        field.performKeyInput { pressKey(Key.Spacebar); pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(0, closed, "space is a space")
        field.performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(1, closed, "esc still closes")
    }

    @Test
    fun `a click inside the sheet stays, one beside it closes`() = runComposeUiTest {
        var closed = 0
        setContent { LoopDoTheme { Sheet("new task", onClose = { closed++ }) { SheetTitle("New task"); Well("", {}, "") } } }
        onNodeWithText("New task").performClick()
        waitForIdle()
        assertEquals(0, closed)
        onRoot().performMouseInput { click(Offset(8f, 8f)) }
        waitForIdle()
        assertEquals(1, closed)
    }

    @Test
    fun `esc closes the topmost sheet first, also with no field in it`() = runComposeUiTest {
        var first by mutableStateOf(true); var second by mutableStateOf(true)
        setContent { LoopDoTheme { if (first) Sheet("one", { first = false }) { SheetTitle("One") }; if (second) Sheet("two", { second = false }) { SheetTitle("Two") } } }
        waitForIdle()
        onNodeWithText("Two").performKeyInput { pressKey(Key.Escape) }; waitForIdle()
        assertEquals(true to false, first to second)
        onNodeWithText("One").performKeyInput { pressKey(Key.Escape) }; waitForIdle()
        assertEquals(false, first)
    }

    @Test
    fun `shift and enter makes a new line where enter saves`() = runComposeUiTest {
        var saved = 0; var text by mutableStateOf("")
        setContent { LoopDoTheme { Well(text, { text = it }, "", grow = 5, onDone = { saved++ }) } }
        val field = onNode(hasSetTextAction()); field.performClick()
        field.performKeyInput { pressKey(Key.A); keyDown(Key.ShiftLeft); pressKey(Key.Enter); keyUp(Key.ShiftLeft); pressKey(Key.B) }
        assertEquals(0, saved); assertEquals(1, text.count { it == '\n' })
        field.performKeyInput { pressKey(Key.Enter) }
        assertEquals(1, saved); assertEquals(1, text.count { it == '\n' })
    }
}
