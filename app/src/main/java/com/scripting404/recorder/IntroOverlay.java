package com.scripting404.recorder;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.Map;

/** Menampilkan intro (kode Lua) di layar. Pada mode satu aplikasi ini tidak ikut terekam; versi yang ikut terekam ada di IntroCompositor. */
final class IntroOverlay {
    static void show(Context ctx, String code, Map<String, String> vars, boolean reportErrors) {
        new Handler(Looper.getMainLooper()).post(() -> {
            try { build(ctx, code, vars, reportErrors); } catch (Throwable ignored) { }
        });
    }

    private static void build(Context c, String code, Map<String, String> vars, boolean report) {
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        DisplayMetrics real = new DisplayMetrics();
        ((android.hardware.display.DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE))
                .getDisplay(android.view.Display.DEFAULT_DISPLAY).getRealMetrics(real);
        IntroScript sc = IntroScript.create(code, vars, dm.density, real.widthPixels, real.heightPixels);
        if (report && sc.loadError() != null)
            Toast.makeText(c, "Kode intro error, dipakai intro bawaan:\n" + sc.loadError(), Toast.LENGTH_LONG).show();
        IntroView v = new IntroView(c, sc, wm, report);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                sc.cardW, sc.cardH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        int gv = sc.vAlign < 0 ? Gravity.TOP : sc.vAlign > 0 ? Gravity.BOTTOM : Gravity.CENTER_VERTICAL;
        int gh = sc.hAlign < 0 ? Gravity.START : sc.hAlign > 0 ? Gravity.END : Gravity.CENTER_HORIZONTAL;
        lp.gravity = gv | gh;
        lp.x = sc.hAlign == 0 ? 0 : (int) sc.marginPx;
        lp.y = sc.vAlign == 0 ? 0 : (int) sc.edgePx;
        v.apply(0);
        wm.addView(v, lp);
        v.start();
    }

    private static final class IntroView extends View {
        private final IntroScript sc;
        private final WindowManager wm;
        private final boolean report;
        private long t0;
        private boolean done;

        IntroView(Context c, IntroScript s, WindowManager w, boolean r) { super(c); sc = s; wm = w; report = r; }

        void start() { t0 = SystemClock.uptimeMillis(); postOnAnimation(frame); }

        void apply(long t) {
            float s = sc.slide(t);
            setTranslationX(sc.dirX * s * (sc.cardW + sc.marginPx + 20f * sc.d));
            setTranslationY(sc.dirY * s * (sc.cardH + sc.edgePx + 20f * sc.d));
            setAlpha(sc.alpha(t));
        }

        private void finish() {
            done = true;
            String err = sc.runError();
            sc.close();
            try { wm.removeView(this); } catch (Throwable ignored) { }
            if (report && err != null)
                Toast.makeText(getContext().getApplicationContext(), "Error di draw(): " + err, Toast.LENGTH_LONG).show();
        }

        private final Runnable frame = new Runnable() {
            @Override public void run() {
                if (done) return;
                long t = SystemClock.uptimeMillis() - t0;
                if (t >= sc.totalMs || sc.runError() != null) { finish(); return; }
                apply(t);
                invalidate();
                postOnAnimation(this);
            }
        };

        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(sc.cardW, sc.cardH); }

        @Override protected void onDraw(Canvas c) { sc.draw(c, Math.max(0, SystemClock.uptimeMillis() - t0)); }

        @Override protected void onDetachedFromWindow() { done = true; sc.close(); super.onDetachedFromWindow(); }
    }
}
