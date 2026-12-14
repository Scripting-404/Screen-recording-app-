package com.scripting404.recorder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

public class OverlayService extends Service {
    static final String ACTION_CLOSE = "com.scripting404.recorder.CLOSE";
    private static final String CH = "overlay";
    private static final int NID = 12;

    static volatile boolean running;

    private WindowManager wm;
    private Btn btn;
    private WindowManager.LayoutParams lp;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        if (i != null && ACTION_CLOSE.equals(i.getAction())) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(NID, notif(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        if (btn == null) {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Izin tampil di atas aplikasi lain belum diberikan", Toast.LENGTH_LONG).show();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
                return START_NOT_STICKY;
            }
            addButton();
            running = true;
            RecorderService.listener = this::refresh;
            refresh();
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (RecorderService.listener != null) RecorderService.listener = null;
        try { if (btn != null) wm.removeView(btn); } catch (Throwable ignored) { }
        btn = null;
        super.onDestroy();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + .5f); }

    private void refresh() {
        if (btn == null) return;
        boolean rec = RecorderService.recording;
        btn.rec = rec;
        btn.invalidate();
        btn.setVisibility(rec && Prefs.hideBtn(this) ? View.GONE : View.VISIBLE);
    }

    private void addButton() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        btn = new Btn();
        int size = dp(52);
        lp = new WindowManager.LayoutParams(size, size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Prefs.sp(this).getInt("bx", dp(8));
        lp.y = Prefs.sp(this).getInt("by", dp(240));
        wm.addView(btn, lp);

        final float[] d = new float[4];
        final boolean[] st = new boolean[2]; // moved, longFired
        final Runnable longPress = () -> {
            st[1] = true;
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        };
        btn.setOnTouchListener((v, e) -> {
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    d[0] = e.getRawX(); d[1] = e.getRawY(); d[2] = lp.x; d[3] = lp.y;
                    st[0] = false; st[1] = false;
                    main.postDelayed(longPress, 700);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - d[0], dy = e.getRawY() - d[1];
                    if (!st[0] && Math.abs(dx) + Math.abs(dy) > dp(8)) { st[0] = true; main.removeCallbacks(longPress); }
                    if (st[0]) {
                        lp.x = (int) (d[2] + dx);
                        lp.y = (int) (d[3] + dy);
                        wm.updateViewLayout(btn, lp);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    main.removeCallbacks(longPress);
                    if (st[0]) {
                        int sw = wm.getCurrentWindowMetrics().getBounds().width();
                        lp.x = (lp.x + dp(26) < sw / 2) ? dp(4) : sw - dp(56);
                        wm.updateViewLayout(btn, lp);
                        Prefs.sp(this).edit().putInt("bx", lp.x).putInt("by", lp.y).apply();
                    } else if (!st[1] && e.getAction() == MotionEvent.ACTION_UP) {
                        onTap();
                    }
                    return true;
            }
            return false;
        });
    }

    private void onTap() {
        if (RecorderService.recording) {
            startService(new Intent(this, RecorderService.class).setAction(RecorderService.ACTION_STOP));
            return;
        }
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

    private Notification notif() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH, "Tombol melayang", NotificationManager.IMPORTANCE_LOW));
        PendingIntent rec = PendingIntent.getActivity(this, 3, new Intent(this, ProjectionActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent close = PendingIntent.getService(this, 4,
                new Intent(this, OverlayService.class).setAction(ACTION_CLOSE),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent open = PendingIntent.getActivity(this, 5, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat_rec)
                .setContentTitle("Scripting 404 siap merekam")
                .setContentText("Ketuk tombol melayang atau Rekam di sini")
                .setOngoing(true)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Rekam", rec).build())
                .addAction(new Notification.Action.Builder(null, "Tutup", close).build())
                .build();
    }

    private final class Btn extends View {
        boolean rec;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        Btn() { super(OverlayService.this); }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy) - dp(2);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xE60B0F1A);
            c.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2));
            p.setColor(0xFFFF3B5C);
            c.drawCircle(cx, cy, r - dp(1), p);
            p.setStyle(Paint.Style.FILL);
            if (rec) {
                float s = r * 0.42f;
                c.drawRoundRect(cx - s, cy - s, cx + s, cy + s, dp(3), dp(3), p);
            } else {
                c.drawCircle(cx, cy, r * 0.42f, p);
            }
        }
    }
}
