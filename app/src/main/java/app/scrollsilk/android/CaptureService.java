package app.scrollsilk.android;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.SparseArray;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static app.scrollsilk.android.KeyBindings.Gesture.DOUBLE_TAP;
import static app.scrollsilk.android.KeyBindings.Gesture.LONG_PRESS;

public final class CaptureService extends AccessibilityService {
    private static final int MAX_FRAMES = 18;
    private static final long SETTLE_MS = 620;
    private static final long MANUAL_SAMPLE_MS = 420;
    private static final long SWIPE_MS = 600;
    private static final long RELEASE_MS = 150;
    private static final long KEY_HOLD_MS = 500;
    private static CaptureService instance;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService images = Executors.newSingleThreadExecutor();
    private final ExecutorService layoutScan = Executors.newSingleThreadExecutor();
    private final Runnable expiry = () -> {
        if (sessionIsIdle()) removeOverlay();
    };
    private WindowManager windows;
    private KeyguardManager keyguard;
    private PowerManager power;
    private AudioManager audio;
    private KeyBindings keyBindings;
    private final SparseArray<VolumePress> volumePresses = new SparseArray<>(2);
    private final SparseArray<VolumeTap> volumeTaps = new SparseArray<>(2);
    private View overlay;
    private Target framingTarget;
    private Session session;
    private boolean finalizing;

    private static final class Session {
        final Target target;
        final Rect crop;
        final Stitch stitch = new Stitch();
        int frames;
        boolean retriedAlignment;
        boolean retriedStillFrame;
        boolean manual;
        boolean switchedToManual;
        boolean gestureInProgress;
        String completionMessage;
        Button stop;
        TextView status;
        Runnable timeout;

        Session(Target target, Rect crop) {
            this.target = target;
            this.crop = crop;
        }
    }

    private record Target(int id, Rect bounds) {}
    private record CropTarget(Target target, Rect available) {}
    private record VolumeTap(int deviceId, long upTime, String binding) {}

    private static final class VolumePress {
        final String longBinding;
        final String doubleBinding;
        final int deviceId;
        final long downTime;
        final boolean secondTap;
        boolean longPress;
        boolean paired;

        VolumePress(String longBinding, String doubleBinding, KeyEvent event, VolumeTap previousTap) {
            this.longBinding = longBinding;
            this.doubleBinding = doubleBinding;
            deviceId = event.getDeviceId();
            downTime = event.getDownTime();
            long gap = previousTap == null ? -1 : downTime - previousTap.upTime();
            secondTap = previousTap != null && previousTap.deviceId() == deviceId
                    && doubleBinding.equals(previousTap.binding())
                    && gap >= 0 && gap <= ViewConfiguration.getDoubleTapTimeout();
        }

        boolean matches(KeyEvent event) {
            return deviceId == event.getDeviceId() && downTime == event.getDownTime();
        }
    }

    static CaptureService current() {
        return instance;
    }

    static File previewDirectory(android.content.Context context) {
        return new File(context.getCacheDir(), "longshot-previews");
    }

    @Override protected void onServiceConnected() {
        windows = getSystemService(WindowManager.class);
        keyguard = getSystemService(KeyguardManager.class);
        power = getSystemService(PowerManager.class);
        audio = getSystemService(AudioManager.class);
        keyBindings = new KeyBindings(this);
        instance = this;
        refreshKeyFiltering();
    }

    void refreshKeyFiltering() {
        volumeTaps.clear();
        var info = getServiceInfo();
        if (info == null) return;
        int flag = AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        int updated = keyBindings.hasBindings() || volumePresses.size() > 0 ? info.flags | flag : info.flags & ~flag;
        if (info.flags == updated) return;
        info.flags = updated;
        setServiceInfo(info);
    }

    @Override protected boolean onKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (key == KeyEvent.KEYCODE_VOLUME_UP || key == KeyEvent.KEYCODE_VOLUME_DOWN) {
            observeVolumeKey(event, key);
        }
        // Let Android handle the original key stream, including volume and system key combinations.
        return false;
    }

    private void observeVolumeKey(KeyEvent event, int key) {
        VolumePress press = volumePresses.get(key);
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            if (press != null && press.matches(event)) return;
            volumePresses.remove(key);
            if (!canUseKeyShortcuts()) {
                volumeTaps.clear();
                return;
            }
            int otherKey = key == KeyEvent.KEYCODE_VOLUME_UP ? KeyEvent.KEYCODE_VOLUME_DOWN : KeyEvent.KEYCODE_VOLUME_UP;
            VolumeTap previousTap = volumeTaps.get(key);
            volumeTaps.clear();
            VolumePress other = volumePresses.get(otherKey);
            if (other != null && other.deviceId == event.getDeviceId()) other.paired = true;
            press = new VolumePress(keyBindings.get(key, LONG_PRESS), keyBindings.get(key, DOUBLE_TAP),
                    event, previousTap);
            press.paired = other != null && other.deviceId == event.getDeviceId();
            volumePresses.put(key, press);
            return;
        }
        if (press == null || !press.matches(event)) return;
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            press.longPress |= event.isLongPress();
            return;
        }
        if (event.getAction() != KeyEvent.ACTION_UP) return;

        volumePresses.remove(key);
        if (!keyBindings.hasBindings() && volumePresses.size() == 0) ui.post(this::refreshKeyFiltering);
        if (event.isCanceled() || press.paired || !canUseKeyShortcuts()) return;
        long duration = event.getEventTime() - press.downTime;
        if (press.longPress || duration >= KEY_HOLD_MS) {
            postKeyShortcut(key, LONG_PRESS, press.longBinding);
        } else if (duration >= 0 && duration <= ViewConfiguration.getDoubleTapTimeout()
                && !press.doubleBinding.isEmpty()) {
            if (press.secondTap) {
                postKeyShortcut(key, DOUBLE_TAP, press.doubleBinding);
            } else {
                volumeTaps.put(key, new VolumeTap(press.deviceId, event.getEventTime(), press.doubleBinding));
            }
        }
    }

    private void postKeyShortcut(int key, KeyBindings.Gesture gesture, String binding) {
        if (binding.isEmpty()) return;
        ui.post(() -> {
            if (instance == this && canUseKeyShortcuts() && binding.equals(keyBindings.get(key, gesture))) {
                runKeyShortcut(binding);
            }
        });
    }

    private boolean canUseKeyShortcuts() {
        if (!power.isInteractive() || keyguard.isKeyguardLocked()) return false;
        int mode = audio.getMode();
        return mode != AudioManager.MODE_RINGTONE && mode != AudioManager.MODE_IN_CALL
                && mode != AudioManager.MODE_IN_COMMUNICATION;
    }

    private void runKeyShortcut(String binding) {
        SystemShortcut system = SystemShortcut.forBinding(binding);
        if (system != null) {
            if (system.action == 0 || !performGlobalAction(system.action)) {
                toast(getString(R.string.action_unavailable, getString(system.label)));
            }
            return;
        }
        switch (binding) {
            case KeyBindings.VIEWFINDER -> arm();
            case KeyBindings.CAPTURE -> captureWithKey();
            default -> {
                var component = KeyBindings.appComponent(binding);
                if (component == null) return;
                try {
                    startActivity(Intent.makeMainActivity(component)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                } catch (ActivityNotFoundException | SecurityException error) {
                    toast(getString(R.string.app_launch_failed));
                }
            }
        }
    }

    private void captureWithKey() {
        if (session != null) {
            requestFinish(session, getString(R.string.ended_by_key));
        } else if (finalizing) {
            toast(getString(R.string.processing));
        } else {
            selectCrop();
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        // Check the focused window when framing or capturing.
    }

    @Override public void onInterrupt() {
        volumePresses.clear();
        volumeTaps.clear();
        refreshKeyFiltering();
        cancelAll();
    }

    @Override public void onDestroy() {
        if (instance == this) instance = null;
        cancelAll();
        images.shutdown();
        layoutScan.shutdownNow();
        super.onDestroy();
    }

    boolean arm() {
        if (!sessionIsIdle()) {
            toast(getString(R.string.processing));
            return false;
        }
        Button frame = Ui.button(this, getString(R.string.frame), true);
        frame.setOnClickListener(view -> selectCrop());
        frame.setOnLongClickListener(view -> {
            removeOverlay();
            toast(getString(R.string.frame_closed));
            return true;
        });
        if (!showPositionedOverlay(frame, frame)) return false;
        ui.postDelayed(expiry, 120_000);
        return true;
    }

    private boolean sessionIsIdle() {
        return session == null && !finalizing;
    }

    private void selectCrop() {
        CropTarget selected = cropTarget();
        if (selected == null) return;
        if (selected.target().equals(framingTarget)) return;
        CropOverlay framing = new CropOverlay(this, selected.available(),
                (crop, manual) -> start(selected.target(), crop, manual), this::removeOverlay);
        if (!showOverlay(framing, true)) return;
        framingTarget = selected.target();
        int minHeight = Ui.dp(this, 260);
        int edgeTolerance = Ui.dp(this, 12);
        layoutScan.execute(() -> {
            Rect suggested = new Rect(selected.available());
            for (AccessibilityWindowInfo window : getWindows()) {
                if (window.getId() == selected.target().id()
                        && window.getDisplayId() == Display.DEFAULT_DISPLAY) {
                    suggested = CropSuggestion.estimate(window.getRoot(), selected.available(), minHeight, edgeTolerance);
                    break;
                }
            }
            Rect initial = suggested;
            ui.post(() -> {
                if (overlay == framing) framing.applySuggestion(initial);
            });
        });
    }

    private CropTarget cropTarget() {
        Target target = activeTarget(true);
        if (target == null) {
            toast(getString(R.string.open_target));
            return null;
        }
        var metrics = windows.getCurrentWindowMetrics();
        Rect available = new Rect(metrics.getBounds());
        if (available.width() >= available.height()) {
            toast(getString(R.string.portrait_required));
            return null;
        }
        var insets = metrics.getWindowInsets().getInsets(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        available.inset(insets.left, insets.top, insets.right, insets.bottom);
        if (!available.intersect(target.bounds) || available.height() < Ui.dp(this, 260)
                || available.width() < metrics.getBounds().width() * .82) {
            toast(getString(R.string.fullscreen_required));
            return null;
        }
        return new CropTarget(target, available);
    }

    private void start(Target target, Rect crop, boolean manual) {
        if (!target.equals(activeTarget(false))) {
            removeOverlay();
            toast(getString(R.string.window_changed));
            return;
        }
        Session run = new Session(target, crop);
        run.manual = manual;
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setGravity(Gravity.START);
        run.stop = Ui.button(this, getString(R.string.done), true);
        run.stop.setOnClickListener(view -> requestFinish(run, getString(R.string.capture_complete)));
        run.stop.setOnLongClickListener(view -> {
            cancelAll();
            toast(getString(R.string.capture_canceled));
            return true;
        });
        controls.addView(run.stop, new LinearLayout.LayoutParams(-2, -2));
        run.status = Ui.text(this, getString(R.string.first_frame), 13, Ui.ink(this), true);
        run.status.setMaxWidth(Ui.dp(this, 154));
        run.status.setBackground(Ui.background(this, Ui.surface(this), 10));
        run.status.setPadding(Ui.dp(this, 9), Ui.dp(this, 5), Ui.dp(this, 9), Ui.dp(this, 5));
        run.status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        var statusLayout = new LinearLayout.LayoutParams(Ui.dp(this, 154), -2);
        statusLayout.topMargin = Ui.dp(this, 4);
        controls.addView(run.status, statusLayout);
        if (!showPositionedOverlay(controls, run.stop)) return;
        session = run;
        run.timeout = () -> finish(run, getString(R.string.time_limit));
        ui.postDelayed(run.timeout, 90_000);
        ui.postDelayed(() -> capture(run), 250);
    }

    private Target activeTarget(boolean rejectSelf) {
        if (keyguard.isKeyguardLocked()) return null;
        for (AccessibilityWindowInfo window : getWindows()) {
            if (!window.isFocused() || window.getDisplayId() != Display.DEFAULT_DISPLAY
                    || window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            if (rejectSelf) {
                var root = window.getRoot();
                if (root == null || root.getPackageName() == null
                        || getPackageName().contentEquals(root.getPackageName())) return null;
            }
            Rect bounds = new Rect();
            window.getBoundsInScreen(bounds);
            return new Target(window.getId(), bounds);
        }
        return null;
    }

    private boolean stillActive(Session run) {
        if (session != run) return false;
        if (run.target.equals(activeTarget(false))) return true;
        finish(run, getString(R.string.scroll_stopped));
        return false;
    }

    private void capture(Session run) {
        capture(run, false);
    }

    private void requestFinish(Session run, String message) {
        if (session != run || run.completionMessage != null) return;
        if (!stillActive(run)) return;
        run.completionMessage = message;
        run.status.setText(getString(R.string.last_frame));
        long delay = SETTLE_MS + (run.gestureInProgress ? SWIPE_MS + RELEASE_MS : 0);
        ui.postDelayed(() -> capture(run, true), delay);
    }

    private boolean canCapture(Session run, boolean last) {
        return (last || run.completionMessage == null) && stillActive(run);
    }

    private void capture(Session run, boolean last) {
        capture(run, last, false);
    }

    private void capture(Session run, boolean last, boolean retriedInterval) {
        if (!canCapture(run, last)) return;
        try {
            takeScreenshotOfWindow(run.target.id, getMainExecutor(), new TakeScreenshotCallback() {
                @Override public void onSuccess(ScreenshotResult shot) {
                    HardwareBuffer buffer = shot.getHardwareBuffer();
                    if (!canCapture(run, last)) {
                        buffer.close();
                        return;
                    }
                    images.execute(() -> {
                        int result = Overlap.UNCERTAIN;
                        String failure = null;
                        try (buffer) {
                            result = run.stitch.add(crop(shot, buffer, run));
                        } catch (IllegalArgumentException | IllegalStateException | OutOfMemoryError error) {
                            failure = getString(R.string.process_error);
                        }
                        int next = result;
                        String reason = failure;
                        ui.post(() -> {
                            if (!canCapture(run, last)) return;
                            if (reason != null) {
                                finish(run, reason);
                            } else if (last) {
                                finish(run, next == Overlap.UNCERTAIN ? getString(R.string.alignment_failed)
                                        : next == Stitch.LIMIT ? getString(R.string.length_limit) : run.completionMessage,
                                        next == Overlap.UNCERTAIN || next == Stitch.LIMIT);
                            } else {
                                onFrame(run, next);
                            }
                        });
                    });
                }

                @Override public void onFailure(int code) {
                    if (!canCapture(run, last)) return;
                    if (code == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && !retriedInterval) {
                        ui.postDelayed(() -> capture(run, last, true), SETTLE_MS);
                    } else if (code == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) {
                        finish(run, getString(R.string.protected_window));
                    } else {
                        finish(run, getString(R.string.system_error, code));
                    }
                }
            });
        } catch (SecurityException | IllegalStateException error) {
            finish(run, getString(R.string.capture_unavailable));
        }
    }

    private Bitmap crop(ScreenshotResult shot, HardwareBuffer buffer, Session run) {
        Rect bounds = run.target.bounds;
        Rect local = new Rect(run.crop);
        local.offset(-bounds.left, -bounds.top);
        if (local.right > buffer.getWidth() || local.bottom > buffer.getHeight()) {
            throw new IllegalArgumentException("Window buffer size differs from crop");
        }
        Bitmap source = Bitmap.wrapHardwareBuffer(buffer, shot.getColorSpace());
        if (source == null) throw new IllegalStateException("Window buffer unavailable");
        try {
            Bitmap part = Bitmap.createBitmap(source, local.left, local.top, local.width(), local.height());
            try {
                if (part.getConfig() != Bitmap.Config.HARDWARE) return part;
                Bitmap software = part.copy(Bitmap.Config.ARGB_8888, false);
                if (software == null) throw new IllegalStateException("Window copy failed");
                return software;
            } finally {
                if (part != source && part.getConfig() == Bitmap.Config.HARDWARE) part.recycle();
            }
        } finally {
            source.recycle();
        }
    }

    private void onFrame(Session run, int result) {
        if (run.manual) {
            onManualFrame(run, result);
            return;
        }
        if (result == Overlap.UNCERTAIN) {
            if (run.retriedAlignment) {
                switchToManual(run, getString(R.string.realign), true);
            } else {
                run.retriedAlignment = true;
                ui.postDelayed(() -> capture(run), SETTLE_MS);
            }
            return;
        }
        if (result == Overlap.SAME) {
            if (!run.retriedStillFrame) {
                // A button or a horizontal carousel can consume a swipe through the center.
                run.retriedStillFrame = true;
                run.retriedAlignment = false;
                scroll(run, .39f);
                return;
            }
            if (run.frames > 1) {
                checkEnd(run);
            } else {
                switchToManual(run, getString(R.string.stuck), false);
            }
            return;
        }
        run.frames++;
        run.retriedAlignment = false;
        run.retriedStillFrame = false;
        if (result == Stitch.LIMIT || run.frames >= MAX_FRAMES) {
            finish(run, getString(R.string.length_limit));
            return;
        }
        run.status.setText(getString(R.string.capture_auto, run.frames));
        scroll(run, .53f);
    }

    private void checkEnd(Session run) {
        run.status.setText(getString(R.string.capture_checking_end, run.frames));
        layoutScan.execute(() -> {
            boolean atEnd = false;
            for (AccessibilityWindowInfo window : getWindows()) {
                if (window.getId() == run.target.id() && window.getDisplayId() == Display.DEFAULT_DISPLAY) {
                    atEnd = CropSuggestion.reachedEnd(window.getRoot(), run.crop);
                    break;
                }
            }
            boolean confirmed = atEnd;
            ui.post(() -> {
                if (!canCapture(run, false)) return;
                if (confirmed) {
                    finish(run, getString(R.string.at_end), false);
                } else {
                    switchToManual(run, getString(R.string.auto_stopped), false);
                }
            });
        });
    }

    private void switchToManual(Session run, String message, boolean needsOverlap) {
        if (session != run || run.completionMessage != null) return;
        run.manual = true;
        run.switchedToManual = true;
        run.retriedAlignment = false;
        toast(message);
        setManualStatus(run, needsOverlap);
        ui.postDelayed(() -> capture(run), SETTLE_MS);
    }

    private void onManualFrame(Session run, int result) {
        if (result == Stitch.LIMIT) {
            finish(run, getString(R.string.length_limit));
            return;
        }
        if (result == Stitch.ADDED) {
            run.frames++;
            if (run.frames == 1) toast(getString(R.string.swipe_tip));
        }
        setManualStatus(run, result == Overlap.UNCERTAIN);
        ui.postDelayed(() -> capture(run), MANUAL_SAMPLE_MS);
    }

    private void setManualStatus(Session run, boolean needsOverlap) {
        String mode = run.switchedToManual ? getString(R.string.manual_fallback) : getString(R.string.manual);
        String status = getString(R.string.manual_count, mode, run.frames) + "\n"
                + (needsOverlap ? getString(R.string.swipe_back) : getString(R.string.swipe_up));
        if (!status.contentEquals(run.status.getText())) run.status.setText(status);
    }

    private void scroll(Session run, float horizontalPosition) {
        if (!canCapture(run, false)) return;
        float startY = run.crop.top + run.crop.height() * .73f;
        float endY = run.crop.top + run.crop.height() * .34f;
        float x = swipeLane(run.crop, horizontalPosition, startY, endY);
        Path swipe = new Path();
        swipe.moveTo(x, startY);
        swipe.lineTo(x, endY);
        var stroke = new GestureDescription.StrokeDescription(swipe, 0, SWIPE_MS, true);
        var gesture = new GestureDescription.Builder().addStroke(stroke).build();
        var completion = new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription description) {
                if (!stillActive(run)) return;
                Path hold = new Path();
                hold.moveTo(x, endY);
                var rest = stroke.continueStroke(hold, 0, RELEASE_MS, false);
                var release = new GestureDescription.Builder().addStroke(rest).build();
                if (!dispatchGesture(release, new GestureResultCallback() {
                    @Override public void onCompleted(GestureDescription description) {
                        run.gestureInProgress = false;
                        if (run.completionMessage == null) ui.postDelayed(() -> capture(run), SETTLE_MS);
                    }

                    @Override public void onCancelled(GestureDescription description) {
                        interruptedScroll(run);
                    }
                }, ui)) interruptedScroll(run);
            }

            @Override public void onCancelled(GestureDescription description) {
                interruptedScroll(run);
            }
        };
        run.gestureInProgress = dispatchGesture(gesture, completion, ui);
        if (!run.gestureInProgress) interruptedScroll(run);
    }

    private void interruptedScroll(Session run) {
        run.gestureInProgress = false;
        switchToManual(run, getString(R.string.interrupted), false);
    }

    private float swipeLane(Rect crop, float fraction, float startY, float endY) {
        float preferred = crop.left + crop.width() * fraction;
        if (overlay == null) return preferred;
        int[] location = new int[2];
        overlay.getLocationOnScreen(location);
        int left = location[0];
        int right = left + overlay.getWidth();
        if (location[1] > startY || location[1] + overlay.getHeight() < endY
                || preferred < left || preferred >= right) return preferred;
        int leftSpace = left - crop.left;
        int rightSpace = crop.right - right;
        return leftSpace > rightSpace ? crop.left + leftSpace / 2f : right + rightSpace / 2f;
    }

    private void finish(Session run, String message) {
        finish(run, message, true);
    }

    private void finish(Session run, String message, boolean interrupted) {
        if (session != run) return;
        session = null;
        ui.removeCallbacks(run.timeout);
        finalizing = true;
        removeOverlay();
        images.execute(() -> {
            Stitch.Result result = null;
            String status = message;
            try {
                result = run.stitch.write(previewDirectory(this));
            } catch (IOException | RuntimeException | OutOfMemoryError error) {
                status = getString(R.string.merge_failed);
            } finally {
                run.stitch.close();
            }
            Stitch.Result preview = result;
            String reason = status;
            ui.post(() -> {
                finalizing = false;
                if (instance != this) {
                    if (preview != null) new File(previewDirectory(this), preview.name()).delete();
                    return;
                }
                if (preview == null) {
                    toast(reason);
                    return;
                }
                // Extras alone don't distinguish launches when an existing
                // preview task is brought forward. Give each PNG its own identity.
                Intent intent = new Intent(this, PreviewActivity.class)
                        .setData(Uri.fromParts("longshot", preview.name(), null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra("file", preview.name())
                        .putExtra("width", preview.width())
                        .putExtra("height", preview.height())
                        .putExtra("notice", preview.notice().onFinish(interrupted).name())
                        .putExtra("reason", reason);
                startActivity(intent);
            });
        });
    }

    private void cancelAll() {
        removeOverlay();
        Session run = session;
        session = null;
        if (run != null) {
            ui.removeCallbacks(run.timeout);
            images.execute(run.stitch::close);
        }
    }

    private boolean showPositionedOverlay(View view, Button handle) {
        var params = overlayParams(false);
        var position = new FloatingButtonPosition(view, windows, params);
        position.restore();
        if (view instanceof LinearLayout group) {
            group.setGravity(position.isOnLeft() ? Gravity.LEFT : Gravity.RIGHT);
        }
        handle.setOnTouchListener(position);
        return showOverlay(view, params);
    }

    private boolean showOverlay(View view, boolean fullscreen) {
        return showOverlay(view, overlayParams(fullscreen));
    }

    private WindowManager.LayoutParams overlayParams(boolean fullscreen) {
        var params = new WindowManager.LayoutParams(
                fullscreen ? -1 : -2, fullscreen ? -1 : -2,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = fullscreen ? Gravity.FILL : Gravity.TOP | Gravity.RIGHT;
        if (!fullscreen) {
            params.x = Ui.dp(this, 14);
            params.y = Ui.dp(this, 100);
        }
        return params;
    }

    private boolean showOverlay(View view, WindowManager.LayoutParams params) {
        removeOverlay();
        try {
            windows.addView(view, params);
            overlay = view;
            return true;
        } catch (WindowManager.BadTokenException | IllegalStateException error) {
            toast(getString(R.string.overlay_failed));
            return false;
        }
    }

    private void removeOverlay() {
        ui.removeCallbacks(expiry);
        if (overlay == null) return;
        windows.removeViewImmediate(overlay);
        overlay = null;
        framingTarget = null;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
