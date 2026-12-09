package com.kvoid.valmoviesub;

import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import java.util.Collections;

public class PlayerActivity extends AppCompatActivity {

    private static final long SEEK_MS = 10000L;
    private static final long DOUBLE_TAP_MS = 280L;

    private ExoPlayer player;
    private PlayerView playerView;
    private TextView hint;
    private ImageButton subBtn;
    private AudioManager audio;
    private Uri video;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean controllerVisible = true;
    private final Runnable singleTap = () -> {
        if (controllerVisible) playerView.hideController();
        else playerView.showController();
    };
    private final Runnable hideHint = () -> {
        if (hint != null) hint.setVisibility(View.GONE);
    };

    private boolean subsOn = true;
    private float touchSlop;
    private float downX, downY;
    private boolean moved;
    private int mode; // 0 none, 1 brightness, 2 volume, 3 horizontal
    private float startBrightness;
    private int startVolume, maxVolume;
    private long lastTapAt;
    private float lastTapX, lastTapY;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);
        enterImmersive();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        video = getIntent().getData();
        if (video == null) {
            finish();
            return;
        }

        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        touchSlop = 16f * getResources().getDisplayMetrics().density;
        hint = findViewById(R.id.gesture_hint);
        subBtn = findViewById(R.id.sub_btn);

        playerView = findViewById(R.id.player_view);
        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        playerView.setKeepScreenOn(true);
        playerView.setControllerVisibilityListener(
                (PlayerView.ControllerVisibilityListener) visibility ->
                        controllerVisible = visibility == View.VISIBLE);
        playerView.setOnTouchListener(this::onPlayerTouch);

        subBtn.setOnClickListener(v -> toggleSubs());
        findViewById(R.id.rotate_btn).setOnClickListener(v -> toggleRotate());

        MediaItem.Builder mb = new MediaItem.Builder().setUri(video);
        String sub = getIntent().getStringExtra("sub");
        if (sub != null) {
            String mime = getIntent().getStringExtra("sub_mime");
            if (mime == null) mime = "application/x-subrip";
            MediaItem.SubtitleConfiguration sc =
                    new MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub))
                            .setMimeType(mime)
                            .setLanguage("en")
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build();
            mb.setSubtitleConfigurations(Collections.singletonList(sc));
        }
        player.setMediaItem(mb.build());
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED && video != null) {
                    long d = player.getDuration();
                    if (d > 0) Progress.save(PlayerActivity.this, video, d, d);
                }
            }
        });
        player.prepare();

        long saved = Progress.pos(this, video);
        if (saved > 5000L) player.seekTo(saved);
        player.play();

        String title = getIntent().getStringExtra("title");
        if (title != null) setTitle(title);

        showHint("Tap: controls | Double-tap sides: 10s | Swipe sides: bright / vol", 2800);
    }

    private void enterImmersive() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat wic =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (wic != null) {
            wic.hide(WindowInsetsCompat.Type.systemBars());
            wic.setSystemBarsBehavior(
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    private boolean onPlayerTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                moved = false;
                mode = 0;
                startBrightness = currentBrightness();
                startVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                maxVolume = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = Math.abs(e.getX() - downX);
                float dy = Math.abs(e.getY() - downY);
                if (!moved && (dx > touchSlop || dy > touchSlop)) {
                    moved = true;
                    if (dy >= dx) {
                        mode = e.getX() < v.getWidth() / 2f ? 1 : 2;
                    } else {
                        mode = 3;
                    }
                }
                if (mode == 1 || mode == 2) {
                    float height = Math.max(1f, v.getHeight() * 0.6f);
                    float frac = (downY - e.getY()) / height;
                    if (mode == 1) {
                        float b = Math.max(0.02f, Math.min(1f, startBrightness + frac));
                        applyBrightness(b);
                        showHint("Brightness " + Math.round(b * 100) + "%");
                    } else {
                        int vol = Math.round(startVolume + frac * maxVolume);
                        vol = Math.max(0, Math.min(maxVolume, vol));
                        if (vol != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) {
                            audio.setStreamVolume(AudioManager.STREAM_MUSIC, vol, 0);
                        }
                        showHint("Volume " + vol + "/" + maxVolume);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (!moved) {
                    long now = SystemClock.uptimeMillis();
                    float x = e.getX(), y = e.getY();
                    boolean dbl = now - lastTapAt < DOUBLE_TAP_MS
                            && Math.abs(x - lastTapX) < touchSlop * 2
                            && Math.abs(y - lastTapY) < touchSlop * 2;
                    ui.removeCallbacks(singleTap);
                    if (dbl) {
                        lastTapAt = 0;
                        if (x < v.getWidth() / 2f) seekBy(-SEEK_MS, true);
                        else seekBy(SEEK_MS, false);
                    } else {
                        lastTapAt = now;
                        lastTapX = x;
                        lastTapY = y;
                        ui.postDelayed(singleTap, DOUBLE_TAP_MS);
                    }
                }
                return true;
            }
        }
        return false;
    }

    private void seekBy(long delta, boolean back) {
        long pos = player.getCurrentPosition() + delta;
        long dur = player.getDuration();
        if (pos < 0) pos = 0;
        if (dur > 0 && pos > dur) pos = dur;
        player.seekTo(pos);
        showHint(back ? "\u23EA 10s" : "10s \u23E9");
    }

    private float currentBrightness() {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        if (lp.screenBrightness >= 0f) return lp.screenBrightness;
        try {
            int v = Settings.System.getInt(
                    getContentResolver(), Settings.System.SCREEN_BRIGHTNESS);
            return Math.max(0.02f, Math.min(1f, v / 255f));
        } catch (Exception e) {
            return 0.5f;
        }
    }

    private void applyBrightness(float b) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = Math.max(0.02f, Math.min(1f, b));
        getWindow().setAttributes(lp);
    }

    private void toggleSubs() {
        subsOn = !subsOn;
        player.setTrackSelectionParameters(
                player.getTrackSelectionParameters().buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subsOn).build());
        subBtn.setImageResource(subsOn ? R.drawable.ic_sub_on : R.drawable.ic_sub_off);
        showHint(subsOn ? "Subtitles on" : "Subtitles off");
    }

    private void toggleRotate() {
        int o = getResources().getConfiguration().orientation;
        if (o == Configuration.ORIENTATION_LANDSCAPE) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }
    }

    private void showHint(String text) {
        showHint(text, 900);
    }

    private void showHint(String text, long ms) {
        if (hint == null) return;
        hint.setText(text);
        hint.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hideHint);
        ui.postDelayed(hideHint, ms);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        enterImmersive();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player != null && video != null) {
            long p = player.getCurrentPosition();
            long d = player.getDuration();
            if (d > 0) {
                long store = (p >= d - 3000) ? d : p;
                Progress.save(this, video, store, d);
            }
            player.pause();
        }
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
        if (player != null) {
            player.release();
            player = null;
        }
    }
}
