package com.scripting404.recorder;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Kartu kecil di kanan atas saat rekaman mulai, gaya perekam NVIDIA. */
final class IntroOverlay {
    static void show(Context ctx, String line2) {
        new Handler(Looper.getMainLooper()).post(() -> {
            try { build(ctx, line2); } catch (Throwable ignored) { }
        });
    }

    private static int dp(Context c, int v) { return (int) (v * c.getResources().getDisplayMetrics().density + .5f); }

    private static void build(Context c, String line2) {
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(c, 14), dp(c, 10), dp(c, 16), dp(c, 10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xEB0B0F1A);
        bg.setCornerRadius(dp(c, 14));
        bg.setStroke(dp(c, 1), 0x44FFFFFF);
        box.setBackground(bg);

        View dot = new View(c);
        GradientDrawable dd = new GradientDrawable();
        dd.setShape(GradientDrawable.OVAL);
        dd.setColor(0xFFFF3B5C);
        dot.setBackground(dd);
        box.addView(dot, new LinearLayout.LayoutParams(dp(c, 12), dp(c, 12)));
        ObjectAnimator pulse = ObjectAnimator.ofFloat(dot, "alpha", 1f, 0.25f);
        pulse.setDuration(600);
        pulse.setRepeatMode(ObjectAnimator.REVERSE);
        pulse.setRepeatCount(ObjectAnimator.INFINITE);
        pulse.start();

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(c, 10), 0, 0, 0);
        TextView t1 = new TextView(c);
        t1.setText("SCRIPTING 404  •  REC");
        t1.setTextColor(0xFFFFFFFF);
        t1.setTextSize(12);
        t1.setTypeface(null, android.graphics.Typeface.BOLD);
        TextView t2 = new TextView(c);
        t2.setText(line2);
        t2.setTextColor(0xFF9AA4B8);
        t2.setTextSize(11);
        t2.setSingleLine(true);
        col.addView(t1);
        col.addView(t2);
        box.addView(col);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.x = dp(c, 12);
        lp.y = dp(c, 36);
        box.setTranslationX(dp(c, 320));
        wm.addView(box, lp);
        box.animate().translationX(0).setDuration(380).start();
        Handler h = new Handler(Looper.getMainLooper());
        h.postDelayed(() -> box.animate().translationX(dp(c, 320)).setDuration(380).withEndAction(() -> {
            pulse.cancel();
            try { wm.removeView(box); } catch (Throwable ignored) { }
        }).start(), 3200);
    }
}
