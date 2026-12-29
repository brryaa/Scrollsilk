package app.scrollsilk.android;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.view.KeyEvent;

final class KeyBindings {
    static final String NONE = "";
    static final String VIEWFINDER = "viewfinder";
    static final String CAPTURE = "capture";
    private static final String APP_PREFIX = "app:";

    enum Gesture {
        LONG_PRESS(""),
        DOUBLE_TAP("_double_tap");

        private final String suffix;

        Gesture(String suffix) {
            this.suffix = suffix;
        }

        String preferenceKey(int keyCode) {
            return keyCode + suffix;
        }
    }

    private final SharedPreferences preferences;

    KeyBindings(Context context) {
        preferences = context.getSharedPreferences("key_bindings", Context.MODE_PRIVATE);
    }

    String get(int keyCode, Gesture gesture) {
        return preferences.getString(gesture.preferenceKey(keyCode), NONE);
    }

    void set(int keyCode, Gesture gesture, String action) {
        preferences.edit().putString(gesture.preferenceKey(keyCode), action).apply();
    }

    boolean hasBindings() {
        for (Gesture gesture : Gesture.values()) {
            if (!get(KeyEvent.KEYCODE_VOLUME_UP, gesture).isEmpty()
                    || !get(KeyEvent.KEYCODE_VOLUME_DOWN, gesture).isEmpty()) return true;
        }
        return false;
    }

    static String openApp(ComponentName app) {
        return APP_PREFIX + app.flattenToShortString();
    }

    static ComponentName appComponent(String action) {
        return action.startsWith(APP_PREFIX) ? ComponentName.unflattenFromString(
                action.substring(APP_PREFIX.length())) : null;
    }

    static String label(Context context, String action) {
        SystemShortcut shortcut = SystemShortcut.forBinding(action);
        if (shortcut != null) return context.getString(shortcut.label);
        return switch (action) {
            case NONE -> context.getString(R.string.unassigned);
            case VIEWFINDER -> context.getString(R.string.arm);
            case CAPTURE -> context.getString(R.string.start_finish);
            default -> appLabel(context, appComponent(action));
        };
    }

    private static String appLabel(Context context, ComponentName component) {
        var packages = context.getPackageManager();
        if (component == null) return context.getString(R.string.unassigned);
        try {
            var activity = packages.getActivityInfo(component, PackageManager.ComponentInfoFlags.of(0));
            return context.getString(R.string.open_app, activity.loadLabel(packages));
        } catch (PackageManager.NameNotFoundException error) {
            return context.getString(R.string.app_unavailable);
        }
    }
}
