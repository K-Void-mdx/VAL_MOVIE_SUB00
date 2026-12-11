package com.kvoid.valmoviesub;

import android.content.Context;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Subs {

    private static final Pattern TS =
            Pattern.compile("(\\d{2}):(\\d{2}):(\\d{2})[,.](\\d{3})");

    public static Uri shiftedSrt(Context c, Uri src, long offsetMs) {
        try {
            String text;
            try (InputStream in = c.getContentResolver().openInputStream(src)) {
                if (in == null) return null;
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                text = bo.toString("UTF-8");
            }
            Matcher m = TS.matcher(text);
            StringBuilder sb = new StringBuilder();
            int last = 0;
            while (m.find()) {
                sb.append(text, last, m.start());
                long t = toMs(m.group(1), m.group(2), m.group(3), m.group(4));
                t = Math.max(0L, t + offsetMs);
                sb.append(format(t));
                last = m.end();
            }
            sb.append(text.substring(last));

            File f = new File(c.getCacheDir(),
                    "sub_" + Math.abs(src.toString().hashCode()) + "_" + offsetMs + ".srt");
            try (Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8")) {
                w.write(sb.toString());
            }
            return Uri.fromFile(f);
        } catch (Exception e) {
            return null;
        }
    }

    private static long toMs(String h, String m, String s, String ms) {
        return ((Long.parseLong(h) * 3600L
                + Long.parseLong(m) * 60L
                + Long.parseLong(s)) * 1000L) + Long.parseLong(ms);
    }

    private static String format(long t) {
        long h = t / 3600000L;
        long m = (t % 3600000L) / 60000L;
        long s = (t % 60000L) / 1000L;
        long ms = t % 1000L;
        return String.format("%02d:%02d:%02d,%03d", h, m, s, ms);
    }
}
