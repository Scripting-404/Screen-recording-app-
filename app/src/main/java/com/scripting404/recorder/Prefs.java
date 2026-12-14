package com.scripting404.recorder;

import android.content.Context;
import android.content.SharedPreferences;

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
}
