package app.scrollsilk.android;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** A transient launcher entry with its own task so previews keep their back stack. */
public final class MainActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if ("app.scrollsilk.android.SETTINGS".equals(getIntent().getAction())) {
            startActivity(new Intent(this, KeySettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            CaptureService service = CaptureService.current();
            if (service == null) {
                startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else {
                service.arm();
            }
        }
        finish();
    }
}
