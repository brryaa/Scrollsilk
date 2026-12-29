package app.scrollsilk.android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.window.OnBackInvokedDispatcher;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PreviewActivity extends Activity {
    private static final ExecutorService FILES = Executors.newSingleThreadExecutor();

    private static final class Export {
        Uri saved;
        boolean running;
        boolean discardOnCompletion;
        boolean exitAfterSave;
        boolean sharedPreview;
        String feedback;
        Runnable update;
    }

    private File source;
    private Export export;
    private Button save;
    private Button share;
    private TextView status;
    private ImageView image;
    private int loadGeneration;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String name = getIntent().getStringExtra("file");
        if (name == null || !name.matches("[a-f0-9-]{36}\\.png")) {
            finish();
            return;
        }
        source = new File(CaptureService.previewDirectory(this), name);
        export = (Export) getLastNonConfigurationInstance();
        if (export == null) {
            export = new Export();
            export.sharedPreview = state != null && state.getBoolean("sharedPreview");
            if (state != null && state.getString("saved") != null) {
                export.saved = Uri.parse(state.getString("saved"));
                export.feedback = getString(R.string.saved);
            }
        }
        getWindow().setDecorFitsSystemWindows(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        Ui.padForSystemBars(root, 18, 12);

        PreviewNotice notice = PreviewNotice.fromName(getIntent().getStringExtra("notice"));
        TextView heading = Ui.text(this, getString(notice.title), 29, Ui.ink(this), true);
        heading.setAccessibilityHeading(true);
        Ui.append(root, heading, 2);
        int width = getIntent().getIntExtra("width", 0);
        int height = getIntent().getIntExtra("height", 0);
        Ui.append(root, Ui.text(this, width + " × " + height + " px", 14, Ui.secondary(this), false), 4);
        status = Ui.text(this, "", 14, Ui.secondary(this), false);
        status.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        Ui.append(root, status, 6);

        ScrollView scroll = new ScrollView(this);
        image = new ImageView(this);
        image.setAdjustViewBounds(true);
        image.setContentDescription(getString(R.string.image_desc));
        scroll.addView(image, new ScrollView.LayoutParams(-1, -2));
        var scrollParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        scrollParams.topMargin = Ui.dp(this, 12);
        root.addView(scroll, scrollParams);

        LinearLayout buttons = new LinearLayout(this);
        save = Ui.button(this, getString(notice.saveLabel), true);
        share = Ui.button(this, getString(R.string.share), false);
        var shareParams = new LinearLayout.LayoutParams(0, -2, 1);
        shareParams.leftMargin = Ui.dp(this, 8);
        buttons.addView(save, new LinearLayout.LayoutParams(0, -2, 2));
        buttons.addView(share, shareParams);
        Ui.append(root, buttons, 12);
        save.setOnClickListener(view -> saveToGallery());
        share.setOnClickListener(view -> shareImage());
        export.update = this::refresh;
        refresh();
        setContentView(root);
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::exitPreview);
    }

    @Override protected void onStart() {
        super.onStart();
        if (source != null) {
            loadPreview(getIntent().getIntExtra("width", 0), getIntent().getIntExtra("height", 0));
        }
    }

    @Override protected void onStop() {
        // Keep the file and save state when another preview opens, but don't
        // retain a decoded long bitmap for every screen in the back stack.
        loadGeneration++;
        if (image != null) image.setImageDrawable(null);
        super.onStop();
    }

    @Override public Object onRetainNonConfigurationInstance() {
        return export;
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (export == null) return;
        if (export.saved != null) outState.putString("saved", export.saved.toString());
        outState.putBoolean("sharedPreview", export.sharedPreview);
    }

    private void exitPreview() {
        if (export.running) {
            export.exitAfterSave = true;
            return;
        }
        if (export.saved != null || !source.isFile()) {
            finish();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.unsaved))
                .setMessage(getString(R.string.leave_preview))
                .setPositiveButton(getString(R.string.save_exit), (dialog, which) -> {
                    export.exitAfterSave = true;
                    saveToGallery();
                })
                .setNegativeButton(getString(R.string.continue_preview), null)
                .setNeutralButton(getString(R.string.discard), (dialog, which) -> finish())
                .show();
    }

    private void loadPreview(int width, int height) {
        int generation = ++loadGeneration;
        FILES.execute(() -> {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 1;
            while (width / options.inSampleSize > 1080 || height / options.inSampleSize > 7000) {
                options.inSampleSize *= 2;
            }
            Bitmap decoded = BitmapFactory.decodeFile(source.getPath(), options);
            runOnUiThread(() -> {
                if (generation != loadGeneration || isDestroyed() || isFinishing()) {
                    if (decoded != null) decoded.recycle();
                    return;
                }
                image.setImageBitmap(decoded);
                if (decoded == null && export.saved == null) {
                    export.feedback = getString(R.string.expired);
                    refresh();
                }
            });
        });
    }

    private void refresh() {
        String message = export.feedback != null ? export.feedback : getIntent().getStringExtra("reason");
        status.setText(message);
        save.setEnabled(source.isFile() && !export.running && export.saved == null);
        save.setAlpha(save.isEnabled() ? 1f : .5f);
        share.setEnabled(export.saved != null || source.isFile());
        share.setAlpha(share.isEnabled() ? 1f : .5f);
        if (export.saved != null && export.exitAfterSave) finish();
    }

    private void saveToGallery() {
        if (export.running || export.saved != null) return;
        Export operation = export;
        operation.running = true;
        operation.feedback = getString(R.string.saving);
        refresh();
        var resolver = getApplicationContext().getContentResolver();
        FILES.execute(() -> {
            Uri target = null;
            boolean finished = false;
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, "ScrollSilk_" + System.currentTimeMillis() + ".png");
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ScrollSilk");
                values.put(MediaStore.Images.Media.IS_PENDING, 1);
                target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (target == null) throw new IOException("MediaStore insert failed");
                try (OutputStream stream = resolver.openOutputStream(target)) {
                    if (stream == null) throw new IOException("MediaStore stream unavailable");
                    Files.copy(source.toPath(), stream);
                }
                ContentValues publish = new ContentValues();
                publish.put(MediaStore.Images.Media.IS_PENDING, 0);
                if (resolver.update(target, publish, null, null) != 1) throw new IOException("MediaStore publish failed");
                finished = true;
            } catch (IOException | RuntimeException error) {
                if (target != null) {
                    try {
                        resolver.delete(target, null, null);
                    } catch (RuntimeException ignored) {
                        // An inaccessible pending item will expire in MediaStore.
                    }
                }
            }
            Uri saved = finished ? target : null;
            runOnUiThread(() -> {
                operation.running = false;
                operation.saved = saved;
                if (saved == null) operation.exitAfterSave = false;
                operation.feedback = saved == null ? getString(R.string.save_failed) : getString(R.string.saved_folder);
                if (operation.discardOnCompletion) source.delete();
                if (operation.update != null) operation.update.run();
            });
        });
    }

    private void shareImage() {
        Uri uri = export.saved;
        if (uri == null) {
            if (!source.isFile()) return;
            uri = FileProvider.getUriForFile(this, getPackageName() + ".previews", source, "ScrollSilk.png");
            // The recipient can read asynchronously after the user leaves this preview.
            export.sharedPreview = true;
        }
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri("ScrollSilk", uri));
        startActivity(Intent.createChooser(send, getString(R.string.share_image)));
    }

    @Override protected void onDestroy() {
        if (export != null) {
            export.update = null;
            if (isFinishing() && !export.sharedPreview) {
                if (export.running) export.discardOnCompletion = true;
                else source.delete();
            }
        }
        super.onDestroy();
    }
}
