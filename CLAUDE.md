Superpowers stuff (specs and plans) goes in the respective directories in `.superpowers/` instead of `.docs/`. The directory is git-ignored (local only). Delete finished plans, and the `.superpowers/sdd/` workspace of a finished run; open work lives in `TODO.md`.

## Build

Run Gradle from PowerShell (faster than Git Bash):

- Build: `.\gradlew.bat :app:assembleDebug`
- Unit tests (JVM + Robolectric): `.\gradlew.bat :app:testDebugUnitTest` (about 1130 tests, several minutes).
- Install on the connected phone: `.\gradlew.bat :app:installDebug`

Use current stable versions of libraries and tooling (check Maven before adding or bumping a dependency).

## Layout

Single `app` module, package `com.thelukez.unsalted`:

- `ui/` Compose screens and ViewModels (`player`, `library`, `settings`, `theme`, `components`, ...)
- `domain/` models and pure logic
- `data/mediastore`, `data/db`, `data/repository`, `data/artwork`, `data/tags`
- `playback/` media session service, queue, shuffle, restore
- `di/` Hilt modules

## Rules

- No network permission. The merged manifest must never contain `INTERNET` or `ACCESS_NETWORK_STATE` (strip ones added by libraries with `tools:node="remove"`). This might change in a future version.
- Room is the UI's only data source. MediaStore only feeds the library sync.
- The UI talks to the player only through `PlayerConnection` / `MediaController`.
- Tag writes go only through the safe-write flow.
- Plans are split per milestone group in `.superpowers/plans/`.
- A full-size overlay must not carry `pointerInput` or `clickable` unless it is meant to block touches: it hides everything below it from hit testing (this broke the whole app once, see `PlayerLayer`).
- `TODO.md`: remove an item when you fix it; open work lives there, not in the README. The README is for readers (what it is, install, build, release), no logs or per-plan feature lists.

## Live testing on device

When doing testing on a connected device via USB Debugging, tell user what to do (and not to do) to avoid interruptions.

## Keystore

NEVER attempt reading `keystore.properties` or print its contents, not even partially.
