package app.loopdo.android.widget

import app.loopdo.shared.life.Tracker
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

/** What a row's name opens: a habit, a task or a tracker's page. */
enum class Opens(val extra: String) { HABIT(MainActivity.EXTRA_HABIT), TASK(MainActivity.EXTRA_TASK), TRACKER(MainActivity.EXTRA_TRACKER) }

val WidgetRow.opens get() = if (isWater) Opens.TRACKER else if (isHabit) Opens.HABIT else Opens.TASK

fun openUri(what: Opens, id: String): String = "$SCHEME://open/${what.name.lowercase()}/$id"

/** What an [openUri] opens; null for anything else. */
fun openedItem(uri: String?): Pair<Opens, String>? = runCatching {
    val u = java.net.URI(uri!!)
    require(u.scheme == SCHEME && u.host == "open")
    val (what, id) = u.path.trim('/').split('/')
    val opens = Opens.entries.first { it.name.lowercase() == what }
    opens to if (opens == Opens.TRACKER) Tracker.of(id)!!.key else java.util.UUID.fromString(id).toString()
}.getOrNull()

/** Receives the widget's taps (not exported: only the widget's own PendingIntents reach it). */
class WidgetTapReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        openedItem(intent.dataString)?.let { (what, id) ->
            context.startActivity(
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(what.extra, id),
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
