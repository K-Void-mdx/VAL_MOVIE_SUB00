# VAL_MOVIE_SUB00

A read-only local video library for Android that groups episodes by show/season and plays each
video with its matching sidecar subtitle (`.srt` / `.ass` / `.vtt`).

## How it works
- You pick **any** folder with Android's own folder picker (SAF).
- The app only **reads** that folder. It never moves, renames, copies, or deletes your files.
- Episodes are grouped by `SxxExx` in the filename; sidecar subtitles with the same name are attached.
- Playback is in-app (Media3/ExoPlayer), so subtitles show even for HEVC/H.265 files.
- No internet, no cloud, no "all files" permission.

## Build
Built automatically by GitHub Actions on every push to `main`.
Download the APK from the **Releases** page:
`https://github.com/K-Void-mdx/VAL_MOVIE_SUB00/releases/download/latest/app-debug.apk`

## Install
Download the APK on the phone and open it (allow "install unknown apps" for your browser/file manager).
Then in the app: **Add folder** → pick your movies folder → tap a show → tap an episode.
