# Sk Player (rewrite)

Package `com.skplayer.org`, versionName 7.0. Kotlin, Jetpack Compose, Media3, Room, Coil.

## Build
Open in Android Studio, let Gradle sync, run the `app` configuration. Release signing reads
KEYSTORE_PATH / STORE_PASSWORD / KEY_PASSWORD from the environment, as before.
This code was written without a compiler. Expect a few small compile errors on the first build.

## Structure
- `core/`: data, settings, database, scanning, file operations, repository, per-section view models
- `player/`: player engine, effects, gestures, panels, notification, PiP
- `ui/`: theme, tabs (local, folders, status), hidden videos, settings drawer, lock screen, about, app root
- `MainActivity.kt`, `AppGraph.kt`, `AppCleanupService.kt`
