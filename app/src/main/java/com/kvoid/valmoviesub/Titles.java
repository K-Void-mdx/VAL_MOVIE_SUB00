package com.kvoid.valmoviesub;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

public class Titles {

    private static Map<String, String> map;

    private static synchronized void load(Context c) {
        if (map != null) return;
        Map<String, String> m = new HashMap<>();
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(c.getAssets().open("titles.tsv")))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.isEmpty() && line.charAt(0) == '\ufeff') line = line.substring(1);
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] p = line.split("\t");
                if (p.length >= 4) {
                    m.put(key(p[0], p[1], p[2]), p[3]);
                }
            }
        } catch (Exception ignored) {
        }
        map = m;
    }

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase().replaceAll("[^a-z0-9]", "");
    }

    private static String key(String show, String s, String n) {
        return norm(show) + "|" + s + "|" + n;
    }

    public static String get(Context c, String show, int season, int number) {
        if (season < 0 || number < 0) return null;
        load(c);
        return map.get(key(show, String.valueOf(season), String.valueOf(number)));
    }
}
