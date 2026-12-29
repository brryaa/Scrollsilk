package app.scrollsilk.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.function.BiConsumer;

final class CropOverlay extends FrameLayout {
    private static final int MARKER = 0xff2fe5c3;
    private final Rect available;
    private final Rect crop;
    private final int minHeight;
    private final int[] origin = new int[2];
    private final View shade;
    private final Handle topHandle;
    private final Handle bottomHandle;
    private final TextView hint;
    private final LinearLayout bar;
    private boolean userAdjusted;

    CropOverlay(Context context, Rect available, BiConsumer<Rect, Boolean> start, Runnable cancel) {
        super(context);
        this.available = new Rect(available);
        minHeight = Ui.dp(context, 260);
        crop = new Rect(available);
        shade = new View(context) {
            private final Paint paint = new Paint();

            @Override protected void onDraw(Canvas canvas) {
                paint.setColor(0x990b1d19);
                canvas.drawRect(0, 0, getWidth(), crop.top - origin[1], paint);
                canvas.drawRect(0, crop.bottom - origin[1], getWidth(), getHeight(), paint);
            }
        };
        shade.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(shade, new LayoutParams(-1, -1));

        int touchHeight = Ui.dp(context, 48);
        topHandle = new Handle(context, true);
        bottomHandle = new Handle(context, false);
        addView(topHandle, new LayoutParams(-1, touchHeight));
        addView(bottomHandle, new LayoutParams(-1, touchHeight));

        hint = Ui.text(context, getContext().getString(R.string.detecting), 14, 0xffffffff, true);
        hint.setBackground(Ui.background(context, 0xff142521, 10));
        hint.setPadding(Ui.dp(context, 10), Ui.dp(context, 5), Ui.dp(context, 10), Ui.dp(context, 5));
        addView(hint, new LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        bar = new LinearLayout(context);
        int inset = Ui.dp(context, 6);
        bar.setPadding(inset, inset, inset, inset);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.background(context, Ui.surface(context), 16));
        addAction(getContext().getString(R.string.cancel), false, cancel);
        addAction(getContext().getString(R.string.manual), false, () -> start.accept(new Rect(crop), true));
        addAction(getContext().getString(R.string.auto), true, () -> start.accept(new Rect(crop), false));
        LayoutParams barParams = new LayoutParams(-1, -2, Gravity.TOP);
        barParams.setMarginStart(Ui.dp(context, 12));
        barParams.setMarginEnd(Ui.dp(context, 12));
        addView(bar, barParams);
    }

    private void addAction(String label, boolean primary, Runnable action) {
        Button button = Ui.button(getContext(), label, primary);
        button.setPadding(Ui.dp(getContext(), 4), Ui.dp(getContext(), 6),
                Ui.dp(getContext(), 4), Ui.dp(getContext(), 6));
        button.setOnClickListener(view -> action.run());
        var params = new LinearLayout.LayoutParams(0, -2, 1f);
        if (bar.getChildCount() > 0) params.setMarginStart(Ui.dp(getContext(), 6));
        bar.addView(button, params);
    }

    void applySuggestion(Rect suggested) {
        if (userAdjusted) return;
        crop.set(suggested);
        hint.setText(suggested.equals(available) ? getContext().getString(R.string.avoid_bars) : getContext().getString(R.string.suggested));
        if (isLaidOut()) updatePositions();
    }

    private void beginAdjustment() {
        if (userAdjusted) return;
        userAdjusted = true;
        hint.setText(getContext().getString(R.string.avoid_bars));
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        getLocationOnScreen(origin);
        updatePositions();
    }

    private void updatePositions() {
        int top = crop.top - origin[1];
        int bottom = crop.bottom - origin[1];
        int halfHandle = topHandle.getHeight() / 2;
        int gap = Ui.dp(getContext(), 6);
        int upperEdge = Math.max(0, available.top - origin[1]);
        int lowerEdge = Math.min(getHeight(), available.bottom - origin[1]);
        topHandle.setTranslationY(top - halfHandle);
        bottomHandle.setTranslationY(bottom - halfHandle);
        int hintAbove = top - halfHandle - gap - hint.getHeight();
        hint.setTranslationY(hintAbove >= upperEdge ? hintAbove : top + halfHandle + gap);
        int barBelow = bottom + halfHandle + gap;
        bar.setTranslationY(barBelow + bar.getHeight() <= lowerEdge ? barBelow
                : Math.max(upperEdge, bottom - halfHandle - gap - bar.getHeight()));
        shade.invalidate();
    }

    private int edge(boolean top) {
        return top ? crop.top : crop.bottom;
    }

    private boolean moveEdge(boolean top, int position) {
        int min = top ? available.top : crop.top + minHeight;
        int max = top ? crop.bottom - minHeight : available.bottom;
        int next = Math.max(min, Math.min(position, max));
        if (next == edge(top)) return false;
        if (top) crop.top = next;
        else crop.bottom = next;
        updatePositions();
        return true;
    }

    private int percentage(boolean top) {
        return Math.round(100f * (edge(top) - available.top) / available.height());
    }

    private final class Handle extends View {
        private final boolean top;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int touchOffset;

        Handle(Context context, boolean top) {
            super(context);
            this.top = top;
            setContentDescription(top ? getContext().getString(R.string.top_edge) : getContext().getString(R.string.bottom_edge));
            setFocusable(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        @Override protected void onDraw(Canvas canvas) {
            float y = getHeight() / 2f;
            float x = getWidth() / 2f;
            int radius = Ui.dp(getContext(), 5);
            paint.setColor(MARKER);
            paint.setStrokeWidth(Ui.dp(getContext(), isFocused() ? 4 : 2));
            canvas.drawLine(0, y, getWidth(), y, paint);
            int halfWidth = Ui.dp(getContext(), 25);
            canvas.drawRoundRect(x - halfWidth, y - radius, x + halfWidth, y + radius, radius, radius, paint);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int y = Math.round(event.getRawY());
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    beginAdjustment();
                    touchOffset = edge(top) - y;
                }
                case MotionEvent.ACTION_MOVE -> moveEdge(top, y + touchOffset);
                case MotionEvent.ACTION_UP -> performClick();
                default -> { }
            }
            return true;
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }

        @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                adjustByStep(keyCode == KeyEvent.KEYCODE_DPAD_DOWN);
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName(SeekBar.class.getName());
            info.setRangeInfo(new AccessibilityNodeInfo.RangeInfo(
                    AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, 0, 100, percentage(top)));
            info.setScrollable(true);
            info.addAction(AccessibilityAction.ACTION_SCROLL_FORWARD);
            info.addAction(AccessibilityAction.ACTION_SCROLL_BACKWARD);
            info.addAction(AccessibilityAction.ACTION_SET_PROGRESS);
        }

        @Override public boolean performAccessibilityAction(int action, Bundle args) {
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) return adjustByStep(true);
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) return adjustByStep(false);
            if (action == AccessibilityAction.ACTION_SET_PROGRESS.getId() && args != null) {
                float progress = args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE);
                return setAccessibleEdge(available.top + Math.round(available.height() * progress / 100f));
            }
            return super.performAccessibilityAction(action, args);
        }

        private boolean adjustByStep(boolean down) {
            int step = Ui.dp(getContext(), 24);
            return setAccessibleEdge(edge(top) + (down ? step : -step));
        }

        private boolean setAccessibleEdge(int position) {
            beginAdjustment();
            if (!moveEdge(top, position)) return false;
            setStateDescription(percentage(top) + "%");
            return true;
        }
    }
}
