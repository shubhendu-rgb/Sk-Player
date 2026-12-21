# Sk Player — Player Architecture

Source: `app/src/main/java/com/example/player/`

<div align="center">
  <sub>⬅️ <i>Swipe left / right to browse all player screenshots</i> ➡️</sub>
<table>
  <tr>
    <td align="center" valign="middle">
      <b>Modern&nbsp;Player&nbsp;HUD</b><br /><br />
      <img src="assets/screenshots/player-controls.webp" alt="Player HUD" width="415" /><br /><br />
      <sub>Squiggly&nbsp;seek&nbsp;bar,&nbsp;tracks,&nbsp;subtitles,&nbsp;favourites,&nbsp;filters,&nbsp;queue&nbsp;&amp;&nbsp;PiP</sub>
    </td>
    <td align="center" valign="middle">
      <b>Auto&nbsp;Enhance&nbsp;&amp;&nbsp;15&nbsp;Filters</b><br /><br />
      <img src="assets/screenshots/player-filters.webp" alt="Filters and Auto Enhance" width="415" /><br /><br />
      <sub>GPU&nbsp;contrast,&nbsp;colour&nbsp;&amp;&nbsp;Android&nbsp;13+&nbsp;sharpening&nbsp;stacked&nbsp;with&nbsp;15&nbsp;presets</sub>
    </td>
    <td align="center" valign="middle">
      <b>Queue,&nbsp;Repeat&nbsp;&amp;&nbsp;Shuffle</b><br /><br />
      <img src="assets/screenshots/player-queue.webp" alt="Queue Panel" width="415" /><br /><br />
      <sub>Frosted&nbsp;thumbnail-tinted&nbsp;panel&nbsp;with&nbsp;live&nbsp;queue&nbsp;counter&nbsp;&amp;&nbsp;instant&nbsp;jump</sub>
    </td>
    <td align="center" valign="middle">
      <b>Audio&nbsp;Effects&nbsp;&amp;&nbsp;200%&nbsp;Boost</b><br /><br />
      <img src="assets/screenshots/player-audio-effects.webp" alt="Audio Effects Panel" width="415" /><br /><br />
      <sub>Loudness&nbsp;booster,&nbsp;multi-band&nbsp;Equalizer,&nbsp;Bass&nbsp;Boost&nbsp;&amp;&nbsp;3D&nbsp;Virtualizer</sub>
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

- **Repeat & shuffle** (Off / Repeat this video / Shuffle): in the Queue list under "Auto play next" and in the three dot menu. "Repeat this video" is handled by the player itself, so there is no gap. "Shuffle" plays every item in random order before repeating, and Next / Previous follow the shuffle order too.
- **Sleep timer**: three dot menu > Sleep timer. 5 to 90 minutes, or "End of video". It pauses the video when time is up. It is one sleeping coroutine, so it uses no battery while waiting. It is not saved: a new video session starts with no timer.
- **Audio output**: Tracks panel > "Audio output". Lists the phone speaker, wired headset and Bluetooth devices that are connected now (the list updates when you plug or unplug). "Automatic" lets the phone decide. Some phones refuse to send sound to the speaker while a Bluetooth device is connected; that is up to the phone.
- **Find subtitles online**: Subtitles panel > "Find subtitles online". It uses SubDL (subdl.com). One-time setup: create a free account there, copy the API key (subdl.com/panel/api) and paste it in the panel. The title is filled in from the file name (add S01E02 for episodes). Tap a result and it is downloaded, converted to UTF-8 and attached to the video. The key is not included in backups. "Search on the web" opens a browser search, and "Add subtitle file" still takes a file you downloaded yourself.
- **Three dot menu** now holds the player settings too: auto play next, repeat, rotate to fit video, hold to speed up (and its speed), status bar in player, player design, seek bar design, controls shade, button opacity, plus quick buttons to every panel.


## Formats, Decoders and Seeking (9.5)

- **Software decoders**: FFmpeg decoders (NextLib) are built in behind the phone's hardware decoders. When the hardware cannot play a video or its sound
  (AC3 / EAC3 / DTS / TrueHD, HEVC or VP9 on a weak phone) the software decoder takes over by itself. *Settings > Player > Software decoding* tries the
  software decoder first, like MX Player's SW. APK size grows because of the native libraries (arm64-v8a and armeabi-v7a only).
- **Containers**: MP4, MKV, WebM, AVI, FLV, MPEG-TS/PS, Ogg, WAV and the audio formats. WMV/ASF and RealMedia are not supported.
- **MKV / WebM without a seek index** (typical for files saved from a browser): Media3 plays them but cannot seek, so every jump restarted at 0:00.
  `MatroskaScanner` + `SeekableMatroskaExtractor` (`player/SkExtractors.kt`) read such a file themselves, find its duration and jump by looking at cluster
  time stamps, like FFmpeg does. Only for files on the phone (not web links); files that already have a seek index are not touched.


## VLC Engine, Audio Sync and Online Quality (9.6)

- **VLC engine (libVLC 3.7)**: `player/vlc/VlcEngine.kt` + `VlcPlayerScreen.kt`. It is a separate screen with its own simple controls (play/pause, 10 s, previous/next, seek bar,
  double tap, a Tracks panel with audio, subtitles, speed, picture shape and audio sync). The normal player (Media3) is not touched. It starts by itself when Media3
  cannot read or decode a local file or web video (*Settings > Player > VLC engine as backup*), or from *player > More > Play with VLC engine*. YouTube links never go
  there (they have their own reader). Not in the VLC screen: Picture-in-Picture, background audio, notification, queue panel, favourites, filters.
  APK size: libVLC adds about 20 MB per CPU type (arm64 and armv7 are kept).
- **Audio sync** (Tracks): `AudioSyncRenderer` shifts the clock of the audio renderer, so the picture moves against the sound. Per video, reset for the next one. The
  seek bar and subtitles follow the picture clock, so they are off by the same amount.
- **Default online quality**: `Settings.onlineQuality` (Auto / 1080p / 720p / 480p / 360p) is the starting quality of YouTube and web streams.
- **Backgrounds**: built-in pictures live in `app/src/main/assets/backgrounds/`; add a file there and an entry in `BuiltInBackgrounds` (`ui/settings/BackgroundPicker.kt`).
- **Support page**: `ui/settings/SupportPage.kt` draws the QR (ZXing core) from the UPI link in the colours of the theme.


## Full and Lite Versions

The app is built in two versions from the same code (Gradle product flavors, `engine` dimension):

| | Full | Lite |
|---|---|---|
| VLC engine (libVLC) | yes | no (about 20 MB per CPU type smaller) |
| Everything else | same | same |

- The VLC code lives in `app/src/full/.../player/vlc/` (the real engine and screen) and `app/src/lite/.../player/vlc/` (a tiny stand-in screen). Both have
  `VlcSupport.AVAILABLE`; in Lite it is `false`, so the "VLC engine as backup" setting, the automatic backup and *More > Play with VLC engine* are hidden.
- libVLC is a dependency of the full version only: `"fullImplementation"("org.videolan.android:libvlc-all:...")`.
- Build: `./gradlew assembleFullRelease` and `./gradlew assembleLiteRelease` (`assembleRelease` builds both). APKs are in
  `app/build/outputs/apk/full/release/` and `.../lite/release/`, with one APK per CPU type plus a universal one.
- Both versions have the same package name and version number, so one can be installed over the other. The About dialog shows "(Lite)" in the lite version.
