package com.kvoid.valmoviesub;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_TREE = 1001;

    private GridView grid;
    private TextView status;
    private ShowAdapter adapter;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private List<Show> shows = new ArrayList<>();
    private boolean scanning = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        grid = findViewById(R.id.grid);
        status = findViewById(R.id.status);
        adapter = new ShowAdapter();
        grid.setAdapter(adapter);

        float widthDp = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density;
        int cols = Math.max(2, Math.min(6, Math.round(widthDp / 170f)));
        grid.setNumColumns(cols);

        findViewById(R.id.add).setOnClickListener(v -> pickFolder());
        findViewById(R.id.rescan).setOnClickListener(v -> scan());

        grid.setOnItemClickListener((parent, view, pos, id) -> {
            if (pos < shows.size()) {
                Intent i = new Intent(this, EpisodeActivity.class);
                i.putExtra("show_index", pos);
                startActivity(i);
            }
        });

        scan();
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("val", MODE_PRIVATE);
    }

    private void pickFolder() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, REQ_TREE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_TREE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
            Set<String> old = prefs().getStringSet("folders", new HashSet<>());
            HashSet<String> ns = new HashSet<>(old);
            ns.add(uri.toString());
            prefs().edit().putStringSet("folders", ns).apply();
            scan();
        }
    }

    private void scan() {
        if (scanning) return;
        List<String> folders = new ArrayList<>(
                prefs().getStringSet("folders", new HashSet<>()));
        if (folders.isEmpty()) {
            status.setText("No folders yet. Tap Add folder.");
            return;
        }
        scanning = true;
        status.setText("Scanning " + folders.size() + " folder(s)...");
        new Thread(() -> {
            final Scanner.ScanResult r = Scanner.scanAll(getContentResolver(), folders);
            ui.post(() -> {
                scanning = false;
                shows = r.shows;
                Repo.shows = r.shows;
                adapter.notifyDataSetChanged();
                status.setText(r.shows.size() + " titles, " + r.episodes + " episodes");
            });
        }).start();
    }

    private class ShowAdapter extends BaseAdapter {
        @Override public int getCount() { return shows.size(); }
        @Override public Object getItem(int i) { return shows.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View convert, ViewGroup parent) {
            View v = convert != null ? convert
                    : LayoutInflater.from(MainActivity.this)
                    .inflate(R.layout.item_show, parent, false);
            Show s = shows.get(i);
            TextView t = v.findViewById(R.id.show_title);
            TextView c = v.findViewById(R.id.show_count);
            t.setText(s.title);
            c.setText(s.episodes.size() + " episode" + (s.episodes.size() == 1 ? "" : "s"));
            return v;
        }
    }
}
