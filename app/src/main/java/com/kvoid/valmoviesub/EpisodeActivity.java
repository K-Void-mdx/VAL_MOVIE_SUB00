package com.kvoid.valmoviesub;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;

public class EpisodeActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_episode);

        int idx = getIntent().getIntExtra("show_index", 0);
        if (idx < 0 || idx >= Repo.shows.size()) {
            finish();
            return;
        }

        Show show = Repo.shows.get(idx);
        ((TextView) findViewById(R.id.header)).setText(show.title);

        ListView list = findViewById(R.id.list);
        final List<String> labels = new ArrayList<>();
        for (Episode e : show.episodes) {
            labels.add(e.label + (e.subtitle != null ? "    [sub]" : ""));
        }
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, labels));

        list.setOnItemClickListener((parent, view, pos, id) -> {
            Episode e = show.episodes.get(pos);
            Intent i = new Intent(this, PlayerActivity.class);
            i.setData(e.video);
            if (e.subtitle != null) {
                i.putExtra("sub", e.subtitle.toString());
                i.putExtra("sub_mime", e.subtitleMime);
            }
            i.putExtra("title", show.title + "  " + e.label);
            startActivity(i);
        });
    }
}
