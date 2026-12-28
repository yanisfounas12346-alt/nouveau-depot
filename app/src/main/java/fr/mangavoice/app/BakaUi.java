package fr.mangavoice.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import static android.view.ViewGroup.LayoutParams.*;

abstract class BakaUi extends Activity {
    static final int BG = 0xff10101c, CARD = 0xff201f33, INK = 0xfff6f4ff,
            SOFT = 0xffc7c3d9, ACCENT = 0xffc5a9ff, MINT = 0xff86e7d4;

    int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    void gap(LinearLayout l, int n) { l.addView(new View(this), dp(n), dp(n)); }

    void flex(LinearLayout l, View v) {
        l.addView(v, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
    }

    GradientDrawable panel(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    TextView label(String name, int size, int color) {
        TextView t = new TextView(this);
        t.setText(name);
        t.setTextColor(color);
        t.setTextSize(size);
        t.setLineSpacing(0, 1.08f);
        return t;
    }

    void tap(View v, Runnable action) {
        v.setMinimumHeight(dp(50));
        v.setFocusable(true);
        v.setOnClickListener(x -> action.run());
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x448870e1),
                v.getBackground(), panel(INK, 17)));
    }

    Button button(String name, boolean primary, Runnable action) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(name);
        b.setTextSize(15);
        b.setTextColor(primary ? BG : INK);
        b.setBackground(panel(primary ? ACCENT : CARD, 17));
        b.setPadding(dp(13), dp(12), dp(13), dp(12));
        tap(b, action);
        return b;
    }

    void display(View content) {
        // Keep the viewport itself inside the system bars. A ScrollView with inset
        // padding can scroll a requested child behind the navigation bar.
        FrameLayout viewport = new FrameLayout(this);
        viewport.setBackgroundColor(BG);
        viewport.addView(content, MATCH_PARENT, MATCH_PARENT);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            viewport.setOnApplyWindowInsetsListener((v, i) -> {
                android.graphics.Insets a = i.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(a.left, a.top, a.right, a.bottom);
                return i;
            });
        }
        setContentView(viewport);
    }

    LinearLayout page(String title) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout l = column();
        l.setPadding(dp(20), dp(16), dp(20), dp(32));
        scroll.addView(l, MATCH_PARENT, WRAP_CONTENT);
        if (title != null) {
            Button back = button("‹  Retour", false, this::finish);
            l.addView(back, WRAP_CONTENT, WRAP_CONTENT);
            gap(l, 18);
            TextView t = label(title, 28, INK);
            t.setTypeface(null, Typeface.BOLD);
            l.addView(t);
            gap(l, 16);
        }
        display(scroll);
        return l;
    }

    void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (RuntimeException e) {
            notice("Action indisponible sur cet appareil.");
        }
    }

    void notice(String text) { Toast.makeText(this, text, Toast.LENGTH_LONG).show(); }
}
