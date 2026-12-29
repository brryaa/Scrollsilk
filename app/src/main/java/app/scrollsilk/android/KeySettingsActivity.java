package app.scrollsilk.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;

import static app.scrollsilk.android.KeyBindings.Gesture.DOUBLE_TAP;
import static app.scrollsilk.android.KeyBindings.Gesture.LONG_PRESS;

public final class KeySettingsActivity extends Activity {
    private KeyBindings bindings;
    private TextView status;
    private final ArrayList<Mapping> mappings = new ArrayList<>(4);

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        bindings = new KeyBindings(this);

        ScrollView page = new ScrollView(this);
        Ui.padForSystemBars(page, 26, 26);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        page.addView(content);

        Ui.append(content, Ui.text(this, getString(R.string.key_shortcuts), 32, Ui.ink(this), true), 12);
        Ui.append(content, Ui.text(this, getString(R.string.gesture_help), 16, Ui.secondary(this), false), 8);
        addKeyGroup(content, KeyEvent.KEYCODE_VOLUME_UP, getString(R.string.volume_up));
        addKeyGroup(content, KeyEvent.KEYCODE_VOLUME_DOWN, getString(R.string.volume_down));

        status = Ui.text(this, "", 15, Ui.secondary(this), false);
        Ui.append(content, status, 24);
        Button accessibility = Ui.button(this, getString(R.string.open_settings), false);
        accessibility.setOnClickListener(view -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        Ui.append(content, accessibility, 10);
        setContentView(page);
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    private void addKeyGroup(LinearLayout content, int keyCode, String title) {
        TextView heading = Ui.text(this, title, 18, Ui.ink(this), true);
        heading.setAccessibilityHeading(true);
        Ui.append(content, heading, 24);

        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackground(Ui.background(this, Ui.surface(this), 14));
        group.setClipToOutline(true);
        addMapping(group, keyCode, LONG_PRESS, title, getString(R.string.long_press));
        View divider = new View(this);
        divider.setBackgroundColor((Ui.ink(this) & 0x00ffffff) | 0x24000000);
        LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(-1, Ui.dp(this, 1));
        line.setMarginStart(Ui.dp(this, 14));
        line.setMarginEnd(Ui.dp(this, 14));
        group.addView(divider, line);
        addMapping(group, keyCode, DOUBLE_TAP, title, getString(R.string.double_tap));
        Ui.append(content, group, 8);
    }

    private void addMapping(LinearLayout group, int keyCode, KeyBindings.Gesture gesture,
                            String title, String gestureLabel) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(this, 54));
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        row.setFocusable(true);
        var ripple = getTheme().obtainStyledAttributes(new int[]{android.R.attr.selectableItemBackground});
        row.setBackgroundResource(ripple.getResourceId(0, 0));
        ripple.recycle();
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });

        TextView label = Ui.text(this, gestureLabel, 16, Ui.ink(this), true);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(label, new LinearLayout.LayoutParams(Ui.dp(this, 85), -2));
        TextView action = Ui.text(this, "", 15, Ui.secondary(this), false);
        action.setGravity(Gravity.END);
        action.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(action, new LinearLayout.LayoutParams(0, -2, 1));
        Mapping mapping = new Mapping(keyCode, gesture, gestureLabel + " · " + title, row, action);
        row.setOnClickListener(view -> chooseAction(mapping));
        group.addView(row, new LinearLayout.LayoutParams(-1, -2));
        mappings.add(mapping);
    }

    private void refresh() {
        for (Mapping mapping : mappings) {
            String binding = bindings.get(mapping.keyCode(), mapping.gesture());
            String action = KeyBindings.label(this, binding);
            mapping.action().setText(action);
            mapping.action().setTextColor(binding.isEmpty() ? Ui.secondary(this) : Ui.accent(this));
            mapping.row().setContentDescription(mapping.title() + ", " + action);
        }
        status.setText(CaptureService.current() == null
                ? getString(R.string.key_hint) : getString(R.string.connected));
    }

    private void chooseAction(Mapping mapping) {
        String[] choices = {getString(R.string.unassigned), getString(R.string.arm), getString(R.string.start_finish), getString(R.string.launch_another), getString(R.string.system_actions)};
        String current = bindings.get(mapping.keyCode(), mapping.gesture());
        int checked = switch (current) {
            case KeyBindings.NONE -> 0;
            case KeyBindings.VIEWFINDER -> 1;
            case KeyBindings.CAPTURE -> 2;
            default -> KeyBindings.appComponent(current) != null ? 3 : 4;
        };
        new AlertDialog.Builder(this).setTitle(mapping.title())
                .setSingleChoiceItems(choices, checked, (dialog, index) -> {
                    dialog.dismiss();
                    switch (index) {
                        case 0 -> save(mapping, KeyBindings.NONE);
                        case 1 -> save(mapping, KeyBindings.VIEWFINDER);
                        case 2 -> save(mapping, KeyBindings.CAPTURE);
                        case 3 -> chooseApp(mapping);
                        case 4 -> chooseSystemAction(mapping);
                    }
                }).setNegativeButton(getString(R.string.cancel), null).show();
    }

    private void chooseSystemAction(Mapping mapping) {
        SystemShortcut[] shortcuts = SystemShortcut.choices();
        String[] names = Arrays.stream(shortcuts).map(shortcut -> getString(shortcut.label)).toArray(String[]::new);
        int checked = Arrays.asList(shortcuts).indexOf(SystemShortcut.forBinding(
                bindings.get(mapping.keyCode(), mapping.gesture())));
        new AlertDialog.Builder(this).setTitle(getString(R.string.pick_system))
                .setSingleChoiceItems(names, checked, (dialog, index) -> {
                    dialog.dismiss();
                    save(mapping, shortcuts[index].binding);
                })
                .setNegativeButton(getString(R.string.cancel), null).show();
    }

    private void chooseApp(Mapping mapping) {
        var packages = getPackageManager();
        var launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        var labels = Collator.getInstance();
        var apps = packages.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0)).stream()
                .filter(result -> result.activityInfo.exported)
                .filter(result -> !getPackageName().equals(result.activityInfo.packageName))
                .map(result -> new AppChoice(result.loadLabel(packages).toString(),
                        new ComponentName(result.activityInfo.packageName, result.activityInfo.name)))
                .sorted(Comparator.comparing(AppChoice::label, labels)
                        .thenComparing(app -> app.component().flattenToShortString()))
                .toList();
        if (apps.isEmpty()) {
            new AlertDialog.Builder(this).setMessage(getString(R.string.no_apps))
                    .setPositiveButton(getString(R.string.ok), null).show();
            return;
        }
        String[] names = apps.stream().map(AppChoice::label).toArray(String[]::new);
        ComponentName selected = KeyBindings.appComponent(bindings.get(mapping.keyCode(), mapping.gesture()));
        int checked = -1;
        for (int i = 0; i < apps.size(); i++) {
            if (apps.get(i).component().equals(selected)) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this).setTitle(getString(R.string.pick_app))
                .setSingleChoiceItems(names, checked, (dialog, index) -> {
                    dialog.dismiss();
                    save(mapping, KeyBindings.openApp(apps.get(index).component()));
                })
                .setNegativeButton(getString(R.string.cancel), null).show();
    }

    private void save(Mapping mapping, String action) {
        bindings.set(mapping.keyCode(), mapping.gesture(), action);
        var service = CaptureService.current();
        if (service != null) service.refreshKeyFiltering();
        refresh();
    }

    private record AppChoice(String label, ComponentName component) {}
    private record Mapping(int keyCode, KeyBindings.Gesture gesture, String title, View row, TextView action) {}
}
