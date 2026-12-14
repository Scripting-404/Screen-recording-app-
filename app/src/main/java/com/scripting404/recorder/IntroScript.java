package com.scripting404.recorder;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import org.luaj.vm2.Globals;
import org.luaj.vm2.LoadState;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.Varargs;
import org.luaj.vm2.compiler.LuaC;
import org.luaj.vm2.lib.BaseLib;
import org.luaj.vm2.lib.Bit32Lib;
import org.luaj.vm2.lib.MathLib;
import org.luaj.vm2.lib.PackageLib;
import org.luaj.vm2.lib.StringLib;
import org.luaj.vm2.lib.TableLib;
import org.luaj.vm2.lib.VarArgFunction;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Intro yang ditulis sebagai kode Lua. Script mendefinisikan tabel `intro` (ukuran, durasi, posisi)
 * dan fungsi `draw(t)` yang menggambar lewat objek `g`. Script berjalan di thread terpisah (sandbox:
 * tanpa io/os/java), hasil gambarnya direkam ke Picture lalu diputar di Canvas mana pun
 * (overlay layar atau frame video).
 */
final class IntroScript {
    private static final String TAG = "S404Intro";

    static final String DEFAULT_CODE = """
-- Intro Scripting 404 (Lua). Semua bagian bisa diubah.
-- Variabel: target, video, audio, res, fps, codec, bitrate, device, date, time
-- Menggambar dengan g.* (satuan dp). Lihat tombol "Panduan" untuk daftar lengkap.

local SPEED, GAP, START, HOLD = 24, 150, 420, 1800
local TXT, CYAN, RED = "#E5E9F0", "#67E8F9", "#FF3B5C"

local lines = {
  { '$ rec --target "' .. target .. '"', CYAN },
  { "> video  " .. video, TXT },
  { "> audio  " .. audio, TXT },
  { "● REC started", RED },
}

g.font("mono")
local starts, acc, widest = {}, START, 0
for i, l in ipairs(lines) do
  starts[i] = acc
  acc = acc + g.len(l[1]) * SPEED + GAP
  widest = math.max(widest, g.measure(l[1] .. "▌", 12.5, true))
end
local W = clamp(widest + 28, 270, 360)
local H = 59 + #lines * 20
local IN_MS = acc + HOLD

intro = { w = W, h = H, duration = IN_MS + 380, pos = "tr", from = "right", enter = 450, exit = 380 }

function draw(t)
  g.push()
  g.clip(0, 0, W, H, 14)
  g.color("#090D16F2"); g.rect(0, 0, W, H)
  g.color("#141A2A"); g.rect(0, 0, W, 34)
  g.color("#FF5F57"); g.circle(16, 17, 4)
  g.color("#FEBC2E"); g.circle(30, 17, 4)
  g.color("#28C840"); g.circle(44, 17, 4)
  g.font("mono")
  g.color("#9AA4B8"); g.text("scripting404 ~ rec", 60, 21, 11)
  g.color(255, 59, 92, 255 * (1 - 0.8 * pulse(t, 1100)))
  g.circle(W - 17, 17, 5)

  for i, l in ipairs(lines) do
    local s = l[1]
    local n = g.len(s)
    local rel = t - starts[i]
    local shown = ""
    if rel >= 0 then
      if rel / SPEED + 1 < n then
        shown = typewrite(s, rel, SPEED) .. "▌"
      elseif i == #lines then
        shown = s .. (blink(rel - n * SPEED, 420) and "▌" or " ")
      else
        shown = s
      end
    end
    g.color(l[2])
    g.text(shown, 14, 58.4 + (i - 1) * 20, 12.5, true)
  end

  g.color(RED); g.rect(0, H - 3, W * clamp(1 - t / IN_MS, 0, 1), 3)
  g.pop()
  g.color("#FF3B5C66"); g.frame(0.5, 0.5, W - 1, H - 1, 14, 1)
end
""";

    private static final String PRELUDE = """
function clamp(x, a, b) if x < a then return a elseif x > b then return b end return x end
function lerp(a, b, k) return a + (b - a) * k end
function ease_out(k) k = clamp(k, 0, 1); return 1 - (1 - k) * (1 - k) end
function ease_in(k) k = clamp(k, 0, 1); return k * k end
function ease_in_out(k) k = clamp(k, 0, 1); if k < 0.5 then return 2 * k * k end return 1 - 2 * (1 - k) * (1 - k) end
function ease_out_back(k) k = clamp(k, 0, 1) - 1; return k * k * (2.1 * k + 1.1) + 1 end
function pulse(t, period) local ph = (t % period) / (period / 2); if ph < 1 then return ph end return 2 - ph end
function blink(t, period) return math.floor(t / period) % 2 == 0 end
function map(x, a, b, c, d) return c + (d - c) * ((x - a) / (b - a)) end
function rnd(n) local x = math.sin(n * 12.9898 + 78.233) * 43758.5453; return x - math.floor(x) end
function ease_out_bounce(k)
  k = clamp(k, 0, 1)
  if k < 1 / 2.75 then return 7.5625 * k * k end
  if k < 2 / 2.75 then k = k - 1.5 / 2.75; return 7.5625 * k * k + 0.75 end
  if k < 2.5 / 2.75 then k = k - 2.25 / 2.75; return 7.5625 * k * k + 0.9375 end
  k = k - 2.625 / 2.75; return 7.5625 * k * k + 0.984375
end
function ease_out_elastic(k)
  k = clamp(k, 0, 1)
  if k == 0 or k == 1 then return k end
  return 2 ^ (-10 * k) * math.sin((k * 10 - 0.75) * (2 * math.pi / 3)) + 1
end
function hsv(h, s, v)
  h = (h % 360) / 60
  local i = math.floor(h)
  local f = h - i
  local p, q, u = v * (1 - s), v * (1 - s * f), v * (1 - s * (1 - f))
  if i == 0 then return v * 255, u * 255, p * 255 end
  if i == 1 then return q * 255, v * 255, p * 255 end
  if i == 2 then return p * 255, v * 255, u * 255 end
  if i == 3 then return p * 255, q * 255, v * 255 end
  if i == 4 then return u * 255, p * 255, v * 255 end
  return v * 255, p * 255, q * 255
end
function typewrite(s, t, speed) if t < 0 then return "" end return g.sub(s, math.floor(t / (speed or 24)) + 1) end
""";

    // ------------------------------------------------------------ properti hasil load
    final float d;
    final int cardW, cardH;
    final long totalMs;
    final int hAlign, vAlign;     // -1 kiri/atas, 0 tengah, 1 kanan/bawah
    final int dirX, dirY;         // arah masuk (0 = tanpa geser)
    final float marginPx, edgePx;
    private final long enterMs, exitMs;
    private final String loadError;

    private ExecutorService ex;
    private Globals globals;
    private LuaValue drawFn;
    private Gfx gfx;
    private volatile Picture front;
    private volatile String runError;
    private volatile boolean dead;
    private final AtomicBoolean busy = new AtomicBoolean();
    private volatile long busySince;

    // ------------------------------------------------------------ pembuatan
    static String code(Context c) {
        String s = Prefs.introCode(c);
        return s == null || s.trim().isEmpty() ? defaultCode(c) : s;
    }

    /** Kode bawaan: layar penuh (default) atau kartu kecil, sesuai pengaturan. */
    static String defaultCode(Context c) {
        return Prefs.introFull(c) ? IntroPresets.FULL_TERMINAL : DEFAULT_CODE;
    }

    /** Membuat intro dari kode; bila kode error, otomatis memakai kode bawaan dan mengisi loadError(). */
    static IntroScript create(String code, Map<String, String> vars, float density, int screenW, int screenH) {
        String err = null;
        if (code != null && !code.trim().isEmpty()) {
            try { return new IntroScript(code, vars, density, screenW, screenH, null); }
            catch (Throwable t) { err = message(t); Log.w(TAG, "Kode intro error: " + err); }
        }
        try { return new IntroScript(DEFAULT_CODE, vars, density, screenW, screenH, err); }
        catch (Throwable t) { throw new RuntimeException(t); }
    }

    String loadError() { return loadError; }
    String runError() { return runError; }

    static Map<String, String> sampleVars() {
        Map<String, String> m = new HashMap<>();
        m.put("target", "Roblox");
        m.put("app", "Roblox");
        m.put("video", "2400x1080 60fps HEVC");
        m.put("audio", "Roblox + Mikrofon ✓");
        m.put("res", "2400x1080");
        m.put("fps", "60");
        m.put("codec", "HEVC");
        m.put("bitrate", "16 Mbps");
        addCommon(m);
        return m;
    }

    static void addCommon(Map<String, String> m) {
        Date now = new Date();
        m.put("device", Build.MODEL == null ? "" : Build.MODEL);
        m.put("date", new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now));
        m.put("time", new SimpleDateFormat("HH:mm:ss", Locale.US).format(now));
    }

    private static String message(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null && c.getCause() != c) c = c.getCause();
        String m = c.getMessage();
        return m == null ? c.toString() : m;
    }

    private IntroScript(String code, Map<String, String> vars, float density, int sw, int sh, String prevErr) throws Exception {
        d = density;
        loadError = prevErr;
        ex = Executors.newSingleThreadExecutor(r -> {
            Thread th = new Thread(r, "s404-lua");
            th.setDaemon(true);
            th.setPriority(Thread.NORM_PRIORITY - 1);
            return th;
        });
        Callable<Object[]> job = () -> {
            Globals gl = new Globals();
            gl.load(new BaseLib());
            gl.load(new PackageLib());
            gl.load(new Bit32Lib());
            gl.load(new TableLib());
            gl.load(new StringLib());
            gl.load(new MathLib());
            LoadState.install(gl);
            LuaC.install(gl);
            gl.set("package", LuaValue.NIL);
            gl.set("require", LuaValue.NIL);
            gl.set("dofile", LuaValue.NIL);
            gl.set("loadfile", LuaValue.NIL);
            gfx = new Gfx();
            gl.set("g", gfx.table());
            LuaTable vt = new LuaTable();
            for (Map.Entry<String, String> e : vars.entrySet()) {
                LuaValue v = LuaValue.valueOf(e.getValue());
                vt.set(e.getKey(), v);
                if (gl.get(e.getKey()).isnil()) gl.set(e.getKey(), v);
            }
            gl.set("vars", vt);
            LuaTable scr = new LuaTable();
            scr.set("w", LuaValue.valueOf((double) (sw / density)));
            scr.set("h", LuaValue.valueOf((double) (sh / density)));
            gl.set("screen", scr);
            gl.load(PRELUDE, "prelude").call();
            gl.load(code, "intro").call();
            LuaValue f = gl.get("draw");
            if (!f.isfunction()) throw new IllegalStateException("fungsi draw(t) tidak ditemukan");
            LuaValue iv = gl.get("intro");
            if (!iv.istable()) throw new IllegalStateException("tabel intro = { w=..., h=..., duration=... } tidak ditemukan");
            globals = gl;
            drawFn = f;
            return new Object[]{
                    iv.get("w").optdouble(280), iv.get("h").optdouble(140), iv.get("duration").optdouble(3500),
                    iv.get("pos").optjstring("tr"), iv.get("from").optjstring(""),
                    iv.get("enter").optdouble(450), iv.get("exit").optdouble(380),
                    iv.get("margin").optdouble(10), iv.get("top").optdouble(40)};
        };
        Object[] cfg;
        try {
            cfg = ex.submit(job).get(1500, TimeUnit.MILLISECONDS);
        } catch (TimeoutException te) {
            ex.shutdownNow();
            throw new IllegalStateException("kode terlalu lama dijalankan (loop tak berhingga?)");
        } catch (ExecutionException ee) {
            ex.shutdownNow();
            throw new IllegalStateException(message(ee));
        }
        String pos0 = ((String) cfg[3]).toLowerCase(Locale.US);
        boolean full = pos0.startsWith("f");
        double sdw = sw / (double) density, sdh = sh / (double) density;
        double w = full ? sdw : clampD((Double) cfg[0], 20, Math.max(480, sdw));
        double h = full ? sdh : clampD((Double) cfg[1], 10, Math.max(640, sdh));
        cardW = (int) Math.ceil(w * d);
        cardH = (int) Math.ceil(h * d);
        enterMs = (long) clampD((Double) cfg[5], 0, 3000);
        exitMs = (long) clampD((Double) cfg[6], 0, 3000);
        totalMs = (long) clampD((Double) cfg[2], 500, 60000);
        String pos = full ? "cc" : pos0;
        if (pos.equals("c")) pos = "cc";
        if (pos.length() < 2) pos = "tr";
        char v = pos.charAt(0), hh = pos.charAt(1);
        vAlign = v == 'b' ? 1 : v == 'c' ? 0 : -1;
        hAlign = hh == 'l' ? -1 : hh == 'c' ? 0 : 1;
        String from = ((String) cfg[4]).toLowerCase(Locale.US);
        if (full && from.isEmpty()) from = "none";
        if (from.isEmpty()) from = (vAlign == 0 && hAlign == 0) ? "top" : (hAlign < 0 ? "left" : "right");
        dirX = from.equals("right") ? 1 : from.equals("left") ? -1 : 0;
        dirY = from.equals("bottom") ? 1 : from.equals("top") ? -1 : 0;
        marginPx = full ? 0f : (float) clampD((Double) cfg[7], 0, 200) * d;
        edgePx = full ? 0f : (float) clampD((Double) cfg[8], 0, 400) * d;
    }

    private static double clampD(double v, double lo, double hi) { return Math.max(lo, Math.min(hi, v)); }

    // ------------------------------------------------------------ animasi masuk / keluar (oleh host)
    /** 0 = di tempat, 1 = sepenuhnya di luar layar. */
    float slide(long t) {
        if (dirX == 0 && dirY == 0) return 0f;
        if (enterMs > 0 && t < enterMs) {
            float x = Math.max(0f, t / (float) enterMs) - 1f;
            return 1f - (x * x * (2.1f * x + 1.1f) + 1f);
        }
        if (exitMs > 0 && t >= totalMs - exitMs) return Math.min(1f, (t - (totalMs - exitMs)) / (float) exitMs);
        return 0f;
    }

    float alpha(long t) {
        if (enterMs > 0 && t < enterMs) return Math.max(0f, t / (float) enterMs);
        if (exitMs > 0 && t >= totalMs - exitMs) return Math.max(0f, 1f - (t - (totalMs - exitMs)) / (float) exitMs);
        return 1f;
    }

    // ------------------------------------------------------------ menggambar
    /** Menggambar frame terbaru yang sudah selesai dihitung script (script jalan di thread lain). */
    void draw(Canvas c, long t) {
        request(t);
        Picture p = front;
        if (p != null) c.drawPicture(p);
    }

    private void request(long t) {
        if (dead || ex == null) return;
        if (busy.compareAndSet(false, true)) {
            busySince = SystemClock.uptimeMillis();
            try {
                ex.execute(() -> {
                    try { render(t); } finally { busy.set(false); }
                });
            } catch (RejectedExecutionException e) {
                busy.set(false);
            }
        } else if (SystemClock.uptimeMillis() - busySince > 2000) {
            dead = true;
            runError = "draw() tidak selesai (loop tak berhingga?)";
            ex.shutdownNow();
        }
    }

    private void render(long t) {
        Picture pic = new Picture();
        Canvas cv = pic.beginRecording(cardW, cardH);
        boolean ok = false;
        try {
            cv.scale(d, d);
            gfx.begin(cv);
            drawFn.call(LuaValue.valueOf((double) t));
            ok = true;
        } catch (Throwable e) {
            runError = message(e);
            dead = true;
            Log.w(TAG, "draw error: " + runError);
        } finally {
            try { gfx.end(); } catch (Throwable ignored) { }
            pic.endRecording();
        }
        if (ok) front = pic;
    }

    /** Menjalankan draw() beberapa kali untuk mencari error. Mengembalikan pesan error atau null jika aman. */
    String test() {
        long[] ts = {0, totalMs / 2, Math.max(0, totalMs - 1)};
        for (long t : ts) {
            try {
                ex.submit(() -> render(t)).get(1500, TimeUnit.MILLISECONDS);
            } catch (TimeoutException te) {
                dead = true;
                ex.shutdownNow();
                return "draw() tidak selesai (loop tak berhingga?)";
            } catch (Exception e) {
                return message(e);
            }
            if (runError != null) return runError;
        }
        return null;
    }

    void close() {
        dead = true;
        try { if (ex != null) ex.shutdownNow(); } catch (Throwable ignored) { }
    }

    // ------------------------------------------------------------ API gambar untuk Lua
    private interface Fn { Varargs run(Varargs a); }

    private static void reg(LuaTable t, String name, Fn f) {
        t.set(name, new VarArgFunction() {
            public Varargs invoke(Varargs a) { return f.run(a); }
        });
    }

    private static int c255(double v) { return (int) Math.max(0, Math.min(255, Math.round(v))); }

    static int parseColor(String s) {
        String k = s.trim().toLowerCase(Locale.US);
        switch (k) {
            case "white": return 0xFFFFFFFF;
            case "black": return 0xFF000000;
            case "red": return 0xFFFF3B5C;
            case "green": return 0xFF4ADE80;
            case "blue": return 0xFF60A5FA;
            case "yellow": return 0xFFFEBC2E;
            case "orange": return 0xFFFB923C;
            case "pink": return 0xFFF472B6;
            case "cyan": return 0xFF67E8F9;
            case "gray": case "grey": case "dim": return 0xFF9AA4B8;
            case "transparent": return 0;
            default: break;
        }
        if (k.startsWith("#")) {
            String h = k.substring(1);
            try {
                if (h.length() == 3) h = "" + h.charAt(0) + h.charAt(0) + h.charAt(1) + h.charAt(1) + h.charAt(2) + h.charAt(2);
                if (h.length() == 6) return 0xFF000000 | (int) Long.parseLong(h, 16);
                if (h.length() == 8) {
                    int r = Integer.parseInt(h.substring(0, 2), 16), gg = Integer.parseInt(h.substring(2, 4), 16);
                    int b = Integer.parseInt(h.substring(4, 6), 16), a = Integer.parseInt(h.substring(6, 8), 16);
                    return Color.argb(a, r, gg, b);
                }
            } catch (NumberFormatException ignored) { }
        }
        throw new IllegalArgumentException("warna tidak valid: " + s);
    }

    private final class Gfx {
        Canvas cv;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();
        final Path gp = new Path();
        final RectF rf = new RectF();
        int col = 0xFFFFFFFF, saves;
        float alpha = 1f;
        Typeface face = Typeface.MONOSPACE;
        Shader shader;

        void begin(Canvas c) { cv = c; col = 0xFFFFFFFF; alpha = 1f; face = Typeface.MONOSPACE; shader = null; saves = 0; }

        void end() { while (saves-- > 0) cv.restore(); }

        Paint paint(boolean fill, float sw) {
            p.reset();
            p.setAntiAlias(true);
            p.setStyle(fill ? Paint.Style.FILL : Paint.Style.STROKE);
            p.setStrokeWidth(sw);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(col);
            p.setAlpha(Math.round(Color.alpha(col) * alpha));
            if (shader != null) p.setShader(shader);
            return p;
        }

        float f(Varargs a, int i) { return (float) a.checkdouble(i); }
        float f(Varargs a, int i, double def) { return (float) a.optdouble(i, def); }

        LuaTable table() {
            LuaTable t = new LuaTable();
            reg(t, "color", a -> {
                if (a.narg() >= 3) col = Color.argb(c255(a.optdouble(4, 255)), c255(a.checkdouble(1)), c255(a.checkdouble(2)), c255(a.checkdouble(3)));
                else col = parseColor(a.checkjstring(1));
                return LuaValue.NONE;
            });
            reg(t, "alpha", a -> { alpha = (float) Math.max(0, Math.min(1, a.checkdouble(1))); return LuaValue.NONE; });
            reg(t, "font", a -> {
                String n = a.optjstring(1, "mono").toLowerCase(Locale.US);
                face = n.equals("sans") ? Typeface.SANS_SERIF : n.equals("serif") ? Typeface.SERIF : Typeface.MONOSPACE;
                return LuaValue.NONE;
            });
            reg(t, "rect", a -> {
                rf.set(f(a, 1), f(a, 2), f(a, 1) + f(a, 3), f(a, 2) + f(a, 4));
                float r = f(a, 5, 0);
                if (r > 0) cv.drawRoundRect(rf, r, r, paint(true, 0)); else cv.drawRect(rf, paint(true, 0));
                return LuaValue.NONE;
            });
            reg(t, "frame", a -> {
                rf.set(f(a, 1), f(a, 2), f(a, 1) + f(a, 3), f(a, 2) + f(a, 4));
                float r = f(a, 5, 0), sw = f(a, 6, 1);
                if (r > 0) cv.drawRoundRect(rf, r, r, paint(false, sw)); else cv.drawRect(rf, paint(false, sw));
                return LuaValue.NONE;
            });
            reg(t, "circle", a -> { cv.drawCircle(f(a, 1), f(a, 2), f(a, 3), paint(true, 0)); return LuaValue.NONE; });
            reg(t, "oval", a -> {
                rf.set(f(a, 1), f(a, 2), f(a, 1) + f(a, 3), f(a, 2) + f(a, 4));
                cv.drawOval(rf, paint(true, 0));
                return LuaValue.NONE;
            });
            reg(t, "oframe", a -> {
                rf.set(f(a, 1), f(a, 2), f(a, 1) + f(a, 3), f(a, 2) + f(a, 4));
                cv.drawOval(rf, paint(false, f(a, 5, 1)));
                return LuaValue.NONE;
            });
            reg(t, "radial", a -> {
                if (a.narg() < 5) { shader = null; return LuaValue.NONE; }
                shader = new RadialGradient(f(a, 1), f(a, 2), Math.max(0.01f, f(a, 3)), parseColor(a.checkjstring(4)), parseColor(a.checkjstring(5)), Shader.TileMode.CLAMP);
                return LuaValue.NONE;
            });
            reg(t, "pbegin", a -> { gp.reset(); gp.moveTo(f(a, 1), f(a, 2)); return LuaValue.NONE; });
            reg(t, "pline", a -> { gp.lineTo(f(a, 1), f(a, 2)); return LuaValue.NONE; });
            reg(t, "pquad", a -> { gp.quadTo(f(a, 1), f(a, 2), f(a, 3), f(a, 4)); return LuaValue.NONE; });
            reg(t, "pcubic", a -> { gp.cubicTo(f(a, 1), f(a, 2), f(a, 3), f(a, 4), f(a, 5), f(a, 6)); return LuaValue.NONE; });
            reg(t, "pclose", a -> { gp.close(); return LuaValue.NONE; });
            reg(t, "pfill", a -> { cv.drawPath(gp, paint(true, 0)); return LuaValue.NONE; });
            reg(t, "pstroke", a -> { cv.drawPath(gp, paint(false, f(a, 1, 1))); return LuaValue.NONE; });
            reg(t, "ring", a -> { cv.drawCircle(f(a, 1), f(a, 2), f(a, 3), paint(false, f(a, 4, 1))); return LuaValue.NONE; });
            reg(t, "line", a -> { cv.drawLine(f(a, 1), f(a, 2), f(a, 3), f(a, 4), paint(false, f(a, 5, 1))); return LuaValue.NONE; });
            reg(t, "arc", a -> {
                float x = f(a, 1), y = f(a, 2), r = f(a, 3);
                rf.set(x - r, y - r, x + r, y + r);
                cv.drawArc(rf, f(a, 4), f(a, 5), false, paint(false, f(a, 6, 1)));
                return LuaValue.NONE;
            });
            reg(t, "poly", a -> {
                int n = a.narg() / 2;
                if (n < 3) return LuaValue.NONE;
                path.reset();
                path.moveTo(f(a, 1), f(a, 2));
                for (int i = 1; i < n; i++) path.lineTo(f(a, 1 + 2 * i), f(a, 2 + 2 * i));
                path.close();
                cv.drawPath(path, paint(true, 0));
                return LuaValue.NONE;
            });
            reg(t, "text", a -> {
                String s = a.checkjstring(1);
                Paint q = paint(true, 0);
                q.setTypeface(Typeface.create(face, a.optboolean(5, false) ? Typeface.BOLD : Typeface.NORMAL));
                q.setTextSize(f(a, 4, 12));
                String al = a.optjstring(6, "l");
                q.setTextAlign(al.equals("c") ? Paint.Align.CENTER : al.equals("r") ? Paint.Align.RIGHT : Paint.Align.LEFT);
                cv.drawText(s, f(a, 2), f(a, 3), q);
                return LuaValue.NONE;
            });
            reg(t, "measure", a -> {
                Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
                q.setTypeface(Typeface.create(face, a.optboolean(3, false) ? Typeface.BOLD : Typeface.NORMAL));
                q.setTextSize(f(a, 2, 12) * 8f);
                return LuaValue.valueOf((double) (q.measureText(a.checkjstring(1)) / 8f));
            });
            reg(t, "clip", a -> {
                float r = f(a, 5, 0);
                rf.set(f(a, 1), f(a, 2), f(a, 1) + f(a, 3), f(a, 2) + f(a, 4));
                if (r > 0) { path.reset(); path.addRoundRect(rf, r, r, Path.Direction.CW); cv.clipPath(path); }
                else cv.clipRect(rf);
                return LuaValue.NONE;
            });
            reg(t, "push", a -> { cv.save(); saves++; return LuaValue.NONE; });
            reg(t, "pop", a -> { if (saves > 0) { cv.restore(); saves--; } return LuaValue.NONE; });
            reg(t, "move", a -> { cv.translate(f(a, 1), f(a, 2)); return LuaValue.NONE; });
            reg(t, "rotate", a -> { cv.rotate(f(a, 1), f(a, 2, 0), f(a, 3, 0)); return LuaValue.NONE; });
            reg(t, "zoom", a -> { float sx = f(a, 1); cv.scale(sx, f(a, 2, sx)); return LuaValue.NONE; });
            reg(t, "gradient", a -> {
                if (a.narg() < 6) { shader = null; return LuaValue.NONE; }
                shader = new LinearGradient(f(a, 1), f(a, 2), f(a, 3), f(a, 4), parseColor(a.checkjstring(5)), parseColor(a.checkjstring(6)), Shader.TileMode.CLAMP);
                return LuaValue.NONE;
            });
            reg(t, "len", a -> { String s = a.checkjstring(1); return LuaValue.valueOf(s.codePointCount(0, s.length())); });
            reg(t, "sub", a -> {
                String s = a.checkjstring(1);
                int len = s.codePointCount(0, s.length());
                int n = (int) Math.max(0, Math.min(len, a.checkdouble(2)));
                return LuaValue.valueOf(s.substring(0, s.offsetByCodePoints(0, n)));
            });
            reg(t, "log", a -> { Log.i(TAG, a.arg1().tojstring()); return LuaValue.NONE; });
            return t;
        }
    }
}
