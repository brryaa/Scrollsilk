package app.scrollsilk.fixture;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/** A deterministic, permission-free target. The two bars cover the scrolling viewport. */
public final class Swatches extends Activity {
    private static final String[] COLORS = {
        "Dawn","Apricot","Ember","Paprika","Clay","Rhubarb",
        "Plum","Mulberry","Dusk","Iris","Lilac","Wisteria",
        "Ink","Midnight","Cobalt","Denim","Sky","Glacier",
        "Fjord","Lagoon","Jade","Mint","Pine","Forest",
        "Fern","Moss","Olive","Pear","Lemon","Honey",
        "Amber","Sand","Shell","Fog","Slate","Basalt"
    };
    private static final String[] HEX = {
        "FFC9A2","FFA469","F06036","C84421","AC5240","AD3153",
        "751F51","9D4388","69519F","7265DD","B099F7","C2B2DE",
        "232D4A","203864","3054DF","437DBA","6AB6E8","A6E4EC",
        "21596E","108D96","168676","59CBA6","104C3E","246548",
        "4B945C","82A650","747F38","B8CE62","F5DB43","F0AD3F",
        "D18121","CEAF80","DFCEC1","C9CFCE","6A797E","282F34"
    };

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        FrameLayout screen = new FrameLayout(this);
        screen.setOnApplyWindowInsetsListener((v,i) -> {
            android.graphics.Insets bars = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return i;
        });
        boolean bars = !getIntent().getBooleanExtra("plain", false);
        ScrollView list = new ScrollView(this);
        list.setVerticalScrollBarEnabled(false);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0,bars ? dp(74) : 0,0,bars ? dp(54) : 0);
        int rows = getIntent().getBooleanExtra("long", false) ? 150 : COLORS.length;
        for (int i = 0; i < rows; i++) page.addView(row(i),-1,dp(72));
        list.addView(page);
        screen.addView(list);
        if (bars) {
            screen.addView(bar("Field Notes     /     COLOUR", 0xff143e36, 19),
                    new FrameLayout.LayoutParams(-1,dp(74),Gravity.TOP));
            screen.addView(bar("PALETTE      ·      " + rows + " SWATCHES", 0xff206254, 14),
                    new FrameLayout.LayoutParams(-1,dp(54),Gravity.BOTTOM));
        }
        setContentView(screen);
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private TextView label(String value, int size, int color) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    private View bar(String value, int background, int size) {
        TextView v = label(value,size,0xfff7f9eb);
        v.setBackgroundColor(background);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(dp(24),0,0,0);
        return v;
    }

    private View row(int index) {
        int i = index % COLORS.length;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(23),0,dp(22),0);
        row.setBackgroundColor(index % 2 == 0 ? 0xfffafaf6 : 0xfff0f1ea);
        row.addView(label(String.format(Locale.ROOT,"%02d",index+1),14,0xff657769),dp(36),-1);
        View chip = new View(this);
        GradientDrawable box = new GradientDrawable();
        box.setColor(Color.parseColor("#"+HEX[i]));
        box.setCornerRadius(dp(12));
        chip.setBackground(box);
        row.addView(chip,dp(46),dp(46));
        TextView name = label(COLORS[i],18,0xff143e36);
        name.setPadding(dp(14),0,0,0);
        row.addView(name,new LinearLayout.LayoutParams(0,-1,1));
        TextView hex = label("#"+HEX[i],13,0xff657769);
        hex.setTypeface(Typeface.MONOSPACE);
        row.addView(hex);
        return row;
    }
}
