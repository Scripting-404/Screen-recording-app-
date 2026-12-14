package com.scripting404.recorder;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Kartu intro bergaya terminal: teks diketik satu per satu, kursor berkedip, bar hitung mundur. */
final class IntroOverlay {
    private static final int HOLD_MS = 1800;

    static void show(Context ctx, String target, String video, String audio) {
        new Handler(Looper.getMainLooper()).post(() -> {
            try { build(ctx, target, video, audio); } catch (Throwable ignored) { }
        });
    }

    private static int dp(Context c, int v) { return (int) (v * c.getResources().getDisplayMetrics().density + .5f); }

    private static GradientDrawable shape(int color, int radius, int stroke, int strokeColor, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radius));
        if (stroke > 0) g.setStroke(dp(c, stroke), strokeColor);
        return g;
    }

    private static View dot(Context c, int color, int size) {
        View v = new View(c);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        v.setBackground(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, size), dp(c, size));
        lp.rightMargin = dp(c, 6);
        v.setLayoutParams(lp);
        return v;
    }

    private static TextView line(Context c, int color) {
        TextView t = new TextView(c);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        t.setTextSize(12.5f);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setPadding(0, dp(c, 2), 0, dp(c, 2));
        t.setText(" ");
        return t;
    }

    private static void build(Context c, String target, String video, String audio) {
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        Handler h = new Handler(Looper.getMainLooper());

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(shape(0xF2090D16, 14, 1, 0x66FF3B5C, c));
        box.setMinimumWidth(dp(c, 270));

        // header: tiga titik + judul + titik REC berdenyut
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(c, 12), dp(c, 9), dp(c, 12), dp(c, 9));
        head.setBackground(shape(0xFF141A2A, 14, 0, 0, c));
        head.addView(dot(c, 0xFFFF5F57, 8));
        head.addView(dot(c, 0xFFFEBC2E, 8));
        head.addView(dot(c, 0xFF28C840, 8));
        TextView title = new TextView(c);
        title.setText("scripting404 ~ rec");
        title.setTypeface(Typeface.MONOSPACE);
        title.setTextSize(11);
        title.setTextColor(0xFF9AA4B8);
        title.setPadding(dp(c, 6), 0, 0, 0);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroupWrap(), 1f));
        View recDot = dot(c, 0xFFFF3B5C, 10);
        ((LinearLayout.LayoutParams) recDot.getLayoutParams()).rightMargin = 0;
        head.addView(recDot);
        box.addView(head);
        ObjectAnimator pulse = ObjectAnimator.ofFloat(recDot, "alpha", 1f, 0.2f);
        pulse.setDuration(550);
        pulse.setRepeatMode(ObjectAnimator.REVERSE);
        pulse.setRepeatCount(ObjectAnimator.INFINITE);
        pulse.start();

        // isi
        LinearLayout body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 12));
        TextView l1 = line(c, 0xFF67E8F9), l2 = line(c, 0xFFE5E9F0), l3 = line(c, 0xFFE5E9F0), l4 = line(c, 0xFFFF3B5C);
        body.addView(l1); body.addView(l2); body.addView(l3); body.addView(l4);
        box.addView(body);

        // bar hitung mundur
        View bar = new View(c);
        bar.setBackgroundColor(0xFFFF3B5C);
        bar.setPivotX(0f);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 3));
        box.addView(bar, bl);

        final TextView[] views = {l1, l2, l3, l4};
        final String[] lines = {
                "$ rec --target \"" + target + "\"",
                "> video  " + video,
                "> audio  " + audio,
                "● REC started"
        };
        int totalChars = 0;
        for (String s : lines) totalChars += s.length();
        long typeMs = totalChars * 24L + lines.length * 150L;
        long total = typeMs + HOLD_MS;

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.x = dp(c, 10);
        lp.y = dp(c, 40);
        box.setTranslationX(dp(c, 320));
        box.setAlpha(0f);
        wm.addView(box, lp);
        box.animate().translationX(0).alpha(1f).setDuration(450)
                .setInterpolator(new OvershootInterpolator(1.1f)).start();

        ObjectAnimator.ofFloat(bar, "scaleX", 1f, 0f).setDuration(total + 450).start();

        final boolean[] alive = {true};
        final boolean[] cursorOn = {true};
        final int[] pos = {0, 0}; // baris, karakter
        Runnable typer = new Runnable() {
            @Override public void run() {
                if (!alive[0]) return;
                if (pos[0] >= lines.length) return;
                String s = lines[pos[0]];
                pos[1]++;
                int shown = Math.min(pos[1], s.length());
                views[pos[0]].setText(s.substring(0, shown) + "▌");
                if (shown >= s.length()) {
                    if (pos[0] < lines.length - 1) views[pos[0]].setText(s);
                    pos[0]++;
                    pos[1] = 0;
                    h.postDelayed(this, 150);
                } else {
                    h.postDelayed(this, 24);
                }
            }
        };
        Runnable blink = new Runnable() {
            @Override public void run() {
                if (!alive[0]) return;
                if (pos[0] >= lines.length) {
                    cursorOn[0] = !cursorOn[0];
                    views[lines.length - 1].setText(lines[lines.length - 1] + (cursorOn[0] ? "▌" : " "));
                }
                h.postDelayed(this, 420);
            }
        };
        h.postDelayed(typer, 420);
        h.postDelayed(blink, 420);

        h.postDelayed(() -> box.animate().translationX(dp(c, 320)).alpha(0f).setDuration(380).withEndAction(() -> {
            alive[0] = false;
            pulse.cancel();
            try { wm.removeView(box); } catch (Throwable ignored) { }
        }).start(), 420 + total);
    }

    private static int ViewGroupWrap() { return LinearLayout.LayoutParams.WRAP_CONTENT; }
}
