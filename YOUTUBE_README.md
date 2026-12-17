# YouTube Links (Personal Use)

Paste any YouTube link in **Folders → Network** (or tap the **Wi-Fi** icon in the floating top bar) and press **Play**.
Supports `youtube.com`, `youtu.be`, `m.youtube.com`, Shorts, and live stream links.

## How It Works

- `core/youtube/YoutubeResolver.kt` resolves playable stream URLs using **NewPipe Extractor (`v0.27.1`)** over OkHttp (`SkDownloader.kt`).
- Standard videos merge separate adaptive video and audio streams in Media3 ExoPlayer. Maximum resolution follows the player's **Quality & Codec** panel (*Auto* defaults to `720p` on low-RAM phones and `1080p` otherwise).
- The resolver reads both YouTube's combined streams and its separate video-only streams (YouTube now serves most qualities separately).
- If the adaptive pair is refused, the player falls back to a combined stream, then to YouTube's HLS playlist.
- Live streams play over **HLS**. Videos watched for over a minute appear in **Watch History** (and videos longer than 5 minutes resume where you left off).
- Streaming only — nothing is downloaded to disk.

## Updating the Extractor

v0.27.1 is the newest release at the time of writing, so first try Retry; a newer tag only helps once one is published.

YouTube periodically updates its playback endpoints. If YouTube links stop resolving:

1. Check the latest release tag at [TeamNewPipe/NewPipeExtractor Releases](https://github.com/TeamNewPipe/NewPipeExtractor/releases).
2. Update `com.github.teamnewpipe:NewPipeExtractor:v0.27.1` in `app/build.gradle.kts` to the newest tag.
3. Sync Gradle and rebuild. *(JitPack builds new tags on first request, which can take a couple of minutes.)*

## Notes

- **License**: NewPipe Extractor is licensed under **GPL-3.0**. Personal use is unaffected; distributing builds requires compliance with GPL-3.0.
- **Terms & Limitations**: Intended for personal use only. Age-restricted, private, members-only, and certain music videos cannot be resolved without signing in.

---

[← Back to main README](README.md)
