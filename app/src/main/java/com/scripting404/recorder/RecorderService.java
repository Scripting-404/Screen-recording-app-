package com.scripting404.recorder;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.hardware.display.DisplayManager;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.Locale;
import java.util.Random;

/**
 * Satu service untuk semuanya: tombol melayang, perekaman, dan SATU notifikasi.
 * Status: IDLE -> REC <-> PAUSED -> IDLE.
 */
public class RecorderService extends Service {
    static final String ACTION_START = "com.scripting404.recorder.START";
    static final String ACTION_STOP = "com.scripting404.recorder.STOP";
    static final String ACTION_PAUSE = "com.scripting404.recorder.PAUSE";
    static final String ACTION_SHOW = "com.scripting404.recorder.SHOW";
    static final String ACTION_CLOSE = "com.scripting404.recorder.CLOSE";
    static final int IDLE = 0, REC = 1, PAUSED = 2;
    private static final String CH = "s404";
    private static final int NID = 11;

    static volatile int state = IDLE;
    static volatile boolean overlayRunning;

    private final Handler main = new Handler(Looper.getMainLooper());
    private Recorder recorder;
    private boolean stopping;

    private WindowManager wm;
    private FloatBtn btn;
    private WindowManager.LayoutParams lp;
    private boolean docked, dragging, blink;
    private int side = 1; // -1 kiri, 1 kanan
    private float yFrac = 0.3f;     // posisi vertikal sebagai pecahan tinggi layar (tetap benar setelah rotasi)
    private int lastSw, lastSh;
    private DisplayManager.DisplayListener dispL;
    private final Random rnd = new Random();

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        scheduleReposition();
    }

    // ============================================================ perintah
    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        String a = i == null ? null : i.getAction();
        if (a == null) { stopSelf(); return START_NOT_STICKY; }
        switch (a) {
            case ACTION_SHOW:
                if (state == IDLE) startForeground(NID, notif(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
                showOverlay();
                break;
            case ACTION_CLOSE:
                hideOverlay();
                if (state == IDLE && recorder == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); }
                else updateNotif();
                break;
            case ACTION_STOP: stopRec(); break;
            case ACTION_PAUSE: togglePause(); break;
            case ACTION_START: startRec(i); break;
            default: break;
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        hideOverlay();
        if (recorder != null) { try { recorder.stop(); } catch (Throwable ignored) { } recorder = null; }
        state = IDLE;
        super.onDestroy();
    }

    private void startRec(Intent i) {
        if (state != IDLE || recorder != null) return;
        // Android 14+: FGS mediaProjection harus aktif sebelum getMediaProjection
        startForeground(NID, notif(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION | (wantMic() ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0));
        try {
            int code = i.getIntExtra("code", 0);
            @SuppressWarnings("deprecation") Intent data = i.getParcelableExtra("data");
            MediaProjectionManager pm = (MediaProjectionManager) getSystemService(MEDIA_PROJECTION_SERVICE);
            MediaProjection mp = pm.getMediaProjection(code, data);

            int uid = -1;
            String label = "Semua audio sistem";
            String pkg = Prefs.target(this);
            if (!pkg.isEmpty()) {
                try {
                    ApplicationInfo ai = getPackageManager().getApplicationInfo(pkg, 0);
                    uid = ai.uid;
                    label = String.valueOf(getPackageManager().getApplicationLabel(ai));
                } catch (PackageManager.NameNotFoundException ignored) { }
            }
            recorder = new Recorder(this);
            recorder.onProjectionStopped = () -> main.post(this::stopRec);
            recorder.start(mp, uid, uid >= 0 ? label : "layar");
            state = REC;
            // Mode seluruh layar + intro sudah ikut terekam di video: jangan tampilkan lagi di layar (akan dobel)
            if (recorder.introVars() != null && !(recorder.introBaked() && Prefs.scope(this) == 0))
                IntroOverlay.show(this, IntroScript.code(this), recorder.introVars(), false);
        } catch (Throwable t) {
            toast("Gagal merekam: " + t.getMessage());
            try { if (recorder != null) recorder.abort(); } catch (Throwable ignored) { }
            recorder = null;
            state = IDLE;
        }
        afterStateChange();
    }

    private void togglePause() {
        if (recorder == null || stopping) return;
        if (state == REC) { recorder.pause(); state = PAUSED; }
        else if (state == PAUSED) { recorder.resume(); state = REC; }
        else return;
        afterStateChange();
    }

    private void stopRec() {
        if (recorder == null) {
            if (!overlayRunning) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); }
            return;
        }
        if (stopping) return;
        stopping = true;
        final Recorder r = recorder;
        new Thread(() -> {
            r.stop();
            final boolean ok = r.saved();
            final String where = r.where();
            main.post(() -> {
                recorder = null;
                state = IDLE;
                stopping = false;
                toast(ok ? "Tersimpan di " + where : "Rekaman terlalu pendek, tidak disimpan");
                afterStateChange();
            }); 
        }, "s404-stop").start();
    }

    /** Dipanggil setiap status berubah: sinkronkan service, notifikasi, dan tombol. */
    private void afterStateChange() {
        if (state == IDLE && !overlayRunning) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return;
        }
        int type = state == IDLE ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                : ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                | (recorder != null && recorder.usesMic() ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0);
        startForeground(NID, notif(), type);
        if (btn != null) {
            docked = false;
            btn.setAlpha(1f);
            int w = state == IDLE ? circle() : pillW();
            lp.width = w;
            reposition();
            resetDock();
        }
    }

    private boolean wantMic() {
        return Prefs.audio(this) && Prefs.modeUsesMic(Prefs.amode(this))
                && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void toast(String s) { main.post(() -> Toast.makeText(getApplicationContext(), s, Toast.LENGTH_LONG).show()); }

    // ============================================================ notifikasi
    private void updateNotif() {
        getSystemService(NotificationManager.class).notify(NID, notif());
    }

    private PendingIntent svc(int code, String action) {
        return PendingIntent.getService(this, code, new Intent(this, RecorderService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification notif() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH, "Scripting 404", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder nb = new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat_rec)
                .setOngoing(true)
                .setContentIntent(open);
        long el = recorder == null ? 0 : recorder.elapsedMs();
        if (state == REC) {
            nb.setContentTitle("Merekam").setContentText("Berjalan • ketuk Jeda atau Berhenti")
                    .setUsesChronometer(true).setWhen(System.currentTimeMillis() - el)
                    .addAction(new Notification.Action.Builder(null, "Jeda", svc(2, ACTION_PAUSE)).build())
                    .addAction(new Notification.Action.Builder(null, "Berhenti", svc(3, ACTION_STOP)).build());
        } else if (state == PAUSED) {
            nb.setContentTitle("Dijeda").setContentText("Durasi " + fmt(el))
                    .addAction(new Notification.Action.Builder(null, "Lanjut", svc(2, ACTION_PAUSE)).build())
                    .addAction(new Notification.Action.Builder(null, "Berhenti", svc(3, ACTION_STOP)).build());
        } else {
            PendingIntent rec = PendingIntent.getActivity(this, 4, new Intent(this, ProjectionActivity.class), PendingIntent.FLAG_IMMUTABLE);
            nb.setContentTitle("Scripting 404 siap").setContentText("Ketuk tombol melayang atau Rekam")
                    .addAction(new Notification.Action.Builder(null, "Rekam", rec).build());
            if (overlayRunning)
                nb.addAction(new Notification.Action.Builder(null, "Tutup", svc(5, ACTION_CLOSE)).build());
        }
        return nb.build();
    }

    static String fmt(long ms) {
        long s = ms / 1000, h = s / 3600, m = (s % 3600) / 60, c = s % 60;
        return h > 0 ? String.format(Locale.US, "%d:%02d:%02d", h, m, c) : String.format(Locale.US, "%02d:%02d", m, c);
    }

    // ============================================================ tombol melayang
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + .5f); }
    private int circle() { return dp(52); }
    private int pillW() { return dp(184); }

    private int screenW() {
        DisplayMetrics m = new DisplayMetrics();
        ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(0).getRealMetrics(m);
        return m.widthPixels;
    }

    private int screenH() {
        DisplayMetrics m = new DisplayMetrics();
        ((DisplayManager) getSystemService(DISPLAY_SERVICE)).getDisplay(0).getRealMetrics(m);
        return m.heightPixels;
    }

    private void showOverlay() {
        if (btn != null) return;
        if (!Settings.canDrawOverlays(this)) {
            toast("Izin tampil di atas aplikasi lain belum diberikan");
            if (state == IDLE && recorder == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); }
            return;
        }
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        btn = new FloatBtn();
        side = Prefs.sp(this).getInt("bside", 1);
        lastSw = screenW();
        lastSh = screenH();
        float saved = Prefs.sp(this).getFloat("byf", -1f);
        if (saved < 0f) {
            int oldY = Prefs.sp(this).getInt("by", dp(240));
            saved = oldY / (float) Math.max(1, lastSh - circle());
        }
        yFrac = Math.max(0f, Math.min(1f, saved));
        lp = new WindowManager.LayoutParams(state == IDLE ? circle() : pillW(), circle(),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        // tetap tampil di area poni/notch saat layar diputar
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        lp.y = yFromFrac();
        lp.x = side < 0 ? dp(4) : lastSw - lp.width - dp(4);
        wm.addView(btn, lp);
        overlayRunning = true;
        btn.setOnTouchListener(this::onTouch);

        dispL = new DisplayManager.DisplayListener() {
            @Override public void onDisplayAdded(int id) { }
            @Override public void onDisplayRemoved(int id) { }
            @Override public void onDisplayChanged(int id) { if (id == Display.DEFAULT_DISPLAY) scheduleReposition(); }
        };
        try { ((DisplayManager) getSystemService(DISPLAY_SERVICE)).registerDisplayListener(dispL, main); } catch (Throwable ignored) { }

        main.post(tick);
        main.post(eyeTick);
        resetDock();
        updateNotif();
    }

    private void hideOverlay() {
        main.removeCallbacks(tick);
        main.removeCallbacks(eyeTick);
        main.removeCallbacks(dockR);
        main.removeCallbacks(repos);
        try { if (dispL != null) ((DisplayManager) getSystemService(DISPLAY_SERVICE)).unregisterDisplayListener(dispL); } catch (Throwable ignored) { }
        dispL = null;
        try { if (btn != null) wm.removeView(btn); } catch (Throwable ignored) { }
        btn = null;
        overlayRunning = false;
    }

    private int yFromFrac() {
        int range = Math.max(0, lastSh - (lp == null ? circle() : lp.height));
        return Math.round(Math.max(0f, Math.min(1f, yFrac)) * range);
    }

    private float fracFromY() {
        int range = Math.max(1, screenH() - lp.height);
        return Math.max(0f, Math.min(1f, lp.y / (float) range));
    }

    private void pushLayout() {
        try { if (btn != null) wm.updateViewLayout(btn, lp); } catch (Throwable ignored) { }
        if (btn != null) btn.invalidate();
    }

    /** Menaruh ulang tombol sesuai ukuran layar sekarang (dipanggil saat rotasi / ukuran layar berubah). */
    private final Runnable repos = this::reposition;

    private void scheduleReposition() {
        if (btn == null) return;
        main.removeCallbacks(repos);
        main.postDelayed(repos, 80);
        main.postDelayed(repos, 500);
    }

    private void reposition() {
        if (btn == null || lp == null) return;
        lastSw = screenW();
        lastSh = screenH();
        int w = lp.width;
        lp.y = yFromFrac();
        if (docked) lp.x = side < 0 ? -w / 2 : lastSw - w / 2;
        else lp.x = side < 0 ? dp(4) : lastSw - w - dp(4);
        pushLayout();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (btn == null) return;
            blink = !blink;
            if (!dragging) {
                if (screenW() != lastSw || screenH() != lastSh) reposition();
                else btn.invalidate();
            }
            main.postDelayed(this, 500);
        }
    };

    private final Runnable eyeTick = new Runnable() {
        @Override public void run() {
            if (btn == null) return;
            btn.stepEye(SystemClock.uptimeMillis());
            btn.invalidate();
            main.postDelayed(this, 40);
        }
    };

    private final Runnable dockR = this::dock;

    private void resetDock() {
        main.removeCallbacks(dockR);
        int ms = Prefs.dock(this);
        if (btn != null && ms > 0) main.postDelayed(dockR, ms);
    }

    private void animateX(int to) {
        ValueAnimator va = ValueAnimator.ofInt(lp.x, to);
        va.setDuration(220);
        va.addUpdateListener(a -> {
            if (btn == null) return;
            lp.x = (Integer) a.getAnimatedValue();
            try { wm.updateViewLayout(btn, lp); } catch (Throwable ignored) { }
        });
        va.start();
    }

    /** Menyembunyikan diri: setengah masuk tepi layar, agak transparan. */
    private void dock() {
        if (btn == null || dragging) return;
        int sw = screenW();
        side = (lp.x + lp.width / 2 < sw / 2) ? -1 : 1;
        yFrac = fracFromY();
        Prefs.sp(this).edit().putInt("bside", side).putFloat("byf", yFrac).apply();
        docked = true;
        int c = circle();
        int oldW = lp.width;
        lp.width = c;
        lp.x = lp.x + (oldW - c) / 2;
        try { wm.updateViewLayout(btn, lp); } catch (Throwable ignored) { }
        animateX(side < 0 ? -c / 2 : sw - c / 2);
        btn.animate().alpha(0.55f).setDuration(220).start();
        btn.invalidate();
    }

    private void expand() {
        if (btn == null) return;
        docked = false;
        int w = state == IDLE ? circle() : pillW();
        lp.width = w;
        int sw = screenW();
        int target = side < 0 ? dp(4) : sw - w - dp(4);
        lp.x = side < 0 ? -w / 2 : sw - w / 2;
        try { wm.updateViewLayout(btn, lp); } catch (Throwable ignored) { }
        animateX(target);
        btn.animate().alpha(1f).setDuration(180).start();
        btn.invalidate();
        resetDock();
    }

    private final float[] drag = new float[4];
    private boolean moved;

    private boolean onTouch(View v, MotionEvent e) {
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                drag[0] = e.getRawX(); drag[1] = e.getRawY(); drag[2] = lp.x; drag[3] = lp.y;
                moved = false;
                main.removeCallbacks(dockR);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getRawX() - drag[0], dy = e.getRawY() - drag[1];
                if (!moved && Math.abs(dx) + Math.abs(dy) > dp(8)) {
                    moved = true;
                    dragging = true;
                    if (docked) {
                        docked = false;
                        lp.width = state == IDLE ? circle() : pillW();
                        int sw = screenW();
                        lp.x = side < 0 ? dp(4) : sw - lp.width - dp(4);
                        btn.setAlpha(1f);
                        drag[0] = e.getRawX(); drag[1] = e.getRawY(); drag[2] = lp.x; drag[3] = lp.y;
                        dx = 0; dy = 0;
                    }
                }
                if (moved) {
                    lp.x = Math.max(0, Math.min((int) (drag[2] + dx), screenW() - lp.width));
                    lp.y = Math.max(0, Math.min((int) (drag[3] + dy), screenH() - lp.height));
                    try { wm.updateViewLayout(btn, lp); } catch (Throwable ignored) { }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                if (moved) {
                    side = (lp.x + lp.width / 2 < screenW() / 2) ? -1 : 1;
                    yFrac = fracFromY();
                    Prefs.sp(this).edit().putInt("bside", side).putFloat("byf", yFrac).apply();
                    resetDock();
                } else if (e.getAction() == MotionEvent.ACTION_UP) {
                    tap(e.getX());
                }
                return true;
        }
        return false;
    }

    private void tap(float x) {
        if (docked) { expand(); return; }
        if (stopping) return;
        if (state == IDLE) {
            tapIdle();
        } else if (x > btn.getWidth() - dp(54)) {
            stopRec();
        } else {
            togglePause();
        }
        resetDock();
    }

    private void tapIdle() {
        if (Prefs.autoDetect(this) && ShizukuHelper.granted()) {
            new Thread(() -> {
                String p = ShizukuHelper.topPackage();
                if (p != null && !p.equals(getPackageName()) && !p.contains("launcher")
                        && !p.equals("com.android.systemui")) {
                    Prefs.sp(this).edit().putString("target", p).apply();
                }
                launch();
            }).start();
        } else {
            launch();
        }
    }

    private void launch() {
        startActivity(new Intent(this, ProjectionActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private final class FloatBtn extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final Path path = new Path();
        private final Path eye = new Path();

        // keadaan mata: posisi pupil saat ini (ex, ey) menuju target (tx, ty), kedip
        private float ex, ey, tx, ty, blinkT;
        private long nextLook, nextBlink, blinkStart = -1;

        FloatBtn() {
            super(RecorderService.this);
            p.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            long now = SystemClock.uptimeMillis();
            nextLook = now + 600;
            nextBlink = now + 2200;
        }

        /** Menggerakkan pupil ke arah acak dan sesekali berkedip. */
        void stepEye(long now) {
            if (now >= nextLook) {
                if (rnd.nextInt(100) < 22) {
                    tx = 0f; ty = 0f;
                } else {
                    double a = rnd.nextDouble() * Math.PI * 2;
                    float r = 0.45f + rnd.nextFloat() * 0.55f;
                    tx = (float) Math.cos(a) * r;
                    ty = (float) Math.sin(a) * r;
                }
                nextLook = now + 450 + rnd.nextInt(1700);
            }
            ex += (tx - ex) * 0.28f;
            ey += (ty - ey) * 0.28f;
            if (blinkStart < 0 && now >= nextBlink) {
                blinkStart = now;
                nextBlink = now + 2200 + rnd.nextInt(4200);
            }
            if (blinkStart >= 0) {
                float k = (now - blinkStart) / 170f;
                if (k >= 1f) { blinkStart = -1; blinkT = 0f; }
                else blinkT = (float) Math.sin(Math.PI * k);
            }
        }

        /** Mata berbentuk almond: kelopak (lid 0..1) menutup sebagian, pupil mengikuti (ex, ey). */
        private void drawEye(Canvas c, float cx, float cy, float r, int iris, float lid) {
            float open = Math.max(0.05f, 1f - Math.max(blinkT, lid));
            float half = r * 0.58f * open;
            eye.reset();
            eye.moveTo(cx - r, cy);
            eye.quadTo(cx, cy - 2f * half, cx + r, cy);
            eye.quadTo(cx, cy + 2f * half, cx - r, cy);
            eye.close();

            c.save();
            c.clipPath(eye);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFEEF1F8);
            c.drawRect(cx - r, cy - r, cx + r, cy + r, p);
            float ir = r * 0.50f;
            float ix = cx + ex * r * 0.42f, iy = cy + ey * r * 0.14f;
            p.setColor(iris);
            c.drawCircle(ix, iy, ir, p);
            p.setColor(0xFF0B0F1A);
            c.drawCircle(ix, iy, ir * 0.5f, p);
            p.setColor(0xCCFFFFFF);
            c.drawCircle(ix - ir * 0.28f, iy - ir * 0.30f, ir * 0.2f, p);
            c.restore();

            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1));
            p.setColor(0x88FFFFFF);
            c.drawPath(eye, p);
            p.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            boolean paused = state == PAUSED;
            int accent = paused ? 0xFFFFB020 : 0xFFFF3B5C;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xF2090D16);
            rf.set(dp(1), dp(1), w - dp(1), h - dp(1));
            c.drawRoundRect(rf, r, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(accent);
            c.drawRoundRect(rf, r, r, p);
            p.setStyle(Paint.Style.FILL);

            boolean pill = state != IDLE && !docked;
            if (!pill) {
                float shift = docked ? (side < 0 ? dp(9) : -dp(9)) : 0;
                float cx = w / 2f + shift, cy = h / 2f;
                int iris = state == IDLE ? 0xFFFF3B5C : (paused || blink ? accent : 0xFF9B2540);
                drawEye(c, cx, cy, w * 0.36f, iris, paused ? 0.45f : 0f);
                return;
            }
            float cy = h / 2f;
            // mata status
            drawEye(c, dp(24), cy, dp(13), paused || blink ? accent : 0xFF9B2540, paused ? 0.45f : 0f);
            // waktu
            p.setColor(0xFFFFFFFF);
            p.setTextSize(dp(15));
            String t = fmt(recorder == null ? 0 : recorder.elapsedMs());
            c.drawText(t, dp(44), cy + dp(5), p);
            // tombol jeda / lanjut
            float gx = w - dp(54) - dp(26);
            p.setColor(0xFFFFFFFF);
            if (paused) {
                path.reset();
                path.moveTo(gx - dp(5), cy - dp(8));
                path.lineTo(gx + dp(8), cy);
                path.lineTo(gx - dp(5), cy + dp(8));
                path.close();
                c.drawPath(path, p);
            } else {
                c.drawRoundRect(gx - dp(7), cy - dp(8), gx - dp(2), cy + dp(8), dp(1), dp(1), p);
                c.drawRoundRect(gx + dp(2), cy - dp(8), gx + dp(7), cy + dp(8), dp(1), dp(1), p);
            }
            // pemisah + tombol berhenti
            p.setColor(0x33FFFFFF);
            c.drawRect(w - dp(54), dp(12), w - dp(54) + dp(1), h - dp(12), p);
            p.setColor(0xFFFF3B5C);
            float sx = w - dp(27);
            c.drawRoundRect(sx - dp(8), cy - dp(8), sx + dp(8), cy + dp(8), dp(3), dp(3), p);
        }
    }
}
