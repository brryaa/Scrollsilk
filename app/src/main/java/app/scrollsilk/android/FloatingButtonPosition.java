package app.scrollsilk.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;

final class FloatingButtonPosition implements View.OnTouchListener {
    private static final int INSET_TYPES = WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
    private static final String FROM_RIGHT = "from_right";
    private static final String FROM_TOP = "from_top";

    private final View overlay;
    private final WindowManager windows;
    private final WindowManager.LayoutParams params;
    private final SharedPreferences preferences;
    private final int touchSlop;
    private final Point travel = new Point();
    private float touchX;
    private float touchY;
    private int initialX;
    private int initialY;
    private boolean dragging;
    private boolean ignoreUntilUp;

    FloatingButtonPosition(View overlay, WindowManager windows, WindowManager.LayoutParams params) {
        this.overlay = overlay;
        this.windows = windows;
        this.params = params;
        Context context = overlay.getContext();
        preferences = context.getSharedPreferences("viewfinder_position", Context.MODE_PRIVATE);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        params.setFitInsetsTypes(INSET_TYPES);
        params.setFitInsetsIgnoringVisibility(true);
    }

    void restore() {
        updateTravel();
        params.x = restoredOffset(FROM_RIGHT, params.x, travel.x);
        params.y = restoredOffset(FROM_TOP, params.y, travel.y);
    }

    boolean isOnLeft() {
        return params.x > travel.x / 2;
    }

    private int restoredOffset(String key, int defaultOffset, int limit) {
        if (!preferences.contains(key)) return clamp(defaultOffset, limit);
        return clamp(Math.round(preferences.getFloat(key, 0f) * limit), limit);
    }

    private void updateTravel() {
        var metrics = windows.getCurrentWindowMetrics();
        var bounds = metrics.getBounds();
        var insets = metrics.getWindowInsets().getInsetsIgnoringVisibility(INSET_TYPES);
        int width = bounds.width() - insets.left - insets.right;
        int height = bounds.height() - insets.top - insets.bottom;
        overlay.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST));
        travel.set(Math.max(0, width - overlay.getMeasuredWidth()),
                Math.max(0, height - overlay.getMeasuredHeight()));
    }

    @Override public boolean onTouch(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchX = event.getRawX();
                touchY = event.getRawY();
                initialX = params.x;
                initialY = params.y;
                dragging = false;
                ignoreUntilUp = false;
                return false;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (dragging) save();
                else cancelButtonTouch(view, event);
                dragging = false;
                ignoreUntilUp = true;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (ignoreUntilUp) return true;
                float dx = event.getRawX() - touchX;
                float dy = event.getRawY() - touchY;
                if (!dragging) {
                    if (dx * dx + dy * dy <= touchSlop * touchSlop) return false;
                    cancelButtonTouch(view, event);
                    updateTravel();
                    dragging = true;
                }
                // The x offset grows leftward because the window uses right gravity.
                params.x = clamp(Math.round(initialX - dx), travel.x);
                params.y = clamp(Math.round(initialY + dy), travel.y);
                windows.updateViewLayout(overlay, params);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!dragging) return ignoreUntilUp;
                save();
                dragging = false;
                return true;
            default:
                return ignoreUntilUp;
        }
    }

    private void cancelButtonTouch(View button, MotionEvent event) {
        MotionEvent cancel = MotionEvent.obtain(event);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        button.onTouchEvent(cancel);
        cancel.recycle();
    }

    private void save() {
        preferences.edit()
                .putFloat(FROM_RIGHT, travel.x == 0 ? 0f : (float) params.x / travel.x)
                .putFloat(FROM_TOP, travel.y == 0 ? 0f : (float) params.y / travel.y)
                .apply();
    }

    private static int clamp(int value, int limit) {
        return Math.max(0, Math.min(value, limit));
    }
}
