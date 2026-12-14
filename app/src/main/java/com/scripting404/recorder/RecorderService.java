package com.scripting404.recorder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.widget.Toast;

public class RecorderService extends Service {
    static final String ACTION_START = "com.scripting404.recorder.START";
    static final String ACTION_STOP = "com.scripting404.recorder.STOP";
    private static final String CH = "rec";
    private static final int NID = 11;

    static volatile boolean recording;
    static volatile Runnable listener;

    private Recorder recorder;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean stopping;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        String a = i == null ? null : i.getAction();
        if (ACTION_STOP.equals(a)) { stopRec(); return START_NOT_STICKY; }
        if (!ACTION_START.equals(a)) { stopSelf(); return START_NOT_STICKY; }

        startForeground(NID, notif(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        if (recording) return START_NOT_STICKY;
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
                    uid = getPackageManager().getApplicationInfo(pkg, 0).uid;
                    label = String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)));
                } catch (PackageManager.NameNotFoundException ignored) { }
            }
            recorder = new Recorder(this);
            recorder.onProjectionStopped = this::stopRec;
            recorder.start(mp, uid);
            recording = true;
            notifyListener();
            IntroOverlay.show(this, label + "  •  " + recorder.width() + "x" + recorder.height()
                    + " " + Prefs.fps(this) + "fps" + (recorder.withAudio() ? "" : "  •  tanpa audio"));
        } catch (Throwable t) {
            recording = false;
            toast("Gagal merekam: " + t.getMessage());
            try { if (recorder != null) recorder.stop(); } catch (Throwable ignored) { }
            notifyListener();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void stopRec() {
        if (stopping) return;
        if (recorder == null) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return; }
        stopping = true;
        new Thread(() -> {
            recorder.stop();
            boolean ok = recorder.saved();
            recorder = null;
            recording = false;
            main.post(() -> {
                notifyListener();
                toast(ok ? "Tersimpan di Movies/Scripting404" : "Rekaman terlalu pendek, tidak disimpan");
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            });
        }, "s404-stop").start();
    }

    private void notifyListener() {
        Runnable l = listener;
        if (l != null) main.post(l);
    }

    private void toast(String s) { main.post(() -> Toast.makeText(getApplicationContext(), s, Toast.LENGTH_LONG).show()); }

    private Notification notif() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH, "Perekaman", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, RecorderService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent open = PendingIntent.getActivity(this, 2, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_stat_rec)
                .setContentTitle("Scripting 404 sedang merekam")
                .setContentText("Ketuk Berhenti untuk menyimpan")
                .setUsesChronometer(true)
                .setWhen(System.currentTimeMillis())
                .setOngoing(true)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "Berhenti", stop).build())
                .build();
    }
}
