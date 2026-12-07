# Rewrite audit against FEATURES.md

Status: DONE, CHANGED (works differently on purpose), REMOVED (you asked), or OPEN (not done yet).

| Area | Status | Notes |
|---|---|---|
| Splash screen | REMOVED | as requested |
| Cloud tab and sample streams | REMOVED | as requested |
| Demo / simulated data | REMOVED | as requested |
| Open video from other apps (VIEW intent) | DONE | `MainActivity.handleIntent` |
| Cleanup service (clears notification on swipe-away) | DONE | `AppCleanupService` |
| Update checker + dialog | DONE | GitHub latest release, "Later" remembers version |
| Permission banners (media, all-files) | DONE | rescans when access changes |
| Tabs: Local, Folders, Statuses | DONE | only the visible tab is composed |
| Swipe between tabs | DONE | setting `Swipe to change tabs` |
| Header: logo, label, refresh/info (statuses), network stream, drawer | DONE | |
| Quick Resume (Resume / Start Over) | DONE | |
| Hidden videos (two-finger swipe, hint, unhide dialog) | DONE | |
| Wallpaper, toolbar offset | DONE | |
| Local: grid/list, sorting, selection, item menu, details, rename, delete | DONE | |
| Batch: hide, delete, extract audio, add to playlist, share | DONE | audio is saved as .m4a/.webm/.3gp (real container) |
| Folders: list, total size, rearrange, detail with sort and path | CHANGED | rearrange uses up/down arrows, not drag |
| Playlists: create, delete, add, remove, reorder, Play All | DONE | the built-in TV playlist was removed (also deleted from existing installs) |
| Auto Detect Series | DONE | rewritten |
| Network streams: add, recent, suggested channels | DONE | |
| TV channel guide (Now / History / Upcoming) | CHANGED | generated schedule removed (it was fake data). Channel Info shows name, address, LIVE |
| Statuses: scan, filters, preview, save, rename, delete, info | DONE | |
| Status "save" notification and its clear action | OPEN | a toast is shown instead |
| Player (all items in PLAYER_README.md) | DONE | |
| Themes (12), custom font, corner radius, button/player opacity, reset | DONE | |
| UI blur | CHANGED | blurs the wallpaper and softens the drawer (Android 12+); the old Haze effect is not used |
| "Sliders & buttons options" | OPEN | I could not tell what this setting did in the old UI. Tell me and I will add it |
| Control UI settings, sorting, grid size, player/seek designs, subtitle settings | DONE | |
| Clear Cache / Clear History | DONE | |
| Security: lock code, secret key, fingerprint, attempts, Reset Lock | CHANGED | full-screen PIN pad instead of dialogs; codes stored as hashes |
| Backup export / import | DONE | settings, playlists, recents, streams. Lock data is never exported |
| About + developer avatar | DONE | |
| Thumbnails | CHANGED | the system's own thumbnail is read once and saved as a small WebP in the app cache (ThumbStore); later scrolls and app starts read only that file. See PERFORMANCE_NOTES.md |
| Old preference keys and database | REMOVED | as requested |

| History (toolbar icon): watch list with resume, remove, clear | DONE | replaces the Recently Played bar on the main screen |
| Folders / Playlists / Network switch | CHANGED | one pill with icons, placed just above the main dock |
| Settings > Updates | CHANGED | shows the release notes (what changed) for the latest version |
| App background opacity | DONE | new slider; controls how much the wallpaper shows. Player controls shade is a separate slider |
| Player: filters button, orientation-aware rotate icon | DONE | |
| Seek bars | CHANGED | your original code is back (Default, Wavy, Slim, Squiggly), with a preview picker in Settings |
| History rule | CHANGED | only videos watched for more than a minute are remembered and resumed; history keeps up to 300 |
| Folder sort | CHANGED | one sort icon with a menu |
| Recent streams: Clear | DONE | with confirmation |
| Statuses empty state | CHANGED | button opens WhatsApp; the list refreshes when you come back. 'Choose folder' is still in the info dialog |
| Scrub preview | CHANGED | larger, white outline (requested), time shown on the picture |
| Navigation area | CHANGED | dark gradient behind the dock and system navigation bar |
| Picture-in-Picture | CHANGED | starts only from its button; leaving the app pauses the video; closing the small window stops the sound |
| Player gestures | CHANGED | seeking, volume and brightness hide the control buttons; messages sit just above the pause button; scrub preview floats above the seek bar |
| YouTube links | NEW | NewPipe Extractor; see YOUTUBE_README.md. Not tested against live YouTube in this environment |
| Playback errors | CHANGED | plain-language reasons (HTTP code, not a direct link, no connection); plain links without an extension are retried as HLS then DASH |
