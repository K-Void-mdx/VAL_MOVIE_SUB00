package com.kvoid.valmoviesub;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Thumbs {

    public interface Cb {
        void done(Bitmap b);
    }

    private static final ExecutorService EX = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE =
            new LruCache<String, Bitmap>(24 * 1024 * 1024) {
                @Override
                protected int sizeOf(String key, Bitmap b) {
                    return b.getByteCount();
                }
            };

    public static void load(Context c, Uri uri, long timeUs, int w, int h, Cb cb) {
        if (uri == null) {
            cb.done(null);
            return;
        }
        final String key = uri + "@" + w + "x" + h;
        Bitmap hit = CACHE.get(key);
        if (hit != null) {
            cb.done(hit);
            return;
        }
        final Context app = c.getApplicationContext();
        EX.execute(() -> {
            Bitmap raw = null;
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            try {
                r.setDataSource(app, uri);
                raw = r.getFrameAtTime(Math.max(0L, timeUs),
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            } catch (Throwable ignored) {
            } finally {
                try {
                    r.release();
                } catch (Throwable ignored) {
                }
            }
            final Bitmap out = raw == null ? null : Bitmap.createScaledBitmap(raw, w, h, true);
            if (out != null) CACHE.put(key, out);
            MAIN.post(() -> cb.done(out));
        });
    }
}
