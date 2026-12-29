package app.scrollsilk.android;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class HomeActivity extends Activity {
    private TextView status;
    private Button action;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        Ui.padForSystemBars(page, 26, 26);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        page.addView(content);

        LinearLayout brand = new LinearLayout(this);
        brand.setGravity(android.view.Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.longshot_icon);
        mark.setBackground(Ui.background(this, 0xff073f39, 14));
        mark.setClipToOutline(true);
        int side = Ui.dp(this, 54);
        brand.addView(mark, new LinearLayout.LayoutParams(side, side));
        TextView title = Ui.text(this, getString(R.string.app_name), 34, Ui.ink(this), true);
        title.setAccessibilityHeading(true);
        title.setPadding(Ui.dp(this, 14), 0, 0, 0);
        brand.addView(title);
        Ui.append(content, brand, 6);
        Ui.append(content, Ui.text(this, getString(R.string.tagline), 18, Ui.secondary(this), false), 14);
        status = Ui.text(this, "", 15, Ui.accent(this), true);
        Ui.append(content, status, 26);
        action = Ui.button(this, "", true);
        Ui.append(content, action, 12);
        Button keySettings = Ui.button(this, getString(R.string.key_shortcuts), false);
        keySettings.setOnClickListener(view -> startActivity(new Intent(this, KeySettingsActivity.class)));
        Ui.append(content, keySettings, 10);
        Ui.append(content, Ui.text(this, getString(R.string.steps), 19, Ui.ink(this), true), 26);
        int[] steps = {R.string.step_frame, R.string.step_auto, R.string.step_finish};
        for (int i = 0; i < steps.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.addView(Ui.text(this, "0" + (i + 1), 15, Ui.accent(this), true),
                    new LinearLayout.LayoutParams(Ui.dp(this, 36), -2));
            row.addView(Ui.text(this, getString(steps[i]), 15, Ui.ink(this), false));
            Ui.append(content, row, 12);
        }
        Ui.append(content, Ui.text(this, getString(R.string.privacy), 16, Ui.ink(this), true), 24);
        Ui.append(content, Ui.text(this, getString(R.string.service_notice), 14, Ui.secondary(this), false), 7);
        setContentView(page);
    }

    @Override public void onResume() {
        super.onResume();
        updateAction();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && status != null) updateAction();
    }

    private void updateAction() {
        boolean connected = CaptureService.current() != null;
        status.setText(connected ? getString(R.string.connected) : getString(R.string.connect_needed));
        action.setText(connected ? getString(R.string.arm) : getString(R.string.open_settings));
        action.setOnClickListener(view -> {
            CaptureService service = CaptureService.current();
            if (service == null) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } else if (service.arm()) {
                moveTaskToBack(true);
            }
        });
    }
}
