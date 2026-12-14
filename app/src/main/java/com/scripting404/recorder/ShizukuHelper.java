package com.scripting404.recorder;

import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import rikka.shizuku.Shizuku;

final class ShizukuHelper {
    static boolean available() {
        try { return Shizuku.pingBinder(); } catch (Throwable t) { return false; }
    }

    static boolean granted() {
        try {
            return available() && !Shizuku.isPreV11()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) { return false; }
    }

    static void request(int code) {
        try { Shizuku.requestPermission(code); } catch (Throwable ignored) { }
    }

    /** Jalankan perintah shell lewat Shizuku. Jangan panggil dari main thread. */
    static String exec(String cmd) {
        try {
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            Process p = (Process) m.invoke(null, new String[]{"sh", "-c", cmd}, null, null);
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line).append('\n');
            }
            p.waitFor();
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /** Paket aplikasi yang sedang di layar (butuh izin Shizuku). */
    static String topPackage() {
        String out = exec("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -n 2");
        if (out == null) return null;
        Matcher m = Pattern.compile("\\bu\\d+ ([\\w.]+)/").matcher(out);
        return m.find() ? m.group(1) : null;
    }

    /** Beri izin otomatis + kecualikan dari hemat baterai. */
    static boolean autoSetup(String pkg) {
        String cmd = "pm grant " + pkg + " android.permission.POST_NOTIFICATIONS;"
                + "pm grant " + pkg + " android.permission.RECORD_AUDIO;"
                + "appops set " + pkg + " SYSTEM_ALERT_WINDOW allow;"
                + "appops set " + pkg + " PROJECT_MEDIA allow;"
                + "cmd deviceidle whitelist +" + pkg + ";echo done";
        String out = exec(cmd);
        return out != null && out.contains("done");
    }
}
