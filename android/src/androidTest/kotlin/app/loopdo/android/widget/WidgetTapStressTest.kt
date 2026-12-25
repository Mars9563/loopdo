package app.loopdo.android.widget

import android.content.Intent
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.loopdo.android.LoopDoApp
import app.loopdo.android.R
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Random

/**
 * Hundreds of real, fast finger taps on the real widget while it scrolls and redraws. Every item must end as its own
 * last tap left it, and no other item may change. On 2026-11-15 a scrolling widget ticked "pay rent" for a tap on "water".
 *
 * Runs only by hand, in the test app, signed in to the TEST account, after
 * `adb shell appwidget grantbind --package app.loopdo.dev --user 0`: pass `-e stress true`.
 */
@RunWith(AndroidJUnit4::class)
class WidgetTapStressTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val graph get() = (inst.targetContext.applicationContext as LoopDoApp).graph

    private class Shown(val key: Long, val title: String, val done: Boolean, val x: Float, val y: Float)

    private fun <T> ui(block: () -> T): T { var r: Result<T>? = null; inst.runOnMainSync { r = runCatching(block) }; return r!!.getOrThrow() }
    private fun findList(v: View): ListView? = v as? ListView ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { findList(g.getChildAt(it)) } }
    private fun rows(): List<WidgetRow> = runBlocking { (graph.widgetSnapshot() as WidgetState.Ready).model.rows }

    private fun touch(action: Int, down: Long, x: Float, y: Float) {
        val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }
        inst.uiAutomation.injectInputEvent(e, true); e.recycle()
    }

    private fun tap(x: Float, y: Float) { val t = SystemClock.uptimeMillis(); touch(MotionEvent.ACTION_DOWN, t, x, y); touch(MotionEvent.ACTION_UP, t, x, y) }

    private fun drag(x: Float, from: Float, to: Float) {
        val t = SystemClock.uptimeMillis(); touch(MotionEvent.ACTION_DOWN, t, x, from)
        for (i in 1..6) { touch(MotionEvent.ACTION_MOVE, t, x, from + (to - from) * i / 6); SystemClock.sleep(8) }
        touch(MotionEvent.ACTION_UP, t, x, to)
    }

    @Test
    fun everyTapReachesItsOwnRow() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue("only by hand", args.getString("stress") == "true")
        assertTrue("only in the test app", inst.targetContext.packageName == "app.loopdo.dev")
        // Its own ten tasks, taken away again at the end; only ever in the test account.
        assertTrue("sign in to the test account first", runBlocking { graph.widgetSnapshot() } is WidgetState.Ready)
        val day = (runBlocking { graph.widgetSnapshot() } as WidgetState.Ready).model.date
        fun mine(): List<String> = runBlocking { graph.sync.db.getAll("SELECT id FROM tasks WHERE title LIKE 'tap test %'") { it.getString(0)!! } }
        fun tidy() = runBlocking { mine().forEach {
            // A done task can't be deleted (it is history), so it is unticked first.
            if (graph.sync.db.getOptional("SELECT 1 FROM tasks WHERE id = ? AND completed_at IS NOT NULL", listOf(it)) { true } == true) graph.actions.reopenTask(java.util.UUID.fromString(it))
            graph.taskActions.deleteTask(java.util.UUID.fromString(it))
        } }
        tidy()
        runBlocking { (1..10).forEach { graph.taskActions.saveTask(null, app.loopdo.client.tasks.TaskDraft("tap test $it", null, day, null, null, null)) } }
        val activity = inst.startActivitySync(
            Intent().setClassName(inst.targetContext, "app.loopdo.android.widget.WidgetHostActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            var list: ListView? = null
            val until = SystemClock.uptimeMillis() + 10_000
            while (SystemClock.uptimeMillis() < until && (list == null || ui { list!!.childCount } == 0)) { SystemClock.sleep(200); list = ui { findList(activity.window.decorView) } }
            val l = list!!
            // Count habits are left alone: their circle and +1 are covered by WidgetCommandsTest.
            // Copies of a repeating task are left alone: ticking or unticking one shows or hides another (a rule of the day,
            // not of the tap; see lateTasks).
            val repeating = runBlocking { graph.sync.db.getAll("SELECT id FROM tasks WHERE template_id IS NOT NULL") { it.getString(0)!! } }.toSet()
            fun counted() = rows().filter { it.right.contains(" of ").not() && it.id !in repeating }
            val expected = counted().associate { it.key to (it.ring == Ring.DONE) }.toMutableMap()
            val before = rows().associate { it.key to it.count }
            assertTrue("needs a longer list", expected.size >= 12)
            fun shown(): List<Shown> = ui {
                val top = IntArray(2).also { l.getLocationOnScreen(it) }[1]
                (0 until l.childCount).mapNotNull { i ->
                    val c = l.getChildAt(i); val check = c.findViewById<View>(R.id.w_check); val at = IntArray(2).also { check.getLocationOnScreen(it) }
                    val key = l.getItemIdAtPosition(l.firstVisiblePosition + i)
                    if (at[1] < top || at[1] + check.height > top + l.height || key !in expected) null
                    else Shown(key, c.findViewById<TextView>(R.id.w_title).text.toString(), check.contentDescription.toString().endsWith(", done"), at[0] + check.width / 2f, at[1] + check.height / 2f)
                }
            }
            val random = Random(21); val titles = rows().associate { it.key to it.title }
            val box = ui { IntArray(2).also { l.getLocationOnScreen(it) }.let { floatArrayOf(it[0] + l.width * .5f, it[1] + l.height * .2f, it[1] + l.height * .8f) } }
            val history = mutableListOf<String>(); var taps = 0; var scrolls = 0; var rounds = 0
            val end = SystemClock.uptimeMillis() + (args.getString("seconds")?.toLong() ?: 40L) * 1000
            while (SystemClock.uptimeMillis() < end) {
                rounds++
                repeat(12) {
                    if (random.nextInt(4) == 0) {
                        scrolls++; if (random.nextBoolean()) drag(box[0], box[2], box[1]) else drag(box[0], box[1], box[2])
                        SystemClock.sleep(350) // a tap on a list that still glides only stops it, as everywhere on Android
                    }
                    val s = shown(); if (s.isEmpty()) return@repeat
                    val r = s[random.nextInt(s.size)]
                    assertEquals("the row shows another item's name", titles[r.key], r.title)
                    tap(r.x, r.y); taps++; expected[r.key] = !r.done; history += "${r.title}->${!r.done}"
                    SystemClock.sleep(170L + random.nextInt(230)) // as fast as a quick thumb. Android drops a press that a redraw lands on, so faster than that a tap can be lost
                }
                val wait = SystemClock.uptimeMillis() + 4_000
                fun now() = rows().filter { it.key in expected }.associate { it.key to (it.ring == Ring.DONE) }
                while (now() != expected && SystemClock.uptimeMillis() < wait) SystemClock.sleep(40)
                val got = now()
                assertEquals("round $rounds after $taps taps; last: $history", emptyList<String>(), expected.filter { got[it.key] != it.value }.map { "${titles[it.key]} should be ${it.value}, is ${got[it.key]}" })
                history.clear()
                assertEquals("a count changed", before, rows().associate { it.key to it.count }.mapValues { (k, v) -> if (k in expected) before[k]!! else v })
                SystemClock.sleep(120)
            }
            inst.sendStatus(0, android.os.Bundle().apply { putString("stream", "\n$taps taps, $scrolls scrolls, $rounds rounds, all right\n") })
        } finally { ui { activity.finish() }; tidy(); assertEquals("left behind", emptyList<String>(), mine()) }
    }
}
