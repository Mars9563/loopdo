package app.loopdo.android.widget

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetStatesTest {
    /** Signing out keeps the local rows, so the database alone never redraws the widget (M4 Task 8 bug). */
    @Test
    fun signInAndOutRedrawTheWidget() = runTest(UnconfinedTestDispatcher()) {
        val rows = MutableSharedFlow<Int>()
        val session = MutableSharedFlow<String>()
        val blocked = MutableSharedFlow<String?>()
        var fired = 0
        val job = launch { widgetTriggers(rows, session, blocked).collect { fired++ } }
        session.emit("SignedOut")
        assertEquals(1, fired)
        rows.emit(1)
        assertEquals(2, fired)
        blocked.emit("another account has unsynced changes") // final review I5: hide the old account's rows at once
        assertEquals(3, fired)
        job.cancel()
    }
}
