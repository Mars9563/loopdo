package app.loopdo.android.widget

import app.loopdo.client.notify.TapKind
import app.loopdo.client.notify.TapResult
import app.loopdo.client.notify.WidgetTap

import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import kotlinx.coroutines.launch
import app.loopdo.android.LoopDoApp
import app.loopdo.android.MainActivity
import java.time.LocalDate

/** Android identifies a widget PendingIntent by its data, so each item gets its own (final review C1). */
fun WidgetTap.toUri(): String = "$SCHEME://tap/${kind.path}/$id?date=$date&done=$done" + if (step != 1) "&step=$step" else ""

private const val SCHEME = "loopdo-widget"

fun parseWidgetTap(uri: String?): WidgetTap? = runCatching {
    val u = java.net.URI(uri!!)
    require(u.scheme == SCHEME && u.host == "tap")
    val (kind, id) = u.path.trim('/').split('/').let { TapKind.entries.first { k -> k.path == it[0] } to it[1] }
    val q = u.query.split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
    WidgetTap(kind, id, LocalDate.parse(q.getValue("date")), q.getValue("done").toBooleanStrict(), q["step"]?.toInt() ?: 1)
}.getOrNull()

/** A row's name: opens that habit or task. */
fun openUri(isHabit: Boolean, id: String): String = "$SCHEME://open/${if (isHabit) "habit" else "task"}/$id"

/** (is it a habit, its id) for an [openUri]; null for anything else. */
fun openedItem(uri: String?): Pair<Boolean, String>? = runCatching {
    val u = java.net.URI(uri!!)
    require(u.scheme == SCHEME && u.host == "open")
    val (what, id) = u.path.trim('/').split('/')
    require(what == "habit" || what == "task")
    (what == "habit") to java.util.UUID.fromString(id).toString()
}.getOrNull()

/** Receives the widget's taps (not exported: only the widget's own PendingIntents reach it). */
class WidgetTapReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        openedItem(intent.dataString)?.let { (isHabit, id) ->
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(if (isHabit) MainActivity.EXTRA_HABIT else MainActivity.EXTRA_TASK, id),
            )
            return
        }
        val tap = parseWidgetTap(intent.dataString) ?: return
        val graph = (context.applicationContext as LoopDoApp).graph
        val done = goAsync()
        graph.scope.launch {
            try {
                graph.widgetTap(tap, undo = "undo=1" in intent.dataString.orEmpty())
            } finally {
                done.finish()
            }
        }
    }
}
