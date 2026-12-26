package app.loopdo.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import app.loopdo.client.life.LifeHands
import app.loopdo.client.life.Spend
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.look.Sheet
import app.loopdo.screens.life.LifeScope
import app.loopdo.screens.life.LifeState
import app.loopdo.screens.life.MealForm
import app.loopdo.screens.life.SpendForm
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** Review of 2026-12: Enter did nothing in the laptop's food, spend and water forms: it ran the form as it was when still empty. */
@OptIn(ExperimentalTestApi::class)
class FormKeysTest {
    private val saved = mutableListOf<String>()
    private val hands = object : LifeHands by LifeSample.hands {
        override fun eat(part: Int, kcal: Int, what: String, on: LocalDate, onSaved: () -> Unit) { saved += "$kcal $what" }
        override fun spend(amount: Long, category: String?, newCategory: String, what: String, on: LocalDate, onSaved: () -> Unit) { saved += "$amount $what" }
        override fun editSpend(s: Spend, amount: Long, category: String, what: String, on: LocalDate, onSaved: () -> Unit) { saved += "$amount $what" }
    }
    private fun ComposeUiTest.show(form: @androidx.compose.runtime.Composable LifeScope.() -> Unit) = setContent {
        LoopDoTheme { Sheet("form", {}) { LifeScope(LifeSample.ui(LifeSample.life), hands, LifeState(null, null)).form() } }
    }
    private fun ComposeUiTest.field(name: String) = onNode(hasSetTextAction() and hasContentDescription(name))
    /** Like a person: one sign after the other. */
    private fun ComposeUiTest.type(name: String, text: String) { field(name).performClick(); text.forEach { field(name).performTextInput("$it"); waitForIdle() } }
    private fun ComposeUiTest.enter(name: String) { field(name).performClick(); field(name).performKeyInput { pressKey(Key.Enter) }; waitForIdle() }

    @Test fun `enter saves the calories just typed`() = runComposeUiTest {
        show { MealForm(0, LocalDate.of(2026, 12, 25)) {} }
        type("Calories", "140"); enter("Calories")
        assertEquals(listOf("140 "), saved)
    }

    @Test fun `enter in the other field sees what the quick keys added`() = runComposeUiTest {
        show { MealForm(0, LocalDate.of(2026, 12, 25)) {} }
        type("What was it? (optional)", "toast"); onNodeWithText("+100").performClick(); onNodeWithText("+50").performClick()
        enter("What was it? (optional)")
        assertEquals(listOf("150 toast"), saved)
    }

    @Test fun `the key logs the last number, not the first digit`() = runComposeUiTest {
        show { MealForm(0, LocalDate.of(2026, 12, 25)) {} }
        type("Calories", "140"); onNodeWithText("Log it").performClick(); waitForIdle()
        assertEquals(listOf("140 "), saved)
    }

    @Test fun `enter saves a spend`() = runComposeUiTest {
        show { SpendForm(LocalDate.of(2026, 12, 25)) {} }
        type("Vegetables, bus, shampoo...", "bus"); type("How much", "45"); enter("How much")
        assertEquals(listOf("4500 bus"), saved)
    }

    @Test fun `an open edit of a spend takes what the other device changed`() = runComposeUiTest {
        val s = LifeSample.life.spends.first(); var now by mutableStateOf(s)
        show { SpendForm(s.date, now) {} }
        type("Vegetables, bus, shampoo...", "!"); now = s.copy(amount = 12_300); waitForIdle()
        enter("How much")
        assertEquals(listOf("12300 ${s.what}!"), saved)
    }

    @Test fun `a new category's name can be typed at once`() = runComposeUiTest {
        show { SpendForm(LocalDate.of(2026, 12, 25)) {} }
        onNodeWithText("New").performClick(); mainClock.advanceTimeBy(300); waitForIdle()
        field("Name of the new category").assertIsFocused()
    }
}
