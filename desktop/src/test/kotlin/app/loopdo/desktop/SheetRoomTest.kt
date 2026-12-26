package app.loopdo.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.loopdo.client.stats.PickItem
import app.loopdo.client.stats.ReviewUi
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.look.Foot
import app.loopdo.look.Key
import app.loopdo.look.LocalDesk
import app.loopdo.look.Sheet
import app.loopdo.look.SheetHost
import app.loopdo.look.Well
import app.loopdo.screens.FocusPicker
import app.loopdo.shared.stats.FocusKind
import app.loopdo.shared.stats.WeekReview
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertTrue

/** A phone's sheet when the keyboard takes half of the screen (review of 2026-12). */
@OptIn(ExperimentalTestApi::class)
class SheetRoomTest {
    private var tall by mutableStateOf(700.dp)
    private fun ComposeUiTest.phone(content: @androidx.compose.runtime.Composable () -> Unit) = setContent {
        LoopDoTheme { CompositionLocalProvider(LocalDesk provides false) { Box(Modifier.size(360.dp, tall)) { SheetHost { content() } } } }
    }
    private val week = LocalDate.of(2026, 12, 21)
    private val review = ReviewUi(
        WeekReview(week, 52, 0, 0, 0, null, 0, 0, emptyList(), null, emptyList(), 0, emptyList()), true, emptyList(), emptyList(), 0, emptySet(), week.plusDays(7), emptyList(), true, "", false, emptyList(),
    )
    private fun ComposeUiTest.bottom(text: String): Dp = onNodeWithText(text).getUnclippedBoundsInRoot().bottom

    @Test fun `the keyboard never covers the box being typed in, nor cuts it in half`() = runComposeUiTest {
        phone { Sheet("s", {}) { Spacer(Modifier.height(330.dp)); Well("", {}, "The box"); Spacer(Modifier.height(200.dp)); Foot { Key("Save") {} } } }
        onNode(hasSetTextAction() and hasContentDescription("The box")).performClick(); waitForIdle()
        tall = 340.dp; waitForIdle()
        val box = onNode(hasSetTextAction() and hasContentDescription("The box")).getUnclippedBoundsInRoot(); val save = onNodeWithText("Save").getUnclippedBoundsInRoot()
        assertTrue(box.top > 0.dp && box.bottom + 8.dp <= save.top, "box $box, save $save")
    }

    @Test fun `a box half under the keys comes up whole when it is tapped`() = runComposeUiTest {
        tall = 340.dp
        phone { Sheet("s", {}) { Spacer(Modifier.height(205.dp)); Well("", {}, "The box"); Spacer(Modifier.height(200.dp)); Foot { Key("Save") {} } } }
        onNode(hasSetTextAction() and hasContentDescription("The box")).performTouchInput { click(androidx.compose.ui.geometry.Offset(60f, 6f)) }; waitForIdle()
        val box = onNode(hasSetTextAction() and hasContentDescription("The box")).getUnclippedBoundsInRoot(); val save = onNodeWithText("Save").getUnclippedBoundsInRoot()
        assertTrue(box.bottom + 8.dp <= save.top, "box $box, save $save")
    }

    @Test fun `the focus picker keeps its keys in sight`() = runComposeUiTest {
        val many = List(30) { PickItem(FocusKind.TASK, "t$it", "task $it", null, null, "No date") }
        phone { FocusPicker(review.copy(picker = many), { _, _ -> }) {} }
        waitForIdle(); onNodeWithText("Save").assertIsDisplayed()
        assertTrue(bottom("Save") < 700.dp)
        onNodeWithText("task 29").performScrollTo(); onNodeWithText("Save").assertIsDisplayed()
    }
}
