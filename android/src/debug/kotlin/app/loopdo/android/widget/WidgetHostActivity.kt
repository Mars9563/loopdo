package app.loopdo.android.widget

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.util.SizeF
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView

/**
 * A small home screen for the widget, for testing its taps and its scrolling. Needs, once:
 * `adb shell appwidget grantbind --package app.loopdo.dev --user 0`. `--ei h 280` picks a height in dp.
 */
class WidgetHostActivity : Activity() {
    private val host by lazy { AppWidgetHost(applicationContext, 77) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = AppWidgetManager.getInstance(this)
        host.deleteHost()
        val id = host.allocateAppWidgetId()
        val root = FrameLayout(this).apply { setBackgroundColor(0xFF3A4A5E.toInt()) }
        setContentView(root)
        if (!manager.bindAppWidgetIdIfAllowed(id, ComponentName(this, LoopDoWidgetReceiver::class.java))) {
            root.addView(TextView(this).apply { text = "not allowed to bind" })
            return
        }
        val density = resources.displayMetrics.density
        val w = intent.getIntExtra("w", 339); val h = intent.getIntExtra("h", 582)
        val view = host.createView(applicationContext, id, manager.getAppWidgetInfo(id))
        view.updateAppWidgetSize(Bundle(), listOf(SizeF(w.toFloat(), h.toFloat())))
        root.addView(view, FrameLayout.LayoutParams((w * density).toInt(), (h * density).toInt(), Gravity.CENTER))
    }

    override fun onStart() { super.onStart(); host.startListening() }
    override fun onStop() { super.onStop(); host.stopListening() }
    override fun onDestroy() { super.onDestroy(); if (isFinishing) host.deleteHost() }
}
