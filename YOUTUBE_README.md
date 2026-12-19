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

## Related Videos, Playlists and Sharing

- **Related videos**: play a single YouTube link and the **Queue** shows YouTube's related videos (up to 25). Next / auto play next goes to the first one;
  tapping a related video plays it and adds its own related videos after it. Previous goes back to what you watched.
- **Playlists and mixes**: a `playlist?list=...` link plays its first video and lists the rest in the Queue (the first page at once, two more pages in the
  background). A `watch?v=ID&list=...` link starts at that video inside the list. Mix links (`list=RD...`) work the same way.
  Private lists and "Watch later" cannot be read; if the link holds a video, that video plays on its own.
- **Share from YouTube**: in the YouTube app tap **Share > Sk Player** and the video (or list) plays straight away. Closing the player goes back to YouTube.
  YouTube links tapped in other apps also offer Sk Player under "Open with".

## Play as Audio in Background

Player > **Tracks** > *Play as audio in background*. With it on, leaving the app or turning the screen off keeps the sound going: the picture is switched off
(nothing is decoded or downloaded for it), a media notification has Previous / Pause / Next, and the video is back when you return.
It needs notifications allowed for the buttons. It uses a small media-playback foreground service that only runs while this switch is on and a video plays.
Swiping the app away from recents stops it.

## History and Favourites for Online Videos

- **History** lists every online video or stream that really started playing: YouTube videos, web video links and live channels. A live channel shows as
  "Online stream" and plays as live again from history. One YouTube video is one history entry, whichever link it was opened with (youtu.be, m.youtube.com, watch?v=).
- **Favourites**: the heart in the player works for YouTube and web videos. They sit in the Favourites folder under the **Online** tab, next to **On this phone**.
  Tap one to play (the list is the queue), tap the heart to remove it. Live channels cannot be favourites; save them in Folders > Network.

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
