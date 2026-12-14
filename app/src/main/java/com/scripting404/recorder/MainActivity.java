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
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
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
    private static final int BG = 0xFF0B0F1A, CARD = 0xFF151B2C, ROW = 0xFF1E2740, ACC = 0xFFFF3B5C,
            TXT = 0xFFFFFFFF, DIM = 0xFFB4BCCE, OK = 0xFF4ADE80;

    private LinearLayout root;
    private Button heroBtn;
    private TextView[] permChip = new TextView[3];
    private TextView shizChip, targetVal;

    private final Shizuku.OnRequestPermissionResultListener permL = (rc, gr) -> runOnUiThread(this::refresh);
    private final Shizuku.OnBinderReceivedListener binderL = () -> runOnUiThread(this::refresh);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(40), dp(16), dp(40));
        sv.addView(root);
        setContentView(sv);

        // ---------- header
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher_foreground);
        logo.setBackground(round(0xFF0B0F1A, 16, 2, ACC));
        head.addView(logo, new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.setPadding(dp(14), 0, 0, 0);
        ht.addView(text("Scripting 404", 26, TXT, true));
        ht.addView(text("Perekam layar untuk game", 14, DIM, false));
        head.addView(ht);
        root.addView(head);

        // ---------- mulai
        LinearLayout hero = card("MULAI");
        heroBtn = big("", v -> toggleOverlay());
        hero.addView(heroBtn);
        hero.addView(text("Cara pakai:\n1. Aktifkan tombol melayang\n2. Buka game Anda\n3. Ketuk tombol merah, pilih \"Bagikan satu aplikasi\" lalu pilih game\n4. Ketuk lagi untuk jeda; ketuk kotak merah untuk berhenti", 14, DIM, false));
        hero.addView(secondary("Mulai rekam sekarang (tanpa tombol)", v -> startActivity(new Intent(this, ProjectionActivity.class))));

        // ---------- izin
        LinearLayout c1 = card("1 · IZIN");
        permChip[0] = chipRow(c1, "Tampil di atas aplikasi lain");
        permChip[1] = chipRow(c1, "Audio (RECORD_AUDIO)");
        permChip[2] = chipRow(c1, "Notifikasi");
        c1.addView(big("Beri izin yang kurang", v -> askPermissions()));

        // ---------- audio
        LinearLayout c2 = card("2 · SUMBER AUDIO");
        c2.addView(text("Hanya suara dari aplikasi pilihan Anda yang direkam. Game yang memblokir capture akan terekam senyap.", 13, DIM, false));
        targetVal = valueRow(c2, "Aplikasi sumber audio", "Ketuk untuk memilih game", v -> pickTarget());
        c2.addView(switchRow("Rekam audio", "Matikan jika hanya butuh video", "audio", true));

        // ---------- kualitas
        LinearLayout c3 = card("3 · KUALITAS");
        cycleRow(c3, "Mode tangkap", "Satu aplikasi: UI lain tidak ikut terekam", "scope", new int[]{1, 0},
                new String[]{"Satu aplikasi", "Seluruh layar"}, 1);
        cycleRow(c3, "Resolusi", "Ketuk untuk ganti", "res", new int[]{0, 1440, 1080, 720, 480},
                new String[]{"Asli layar", "1440p", "1080p", "720p", "480p"}, 0);
        cycleRow(c3, "FPS", "Frame per detik", "fps", new int[]{30, 60, 90}, new String[]{"30", "60", "90"}, 60);
        cycleRow(c3, "Bitrate video", "Makin tinggi makin tajam & besar", "vbr", new int[]{8, 12, 16, 24, 32, 50},
                new String[]{"8 Mbps", "12 Mbps", "16 Mbps", "24 Mbps", "32 Mbps", "50 Mbps"}, 16);
        cycleRow(c3, "Codec", "HEVC lebih hemat ukuran", "codec", new int[]{1, 0}, new String[]{"HEVC (H.265)", "H.264"}, 1);
        cycleRow(c3, "Bitrate audio", "Kualitas suara", "abr", new int[]{128, 192, 256, 320},
                new String[]{"128 kbps", "192 kbps", "256 kbps", "320 kbps"}, 192);

        // ---------- tombol
        LinearLayout c4 = card("4 · TOMBOL MELAYANG");
        cycleRow(c4, "Sembunyi otomatis", "Menyisakan setengah di tepi layar", "dock", new int[]{0, 2000, 3000, 5000, 8000},
                new String[]{"Mati", "2 detik", "3 detik", "5 detik", "8 detik"}, 3000);
        c4.addView(switchRow("Sembunyikan saat merekam", "Untuk mode seluruh layar, supaya tombol tidak ikut terekam", "hideBtn", false));

        // ---------- shizuku
        LinearLayout c5 = card("5 · SHIZUKU (opsional)");
        shizChip = chipRow(c5, "Status Shizuku");
        c5.addView(secondary("Hubungkan Shizuku", v -> connectShizuku()));
        c5.addView(secondary("Auto-izin + kecualikan hemat baterai", v -> shizukuSetup()));
        c5.addView(switchRow("Auto-pilih app yang sedang dibuka", "Sumber audio mengikuti game di layar saat tombol ditekan", "autoDetect", false));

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

    // ============================================================ logika
    private void refresh() {
        setChip(permChip[0], Settings.canDrawOverlays(this), "Aktif", "Belum");
        setChip(permChip[1], checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED, "Aktif", "Belum");
        setChip(permChip[2], checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED, "Aktif", "Belum");
        if (ShizukuHelper.granted()) setChip(shizChip, true, "Terhubung", "");
        else setChip(shizChip, false, "", ShizukuHelper.available() ? "Belum diizinkan" : "Tidak berjalan");
        targetVal.setText(targetLabel() + "  ›");
        heroBtn.setText(RecorderService.overlayRunning ? "Matikan tombol melayang" : "Aktifkan tombol melayang");
    }

    private String targetLabel() {
        String p = Prefs.target(this);
        if (p.isEmpty()) return "Semua audio";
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
        if (RecorderService.overlayRunning) {
            startService(new Intent(this, RecorderService.class).setAction(RecorderService.ACTION_CLOSE));
            heroBtn.setText("Aktifkan tombol melayang");
            return;
        }
        if (!Settings.canDrawOverlays(this)) { askPermissions(); return; }
        startForegroundService(new Intent(this, RecorderService.class).setAction(RecorderService.ACTION_SHOW));
        heroBtn.setText("Matikan tombol melayang");
        Toast.makeText(this, "Buka game Anda, lalu ketuk tombol merah", Toast.LENGTH_LONG).show();
    }

    private void pickTarget() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> l = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        Set<String> seen = new HashSet<>();
        List<String[]> items = new ArrayList<>();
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

    // ============================================================ UI helper
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + .5f); }

    private GradientDrawable round(int color, int r, int stroke, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(r));
        if (stroke > 0) g.setStroke(dp(stroke), strokeColor);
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
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        c.setBackground(round(CARD, 20, 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        root.addView(c, lp);
        TextView t = text(title, 13, ACC, true);
        t.setLetterSpacing(0.1f);
        t.setPadding(0, 0, 0, dp(6));
        c.addView(t);
        return c;
    }

    private Button big(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(0xFFFFFFFF);
        b.setBackground(round(ACC, 14, 0, 0));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private Button secondary(String s, View.OnClickListener l) {
        Button b = big(s, l);
        b.setTextSize(14);
        b.setBackground(round(ROW, 14, 1, 0x55FFFFFF));
        return b;
    }

    private LinearLayout rowBase(String title, String sub) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(60));
        r.setPadding(dp(14), dp(8), dp(14), dp(8));
        r.setBackground(round(ROW, 14, 0, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        r.setLayoutParams(lp);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(text(title, 15, TXT, true));
        if (sub != null) left.addView(text(sub, 12, DIM, false));
        r.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    private TextView chipRow(LinearLayout parent, String title) {
        LinearLayout r = rowBase(title, null);
        TextView chip = new TextView(this);
        chip.setTextSize(13);
        chip.setTypeface(null, Typeface.BOLD);
        chip.setPadding(dp(12), dp(5), dp(12), dp(5));
        r.addView(chip);
        parent.addView(r);
        return chip;
    }

    private void setChip(TextView chip, boolean ok, String yes, String no) {
        chip.setText(ok ? "✓ " + yes : "✗ " + no);
        chip.setTextColor(ok ? OK : ACC);
        chip.setBackground(round(ok ? 0x334ADE80 : 0x33FF3B5C, 20, 0, 0));
    }

    private TextView valueRow(LinearLayout parent, String title, String sub, View.OnClickListener l) {
        LinearLayout r = rowBase(title, sub);
        TextView v = text("", 15, ACC, true);
        v.setGravity(Gravity.END);
        r.addView(v);
        r.setOnClickListener(l);
        parent.addView(r);
        return v;
    }

    private void cycleRow(LinearLayout parent, String title, String sub, String key, int[] vals, String[] names, int def) {
        TextView v = valueRow(parent, title, sub, null);
        Runnable upd = () -> {
            int cur = Prefs.sp(this).getInt(key, def), idx = 0;
            for (int i = 0; i < vals.length; i++) if (vals[i] == cur) idx = i;
            v.setText(names[idx] + "  ›");
        };
        upd.run();
        ((View) v.getParent()).setOnClickListener(x -> {
            int cur = Prefs.sp(this).getInt(key, def), idx = 0;
            for (int i = 0; i < vals.length; i++) if (vals[i] == cur) idx = i;
            Prefs.sp(this).edit().putInt(key, vals[(idx + 1) % vals.length]).apply();
            upd.run();
        });
    }

    private LinearLayout switchRow(String title, String sub, String key, boolean def) {
        LinearLayout r = rowBase(title, sub);
        Switch s = new Switch(this);
        s.setChecked(Prefs.sp(this).getBoolean(key, def));
        s.setOnCheckedChangeListener((v, on) -> Prefs.sp(this).edit().putBoolean(key, on).apply());
        r.addView(s);
        r.setOnClickListener(x -> s.toggle());
        return r;
    }
}
