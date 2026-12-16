# Sk Player — Player Architecture

Source: `app/src/main/java/com/example/player/`

<div align="center">
<table>
  <tr>
    <td align="center" width="50%">
      <img src="assets/screenshots/player-controls.jpg" alt="Player HUD" width="420" /><br />
      <sub>Fullscreen HUD & Squiggly Seek Bar</sub>
    </td>
    <td align="center" width="50%">
      <img src="assets/screenshots/player-filters.jpg" alt="Filters and Auto Enhance" width="420" /><br />
      <sub>Auto Enhance & 15 GPU Colour Filters</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <img src="assets/screenshots/player-queue.jpg" alt="Queue Panel" width="420" /><br />
      <sub>Queue Panel & Auto Play Next</sub>
    </td>
    <td align="center" width="50%">
      <img src="assets/screenshots/player-audio-effects.jpg" alt="Audio Effects Panel" width="420" /><br />
      <sub>Audio Effects, 200% Boost & 3D Audio</sub>
    </td>
  </tr>
</table>
</div>

## Modules

| File | Responsibility |
|---|---|
| `PlayerEngine.kt` | Media3 ExoPlayer setup, `DefaultTrackSelector`, browser-like HTTP headers, adaptive buffers sized for low-RAM devices, and separate stream merging (used for YouTube adaptive streams) |
| `PlayerSession.kt` | Owns active player state and actions (created when opening a video, fully released on close), plus `PlayerHost` for hardware volume keys, PiP state, and lifecycle pauses |
| `AudioFx.kt` | `LoudnessEnhancer` (up to 200% volume boost), multi-band `Equalizer`, `BassBoost`, and `Virtualizer` (3D Audio); attached only while a video is open |
| `Filters.kt` | 4-level **Auto Enhance** (*Off*, *Low*, *Medium*, *High*) with AGSL `RuntimeShader` sharpening on Android 13+, stackable with **15 GPU colour filters** |
| `CustomSubtitles.kt` | Sideloads and persists external `.srt`, `.vtt`, `.ass`, `.ssa`, and `.ttml` subtitle files per video (up to 5 MB) |
| `ScrubPreview.kt` | On-demand video frame preview shown above the seek bar while scrubbing local videos (small in-memory LRU, no disk sprite sheets) |
| `PlayerNotifications.kt` | Active `MediaSession` and playback notification with Previous / Play-Pause / Next controls |
| `PipHelper.kt` | Picture-in-Picture window with Previous / Play-Pause / Next remote actions |
| `PlayerGestures.kt` | Unified pointer gesture handler for tap, double-tap seek, press-and-hold speed boost, horizontal scrub, left-side brightness (with 0% auto-brightness return), right-side volume, and pinch resize |
| `SeekBars.kt` | 4 seek bar styles (*Default*, *Wavy*, *Slim*, *Squiggly*) animated only while playing with controls visible |
| `PlayerDesigns.kt` | 6 player HUD themes (*Midnight*, *Minimal HUD*, *Classic Dark*, *Neon Dream*, *Material You*, *Solar Burst*) |
| `PlayerPanels.kt` | Frosted glass side panels (landscape) / bottom sheets (portrait) tinted from the video's thumbnail: **Queue**, **Speed**, **Audio Effects**, **Tracks**, **Subtitles**, **Filters**, **Quality & Codec**, and **More** |
| `PlayerScreen.kt` | Ties video surface, filters/sharpening, gestures, HUD controls, scrub preview, subtitles, and panels together |

## Design & Behaviour Notes

- **Zero background overhead**: ExoPlayer, `MediaSession`, notification, audio effects, and scrub frame retriever are created on player open and released immediately when closed.
- **Smart resume**: Playback progress is recorded periodically and on close; videos longer than 5 minutes automatically resume from their saved position, while videos 5 minutes or shorter always start from `0:00`.
- **Subtitle sync**: Supports live delay adjustment from `0 ms` to `+10,000 ms` (later only, as cues arrive at presentation time), vertical offset positioning, 6 text colours, background box, and text outline.
- **Quality & codec limits**: *Auto / 1080p / 720p / 480p / 360p* and *H.264 (AVC) / H.265 (HEVC)* preferences apply to adaptive network streams and resolved YouTube videos.
- **Low-RAM friendly buffers**: `10–20 s` on low-RAM phones (`20–40 s` on standard devices).

---

[← Back to main README](README.md)

## Repeat, sleep timer, audio output, online subtitles, menu settings

- **Repeat** (Off / Repeat this video / Repeat all): in the Queue list under "Auto play next" and in the three dot menu. "Repeat this video" is handled by the player itself, so there is no gap. "Repeat all" plays through the list and starts again from the first video; it keeps going even if "Auto play next" is off.
- **Sleep timer**: three dot menu > Sleep timer. 5 to 90 minutes, or "End of video". It pauses the video when time is up. It is one sleeping coroutine, so it uses no battery while waiting. It is not saved: a new video session starts with no timer.
- **Audio output**: Tracks panel > "Audio output". Lists the phone speaker, wired headset and Bluetooth devices that are connected now (the list updates when you plug or unplug). "Automatic" lets the phone decide. Some phones refuse to send sound to the speaker while a Bluetooth device is connected; that is up to the phone.
- **Find subtitles online**: Subtitles panel > "Find subtitles online". It uses SubDL (subdl.com). One-time setup: create a free account there, copy the API key (subdl.com/panel/api) and paste it in the panel. The title is filled in from the file name (add S01E02 for episodes). Tap a result and it is downloaded, converted to UTF-8 and attached to the video. The key is not included in backups. "Search on the web" opens a browser search, and "Add subtitle file" still takes a file you downloaded yourself.
- **Three dot menu** now holds the player settings too: auto play next, repeat, rotate to fit video, hold to speed up (and its speed), status bar in player, player design, seek bar design, controls shade, button opacity, plus quick buttons to every panel.
