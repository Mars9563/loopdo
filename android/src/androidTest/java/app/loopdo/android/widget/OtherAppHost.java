package app.loopdo.android.widget;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Bundle;
import android.util.SizeF;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.Collections;

/**
 * The widget as a home screen shows it: hosted by another app (the test package has its own identity), so what Android
 * lets a tap do is the same as there. Java and the framework only: this package has no Kotlin library of its own.
 * Once: `adb shell appwidget grantbind --package app.loopdo.dev.test --user 0`.
 */
public class OtherAppHost extends Activity {
    private AppWidgetHost host;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        host = new AppWidgetHost(getApplicationContext(), 78);
        host.deleteHost();
        int id = host.allocateAppWidgetId();
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF5E4A3A);
        setContentView(root);
        ComponentName widget = new ComponentName("app.loopdo.dev", "app.loopdo.android.widget.LoopDoWidgetReceiver");
        if (!manager.bindAppWidgetIdIfAllowed(id, widget)) {
            TextView no = new TextView(this);
            no.setText("not allowed to bind");
            root.addView(no);
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        AppWidgetHostView view = host.createView(getApplicationContext(), id, manager.getAppWidgetInfo(id));
        view.updateAppWidgetSize(new Bundle(), Collections.singletonList(new SizeF(339f, 582f)));
        root.addView(view, new FrameLayout.LayoutParams((int) (339 * density), (int) (582 * density), Gravity.CENTER));
    }

    @Override protected void onStart() { super.onStart(); host.startListening(); }
    @Override protected void onStop() { super.onStop(); host.stopListening(); }
    @Override protected void onDestroy() { super.onDestroy(); host.deleteHost(); }
}
