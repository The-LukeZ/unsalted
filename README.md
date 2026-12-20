# Unsalted

![Unsalted: a local music player for Android](.github/social-preview.png)

A local music player for Android. It plays the music already on your phone, edits tags safely, and has no network access.

## Features

- Library by songs, albums, artists, folders and playlists, with search and sorting. Tab order is yours to change.
- Now Playing sheet with album-based colors, a queue you can reorder, shuffle and repeat modes, and a sleep timer (minutes or end of track).
- Favorites, playlists and play counts, kept in an on-device database.
- Tag editor: title, artist, album, album artist, track, disc, year, genre and cover art. Writes go through a safe flow that keeps a backup and verifies the result.
- Media notification, Bluetooth and car controls, and resume after a restart.
- System equalizer support, light and dark theme, optional wallpaper colors.
- Available in English (US and UK), German, French, Spanish, Italian, Portuguese (Brazil), Russian, Polish, Turkish, Hindi, Indonesian, Chinese (Simplified) and Japanese. Follows the system language; change it in Settings.
- No network permission. The merged release manifest is checked in CI to make sure it stays that way.

## Requirements

Android 13 (API 33) or newer. The app asks for the audio permission to read your library.

## Install

Download the signed APK from the [Releases page](https://github.com/The-LukeZ/unsalted/releases) and open it on the phone. Android asks once to allow installs from the browser or file manager you used.

## Build from source

Needs JDK 21 and the Android SDK (set `sdk.dir` in `local.properties`).

```
./gradlew :app:assembleDebug         # debug APK
./gradlew :app:testDebugUnitTest     # unit tests (JVM + Robolectric)
./gradlew :app:lintDebug
```

The project is a single `app` module. Room is the UI's only data source, MediaStore only feeds the library sync, and the UI reaches the player only through `PlayerConnection`.

## Releasing

Releases are cut from a green `main`.

1. `git tag vX.Y.Z` and `git push origin vX.Y.Z`. The tag is the only version input: `v1.2.3` becomes versionName `1.2.3` and versionCode `10203` (minor and patch stay at 99 or below).
2. The `Release` workflow builds and signs the APK and AAB, checks the signature and the manifest, and creates a **draft** GitHub release with generated notes. A suffix such as `v1.2.3-rc1` makes it a pre-release.
3. Open the draft, check the APK name (`unsalted-X.Y.Z.apk`) and the notes, then publish.

Signing needs four repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. For local release builds, put `storeFile`, `storePassword`, `keyAlias` and `keyPassword` in a git-ignored `keystore.properties`.

The keystore and its passwords live outside git, with two backups. Losing the keystore means installed copies can never be updated. Do not upload to Google Play before the keystore is chosen as the app signing key.

## Known limitations

- OGG files cannot be edited (the tag library cannot write them). AAC and Opus are not supported.
- Album views show the album cover from MediaStore, so they may show an old cover after a cover edit. Songs show their own embedded cover.
- Other apps (for example Xiaomi Music) may show old tags until they rescan their own library.
- Below Android 13 the audio permission does not exist, so the library would never load.
- In the light theme, primary and tertiary text on some surfaces has a contrast of about 4.0 to 4.3, below WCAG AA (4.5).

Open work and known bugs are tracked in [TODO.md](TODO.md).

## License

PolyForm Noncommercial 1.0.0 (source-available, free for noncommercial use). See [LICENSE](LICENSE) and [NOTICE](NOTICE) for the third-party components. The app shows the JAudioTagger notice and the LGPL 2.1 text under Settings, Open source licenses.
