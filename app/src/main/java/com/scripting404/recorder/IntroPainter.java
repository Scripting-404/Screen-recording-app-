package com.scripting404.recorder;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

/** Menggambar kartu intro bergaya terminal untuk waktu t (ms). Dipakai overlay layar dan perekaman video. */
final class IntroPainter {
    static final int START_DELAY = 420, SLIDE_IN = 450, SLIDE_OUT = 380, LINE_GAP = 150;

    final IntroSpec spec;
    final float d;
    final int cardW, cardH;
    final long inMs;      // saat mulai keluar
    final long totalMs;   // durasi total

    private final float textSize, headH, lineH;
    private final long[] lineStart;
    private final Paint bold = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint norm = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path clip = new Path();

    IntroPainter(IntroSpec s, float density, int maxWidthPx) {
        spec = s;
        d = density;
        textSize = 12.5f * d;
        headH = 34f * d;
        lineH = 20f * d;
        bold.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        bold.setTextSize(textSize);
        norm.setTypeface(Typeface.MONOSPACE);
        norm.setTextSize(11f * d);

        float maxText = 0;
        for (IntroSpec.Line l : s.lines) maxText = Math.max(maxText, bold.measureText(l.text + "▌"));
        float w = Math.max(270f * d, maxText + 28f * d);
        float cap = Math.max(200f * d, Math.min(maxWidthPx, 360f * d));
        cardW = (int) Math.ceil(Math.min(w, cap));
        cardH = (int) Math.ceil(headH + 10f * d + s.lines.size() * lineH + 12f * d + 3f * d);

        lineStart = new long[s.lines.size()];
        long t = 0;
        for (int i = 0; i < lineStart.length; i++) {
            lineStart[i] = t;
            t += (long) s.lines.get(i).text.length() * s.speedMs + LINE_GAP;
        }
        inMs = START_DELAY + t + s.holdMs;
        totalMs = inMs + SLIDE_OUT;
    }

    /** 0 = di tempat, 1 = sepenuhnya di luar. Bisa sedikit negatif (efek overshoot). */
    float slide(long t) {
        if (t < SLIDE_IN) {
            float x = Math.max(0f, t / (float) SLIDE_IN) - 1f;
            float ov = x * x * (2.1f * x + 1.1f) + 1f;
            return 1f - ov;
        }
        if (t >= inMs) return Math.min(1f, (t - inMs) / (float) SLIDE_OUT);
        return 0f;
    }

    float alpha(long t) {
        if (t < SLIDE_IN) return Math.max(0f, t / (float) SLIDE_IN);
        if (t >= inMs) return Math.max(0f, 1f - (t - inMs) / (float) SLIDE_OUT);
        return 1f;
    }

    void draw(Canvas c, long t) {
        rf.set(0, 0, cardW, cardH);
        c.save();
        clip.reset();
        clip.addRoundRect(rf, 14f * d, 14f * d, Path.Direction.CW);
        c.clipPath(clip);

        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xF2090D16);
        c.drawRect(rf, fill);
        fill.setColor(0xFF141A2A);
        c.drawRect(0, 0, cardW, headH, fill);

        float cy = headH / 2f;
        int[] dots = {0xFFFF5F57, 0xFFFEBC2E, 0xFF28C840};
        float x = 16f * d;
        for (int col : dots) { fill.setColor(col); c.drawCircle(x, cy, 4f * d, fill); x += 14f * d; }
        norm.setColor(0xFF9AA4B8);
        c.drawText(ellipsize(spec.title, norm, cardW - 60f * d - 30f * d), 60f * d, cy + 4f * d, norm);

        float ph = (t % 1100L) / 550f;
        float a = ph < 1f ? ph : 2f - ph;
        fill.setColor(Color.argb((int) (255 * (1f - 0.8f * a)), 255, 59, 92));
        c.drawCircle(cardW - 17f * d, cy, 5f * d, fill);

        long tt = t - START_DELAY;
        int n = spec.lines.size();
        for (int i = 0; i < n; i++) {
            IntroSpec.Line l = spec.lines.get(i);
            String full = l.text;
            String shown;
            if (tt < lineStart[i]) {
                shown = "";
            } else {
                long rel = tt - lineStart[i];
                int len = full.length();
                long chars = rel / spec.speedMs + 1;
                if (chars < len) {
                    shown = full.substring(0, (int) chars) + "▌";
                } else if (i == n - 1) {
                    long end = lineStart[i] + (long) len * spec.speedMs;
                    boolean on = ((tt - end) / 420L) % 2L == 0L;
                    shown = full + (on ? "▌" : " ");
                } else {
                    shown = full;
                }
            }
            bold.setColor(l.color);
            float by = headH + 10f * d + i * lineH + lineH / 2f + textSize * 0.35f;
            c.drawText(ellipsize(shown, bold, cardW - 28f * d), 14f * d, by, bold);
        }

        float frac = Math.max(0f, 1f - t / (float) inMs);
        fill.setColor(0xFFFF3B5C);
        c.drawRect(0, cardH - 3f * d, cardW * frac, cardH, fill);
        c.restore();

        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeWidth(1f * d);
        fill.setColor(0x66FF3B5C);
        rf.set(0.5f * d, 0.5f * d, cardW - 0.5f * d, cardH - 0.5f * d);
        c.drawRoundRect(rf, 14f * d, 14f * d, fill);
        fill.setStyle(Paint.Style.FILL);
    }

    private static String ellipsize(String s, Paint p, float max) {
        if (p.measureText(s) <= max) return s;
        int n = s.length();
        while (n > 1 && p.measureText(s, 0, n) + p.measureText("…") > max) n--;
        return s.substring(0, n) + "…";
    }
}
