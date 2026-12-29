package app.scrollsilk.android;

import android.accessibilityservice.AccessibilityService;
import android.os.Build;

import java.util.Arrays;

enum SystemShortcut {
    BACK("back", R.string.sys_back, AccessibilityService.GLOBAL_ACTION_BACK),
    HOME("home", R.string.sys_home, AccessibilityService.GLOBAL_ACTION_HOME),
    RECENTS("recents", R.string.sys_recents, AccessibilityService.GLOBAL_ACTION_RECENTS),
    NOTIFICATIONS("notifications", R.string.sys_notifications, AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS),
    QUICK_SETTINGS("quick_settings", R.string.sys_quick, AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS),
    LOCK("lock", R.string.sys_lock, AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN),
    SCREENSHOT("screenshot", R.string.sys_shot, AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT),
    MEDIA_PLAY_PAUSE("media_play_pause", R.string.sys_play,
            Build.VERSION.SDK_INT >= 36 ? AccessibilityService.GLOBAL_ACTION_MEDIA_PLAY_PAUSE : 0);

    final String binding;
    final int label;
    final int action;

    SystemShortcut(String id, int label, int action) {
        this.binding = "system:" + id;
        this.label = label;
        this.action = action;
    }

    static SystemShortcut forBinding(String binding) {
        if (!binding.startsWith("system:")) return null;
        for (SystemShortcut shortcut : values()) {
            if (shortcut.binding.equals(binding)) return shortcut;
        }
        return null;
    }

    static SystemShortcut[] choices() {
        return Arrays.stream(values())
                .filter(shortcut -> shortcut.action != 0)
                .toArray(SystemShortcut[]::new);
    }
}
