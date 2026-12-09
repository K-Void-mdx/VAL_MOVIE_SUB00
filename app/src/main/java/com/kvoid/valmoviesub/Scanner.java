package com.kvoid.valmoviesub;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Scanner {

    private static final Pattern EP =
            Pattern.compile("(?i)S(\\d{1,2})[ ._\\-]?E(\\d{1,3})");
    private static final Pattern QUALITY =
            Pattern.compile("(?i)\\b(2160p|1080p|720p|480p|360p|240p|hdtv|webrip|web-dl|bluray|brrip|x264|x265|hevc|h264|aac|10bit|hdr)\\b");

    public static class ScanResult {
        public final List<Show> shows = new ArrayList<>();
        public int episodes = 0;
    }

    private static class VideoFile {
        final String name;
        final Uri uri;
        VideoFile(String n, Uri u) { name = n; uri = u; }
    }

    private static class SubFile {
        final Uri uri;
        final String mime;
        SubFile(Uri u, String m) { uri = u; mime = m; }
    }

    public static ScanResult scanAll(ContentResolver cr, List<String> treeUris) {
        ScanResult res = new ScanResult();
        List<VideoFile> videos = new ArrayList<>();
        Map<String, SubFile> subsByBase = new HashMap<>();
        Map<String, SubFile> subsByKey = new HashMap<>();

        for (String s : treeUris) {
            try {
                walk(cr, Uri.parse(s), videos, subsByBase, subsByKey);
            } catch (Exception ignored) {
            }
        }

        Map<String, Show> byTitle = new LinkedHashMap<>();
        for (VideoFile v : videos) {
            String base = stripExt(v.name);
            Integer[] se = seasonEp(v.name);
            SubFile sub = subsByBase.get(base);
            if (sub == null && se != null) {
                sub = subsByKey.get("s" + se[0] + "e" + se[1]);
            }
            String title = showName(v.name);
            String key = title.toLowerCase();
            Show show = byTitle.get(key);
            if (show == null) {
                show = new Show(title);
                byTitle.put(key, show);
            }
            Episode ep = new Episode();
            ep.name = v.name;
            ep.video = v.uri;
            ep.subtitle = sub != null ? sub.uri : null;
            ep.subtitleMime = sub != null ? sub.mime : null;
            if (se != null) {
                ep.season = se[0];
                ep.number = se[1];
                ep.label = String.format("S%02dE%02d", se[0], se[1]);
            } else {
                ep.label = base;
            }
            show.episodes.add(ep);
            res.episodes++;
        }

        for (Show show : byTitle.values()) {
            show.episodes.sort((a, b) -> {
                if (a.season >= 0 && b.season >= 0) {
                    if (a.season != b.season) return Integer.compare(a.season, b.season);
                    if (a.number != b.number) return Integer.compare(a.number, b.number);
                }
                return a.name.compareToIgnoreCase(b.name);
            });
            res.shows.add(show);
        }
        res.shows.sort((a, b) -> a.title.compareToIgnoreCase(b.title));
        return res;
    }

    private static void walk(ContentResolver cr, Uri treeUri, List<VideoFile> videos,
                             Map<String, SubFile> subsByBase, Map<String, SubFile> subsByKey) {
        String docId = DocumentsContract.getTreeDocumentId(treeUri);
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
        walkDir(cr, treeUri, children, videos, subsByBase, subsByKey);
    }

    private static void walkDir(ContentResolver cr, Uri treeUri, Uri children,
                                List<VideoFile> videos, Map<String, SubFile> subsByBase,
                                Map<String, SubFile> subsByKey) {
        String[] proj = {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
        };
        try (Cursor c = cr.query(children, proj, null, null, null)) {
            if (c == null) return;
            while (c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                if (name == null) name = "";
                Uri docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    Uri sub = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, id);
                    walkDir(cr, treeUri, sub, videos, subsByBase, subsByKey);
                } else if (isVideo(name, mime)) {
                    videos.add(new VideoFile(name, docUri));
                } else if (isSub(name)) {
                    String base = stripExt(name);
                    SubFile sf = new SubFile(docUri, subMime(name));
                    subsByBase.put(base, sf);
                    Integer[] se = seasonEp(name);
                    if (se != null) subsByKey.put("s" + se[0] + "e" + se[1], sf);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean isVideo(String name, String mime) {
        if (mime != null && mime.startsWith("video/")) return true;
        String e = ext(name);
        return e.equals("mp4") || e.equals("mkv") || e.equals("avi") || e.equals("m4v")
                || e.equals("mov") || e.equals("webm") || e.equals("ts") || e.equals("flv")
                || e.equals("wmv") || e.equals("mpg") || e.equals("mpeg");
    }

    private static boolean isSub(String name) {
        String e = ext(name);
        return e.equals("srt") || e.equals("ass") || e.equals("ssa")
                || e.equals("vtt") || e.equals("sub");
    }

    private static String subMime(String name) {
        String e = ext(name);
        if (e.equals("vtt")) return "text/vtt";
        if (e.equals("ass") || e.equals("ssa")) return "text/x-ssa";
        return "application/x-subrip";
    }

    private static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i >= 0 ? name.substring(i + 1).toLowerCase() : "";
    }

    private static String stripExt(String name) {
        int i = name.lastIndexOf('.');
        return i > 0 ? name.substring(0, i) : name;
    }

    private static Integer[] seasonEp(String name) {
        Matcher m = EP.matcher(name);
        if (m.find()) {
            try {
                return new Integer[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))};
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static String showName(String name) {
        String n = stripExt(name);
        Matcher m = EP.matcher(n);
        String base = m.find() ? n.substring(0, m.start()) : n;
        base = base.replaceAll("[._\\-]+", " ");
        base = QUALITY.matcher(base).replaceAll(" ");
        base = base.replaceAll("\\s{2,}", " ").trim();
        if (base.isEmpty()) base = stripExt(name);
        return base;
    }
}
