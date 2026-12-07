# Sk Player rewrite: Stage 1 (backend)

Source: `app/src/main/java/com/example/core/` plus `AppGraph.kt`.
UI is not rewritten yet (stages 2 and 3), so this stage is not a runnable app on its own.

## Layout
- `Models.kt`, `Format.kt`, `Tab.kt`: plain data types and formatting helpers (display strings are computed, not stored per item)
- `settings/`: one immutable `Settings` object, one `StateFlow`, debounced disk writes
- `db/`: fresh Room schema (v1): playlist, playlist_item, hidden_video, recent, label, stream
- `media/`: video scanner, status scanner, file operations, thumbnail loader, audio extractor, series detector
- `Repository.kt`: the single facade the view models use
- `Backup.kt`: JSON export/import
- `playback/PlaybackViewModel.kt`: what is playing, queue, next/previous, saved progress
- `section/`: one view model per section (Library, Status, Playlist, Hidden)
- `AppGraph.kt`: lazy wiring, view model factory, Coil loader

## How "only the active section runs" works
- UI shows one tab at a time (`when(tab)`, no pager that pre-builds neighbours).
- Library streams use `WhileSubscribed(5s)`: when no tab shows videos, the MediaStore observer is
  unregistered and no scan or sort runs.
- Statuses are scanned only when the Statuses tab calls `load()`.
- Hidden videos and playlists are queried only while their screen collects.
- The `AppGraph` creates database, settings and repository lazily.
- Player parts (ExoPlayer, equalizer, scrub preview, notification) will live only while a video is open (stage 2).

## Thumbnails
`VideoThumb(uri)` replaces the old interceptor, semaphore patches and disk cache.
It asks Android's own thumbnail cache, falls back to one scaled frame, decodes 2 at a time, and uses a
small memory cache (12% on low-RAM phones).

## Behaviour changes (on purpose)
- Lock code and secret word are stored as salted SHA-256 hashes, never plain text. Backups exclude them.
- Extracted audio keeps its real container (.m4a / .webm / .3gp) instead of an AAC file named .mp3.
- Status rename/delete act on the real file only (no hidden "deleted" flags).
- Old SharedPreferences keys and old database are not read.
