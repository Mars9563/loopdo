package app.loopdo.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import app.loopdo.client.today.demoToday
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.desktop.ui.Place
import app.loopdo.desktop.ui.Saved
import app.loopdo.desktop.ui.Shell
import app.loopdo.desktop.ui.railSays
import app.loopdo.desktop.ui.root
import app.loopdo.desktop.ui.sheetEsc
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The slim rail (owner, 2026-12-26): icons with a small plate beside them, and no letter keys. */
@OptIn(ExperimentalTestApi::class)
class RailTest {
    private val ui = LifeSample.ui()
    private fun says(p: Place) = railSays(p, demoToday(), null, null, ui)
    private fun ComposeUiTest.shell(h: Int, place: () -> Place, go: (Place) -> Unit) = setContent { LoopDoTheme { Box(Modifier.requiredSize(1000.dp, h.dp)) { Shell(place(), go, Saved("All saved", "just now"), says = ::says) {} } } }

    @Test fun `a key opens its place and the logo goes to today`() = runComposeUiTest {
        var place by mutableStateOf(Place.TODAY); shell(700, { place }) { place = it }
        onNodeWithContentDescription("Money").performClick(); assertEquals(Place.MONEY, place); onNodeWithContentDescription("Money").assertIsSelected()
        onNodeWithContentDescription("loopdo_").performClick(); assertEquals(Place.TODAY, place)
    }

    @Test fun `every key can be reached in the smallest window`() = runComposeUiTest {
        var place by mutableStateOf(Place.TODAY); shell(640, { place }) { place = it }
        Place.entries.forEach { p -> onNodeWithContentDescription(p.title).performScrollTo().performClick(); assertEquals(p, place) }
        assertTrue(onNodeWithContentDescription("Settings").getBoundsInRoot().bottom <= 640.dp)
    }

    @Test fun `letters do nothing and esc closes`() = runComposeUiTest {
        var place by mutableStateOf(Place.TODAY); var closed = 0; val fr = FocusRequester()
        setContent { LoopDoTheme { Box(Modifier.fillMaxSize().sheetEsc(true) { closed++ }.root(fr)) { Shell(place, { place = it }, Saved("All saved")) {} } } }
        runOnIdle { fr.requestFocus() }
        onRoot().performKeyInput { listOf(Key.H, Key.M, Key.N, Key.W, Key.R, Key.Backspace, Key.Comma).forEach { pressKey(it) } }
        assertEquals(Place.TODAY to 0, place to closed); onRoot().performKeyInput { pressKey(Key.Escape) }; assertEquals(1, closed)
    }

    @Test fun `the plates say how each place stands`() {
        assertEquals("₹4,546 left", says(Place.MONEY)); assertEquals("2 books open", says(Place.LIBRARY)); assertEquals("Version $VERSION", says(Place.SETTINGS)); assertEquals("JLPT N5, 194 days left", says(Place.GOALS))
        assertTrue(Regex("\\d+ of \\d+ done").matches(says(Place.HABITS)!!)); assertNull(says(Place.TASKS))
    }

    /** Drawn with the mouse on Money. */
    @Test fun `a plate comes out beside the key`() = runComposeUiTest {
        shell(768, { Place.TODAY }) {}
        onNodeWithContentDescription("Money").performMouseInput { moveTo(center) }; mainClock.advanceTimeBy(1_000); waitForIdle()
        val pic = onAllNodes(isRoot())[0].captureToImage().toAwtImage(); onNodeWithContentDescription("Money").assertExists(); File("build/renders").mkdirs(); javax.imageio.ImageIO.write(pic, "png", File("build/renders/rail-tip.png"))
    }
}
