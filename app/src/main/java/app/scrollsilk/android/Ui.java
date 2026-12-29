package app.scrollsilk.android;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    private static boolean night(Context context) {
        return (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    static int ink(Context context) {
        return night(context) ? 0xffe4f0ed : 0xff142521;
    }

    static int secondary(Context context) {
        return night(context) ? 0xffaac2bb : 0xff49605b;
    }

    static int accent(Context context) {
        return night(context) ? 0xff84dfcd : 0xff006b60;
    }

    static int surface(Context context) {
        return night(context) ? 0xff1d322e : 0xffe0edea;
    }

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable background(Context context, int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radius));
        return drawable;
    }

    static TextView text(Context context, CharSequence label, int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    static Button button(Context context, String label, boolean primary) {
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextSize(15);
        int textColor = primary && !night(context) ? 0xffffffff : primary ? 0xff06372e : accent(context);
        button.setTextColor(textColor);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf((textColor & 0x00ffffff) | 0x26000000),
                background(context, primary ? accent(context) : surface(context), 14), null));
        button.setMinHeight(dp(context, 48));
        button.setPadding(dp(context, 14), dp(context, 6), dp(context, 14), dp(context, 6));
        return button;
    }

    static void append(LinearLayout layout, View view, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(layout.getContext(), top);
        layout.addView(view, params);
    }

    static void padForSystemBars(View root, int horizontal, int vertical) {
        int x = dp(root.getContext(), horizontal);
        int y = dp(root.getContext(), vertical);
        root.setBackgroundColor(night(root.getContext()) ? 0xff101e1b : 0xfff4f7f7);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(x + bars.left, y + bars.top, x + bars.right, y + bars.bottom);
            return insets;
        });
        root.requestApplyInsets();
    }
}
