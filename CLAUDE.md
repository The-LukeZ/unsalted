Superpowers stuff (specs and plans) goes in the respective directories in `.superpowers/` instead of `.docs/`.

## Build

Run Gradle from PowerShell (faster than Git Bash):

- Build: `.\gradlew.bat :app:assembleDebug`
- Unit tests (JVM + Robolectric): `.\gradlew.bat :app:testDebugUnitTest`
- Install on the connected phone: `.\gradlew.bat :app:installDebug`

Use current stable versions of libraries and tooling (check Maven before adding or bumping a dependency).

## Layout

Single `app` module, package `com.thelukez.lzmusic`:

- `ui/` Compose screens and ViewModels
- `domain/` models and pure logic
- `data/mediastore`, `data/db`, `data/repository`
- `playback/` (from Plan 2)
- `di/` Hilt modules

## Rules

- No network permission. The merged manifest must never contain `INTERNET` or `ACCESS_NETWORK_STATE` (strip ones added by libraries with `tools:node="remove"`). This might change in a future version.
- Room is the UI's only data source. MediaStore only feeds the library sync.
- The UI talks to the player only through `PlayerConnection` / `MediaController`.
- Tag writes go only through the safe-write flow.
- Plans are split per milestone group in `.superpowers/plans/`.

## Live testing on device

When doing testing on a connected device via USB Debugging, tell user what to do (and not to do) to avoid interruptions.
