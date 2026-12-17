package org.twiliom.gesture;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;

/**
 * Carries out the actions that need system-level access: scrolling the current
 * app, taking a screenshot, and locking the screen. GestureService detects the
 * hand pose and calls into the single live instance held here.
 */
public class GestureAccessibilityService extends AccessibilityService {
    static volatile GestureAccessibilityService instance;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }

    /** Swipe the current screen so its content moves in the given direction. */
    void scroll(boolean up) {
        try {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            float x = dm.widthPixels / 2f;
            float from = up ? dm.heightPixels * 0.70f : dm.heightPixels * 0.30f;
            float to   = up ? dm.heightPixels * 0.30f : dm.heightPixels * 0.70f;
            Path path = new Path();
            path.moveTo(x, from);
            path.lineTo(x, to);
            dispatchGesture(new GestureDescription.Builder()
                    .addStroke(new GestureDescription.StrokeDescription(path, 0, 100))
                    .build(), null, null);
        } catch (Throwable t) {
            android.util.Log.e("Twiliom", "scroll failed", t);
        }
    }

    void screenshot() {
        if (Build.VERSION.SDK_INT >= 30) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT);
        } else {
            android.util.Log.w("Twiliom", "screenshot needs Android 11+");
        }
    }

    void lockScreen() {
        if (Build.VERSION.SDK_INT >= 28) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        }
    }
}
