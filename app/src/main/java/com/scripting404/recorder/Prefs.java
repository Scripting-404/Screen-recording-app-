package com.scripting404.recorder;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.DocumentsContract;

final class Prefs {
    static SharedPreferences sp(Context c) { return c.getSharedPreferences("s404", Context.MODE_PRIVATE); }
    static String target(Context c) { return sp(c).getString("target", ""); }
    static int res(Context c) { return sp(c).getInt("res", 0); }        // 0 = asli, selain itu sisi pendek maksimum
    static int fps(Context c) { return sp(c).getInt("fps", 60); }
    static int vbr(Context c) { return sp(c).getInt("vbr", 16); }       // Mbps
    static boolean hevc(Context c) { return sp(c).getInt("codec", 1) == 1; }
    static int abr(Context c) { return sp(c).getInt("abr", 192); }      // kbps
    static boolean audio(Context c) { return sp(c).getBoolean("audio", true); }
    static boolean hideBtn(Context c) { return sp(c).getBoolean("hideBtn", false); }
    static int scope(Context c) { return sp(c).getInt("scope", 1); }  // 1 = satu aplikasi, 0 = seluruh layar
    static int dock(Context c) { return sp(c).getInt("dock", 3000); }  // ms, 0 = mati
    static boolean autoDetect(Context c) { return sp(c).getBoolean("autoDetect", false); }

    // ---- mode audio: 0 aplikasi, 1 mikrofon, 2 aplikasi+mikrofon, 3 sistem, 4 sistem+mikrofon
    static int amode(Context c) { return sp(c).getInt("amode", 0); }
    static boolean modeUsesMic(int m) { return m == 1 || m == 2 || m == 4; }
    static boolean modeUsesPlayback(int m) { return m == 0 || m == 2 || m == 3 || m == 4; }
    static int micGain(Context c) { return sp(c).getInt("micGain", 100); }   // persen

    // ---- intro
    static boolean introOn(Context c) { return sp(c).getBoolean("introOn", true); }
    static boolean introFull(Context c) { return sp(c).getBoolean("introFull", true); }
    static boolean introVideo(Context c) { return sp(c).getBoolean("introVideo", true); }
    static String introCode(Context c) { return sp(c).getString("introCode", ""); }  // kosong = kode bawaan (Lua)

    // ---- lokasi simpan: 0 = galeri (MediaStore), 1 = folder pilihan (SAF)
    static int saveMode(Context c) { return sp(c).getInt("saveMode", 0); }
    static int saveBase(Context c) { return sp(c).getInt("saveBase", 0); }  // 0 = Movies, 1 = DCIM
    static String saveFolder(Context c) {
        String s = sp(c).getString("saveFolder", "Scripting404");
        s = s == null ? "" : s.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (s.length() > 60) s = s.substring(0, 60);
        return s.isEmpty() ? "Scripting404" : s;
    }
    static String galleryPath(Context c) { return (saveBase(c) == 1 ? "DCIM" : "Movies") + "/" + saveFolder(c); }
    static String safTree(Context c) { return sp(c).getString("safTree", ""); }
    static String safDir(Context c) { return sp(c).getString("safDir", ""); }

    /** Label ramah untuk folder SAF, mis. "Internal/Movies/Rekaman" atau "SD 1A2B-3C4D/Rekaman". */
    static String safLabel(Context c) {
        String s = safDir(c);
        if (s.isEmpty()) return "";
        try {
            String id = DocumentsContract.getDocumentId(Uri.parse(s));
            int i = id.indexOf(':');
            String vol = i < 0 ? id : id.substring(0, i);
            String rel = i < 0 ? "" : id.substring(i + 1);
            String v = "primary".equals(vol) ? "Internal" : "SD " + vol;
            return rel.isEmpty() ? v : v + "/" + rel;
        } catch (Throwable t) { return s; }
    }
}
