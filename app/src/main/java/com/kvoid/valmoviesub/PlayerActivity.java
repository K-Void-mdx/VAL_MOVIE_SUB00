package com.kvoid.valmoviesub;

import android.net.Uri;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

import java.util.Collections;

public class PlayerActivity extends AppCompatActivity {

    private ExoPlayer player;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);

        Uri video = getIntent().getData();
        if (video == null) {
            finish();
            return;
        }

        PlayerView view = findViewById(R.id.player_view);
        player = new ExoPlayer.Builder(this).build();
        view.setPlayer(player);
        view.setKeepScreenOn(true);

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
        player.prepare();
        player.play();

        String title = getIntent().getStringExtra("title");
        if (title != null) setTitle(title);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (player != null) {
            player.release();
            player = null;
        }
    }
}
