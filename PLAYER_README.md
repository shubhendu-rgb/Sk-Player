# Sk Player rewrite: Stage 2 (player)

Source: `app/src/main/java/com/example/player/`

| File | Job |
|---|---|
| `PlayerEngine.kt` | ExoPlayer, track selector, browser-like headers, buffers sized for low-RAM phones |
| `PlayerSession.kt` | All player state and actions. Created on open, released on close. Also `PlayerHost` for volume keys, PiP and lifecycle |
| `AudioFx.kt` | Equalizer, bass boost, 3D audio, volume boost. Created only while a video is open |
| `Filters.kt` | 14 colour filters, applied to the video surface on the GPU |
| `ScrubPreview.kt` | Frame above the seek bar while scrubbing. On demand, small LRU, no files |
| `PlayerNotifications.kt` | MediaSession and notification with Previous / Play-Pause / Next |
| `PipHelper.kt` | Picture-in-Picture with the same three buttons |
| `PlayerGestures.kt` | One handler for tap, double tap, hold, scrub, brightness, volume, pinch |
| `SeekBars.kt` | 4 seek bar styles (Default, Wavy, Slim, Squiggly), fills only |
| `PlayerDesigns.kt` | 6 designs as colour and shape tables |
| `PlayerPanels.kt` | Speed, Effects, Tracks, Subtitles, Filters, Quality and Codec, More |
| `PlayerScreen.kt` | The screen that ties everything together |

## Wiring (done in stage 3 when MainActivity is rewritten)
```kotlin
// show the player
val pb by playbackVm.state.collectAsStateWithLifecycle()
pb.current?.let { item ->
    PlayerScreen(
        item = item, startMs = pb.startPositionMs,
        hasPrevious = pb.hasPrevious, hasNext = pb.hasNext,
        settingsStore = graph.settings,
        onPrevious = playbackVm::previous, onNext = playbackVm::next,
        onEnded = { playbackVm.onEnded(settings.autoPlayNext) },
        onProgress = playbackVm::saveProgress,
        onClose = playbackVm::stop,
    )
}

// MainActivity
override fun onKeyDown(code: Int, e: KeyEvent): Boolean =
    if ((code == KEYCODE_VOLUME_UP || code == KEYCODE_VOLUME_DOWN) && PlayerHost.onVolumeKey(code == KEYCODE_VOLUME_UP)) true
    else super.onKeyDown(code, e)
override fun onUserLeaveHint() { PlayerHost.onUserLeaveHint(this) }
override fun onPictureInPictureModeChanged(isInPip: Boolean, c: Configuration) {
    super.onPictureInPictureModeChanged(isInPip, c); PlayerHost.onPipChanged(isInPip)
}
```
Manifest: `android:supportsPictureInPicture="true"` on the activity (already present in the old manifest).

## Changes you should know about
- Subtitle delay now really works, but only "later" (0 to +10 s). The old control changed a number that was never applied. "Earlier" is not possible because cues arrive live at their display time.
- Filters: the old code defined 14 filters but only 6 were reachable. All 14 are now in the Filters panel.
- Quality limit (Auto/1080p/720p/480p/360p) and codec preference (H.264/H.265) are kept in the Quality & Codec panel. These apply to adaptive streams only, as before.
- Scrub preview is generated on demand instead of building a sprite sheet on disk.
- Buffers are 10-20 s on low-RAM phones (was a fixed 50 s).
- Seek bar animation runs only while playing with controls visible.
- The notification, MediaSession, audio effects and scrub retriever exist only while the player is open.
