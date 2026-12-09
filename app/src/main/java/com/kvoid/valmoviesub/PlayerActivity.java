package com.kvoid.valmoviesub;

import android.content.SharedPreferences;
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
import android.widget.SeekBar;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PlayerActivity extends AppCompatActivity {

    private static final long DOUBLE_TAP_MS = 280L;
    private static final long ADVANCE_WINDOW_MS = 20000L;
    private static final long CONTROLS_TIMEOUT_MS = 3000L;

    private ExoPlayer player;
    private PlayerView playerView;
    private TextView hint;
    private ImageButton subBtn;
    private AudioManager audio;
    private Uri video;

    private View controls;
    private TextView ctrlTitle;
    private TextView timeCur;
    private TextView timeDur;
    private SeekBar seekBar;
    private ImageButton btnPlay;
    private boolean dragging;

    private final List<Episode> playlist = new ArrayList<>();
    private int index = 0;
    private String showTitle = "";
    private int seekSeconds = 10;
    private boolean autoPlayNext = true;

    private View upNext;
    private TextView upNextText;
    private boolean upNextShown;
    private boolean advanceCancelled;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable singleTap = () -> {
        if (controls == null) return;
        if (controls.getVisibility() == View.VISIBLE) hideControls();
        else showControls();
    };
    private final Runnable hideHint = () -> {
        if (hint != null) hint.setVisibility(View.GONE);
    };
    private final Runnable autoHide = this::hideControls;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                if (controls != null && controls.getVisibility() == View.VISIBLE) {
                    updateProgressUi();
                }
                if (player != null && !advanceCancelled && autoPlayNext
                        && hasNext() && player.isPlaying()) {
                    long d = player.getDuration();
                    long p = player.getCurrentPosition();
                    if (d > 0) {
                        long rem = d - p;
                        if (rem <= ADVANCE_WINDOW_MS) {
                            if (!upNextShown) {
                                upNextShown = true;
                                if (upNext != null) upNext.setVisibility(View.VISIBLE);
                            }
                            int secs = (int) Math.max(0, (rem + 999) / 1000);
                            if (upNextText != null) {
                                upNextText.setText("Up next: " + nextName()
                                        + "\nAuto-playing in " + secs + "s");
                            }
                            if (rem <= 800) {
                                playNext();
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            ui.postDelayed(this, 500);
        }
    };

    private boolean subsOn = true;
    private float touchSlop;
    private float downX, downY;
    private boolean moved;
    private int mode;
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

        readSettings();

        video = getIntent().getData();
        if (video == null) {
            finish();
            return;
        }

        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        touchSlop = 16f * getResources().getDisplayMetrics().density;
        hint = findViewById(R.id.gesture_hint);
        subBtn = findViewById(R.id.sub_btn);

        controls = findViewById(R.id.controls);
        ctrlTitle = findViewById(R.id.ctrl_title);
        timeCur = findViewById(R.id.time_cur);
        timeDur = findViewById(R.id.time_dur);
        seekBar = findViewById(R.id.seek);
        btnPlay = findViewById(R.id.btn_play);
        ImageButton btnRewind = findViewById(R.id.btn_rewind);
        ImageButton btnForward = findViewById(R.id.btn_forward);

        upNext = findViewById(R.id.up_next);
        upNextText = findViewById(R.id.up_next_text);

        playerView = findViewById(R.id.player_view);
        playerView.setUseController(false);
        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        playerView.setKeepScreenOn(true);
        playerView.setOnTouchListener(this::onPlayerTouch);

        subBtn.setOnClickListener(v -> toggleSubs());
        findViewById(R.id.rotate_btn).setOnClickListener(v -> toggleRotate());
        findViewById(R.id.up_next_play).setOnClickListener(v -> playNext());
        findViewById(R.id.up_next_cancel).setOnClickListener(v -> {
            advanceCancelled = true;
            hideUpNext();
        });

        btnPlay.setOnClickListener(v -> {
            if (player == null) return;
            if (player.isPlaying()) player.pause();
            else player.play();
            showControls();
        });
        btnRewind.setOnClickListener(v -> {
            seekBy(-seekSeconds * 1000L, true);
            showControls();
        });
        btnForward.setOnClickListener(v -> {
            seekBy(seekSeconds * 1000L, false);
            showControls();
        });

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && timeCur != null) timeCur.setText(fmt(progress * 1000L));
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
                dragging = true;
                ui.removeCallbacks(autoHide);
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                dragging = false;
                if (player != null) player.seekTo(sb.getProgress() * 1000L);
                showControls();
            }
        });

        buildPlaylist();

        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_ENDED) onEnded();
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                updatePlayIcon();
            }
        });

        playCurrent();
        showControls();
    }

    private void readSettings() {
        SharedPreferences sp = getSharedPreferences("val", MODE_PRIVATE);
        autoPlayNext = sp.getBoolean("autoplay", true);
        seekSeconds = sp.getInt("seek", 10);
        if (seekSeconds <= 0) seekSeconds = 10;
    }

    private void buildPlaylist() {
        playlist.clear();
        index = 0;
        showTitle = "";
        int si = getIntent().getIntExtra("show_index", -1);
        int ei = getIntent().getIntExtra("ep_index", -1);
        if (si >= 0 && si < Repo.shows.size()) {
            Show s = Repo.shows.get(si);
            if (!s.episodes.isEmpty()) {
                playlist.addAll(s.episodes);
                showTitle = s.title;
                index = ei;
            }
        }
        if (playlist.isEmpty()) {
            Episode e = new Episode();
            e.video = video;
            String sub = getIntent().getStringExtra("sub");
            if (sub != null) {
                e.subtitle = Uri.parse(sub);
                e.subtitleMime = getIntent().getStringExtra("sub_mime");
            }
            e.label = getIntent().getStringExtra("title");
            if (e.label == null) e.label = "";
            playlist.add(e);
            index = 0;
        }
        if (index < 0 || index >= playlist.size()) index = 0;
    }

    private void playCurrent() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) return;
        Episode e = playlist.get(index);
        video = e.video;

        MediaItem.Builder mb = new MediaItem.Builder().setUri(video);
        if (e.subtitle != null) {
            String mime = e.subtitleMime != null ? e.subtitleMime : "application/x-subrip";
            MediaItem.SubtitleConfiguration sc =
                    new MediaItem.SubtitleConfiguration.Builder(e.subtitle)
                            .setMimeType(mime)
                            .setLanguage("en")
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build();
            mb.setSubtitleConfigurations(Collections.singletonList(sc));
        }

        player.setMediaItem(mb.build());
        player.setTrackSelectionParameters(
                player.getTrackSelectionParameters().buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subsOn).build());
        player.prepare();

        long saved = Progress.pos(this, video);
        if (saved > 5000L) player.seekTo(saved);
        player.play();

        updateTitleText();
        updatePlayIcon();

        advanceCancelled = false;
        upNextShown = false;
        hideUpNext();
    }

    private void updateTitleText() {
        if (playlist.isEmpty() || index < 0 || index >= playlist.size()) return;
        Episode e = playlist.get(index);
        String name = showTitle == null || showTitle.isEmpty() ? "" : showTitle;
        String lab = e.label != null ? e.label : "";
        String full = name.isEmpty() ? lab : (lab.isEmpty() ? name : name + "  \u00b7  " + lab);
        if (ctrlTitle != null) ctrlTitle.setText(full);
        setTitle(full);
    }

    private void showControls() {
        if (controls == null) return;
        controls.animate().cancel();
        controls.setVisibility(View.VISIBLE);
        controls.animate().alpha(1f).setDuration(150).start();
        ui.removeCallbacks(autoHide);
        ui.postDelayed(autoHide, CONTROLS_TIMEOUT_MS);
        updatePlayIcon();
        updateProgressUi();
    }

    private void hideControls() {
        if (controls == null) return;
        ui.removeCallbacks(autoHide);
        controls.animate().cancel();
        controls.animate().alpha(0f).setDuration(150).withEndAction(() -> {
            if (controls != null) controls.setVisibility(View.GONE);
        }).start();
    }

    private void updatePlayIcon() {
        if (btnPlay == null) return;
        boolean playing = player != null && player.isPlaying();
        btnPlay.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
    }

    private void updateProgressUi() {
        if (player == null || seekBar == null) return;
        long d = player.getDuration();
        long p = player.getCurrentPosition();
        if (d > 0) {
            int secs = (int) (d / 1000);
            if (seekBar.getMax() != secs) seekBar.setMax(secs);
            if (!dragging) seekBar.setProgress((int) (p / 1000));
            timeDur.setText(fmt(d));
            if (!dragging) timeCur.setText(fmt(p));
        }
    }

    private String fmt(long ms) {
        long s = Math.max(0L, ms) / 1000L;
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        if (h > 0) return String.format("%d:%02d:%02d", h, m, sec);
        return String.format("%d:%02d", m, sec);
    }

    private boolean hasNext() {
        return index + 1 < playlist.size();
    }

    private String nextName() {
        if (!hasNext()) return "";
        Episode n = playlist.get(index + 1);
        String t = showTitle == null || showTitle.isEmpty() ? "" : showTitle + " \u00b7 ";
        return t + (n.label != null ? n.label : n.name);
    }

    private void playNext() {
        if (!hasNext()) return;
        if (video != null) {
            long d = player.getDuration();
            if (d > 0) Progress.save(this, video, d, d);
        }
        index++;
        playCurrent();
    }

    private void onEnded() {
        if (video != null) {
            long d = player.getDuration();
            if (d > 0) Progress.save(this, video, d, d);
        }
        if (autoPlayNext && hasNext() && !advanceCancelled) playNext();
    }

    private void hideUpNext() {
        if (upNext != null) upNext.setVisibility(View.GONE);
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
                        long delta = seekSeconds * 1000L;
                        if (x < v.getWidth() / 2f) seekBy(-delta, true);
                        else seekBy(delta, false);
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
        long s = Math.abs(delta) / 1000L;
        showHint(back ? "\u23EA " + s + "s" : s + "s \u23E9");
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
    protected void onStart() {
        super.onStart();
        readSettings();
        ui.removeCallbacks(tick);
        ui.post(tick);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        enterImmersive();
    }

    @Override
    protected void onStop() {
        super.onStop();
        ui.removeCallbacks(tick);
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
