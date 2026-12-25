package app.loopdo.android.widget

import app.loopdo.look.Hue
import androidx.compose.ui.graphics.toArgb
import android.graphics.Color
import android.content.res.ColorStateList
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import app.loopdo.android.LoopDoApp
import app.loopdo.android.MainActivity
import app.loopdo.android.R
import app.loopdo.android.popup.AddPopupActivity
import app.loopdo.android.popup.JournalPopupActivity
import app.loopdo.client.notify.WidgetTap
import kotlinx.coroutines.launch

/** Below this height the streak line is left out, so more rows fit. */
private const val TALL_DP = 300f

/** The home-screen widget: plain Android views, so the rows are a real scrolling list and the keys show a press at once. */
object LoopDoWidget {
    fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, LoopDoWidgetReceiver::class.java))

    fun draw(context: Context, state: WidgetState, said: WidgetSaid?) {
        val ids = ids(context)
        if (ids.isNotEmpty()) AppWidgetManager.getInstance(context).updateAppWidget(ids, views(context, state, said))
    }

    fun views(context: Context, state: WidgetState, said: WidgetSaid?): RemoteViews = when (state) {
        is WidgetState.Ready -> RemoteViews(mapOf(SizeF(120f, 100f) to day(context, state.model, said, tall = false), SizeF(120f, TALL_DP) to day(context, state.model, said, tall = true)))
        WidgetState.SignedOut -> message(context, "Sign in to see your day")
        WidgetState.Restoring -> message(context, "Restoring your data")
        WidgetState.NeedsSetup -> message(context, "Finish the setup in the app")
    }

    /** No circles before the app is ready (ticks could collide with data still being restored). */
    private fun message(context: Context, text: String) = RemoteViews(context.packageName, R.layout.widget_message).apply {
        setTextViewText(R.id.w_message, text)
        setOnClickPendingIntent(android.R.id.background, activity(context, MainActivity::class.java))
        setOnClickPendingIntent(R.id.w_open, activity(context, MainActivity::class.java))
    }

    private fun day(context: Context, m: WidgetModel, said: WidgetSaid?, tall: Boolean) = RemoteViews(context.packageName, R.layout.widget_day).apply {
        setTextViewText(R.id.w_date, m.dateLabel)
        setTextViewText(R.id.w_left, m.left)
        setViewVisibility(R.id.w_streaks, if (tall) View.VISIBLE else View.GONE)
        listOf(R.id.w_s1, R.id.w_s2, R.id.w_s3, R.id.w_s4).forEachIndexed { i, id -> setTextViewText(id, m.streaks[i]) }
        removeAllViews(R.id.w_pieces)
        pieceColors(m.rows).forEach { c ->
            addView(R.id.w_pieces, RemoteViews(context.packageName, if (c == null) R.layout.widget_piece_off else R.layout.widget_piece_on).apply {
                if (c != null) setColorStateList(R.id.w_piece, "setBackgroundTintList", ColorStateList.valueOf(c.light()))
            })
        }
        setContentDescription(R.id.w_day, "${m.dateLabel}, ${m.left}, ${m.done} of ${m.rows.size} done")
        setOnClickPendingIntent(R.id.w_display, activity(context, MainActivity::class.java))

        setViewVisibility(R.id.w_said, if (said == null) View.GONE else View.VISIBLE)
        // Under the message the day keeps its room, so the rows below never move.
        setViewVisibility(R.id.w_day, if (said == null) View.VISIBLE else View.INVISIBLE)
        if (said != null) {
            setTextViewText(R.id.w_said_text, said.text)
            setOnClickPendingIntent(R.id.w_undo, PendingIntent.getBroadcast(context, 0, tap(context).setData(Uri.parse(said.undo.toUri() + "&undo=1")), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }

        // Every row names its own item by a number that never depends on its place, and carries its own tap.
        val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
        (listOfNotNull(m.water) + m.rows).forEachIndexed { i, r -> items.addItem(r.key, row(context, r, i == 0)) }
        setRemoteAdapter(R.id.w_rows, items.build())
        setEmptyView(R.id.w_rows, R.id.w_empty)
        setPendingIntentTemplate(R.id.w_rows, PendingIntent.getBroadcast(context, 1, tap(context), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))

        setOnClickPendingIntent(R.id.w_add, activity(context, AddPopupActivity::class.java))
        setOnClickPendingIntent(R.id.w_journal, activity(context, JournalPopupActivity::class.java))
        setImageViewResource(R.id.w_lamp, if (m.journalWritten) R.drawable.widget_lamp_written else R.drawable.widget_lamp_unwritten)
        setContentDescription(R.id.w_journal, if (m.journalWritten) "Journal, written today" else "Journal, nothing written today")
    }

    /** A recycled row keeps nothing of the one before it: every part is set on every row. */
    private fun row(context: Context, r: WidgetRow, first: Boolean) = RemoteViews(context.packageName, R.layout.widget_row).apply {
        setViewVisibility(R.id.w_line, if (first || r.split) View.GONE else View.VISIBLE)
        setViewVisibility(R.id.w_split, if (r.split) View.VISIBLE else View.GONE)
        val light = r.color?.light()
        setImageViewResource(R.id.w_ring, when {
            r.isWater -> R.drawable.widget_drop
            light != null -> if (r.ring == Ring.DONE) R.drawable.widget_ring_done else R.drawable.widget_ring
            else -> when (r.ring) { Ring.OPEN -> R.drawable.widget_open; Ring.DONE -> R.drawable.widget_done; Ring.LATE -> R.drawable.widget_late }
        })
        // The coloured ones are drawn in white; clear = as they are drawn.
        setInt(R.id.w_ring, "setColorFilter", light ?: Color.TRANSPARENT)
        setTextViewText(R.id.w_title, r.title)
        setTextColor(R.id.w_title, if (r.ring == Ring.DONE) 0xFF7D818B.toInt() else 0xFFDCDFE6.toInt())
        setTextViewText(R.id.w_right, r.right)
        setTextColor(R.id.w_right, if (r.ring == Ring.LATE) 0xFFFF8A7D.toInt() else 0xFF9CA0AB.toInt())
        val open = Intent().setData(Uri.parse(openUri(r.opens, r.id)))
        setOnClickFillInIntent(R.id.w_name, open)
        setOnClickFillInIntent(R.id.w_check, r.check?.let { Intent().setData(Uri.parse(it.toUri())) } ?: open)
        setContentDescription(R.id.w_check, r.title + if (r.isWater) ", opens it" else if (r.check == null) ", done, opens it" else if (r.ring == Ring.DONE) ", done" else ", not done")
        setViewVisibility(R.id.w_step, if (r.plus == null) View.GONE else View.VISIBLE)
        setTextViewText(R.id.w_step_text, r.plusText)
        setTextColor(R.id.w_step_text, light ?: 0xFFDCDFE6.toInt())
        setOnClickFillInIntent(R.id.w_step, r.plus?.let { Intent().setData(Uri.parse(it.toUri())) } ?: open)
        setContentDescription(R.id.w_step, r.plus?.let { "Add ${r.plusText.drop(1)} to ${r.title}" }.orEmpty())
    }

    private fun tap(context: Context) = Intent(context, WidgetTapReceiver::class.java)

    private fun activity(context: Context, to: Class<*>) =
        PendingIntent.getActivity(context, 0, Intent(context, to).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

/** A colour's key as Android's colour number. */
private fun String.light(): Int = Hue.of(this).from.toArgb()

/** The strip's lamps from the left: what is done, each in its own colour (a task is green), then null for what is not. */
fun pieceColors(rows: List<WidgetRow>): List<String?> {
    val done = rows.filter { it.ring == Ring.DONE }.map { it.color ?: "green" }; val (on, all) = pieces(done.size, rows.size)
    return List(all) { if (it < on) done[it * done.size / on] else null }
}

/** The strip of lamps: one per row, or a share of 24 when there are more rows than that. */
fun pieces(done: Int, all: Int): Pair<Int, Int> = if (all <= 24) done to all else (if (done == all) 24 else done * 24 / all) to 24

/** Keeps its old name: a widget already on the home screen stays there through the update. */
class LoopDoWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val graph = (context.applicationContext as LoopDoApp).graph
        val done = goAsync()
        graph.scope.launch { try { graph.redrawWidgetAnew() } finally { done.finish() } }
    }
}
