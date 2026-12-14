package com.scripting404.recorder;

import android.content.Context;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Isi intro hasil parsing "kode intro" yang bisa diubah pengguna. */
final class IntroSpec {
    static final String DEFAULT =
            "#title scripting404 ~ rec\n"
                    + "#hold 1800\n"
                    + "#speed 24\n"
                    + "#pos tr\n"
                    + "[cyan]$ rec --target \"{target}\"\n"
                    + "> video  {video}\n"
                    + "> audio  {audio}\n"
                    + "[red]● REC started\n";

    static final class Line {
        final String text;
        final int color;
        Line(String t, int c) { text = t; color = c; }
    }

    static final int WHITE = 0xFFE5E9F0;

    String title = "scripting404 ~ rec";
    int holdMs = 1800;
    int speedMs = 24;
    String pos = "tr"; // tl, tr, bl, br, c
    final List<Line> lines = new ArrayList<>();

    static String script(Context c) {
        String s = Prefs.introScript(c);
        return s == null || s.trim().isEmpty() ? DEFAULT : s;
    }

    static Map<String, String> sampleVars(Context c) {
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

    static int color(String n) {
        String k = n.toLowerCase(Locale.US);
        switch (k) {
            case "cyan": return 0xFF67E8F9;
            case "white": return WHITE;
            case "red": return 0xFFFF3B5C;
            case "green": return 0xFF4ADE80;
            case "yellow": return 0xFFFEBC2E;
            case "orange": return 0xFFFB923C;
            case "blue": return 0xFF60A5FA;
            case "pink": return 0xFFF472B6;
            case "dim": case "gray": case "grey": return 0xFF9AA4B8;
            default: break;
        }
        if (k.length() == 7 && k.charAt(0) == '#') {
            try { return 0xFF000000 | (int) Long.parseLong(k.substring(1), 16); } catch (NumberFormatException ignored) { }
        }
        return 0;
    }

    static IntroSpec parse(String script, Map<String, String> vars) {
        IntroSpec s = new IntroSpec();
        s.fill(script, vars);
        if (s.lines.isEmpty()) { s.title = "scripting404 ~ rec"; s.fill(DEFAULT, vars); }
        return s;
    }

    private void fill(String script, Map<String, String> vars) {
        if (script == null) return;
        for (String raw : script.split("\r?\n", -1)) {
            String ln = raw;
            if (ln.startsWith("#")) {
                String low = ln.toLowerCase(Locale.US);
                if (low.startsWith("#title")) { title = sub(ln.length() > 6 ? ln.substring(6).trim() : "", vars); continue; }
                if (low.startsWith("#hold")) { holdMs = clamp(num(ln.substring(5), holdMs), 500, 10000); continue; }
                if (low.startsWith("#speed")) { speedMs = clamp(num(ln.substring(6), speedMs), 5, 120); continue; }
                if (low.startsWith("#pos")) {
                    String v = ln.substring(4).trim().toLowerCase(Locale.US);
                    if (v.equals("tl") || v.equals("tr") || v.equals("bl") || v.equals("br") || v.equals("c")) pos = v;
                    continue;
                }
                // "#RRGGBB" di awal baris bukan perintah: biarkan jadi teks biasa
            }
            int col = WHITE;
            if (ln.startsWith("[")) {
                int e = ln.indexOf(']');
                if (e > 1) {
                    int c = color(ln.substring(1, e));
                    if (c != 0) { col = c; ln = ln.substring(e + 1); }
                }
            }
            if (lines.size() >= 10) break;
            ln = sub(ln, vars);
            if (ln.length() > 90) ln = ln.substring(0, 90);
            lines.add(new Line(ln, col));
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).text.trim().isEmpty()) lines.remove(lines.size() - 1);
    }

    private static String sub(String s, Map<String, String> vars) {
        if (vars == null || s.indexOf('{') < 0) return s;
        for (Map.Entry<String, String> e : vars.entrySet()) s = s.replace("{" + e.getKey() + "}", e.getValue());
        return s;
    }

    private static int num(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return def; }
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
