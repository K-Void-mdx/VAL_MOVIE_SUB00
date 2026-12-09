package com.kvoid.valmoviesub;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

public class Progress {

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("val", Context.MODE_PRIVATE);
    }

    private static String k(Uri u) {
        return "pr:" + u.toString();
    }

    public static void save(Context c, Uri u, long pos, long dur) {
        if (u == null || dur <= 0) return;
        if (pos < 0) pos = 0;
        if (pos > dur) pos = dur;
        prefs(c).edit()
                .putLong(k(u), pos)
                .putLong(k(u) + ":d", dur)
                .apply();
    }

    public static boolean opened(Context c, Uri u) {
        return u != null && prefs(c).contains(k(u));
    }

    public static long pos(Context c, Uri u) {
        return u == null ? -1 : prefs(c).getLong(k(u), -1);
    }

    public static long dur(Context c, Uri u) {
        return u == null ? -1 : prefs(c).getLong(k(u) + ":d", -1);
    }

    public static int percent(Context c, Uri u) {
        if (!opened(c, u)) return -1;
        long p = pos(c, u);
        long d = dur(c, u);
        if (d <= 0) return 0;
        int pc = (int) Math.round(p * 100.0 / d);
        if (pc >= 92) pc = 100;
        return Math.max(0, Math.min(100, pc));
    }

    public static void clear(Context c, Uri u) {
        if (u == null) return;
        prefs(c).edit().remove(k(u)).remove(k(u) + ":d").apply();
    }
}
