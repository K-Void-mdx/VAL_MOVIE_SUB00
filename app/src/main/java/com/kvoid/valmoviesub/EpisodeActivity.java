package com.kvoid.valmoviesub;

import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public class EpisodeActivity extends AppCompatActivity {

    private Show show;
    private int showIndex;
    private final List<Row> rows = new ArrayList<>();
    private RowAdapter adapter;

    private boolean selecting;
    private final Set<Integer> sel = new HashSet<>();
    private View selectBar;
    private TextView selCount;

    private static class Row {
        boolean header;
        String title;
        String meta;
        int progress;
        int epIndex;
        Episode ep;
        List<Integer> members;
    }

    private static class Agg {
        int total, opened, watched, subs, pct;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_episode);

        int idx = getIntent().getIntExtra("show_index", 0);
        if (idx < 0 || idx >= Repo.shows.size()) {
            finish();
            return;
        }
        showIndex = idx;
        show = Repo.shows.get(idx);
        ((TextView) findViewById(R.id.header)).setText(show.title);

        selectBar = findViewById(R.id.select_bar);
        selCount = findViewById(R.id.sel_count);
        findViewById(R.id.sel_cancel).setOnClickListener(v -> exitSelection());
        findViewById(R.id.sel_delete).setOnClickListener(v -> confirmDelete());
        findViewById(R.id.sel_all).setOnClickListener(v -> toggleSelectAll());

        ListView list = findViewById(R.id.list);
        adapter = new RowAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, pos, id) -> {
            if (pos < 0 || pos >= rows.size()) return;
            Row r = rows.get(pos);
            if (selecting) {
                if (r.header) toggleMembers(r.members);
                else toggleEpisode(r.epIndex);
                return;
            }
            if (r.header || r.ep == null) return;
            play(r.ep, r.epIndex);
        });
        list.setOnItemLongClickListener((parent, view, pos, id) -> {
            if (pos < 0 || pos >= rows.size()) return false;
            Row r = rows.get(pos);
            if (!selecting) {
                selecting = true;
                sel.clear();
                if (r.header) toggleMembers(r.members);
                else toggleEpisode(r.epIndex);
                updateSelUi();
            } else {
                if (r.header) toggleMembers(r.members);
                else toggleEpisode(r.epIndex);
            }
            return true;
        });

        rebuild();
    }

    private void play(Episode e, int epIndex) {
        Intent i = new Intent(this, PlayerActivity.class);
        i.setData(e.video);
        if (e.subtitle != null) {
            i.putExtra("sub", e.subtitle.toString());
            i.putExtra("sub_mime", e.subtitleMime);
        }
        i.putExtra("title", show.title + "  " + e.label);
        i.putExtra("show_index", showIndex);
        i.putExtra("ep_index", epIndex);
        startActivity(i);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!selecting) rebuild();
    }

    private Agg agg(List<Episode> eps) {
        Agg a = new Agg();
        a.total = eps.size();
        int sum = 0;
        for (Episode e : eps) {
            int p = Progress.percent(this, e.video);
            if (p >= 0) {
                a.opened++;
                if (p >= 92) a.watched++;
            }
            if (p > 0) sum += p;
            if (e.subtitle != null) a.subs++;
        }
        a.pct = eps.isEmpty() ? 0 : Math.round(sum / (float) eps.size());
        return a;
    }

    private void rebuild() {
        if (show == null) return;
        rows.clear();
        TreeMap<Integer, List<Episode>> seasons = new TreeMap<>();
        List<Episode> movies = new ArrayList<>();
        for (Episode e : show.episodes) {
            if (e.season >= 0) {
                List<Episode> l = seasons.get(e.season);
                if (l == null) {
                    l = new ArrayList<>();
                    seasons.put(e.season, l);
                }
                l.add(e);
            } else {
                movies.add(e);
            }
        }
        for (Map.Entry<Integer, List<Episode>> en : seasons.entrySet()) {
            List<Episode> eps = en.getValue();
            Row h = headerRow(String.format("Season %02d", en.getKey()), eps);
            rows.add(h);
            for (Episode e : eps) rows.add(episodeRow(e));
        }
        if (!movies.isEmpty()) {
            rows.add(headerRow("Movies", movies));
            for (Episode e : movies) rows.add(episodeRow(e));
        }
        adapter.notifyDataSetChanged();
    }

    private Row headerRow(String title, List<Episode> eps) {
        Agg a = agg(eps);
        Row h = new Row();
        h.header = true;
        h.title = title;
        h.meta = metaText(a);
        h.progress = a.pct;
        h.members = new ArrayList<>();
        for (Episode e : eps) h.members.add(show.episodes.indexOf(e));
        return h;
    }

    private Row episodeRow(Episode e) {
        Row r = new Row();
        r.ep = e;
        r.epIndex = show.episodes.indexOf(e);
        return r;
    }

    private String metaText(Agg a) {
        if (a.opened == 0) {
            return a.total + " eps  \u00b7  " + a.subs + " sub  \u00b7  Not opened";
        }
        return a.total + " eps  \u00b7  " + a.subs + " sub  \u00b7  "
                + a.watched + "/" + a.total + "  \u00b7  " + a.pct + "%";
    }

    private void toggleEpisode(int epIndex) {
        if (!sel.remove(epIndex)) sel.add(epIndex);
        afterToggle();
    }

    private void toggleMembers(List<Integer> members) {
        if (members == null || members.isEmpty()) return;
        boolean all = sel.containsAll(members);
        if (all) sel.removeAll(members);
        else sel.addAll(members);
        afterToggle();
    }

    private void afterToggle() {
        if (sel.isEmpty()) exitSelection();
        else updateSelUi();
    }

    private void toggleSelectAll() {
        if (show == null) return;
        int total = show.episodes.size();
        if (sel.size() >= total) {
            exitSelection();
            return;
        }
        selecting = true;
        for (int i = 0; i < total; i++) sel.add(i);
        updateSelUi();
    }

    private void exitSelection() {
        selecting = false;
        sel.clear();
        updateSelUi();
    }

    private void updateSelUi() {
        if (selectBar != null) {
            selectBar.setVisibility(selecting ? View.VISIBLE : View.GONE);
        }
        if (selCount != null) selCount.setText(sel.size() + " selected");
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void confirmDelete() {
        if (sel.isEmpty()) return;
        final List<Integer> chosen = new ArrayList<>(sel);
        new AlertDialog.Builder(this)
                .setTitle("Delete " + chosen.size() + " episode(s)?")
                .setMessage("This permanently removes the video and subtitle files "
                        + "from this device. It cannot be undone.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> doDelete(chosen))
                .show();
    }

    private void doDelete(List<Integer> chosen) {
        final ContentResolver cr = getContentResolver();
        final List<Episode> targets = new ArrayList<>();
        for (int i : chosen) {
            if (i >= 0 && i < show.episodes.size()) targets.add(show.episodes.get(i));
        }
        new Thread(() -> {
            final List<Episode> removed = new ArrayList<>();
            int failed = 0;
            for (Episode e : targets) {
                boolean ok = false;
                try {
                    if (e.video != null) {
                        DocumentsContract.deleteDocument(cr, e.video);
                        ok = true;
                    }
                } catch (Exception ignored) {
                }
                if (ok) {
                    try {
                        if (e.subtitle != null) {
                            DocumentsContract.deleteDocument(cr, e.subtitle);
                        }
                    } catch (Exception ignored) {
                    }
                    Progress.clear(EpisodeActivity.this, e.video);
                    removed.add(e);
                } else {
                    failed++;
                }
            }
            final int f = failed;
            runOnUiThread(() -> {
                show.episodes.removeAll(removed);
                selecting = false;
                sel.clear();
                rebuild();
                updateSelUi();
                String msg = removed.size() + " deleted";
                if (f > 0) msg += ", " + f + " failed (re-add folder with write access)";
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    private class RowAdapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int i) { return rows.get(i); }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return rows.get(i).header ? 0 : 1; }

        @Override
        public View getView(int i, View convert, ViewGroup parent) {
            Row r = rows.get(i);
            LayoutInflater inf = LayoutInflater.from(EpisodeActivity.this);
            if (r.header) {
                View v = convert != null ? convert
                        : inf.inflate(R.layout.item_season_header, parent, false);
                ((TextView) v.findViewById(R.id.hdr_title)).setText(r.title);
                ((TextView) v.findViewById(R.id.hdr_meta)).setText(r.meta);
                ((ProgressBar) v.findViewById(R.id.hdr_progress)).setProgress(r.progress);
                CheckBox check = v.findViewById(R.id.hdr_check);
                check.setVisibility(selecting ? View.VISIBLE : View.GONE);
                check.setChecked(selecting && r.members != null
                        && !r.members.isEmpty() && sel.containsAll(r.members));
                return v;
            }

            View v = convert != null ? convert
                    : inf.inflate(R.layout.item_episode, parent, false);
            Episode e = r.ep;
            String title = Titles.get(EpisodeActivity.this, show.title, e.season, e.number);
            String label = e.label != null ? e.label : "";
            if (title != null && !title.isEmpty()) label = label + "  \u00b7  " + title;
            ((TextView) v.findViewById(R.id.ep_label)).setText(label);

            TextView pct = v.findViewById(R.id.ep_pct);
            ProgressBar bar = v.findViewById(R.id.ep_progress);
            TextView sub = v.findViewById(R.id.ep_sub);
            ImageView thumb = v.findViewById(R.id.ep_thumb);
            CheckBox check = v.findViewById(R.id.ep_check);

            check.setVisibility(selecting ? View.VISIBLE : View.GONE);
            check.setChecked(selecting && sel.contains(r.epIndex));

            int p = Progress.percent(EpisodeActivity.this, e.video);
            if (p < 0) {
                pct.setText("Not opened");
                pct.setTextColor(0xFF8A9BAE);
                bar.setProgress(0);
            } else {
                pct.setText(p + "%");
                pct.setTextColor(0xFF4FC3F7);
                bar.setProgress(p);
            }

            if (e.subtitle != null) {
                sub.setText("SUB");
                sub.setTextColor(0xFF7CFFB2);
            } else {
                sub.setText("NO SUB");
                sub.setTextColor(0xFF8A9BAE);
            }

            final Uri src = e.video;
            thumb.setTag(src);
            thumb.setImageDrawable(null);
            Thumbs.load(EpisodeActivity.this, src, 30000000L, 208, 117, b -> {
                if (b != null && src.equals(thumb.getTag())) thumb.setImageBitmap(b);
            });
            return v;
        }
    }
}
