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

/** Kartu intro di layar (tidak ikut terekam pada mode satu aplikasi; versi yang ikut terekam ada di IntroCompositor). */
final class IntroOverlay {
    static void show(Context ctx, IntroSpec spec) {
        new Handler(Looper.getMainLooper()).post(() -> {
            try { build(ctx, spec); } catch (Throwable ignored) { }
        });
    }

    private static void build(Context c, IntroSpec spec) {
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        IntroPainter pt = new IntroPainter(spec, dm.density, (int) (dm.widthPixels * 0.92f));
        IntroView v = new IntroView(c, pt, wm);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                pt.cardW, pt.cardH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        int m = (int) (10 * dm.density), edge = (int) (40 * dm.density);
        switch (spec.pos) {
            case "tl": lp.gravity = Gravity.TOP | Gravity.START; lp.x = m; lp.y = edge; break;
            case "bl": lp.gravity = Gravity.BOTTOM | Gravity.START; lp.x = m; lp.y = edge; break;
            case "br": lp.gravity = Gravity.BOTTOM | Gravity.END; lp.x = m; lp.y = edge; break;
            case "c": lp.gravity = Gravity.CENTER; break;
            default: lp.gravity = Gravity.TOP | Gravity.END; lp.x = m; lp.y = edge; break;
        }
        v.setDirection(spec.pos);
        v.apply(0);
        wm.addView(v, lp);
        v.start();
    }

    private static final class IntroView extends View {
        private final IntroPainter pt;
        private final WindowManager wm;
        private long t0;
        private float dirX, dirY;
        private boolean done;

        IntroView(Context c, IntroPainter p, WindowManager w) { super(c); pt = p; wm = w; }

        void setDirection(String pos) {
            dirX = 0; dirY = 0;
            if (pos.equals("c")) dirY = -1;
            else if (pos.endsWith("l")) dirX = -1;
            else dirX = 1;
        }

        void start() { t0 = SystemClock.uptimeMillis(); postOnAnimation(frame); }

        void apply(long t) {
            float s = pt.slide(t);
            float travel = pt.cardW + 20f * pt.d;
            setTranslationX(dirX * s * travel);
            setTranslationY(dirY * s * (pt.cardH + 60f * pt.d));
            setAlpha(pt.alpha(t));
        }

        private final Runnable frame = new Runnable() {
            @Override public void run() {
                if (done) return;
                long t = SystemClock.uptimeMillis() - t0;
                if (t >= pt.totalMs) {
                    done = true;
                    try { wm.removeView(IntroView.this); } catch (Throwable ignored) { }
                    return;
                }
                apply(t);
                invalidate();
                postOnAnimation(this);
            }
        };

        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(pt.cardW, pt.cardH); }

        @Override protected void onDraw(Canvas c) { pt.draw(c, Math.max(0, SystemClock.uptimeMillis() - t0)); }

        @Override protected void onDetachedFromWindow() { done = true; super.onDetachedFromWindow(); }
    }
}
