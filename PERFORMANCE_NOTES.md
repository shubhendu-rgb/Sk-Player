# Scroll performance notes

## How work is ordered now
1. **Screen** is filled from the saved Room index (no scan).
2. **Stage 1 - metadata** (name, duration, size) of the Local-tab videos from MediaStore. First ever run: immediately.
   Later runs: after 1.2 s, and never while a list is scrolling.
3. **Stage 2 - thumbnails** for the first 80 videos of the sorted list, one picture at a time (`Thumbs.warmUp`).
4. **Stage 3 - update check** after 15 s (network).
5. Folders and Statuses do nothing until their tab is opened. MediaStore changes are debounced for 6 s.

`core/Background.kt` is the single gate: heavy jobs run one at a time on one background-priority thread and wait
while any list is scrolling. Every list reports its scrolling with `rememberTrackedListState()` / `rememberTrackedGridState()`.

## Thumbnails
`VideoThumb` -> memory cache -> `ThumbStore` (cache/vthumbs, WebP, 96 MB LRU) -> the system's own thumbnail
(`ContentResolver.loadThumbnail`) -> frame extraction only for files MediaStore does not know (hidden videos, statuses).
Videos with no thumbnail are remembered for 24 h, so they are not retried on every scroll.
`Thumbs.EXTRACT_FRAMES_FOR_MEDIASTORE` (default false) lets the app cut frames itself when the system has none.
Pictures are moved to GPU memory on the worker thread, so the render thread does not upload them while scrolling.
"Clear Cache" in settings removes the saved pictures; they are made again gradually.

## UI fixes
- "UI blur" no longer uses `Modifier.blur` (a full-screen GPU blur re-run on every frame); the wallpaper is decoded small and stretched.
- Card "..." button is a plain clickable box instead of an `IconButton` (dozens on screen at once).
- Name sorting uses a lower-case key made once per video instead of two `lowercase()` calls per comparison.

Test scroll speed on a **release** build (`assembleRelease`); debug builds are several times slower in Compose.
