package com.scripting404.recorder;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private static final int BG = 0xFF0B0F1A, CARD = 0xFF141A2A, ACC = 0xFFFF3B5C, TXT = 0xFFF2F5FA, DIM = 0xFF8A93A6, SEC = 0xFF232C44;

    private LinearLayout root;
    private TextView permStatus, shizStatus;
    private Button targetBtn, overlayBtn;

    private final Shizuku.OnRequestPermissionResultListener permL = (rc, gr) -> runOnUiThread(this::refresh);
    private final Shizuku.OnBinderReceivedListener binderL = () -> runOnUiThread(this::refresh);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(36), dp(16), dp(32));
        sv.addView(root);
        setContentView(sv);

        TextView t = text("Scripting 404", 28, TXT, true);
        root.addView(t);
        root.addView(text("Game Recorder • audio per aplikasi", 13, DIM, false));

        // --- izin
        LinearLayout c1 = card("IZIN");
        permStatus = text("", 13, TXT, false);
        c1.addView(permStatus);
        c1.addView(btn("Atur izin", true, v -> askPermissions()));

        // --- shizuku
        LinearLayout c2 = card("SHIZUKU (opsional)");
        shizStatus = text("", 13, TXT, false);
        c2.addView(shizStatus);
        c2.addView(btn("Hubungkan Shizuku", false, v -> connectShizuku()));
        c2.addView(btn("Auto-izin + kecualikan hemat baterai", false, v -> shizukuSetup()));
        c2.addView(sw("Auto-pilih app yang sedang dibuka saat tombol ditekan", "autoDetect", false));

        // --- audio target
        LinearLayout c3 = card("SUMBER AUDIO");
        c3.addView(text("Audio hanya diambil dari app yang dipilih. Game yang memblokir capture akan terekam senyap.", 12, DIM, false));
        targetBtn = btn("", false, v -> pickTarget());
        c3.addView(targetBtn);
        c3.addView(sw("Rekam audio", "audio", true));

        // --- kualitas
        LinearLayout c4 = card("KUALITAS");
        c4.addView(cycle("Resolusi", "res", new int[]{0, 1440, 1080, 720, 480},
                new String[]{"Asli layar", "1440p", "1080p", "720p", "480p"}, 0));
        c4.addView(cycle("FPS", "fps", new int[]{30, 60, 90}, new String[]{"30", "60", "90"}, 60));
        c4.addView(cycle("Bitrate video", "vbr", new int[]{8, 12, 16, 24, 32, 50},
                new String[]{"8 Mbps", "12 Mbps", "16 Mbps", "24 Mbps", "32 Mbps", "50 Mbps"}, 16));
        c4.addView(cycle("Codec", "codec", new int[]{1, 0}, new String[]{"HEVC (H.265)", "H.264"}, 1));
        c4.addView(cycle("Bitrate audio", "abr", new int[]{128, 192, 256, 320},
                new String[]{"128 kbps", "192 kbps", "256 kbps", "320 kbps"}, 192));

        // --- tombol
        LinearLayout c5 = card("KONTROL");
        c5.addView(sw("Sembunyikan tombol melayang saat merekam (berhenti lewat notifikasi)", "hideBtn", true));
        overlayBtn = btn("", true, v -> toggleOverlay());
        c5.addView(overlayBtn);
        c5.addView(btn("Mulai rekam sekarang", false, v ->
                startActivity(new Intent(this, ProjectionActivity.class))));
        c5.addView(text("Hasil: Movies/Scripting404", 12, DIM, false));

        try {
            Shizuku.addBinderReceivedListenerSticky(binderL);
            Shizuku.addRequestPermissionResultListener(permL);
        } catch (Throwable ignored) { }
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    @Override
    protected void onDestroy() {
        try {
            Shizuku.removeBinderReceivedListener(binderL);
            Shizuku.removeRequestPermissionResultListener(permL);
        } catch (Throwable ignored) { }
        super.onDestroy();
    }

    // ------------------------------------------------------------ logika
    private void refresh() {
        boolean ov = Settings.canDrawOverlays(this);
        boolean au = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        boolean no = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        permStatus.setText((ov ? "✓" : "✗") + " Tampil di atas aplikasi lain\n"
                + (au ? "✓" : "✗") + " Audio (RECORD_AUDIO)\n"
                + (no ? "✓" : "✗") + " Notifikasi");
        String sh = ShizukuHelper.granted() ? "✓ Terhubung & diizinkan"
                : ShizukuHelper.available() ? "• Berjalan, belum diizinkan" : "✗ Tidak berjalan (opsional)";
        shizStatus.setText(sh);
        targetBtn.setText("App: " + targetLabel());
        overlayBtn.setText(OverlayService.running ? "Matikan tombol melayang" : "Tampilkan tombol melayang");
    }

    private String targetLabel() {
        String p = Prefs.target(this);
        if (p.isEmpty()) return "Semua audio sistem";
        try {
            return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(p, 0)));
        } catch (PackageManager.NameNotFoundException e) { return p; }
    }

    private void askPermissions() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.RECORD_AUDIO);
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.POST_NOTIFICATIONS);
        if (!need.isEmpty()) requestPermissions(need.toArray(new String[0]), 1);
        else Toast.makeText(this, "Semua izin sudah diberikan", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        super.onRequestPermissionsResult(rc, p, r);
        refresh();
    }

    private void connectShizuku() {
        if (!ShizukuHelper.available()) {
            Intent i = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
            Toast.makeText(this, "Jalankan Shizuku dulu, lalu kembali ke sini", Toast.LENGTH_LONG).show();
            if (i != null) startActivity(i);
            return;
        }
        if (!ShizukuHelper.granted()) ShizukuHelper.request(100);
        else Toast.makeText(this, "Shizuku sudah diizinkan", Toast.LENGTH_SHORT).show();
    }

    private void shizukuSetup() {
        if (!ShizukuHelper.granted()) { Toast.makeText(this, "Hubungkan Shizuku dulu", Toast.LENGTH_SHORT).show(); return; }
        new Thread(() -> {
            boolean ok = ShizukuHelper.autoSetup(getPackageName());
            runOnUiThread(() -> {
                Toast.makeText(this, ok ? "Izin & hemat baterai diatur via Shizuku" : "Perintah Shizuku gagal", Toast.LENGTH_LONG).show();
                refresh();
            });
        }).start();
    }

    private void toggleOverlay() {
        if (OverlayService.running) {
            startService(new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_CLOSE));
            overlayBtn.setText("Tampilkan tombol melayang");
            return;
        }
        if (!Settings.canDrawOverlays(this)) { askPermissions(); return; }
        startForegroundService(new Intent(this, OverlayService.class));
        overlayBtn.setText("Matikan tombol melayang");
        Toast.makeText(this, "Buka game Anda, lalu ketuk tombol merah", Toast.LENGTH_LONG).show();
    }

    private void pickTarget() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> l = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Set<String> seen = new HashSet<>();
        List<String[]> items = new ArrayList<>(); // {sortKey, label, pkg}
        for (ResolveInfo ri : l) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
            ApplicationInfo ai = ri.activityInfo.applicationInfo;
            boolean game = (ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0 || ai.category == ApplicationInfo.CATEGORY_GAME;
            String label = String.valueOf(ri.loadLabel(pm));
            items.add(new String[]{(game ? "0" : "1") + label.toLowerCase(), (game ? "🎮 " : "") + label, pkg});
        }
        Collections.sort(items, (a, b) -> a[0].compareTo(b[0]));
        String[] names = new String[items.size() + 1];
        names[0] = "Semua audio sistem (tanpa pilih app)";
        for (int i = 0; i < items.size(); i++) names[i + 1] = items.get(i)[1];
        new AlertDialog.Builder(this).setTitle("Ambil audio dari")
                .setItems(names, (d, which) -> {
                    Prefs.sp(this).edit().putString("target", which == 0 ? "" : items.get(which - 1)[2]).apply();
                    refresh();
                }).show();
    }

    // ------------------------------------------------------------ UI helper
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + .5f); }

    private GradientDrawable round(int color, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        return g;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        t.setPadding(0, dp(3), 0, dp(3));
        return t;
    }

    private LinearLayout card(String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(round(CARD, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        root.addView(c, lp);
        c.addView(text(title, 12, ACC, true));
        return c;
    }

    private Button btn(String s, boolean primary, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setBackground(round(primary ? ACC : SEC, 12));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private Switch sw(String label, String key, boolean def) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextColor(TXT);
        s.setTextSize(13);
        s.setPadding(0, dp(10), 0, dp(4));
        s.setChecked(Prefs.sp(this).getBoolean(key, def));
        s.setOnCheckedChangeListener((CompoundButton v, boolean on) -> Prefs.sp(this).edit().putBoolean(key, on).apply());
        return s;
    }

    private Button cycle(String title, String key, int[] vals, String[] names, int def) {
        Button b = btn("", false, null);
        Runnable upd = () -> {
            int cur = Prefs.sp(this).getInt(key, def), idx = 0;
            for (int i = 0; i < vals.length; i++) if (vals[i] == cur) idx = i;
            b.setText(title + ": " + names[idx] + "  ▸");
        };
        upd.run();
        b.setOnClickListener(v -> {
            int cur = Prefs.sp(this).getInt(key, def), idx = 0;
            for (int i = 0; i < vals.length; i++) if (vals[i] == cur) idx = i;
            Prefs.sp(this).edit().putInt(key, vals[(idx + 1) % vals.length]).apply();
            upd.run();
        });
        return b;
    }
}
