# Sk Player — Backend & Core Architecture

Source: `app/src/main/java/com/example/core/` and `AppGraph.kt`

## Layout

| Path | Responsibility |
|---|---|
| `Models.kt`, `Format.kt`, `Tab.kt` | Immutable domain models (`Video`, `Folder`, `PlayItem`, `Status`, `SuggestedStream`) and duration/size/format helpers |
| `settings/` | Single immutable `Settings` snapshot exposed via one `StateFlow`, with debounced JSON disk persistence (`SettingsStore`) |
| `db/` | Room database (`AppDb`, `Dao`, `Entities`): video index, playlists & items, hidden videos, recents/history, favourites, saved network streams, and saved IPTV playlists/channels (`SavedLink`) |
| `media/` | `VideoScanner`, `StatusScanner`, `FileOps`, `Thumbs`, `ThumbStore`, `AudioExtractor`, and `SeriesDetector` |
| `network/` | `M3uParser`, `ChannelLoader` (6-hour offline IPTV playlist cache), and `ChannelPlay` |
| `Background.kt` | Single-lane background work gate that pauses heavy jobs while any list or grid is scrolling |
| `ProgressStore.kt` | In-memory Compose state map of resumable video positions (isolated from the video list so saving progress only redraws the affected row) |
| `Repository.kt` | Unified facade for all ViewModels: Room index sync, progress & >5 min resume rules, playlists, series detection, favourites, streams, and saved IPTV links |
| `Backup.kt` | Full JSON export & import of settings, playlists, watch history, saved streams, and saved IPTV links *(security hashes & SubDL key are never exported)* |
| `playback/PlaybackViewModel.kt` | Active playback item, queue, next/previous navigation, PiP state, and smart resume lookup |
| `section/` | Section-scoped ViewModels (`LibraryViewModel`, `StatusViewModel`, `PlaylistViewModel`, `HiddenViewModel`) |
| `youtube/` | `YoutubeResolver` and `SkDownloader` (OkHttp) for personal-use YouTube link streaming via NewPipe Extractor |
| `AppGraph.kt` | Lazy dependency graph, `SkApplication` (Coil `ImageLoaderFactory`), and `VmFactory` |

## Active-Section Lifecycle

- **One active tab at a time**: The root UI renders the selected tab without pre-building off-screen tabs.
- **Scoped collection**: Library queries use `WhileSubscribed(5s)`; Statuses scan only when the Statuses tab opens (or on returning from WhatsApp); Hidden videos and Playlists query only while their screens are open.
- **Lazy initialization**: Database, settings, repository, and backup manager are created lazily via `AppGraph`.
- **On-demand player**: ExoPlayer, audio effects, scrub preview, and `MediaSession` live strictly while a video is open.

## Multi-Tier Thumbnail Pipeline

`VideoThumb(uri)` resolves thumbnails through a fast, scroll-friendly hierarchy:

1. **Coil memory cache** *(15% RAM on low-RAM devices, 25% otherwise)* — instant.
2. **`ThumbStore`** *(96 MB WebP LRU in app cache)* — fast read on dedicated reader threads with off-UI-thread GPU hardware bitmap upload.
3. **Android `MediaStore` thumbnail** (`ContentResolver.loadThumbnail`) — reuses system thumbnails without decoding video frames in-app.
4. **Scaled `MediaMetadataRetriever` fallback** — used only for files MediaStore does not index (hidden videos and WhatsApp statuses).

Missing thumbnails are cached for 24 hours so broken files are not retried on every scroll, and look-ahead prefetching (`PrefetchThumbs`) warms upcoming rows smoothly.

## Key Implementation Decisions

- **Security**: App lock codes and recovery secret keys are stored exclusively as salted SHA-256 hashes (never plaintext) and excluded from JSON backups.
- **Smart resume**: Only videos longer than **5 minutes** (`Repository.MIN_RESUME_DURATION_MS`) save and resume playback positions; shorter videos always start from `0:00`.
- **Audio extraction**: Keeps the real audio container (`.m4a`, `.webm`, `.3gp`) without mislabeling containers.
- **Status file ops**: Rename and delete operate directly on the underlying file / `DocumentFile`.

---

[← Back to main README](README.md)
