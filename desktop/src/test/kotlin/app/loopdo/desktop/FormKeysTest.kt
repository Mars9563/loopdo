package app.loopdo.desktop

import kotlin.test.assertTrue
import app.loopdo.shared.life.Tracker
import app.loopdo.screens.life.MoneySheet
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import app.loopdo.client.life.Bill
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
        override fun spend(amount: Long, category: String?, newCategory: String, what: String, on: LocalDate, bill: Bill?, onSaved: () -> Unit) { saved += "$amount $what" + bill?.let { " of ${it.total}, ${it.paidBy} paid, ${it.shares}" }.orEmpty() }
        override fun editSpend(s: Spend, amount: Long, category: String, what: String, on: LocalDate, bill: Bill?, onSaved: () -> Unit) { saved += "$amount $what" }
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

    @Test fun `a bill with friends is cut up and saved`() = runComposeUiTest {
        show { SpendForm(LocalDate.of(2026, 12, 25)) {} }
        onNodeWithText("With friends").performClick(); type("The whole bill", "1000"); onNodeWithText("Aman").performClick(); onNodeWithText("Riya").performClick(); waitForIdle()
        onNodeWithText("₹334 counts as your spending. Aman and Riya owe you ₹333 each.").assertExists()
        onAllNodesWithText("Aman").filterToOne(androidx.compose.ui.test.hasClickAction() and androidx.compose.ui.test.isNotSelected()).performClick(); waitForIdle()
        onNodeWithText("₹334 counts as your spending. You owe Aman ₹334.").assertExists(); enter("The whole bill")
        onNodeWithText("By amount").performClick(); type("What Aman had", "900"); waitForIdle(); type("What Riya had", "200"); waitForIdle()
        onNodeWithText("That is more than the bill.").assertExists(); enter("The whole bill") // refused
        assertEquals(1, saved.size, "$saved")
        assertEquals("33400  of 100000, f0 paid, {f0=33300, f1=33300}", saved.single())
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

    /** Review of 2026-12: 17 taps for a month's limit. Holding the key keeps going, and only the last number is written. */
    @Test fun `holding More keeps counting and saves once`() = runComposeUiTest {
        val set = mutableListOf<Long>()
        val counting = object : LifeHands by LifeSample.hands { override fun target(t: Tracker, value: Long) { set += value } }
        setContent { LoopDoTheme { LifeScope(LifeSample.ui(LifeSample.life), counting, LifeState(null, null)).MoneySheet {} } }
        val from = LifeSample.ui(LifeSample.life).life.target(Tracker.MONEY)
        waitForIdle(); mainClock.autoAdvance = false // while it is held the screen is never idle
        onNodeWithContentDescription("More").performMouseInput { moveTo(center); press() }
        mainClock.advanceTimeBy(2_000)
        onNodeWithContentDescription("More").performMouseInput { release() }
        mainClock.advanceTimeBy(1_000); mainClock.autoAdvance = true; waitForIdle()
        assertEquals(1, set.size, "$set"); assertTrue(set.single() >= from + 10 * 50_000, "$from to $set")
        onNodeWithContentDescription("Less").performClick(); mainClock.advanceTimeBy(1_000); waitForIdle()
        assertEquals(2, set.size)
    }

    @Test fun `a habit without a streak starts today only on its first day`() {
        val h = app.loopdo.client.today.HabitItem("h", "gym", app.loopdo.shared.habit.HabitKind.YES_NO, 0, 1, 0, null)
        assertEquals("No streak yet", app.loopdo.screens.habitMeta(h)); assertEquals("Starts today", app.loopdo.screens.habitMeta(h.copy(firstDay = true)))
    }
}
