package com.scripting404.recorder;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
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
    private static final int REQ_SAF = 7;
    private TextView shizChip, targetVal, safVal, galVal, introVal;

    private final Shizuku.OnRequestPermissionResultListener permL = (rc, gr) -> runOnUiThread(this::refresh);
    private final Shizuku.OnBinderReceivedListener binderL = () -> runOnUiThread(this::refresh);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setClipToPadding(false);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(40), dp(16), dp(40));
        sv.addView(root);
        setContentView(sv);
        edgeToEdge(sv);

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
        c2.addView(text("Pilih suara yang direkam. Game yang memblokir capture akan terekam senyap, mikrofon tetap terekam.", 13, DIM, false));
        cycleRow(c2, "Mode audio", "Sistem sudah termasuk suara aplikasi", "amode", new int[]{0, 1, 2, 3, 4},
                new String[]{"Aplikasi", "Mikrofon", "Aplikasi + Mikrofon", "Sistem", "Sistem + Mikrofon"}, 0);
        targetVal = valueRow(c2, "Aplikasi sumber audio", "Ketuk untuk memilih game", v -> pickTarget());
        cycleRow(c2, "Volume mikrofon", "Dipakai pada mode yang memakai mikrofon", "micGain", new int[]{50, 75, 100, 150, 200},
                new String[]{"50%", "75%", "100%", "150%", "200%"}, 100);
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

        // ---------- penyimpanan
        LinearLayout cs = card("5 · PENYIMPANAN");
        cycleRow(cs, "Lokasi simpan", "Galeri HP, atau folder pilihan (memori / kartu SD)", "saveMode", new int[]{0, 1},
                new String[]{"Galeri HP", "Folder pilihan"}, 0);
        cycleRow(cs, "Induk folder galeri", "Dipakai saat lokasi = Galeri HP", "saveBase", new int[]{0, 1},
                new String[]{"Movies", "DCIM"}, 0, this::refresh);
        galVal = valueRow(cs, "Nama folder galeri", "Dibuat otomatis jika belum ada", v -> askGalleryFolder());
        safVal = valueRow(cs, "Folder pilihan", "Pilih folder di memori internal atau kartu SD", v -> pickSafFolder());
        valueRow(cs, "Buat folder baru", "Dibuat di dalam folder pilihan", v -> createSafFolder()).setText("Buat  ›");

        // ---------- intro
        LinearLayout ci = card("6 · INTRO");
        ci.addView(switchRow("Tampilkan intro", "Kartu kecil saat rekaman dimulai", "introOn", true));
        ci.addView(switchRow("Intro layar penuh", "Berlaku untuk kode bawaan; matikan untuk kartu kecil", "introFull", true));
        ci.addView(switchRow("Rekam intro ke dalam video", "Intro ikut terekam, termasuk di mode satu aplikasi", "introVideo", true));
        introVal = valueRow(ci, "Kode intro (Lua)", "Tulis kode sendiri untuk menggambar intro", v -> openIntroEditor());
        ci.addView(secondary("Pratinjau intro", v -> previewIntro(IntroScript.code(this))));

        // ---------- shizuku
        LinearLayout c5 = card("7 · SHIZUKU (opsional)");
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
        galVal.setText(Prefs.galleryPath(this) + "  ›");
        safVal.setText(safStatus() + "  ›");
        introVal.setText((Prefs.introCode(this).trim().isEmpty() ? "Bawaan" : "Kustom") + "  ›");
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

    // ============================================================ layar penuh
    private void edgeToEdge(View sv) {
        Window w = getWindow();
        w.setStatusBarColor(0);
        w.setNavigationBarColor(0);
        w.setStatusBarContrastEnforced(false);
        w.setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
        } else {
            sv.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        WindowManager.LayoutParams a = w.getAttributes();
        a.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        w.setAttributes(a);
        sv.setOnApplyWindowInsetsListener((v, ins) -> {
            int l, t, r, b;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                l = i.left; t = i.top; r = i.right; b = i.bottom;
            } else {
                l = ins.getSystemWindowInsetLeft(); t = ins.getSystemWindowInsetTop();
                r = ins.getSystemWindowInsetRight(); b = ins.getSystemWindowInsetBottom();
            }
            root.setPadding(dp(16) + l, dp(20) + t, dp(16) + r, dp(24) + b);
            return ins;
        });
        sv.requestApplyInsets();
    }

    // ============================================================ penyimpanan
    private String safStatus() {
        String dir = Prefs.safDir(this), tree = Prefs.safTree(this);
        if (dir.isEmpty() || tree.isEmpty()) return "Belum dipilih";
        boolean ok = false;
        for (android.content.UriPermission p : getContentResolver().getPersistedUriPermissions()) {
            if (p.getUri().toString().equals(tree) && p.isWritePermission()) ok = true;
        }
        return ok ? Prefs.safLabel(this) : "Izin hilang, pilih ulang";
    }

    private void pickSafFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        Toast.makeText(this, "Pilih folder, atau ketuk ikon folder+ untuk membuat folder baru. Bisa di kartu SD.", Toast.LENGTH_LONG).show();
        try { startActivityForResult(i, REQ_SAF); }
        catch (Throwable t) { Toast.makeText(this, "Pemilih folder tidak tersedia", Toast.LENGTH_SHORT).show(); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_SAF || res != RESULT_OK || data == null || data.getData() == null) return;
        Uri tree = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(tree,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            String old = Prefs.safTree(this);
            if (!old.isEmpty() && !old.equals(tree.toString())) {
                try {
                    getContentResolver().releasePersistableUriPermission(Uri.parse(old),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Throwable ignored) { }
            }
            Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            Prefs.sp(this).edit().putString("safTree", tree.toString()).putString("safDir", doc.toString())
                    .putInt("saveMode", 1).apply();
            Toast.makeText(this, "Rekaman akan disimpan di " + Prefs.safLabel(this), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "Folder ini tidak bisa dipakai, pilih folder lain", Toast.LENGTH_LONG).show();
        }
        refresh();
    }

    private void createSafFolder() {
        if (Prefs.safDir(this).isEmpty()) {
            Toast.makeText(this, "Pilih folder dulu", Toast.LENGTH_SHORT).show();
            return;
        }
        EditText et = input("Nama folder baru", "");
        new AlertDialog.Builder(this).setTitle("Buat folder baru").setView(pad(et))
                .setPositiveButton("Buat", (d, w) -> {
                    String n = et.getText().toString().replaceAll("[\\\\/:*?\"<>|]", "_").trim();
                    if (n.isEmpty()) return;
                    try {
                        Uri nu = DocumentsContract.createDocument(getContentResolver(), Uri.parse(Prefs.safDir(this)),
                                DocumentsContract.Document.MIME_TYPE_DIR, n);
                        if (nu == null) throw new IllegalStateException();
                        Prefs.sp(this).edit().putString("safDir", nu.toString()).putInt("saveMode", 1).apply();
                        Toast.makeText(this, "Folder dibuat: " + Prefs.safLabel(this), Toast.LENGTH_LONG).show();
                        refresh();
                    } catch (Throwable t) {
                        Toast.makeText(this, "Gagal membuat folder", Toast.LENGTH_LONG).show();
                    }
                }).setNegativeButton("Batal", null).show();
    }

    private void askGalleryFolder() {
        EditText et = input("Nama folder", Prefs.saveFolder(this));
        new AlertDialog.Builder(this).setTitle("Nama folder galeri").setView(pad(et))
                .setPositiveButton("Simpan", (d, w) -> {
                    Prefs.sp(this).edit().putString("saveFolder", et.getText().toString()).apply();
                    refresh();
                }).setNegativeButton("Batal", null).show();
    }

    private EditText input(String hint, String value) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setText(value);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        return et;
    }

    private View pad(View v) {
        LinearLayout l = new LinearLayout(this);
        l.setPadding(dp(20), dp(8), dp(20), 0);
        l.addView(v, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return l;
    }

    // ============================================================ intro
    private void previewIntro(String code) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Beri izin tampil di atas aplikasi lain dulu", Toast.LENGTH_SHORT).show();
            return;
        }
        IntroOverlay.show(getApplicationContext(), code, IntroScript.sampleVars(), true);
    }

    /** Menjalankan kode di latar belakang lalu menampilkan hasilnya (OK atau pesan error + nomor baris). */
    private void checkIntro(String code) {
        final android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        new Thread(() -> {
            String msg;
            try {
                IntroScript sc = IntroScript.create(code, IntroScript.sampleVars(), dm.density, dm.widthPixels, dm.heightPixels);
                String err = sc.loadError() != null ? sc.loadError() : sc.test();
                msg = err != null ? "Error:\n" + err
                        : "Kode OK.\nUkuran " + Math.round(sc.cardW / dm.density) + "x" + Math.round(sc.cardH / dm.density)
                        + " dp, durasi " + sc.totalMs + " ms.";
                sc.close();
            } catch (Throwable t) {
                msg = "Error: " + t.getMessage();
            }
            final String m = msg;
            runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("Cek kode").setMessage(m)
                    .setPositiveButton("OK", null).show());
        }).start();
    }

    private static final String HELP =
            "STRUKTUR\n"
            + "intro = { w=290, h=130, duration=4000, pos=\"tr\", from=\"right\", enter=450, exit=380, margin=10, top=40 }\n"
            + "function draw(t) ... end   -- t = ms sejak intro mulai\n\n"
            + "pos: tl tc tr cl c cr bl bc br full   |   from: right left top bottom none\n"
            + "pos=\"full\" -> kartu menutupi seluruh layar (w,h diabaikan); pakai screen.w dan screen.h.\n"
            + "Satuan semua dalam dp. Titik (0,0) = pojok kiri atas kartu.\n\n"
            + "GAMBAR (objek g)\n"
            + "g.color(\"#RRGGBB\" / \"#RRGGBBAA\" / nama)  atau g.color(r,g,b,a)\n"
            + "g.alpha(0..1)   g.font(\"mono\"|\"sans\"|\"serif\")\n"
            + "g.rect(x,y,w,h,radius)   g.frame(x,y,w,h,radius,tebal)\n"
            + "g.circle(x,y,r)   g.ring(x,y,r,tebal)\n"
            + "g.line(x1,y1,x2,y2,tebal)   g.arc(x,y,r,mulai,sapu,tebal)\n"
            + "g.poly(x1,y1,x2,y2,x3,y3,...)\n"
            + "g.text(teks,x,y,ukuran,tebal,\"l\"|\"c\"|\"r\")   y = garis dasar\n"
            + "g.measure(teks,ukuran,tebal)   g.len(teks)   g.sub(teks,n)\n"
            + "g.clip(x,y,w,h,radius)   g.push()   g.pop()\n"
            + "g.move(x,y)   g.rotate(derajat,px,py)   g.zoom(sx,sy)\n"
            + "g.gradient(x1,y1,x2,y2,\"#c1\",\"#c2\")  (tanpa argumen = hapus)\n"
            + "g.radial(x,y,r,\"#c1\",\"#c2\")  gradien lingkaran (tanpa argumen = hapus)\n"
            + "g.oval(x,y,w,h)   g.oframe(x,y,w,h,tebal)\n"
            + "BENTUK BEBAS: g.pbegin(x,y) g.pline(x,y) g.pquad(cx,cy,x,y) g.pcubic(x1,y1,x2,y2,x,y)\n"
            + "              g.pclose()  lalu g.pfill() atau g.pstroke(tebal)\n\n"
            + "BANTUAN\n"
            + "clamp(x,a,b) lerp(a,b,k) map(x,a,b,c,d) rnd(seed)=acak tetap 0..1\n"
            + "ease_out ease_in ease_in_out ease_out_back ease_out_bounce ease_out_elastic\n"
            + "hsv(h,s,v) -> r,g,b  (pakai: g.color(hsv(120,1,1)))\n"
            + "pulse(t,periode) blink(t,periode) typewrite(teks,t,ms_per_huruf)\n\n"
            + "VARIABEL\n"
            + "target video audio res fps codec bitrate device date time\n"
            + "screen.w screen.h (ukuran layar dalam dp)\n\n"
            + "CATATAN\n"
            + "Variabel global di script tetap hidup antar frame, jadi bisa dipakai sebagai state. "
            + "Tombol Contoh berisi kode siap pakai. "
            + "Gunakan Cek kode sebelum menyimpan. Jika kode error, aplikasi memakai intro bawaan. "
            + "Lua 5.2 tanpa akses file / sistem.";

    private void pickPreset(EditText et) {
        new AlertDialog.Builder(this).setTitle("Contoh intro (belum tersimpan)")
                .setItems(IntroPresets.NAMES, (d, which) -> et.setText(IntroPresets.code(which)))
                .show();
    }

    private void openIntroEditor() {
        Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(BG);
        box.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text("Kode intro (Lua)", 20, TXT, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView guide = text("Panduan", 15, ACC, true);
        guide.setPadding(dp(12), dp(6), dp(12), dp(6));
        guide.setOnClickListener(v -> {
            TextView tv = text(HELP, 12, TXT, false);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setPadding(dp(20), dp(12), dp(20), dp(12));
            ScrollView hs = new ScrollView(this);
            hs.addView(tv);
            new AlertDialog.Builder(this).setTitle("Panduan kode intro").setView(hs).setPositiveButton("Tutup", null).show();
        });
        head.addView(guide);
        TextView close = text("Tutup", 15, ACC, true);
        close.setOnClickListener(v -> dlg.dismiss());
        head.addView(close);
        box.addView(head);

        EditText et = new EditText(this);
        et.setTypeface(Typeface.MONOSPACE);
        et.setTextSize(12);
        et.setTextColor(TXT);
        et.setBackground(round(ROW, 12, 0, 0));
        et.setPadding(dp(12), dp(12), dp(12), dp(12));
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setHorizontallyScrolling(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        et.setText(IntroScript.code(this));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        elp.topMargin = dp(10);
        elp.bottomMargin = dp(10);
        box.addView(et, elp);

        LinearLayout row1 = new LinearLayout(this);
        row1.addView(rowBtn("Pratinjau", false, v -> previewIntro(et.getText().toString())));
        row1.addView(rowBtn("Cek kode", false, v -> checkIntro(et.getText().toString())));
        row1.addView(rowBtn("Contoh", false, v -> pickPreset(et)));
        box.addView(row1);
        LinearLayout row2 = new LinearLayout(this);
        row2.addView(rowBtn("Reset ke bawaan", false, v -> {
            et.setText(IntroScript.defaultCode(this));
            Prefs.sp(this).edit().remove("introCode").apply();
            Toast.makeText(this, "Dikembalikan ke bawaan", Toast.LENGTH_SHORT).show();
            refresh();
        }));
        row2.addView(rowBtn("Simpan", true, v -> {
            String c = et.getText().toString();
            if (c.trim().isEmpty() || c.equals(IntroScript.DEFAULT_CODE) || c.equals(IntroPresets.FULL_TERMINAL)) Prefs.sp(this).edit().remove("introCode").apply();
            else Prefs.sp(this).edit().putString("introCode", c).apply();
            Toast.makeText(this, "Intro disimpan", Toast.LENGTH_SHORT).show();
            refresh();
        }));
        box.addView(row2);

        dlg.setContentView(box);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        dlg.show();
    }

    private Button rowBtn(String s, boolean primary, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(null, Typeface.BOLD);
        b.setTextColor(0xFFFFFFFF);
        b.setBackground(primary ? round(ACC, 14, 0, 0) : round(ROW, 14, 1, 0x55FFFFFF));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        b.setLayoutParams(lp);
        return b;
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
        cycleRow(parent, title, sub, key, vals, names, def, null);
    }

    private void cycleRow(LinearLayout parent, String title, String sub, String key, int[] vals, String[] names, int def, Runnable after) {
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
            if (after != null) after.run();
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
