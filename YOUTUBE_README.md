# YouTube links (personal use)

Paste a YouTube link in **Folders > Network** (or the Wi-Fi icon in the toolbar) and press Play.
Works with youtube.com, youtu.be, m.youtube.com, shorts and live links.

## How it works
- `core/youtube/YoutubeResolver.kt` asks the NewPipe Extractor library (v0.27.1) for the stream addresses.
- Video and audio come as separate streams; the player merges them. Quality follows the Quality panel
  (Auto = 720p on low-RAM phones, 1080p otherwise).
- If the separate pair is refused, it automatically retries with one combined stream (usually 360p).
- Live streams play through HLS. Videos watched for more than a minute appear in History and resume.
- Nothing is downloaded or saved. Streaming only.

## When it stops working
YouTube changes often and the extractor must follow. If you see "Could not read this YouTube link":
1. Open https://github.com/TeamNewPipe/NewPipeExtractor/releases and find the newest tag.
2. In `app/build.gradle.kts` change `NewPipeExtractor:v0.27.1` to that tag.
3. Sync and rebuild.
Libraries on JitPack are built on request, so the first sync of a new tag can take a few minutes.

## Notes
- NewPipe Extractor is GPL-3.0 licensed. That is fine for personal use. If you ever share the app, the app must follow GPL-3.0.
- YouTube's terms do not allow third-party players. This is for your own use only.
- Age-restricted, private, members-only and some music videos cannot be played without signing in.
