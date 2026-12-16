# LZMusic

An Android music player. Milestones M1 to M10 are done (Plans 1 to 6). Debug build only so far.

## TODO

### Before the first release

In this order:

1. Rename the project to "Unsalted" (insider joke with a few Discord friends: we are 8 people named "butter" in a Discord; 'Unsalted' fits because this thing is "without bloat"). This changes `applicationId` and the app name, so do it before anything is installed or published; changing the `applicationId` later makes a different app.
2. Fix the light-theme queue bug (system bar icons almost invisible, see "Bugs to fix").
3. Release signing: create a keystore (kept out of git), add a `signingConfig` for the release build type.
4. Build the release variant and install it on the phone.
5. Release-build phone checks: the car test (ID3 tags and the equalizer, see "Phone checks not done yet") and the song list scroll after a cold start.
6. Phone checks that still count for the release: restore after a reboot, and Bluetooth or car resume after a reboot.
7. Check `backup_rules` and `data_extraction_rules` for the Room database and DataStore, since `allowBackup` is on.
8. Add a LICENSE and read the JAudioTagger license terms (LGPL) before distributing.

R8 stays off for the first release (fix the `ShufflingPlayer` proxy match first).

### Next

- Add a crossfade duration setting (number of seconds): start the next song early by that duration. If playback stops during a crossfade, treat the outgoing song as complete so resume plays only the incoming song. Deferred to its own plan: a real crossfade needs a second player instance (session, queue saving, play counts and the equalizer all assume one).
- Wear OS verification as its own plan (spec: `.superpowers/specs/2026-12-16-lzmusic-wear-verification-design.md`, not yet approved).

### Bugs to fix

- Light theme, queue open: the system bar icons stay light on the light queue background, so clock and battery are almost invisible. `PlayerBarIcons` (`PlayerLayer.kt`) only sees the sheet progress; pass `showQueue` and use light icons only for `expanded && !showQueue` in a light theme. Add a test.
- `QueueRowTest.accentBarIsOnTheLeftInLtr` fails in about half of the full-suite runs (blank Robolectric pixel capture; passes alone). Harden or retire the pixel probe; `QueueRowColorsTest` already covers the colors.
- Status bar icon switch uses the 0.5 sheet progress, not the moment the dark sheet reaches the bar, and the first frame after rotation or a first song load uses the theme style (short flicker).
- Playing a song from the notification or a Bluetooth button while its tags are being saved still restarts the preparation (in-app play waits).
- After removing a cover, the per-song fallback thumbnail from Android may stay stale for a while (unverified).
- Once All songs took a couple of seconds to open and froze the UI. It did not reproduce (only a ~0.5 s frame drop at cold start in a debug build). Watch for it.
- Queue screen: the highlight may jump during a drag.
- Known limitations below that are really bugs: the sheet staying slightly open, light-theme contrast, the Settings flicker.

### Phone checks not done yet

- Largest font size on Settings, the song options sheet and the sleep timer.
- Restore after a reboot, and Bluetooth or car resume after a reboot. A dropped Bluetooth resume puts shuffle and repeat back and does not skip the start restore (unit-tested only).
- Car test: ID3 tags edited with the tag editor read correctly in the car; the equalizer stays applied across connect, skip and reconnect without opening its screen.
- Song list scroll after a cold start in a release build (the song list may stutter briefly after a cold start in the debug build, each row reads its file's cover).
- System bar icons with Now Playing expanded in the light theme, and with the options and sleep timer sheets open.
- `queueEntries()` is recomputed on every timeline change on the main thread; not measured on 10k-song queues.

### Small cleanups and test gaps

- Share from the Now Playing sheet still reads the MIME type with `contentResolver.getType` (a main-thread MediaStore call), because `QueueItem` carries no MIME type.
- `QueueViewModel` seeds favorites with an empty set; give `FavoritesRepository` a `StateFlow` of ids.
- About 220 lines over 120 characters remain, outside `playback/`, `ui/player/` and `ui/components/`.
- `ShufflingPlayer` matches `onAvailableCommandsChanged` by `method.name`; match on `args?.singleOrNull() is Player.Commands` before enabling R8.
- Tests to add: a real-ExoPlayer test that `seekToNextMediaItem` reports SEEK, `ErrorSkipPolicy` clearing on Stop, `EditRecovery` with a throwing `hasRow`, grab-stops-settle and mouse wheel on the new player touch chains, `AppearanceGate` applying the bar style, a text-on-surfaceContainer pair in `ThemeContrastTest`, `PlayCountTrackerTest` with separate scopes, tab-order Move up/down actions.
- Possible splits: `QueueScreen.kt` drag tracker into `QueueDrag.kt`, the pointer and settle code of `SheetNestedScroll.kt` into `SheetGestures.kt`.
- Sync: `LibrarySyncer` depends on `TagEditCoordinator` only for `rescanTimeoutMs` (move it next to `MediaRescanner`); the sync lock can be held up to 30 s on a hung scanner.
- Tag edit: the backup sweep matches by normalized absolute path; a verified write with a failed journal close leaves Room stale until the next sync; an INFO year with a full date rejects the edit (fails safe).

## Known limitations

By design or not worth fixing now.

- OGG files are not editable (JAudioTagger cannot write them). AAC and Opus are not supported either.
- Songs show their own embedded cover. Album views (grid, header, album search results, playlist tiles) show the album cover from MediaStore, not per-song covers, and may still show the old cover after a cover edit.
- Other apps (for example Xiaomi Music) may show old tags until they rescan their own library.
- The queue screen, the song options sheet and the sleep timer sheet follow the theme (light in the light theme). Only Now Playing stays dark.
- Sheet animations started in code (back collapse, tap on the mini-player) and foundation flings are not owned by the sheet settler, so a grab during them may still jitter.
- A trackpad two-finger scroll may not register as a mouse wheel, so it can still pull the sheet at the top.
- About 220 lines over 120 characters remain, outside `playback/`, `ui/player/` and `ui/components/`.
- `QueueViewModel` seeds favorites with an empty set (`FavoritesRepository.favoriteIds` is a plain `Flow`, so the current value needs a repository API change).
- Debug build only so far: there is no release signing yet.
- The sheet can stay slightly open after a grab during a settle followed by a horizontal drag (seek bar or queue row swipe); the next vertical drag settles it.
- In the light theme, primary and tertiary text on surfaceContainer has a contrast of about 4.0 to 4.3, below WCAG AA (4.5).
- Settings shows the default values (Dark, 30 s) for one frame before the stored ones load.
- The proxy match by `method.name` in `ShufflingPlayer` is latent while R8 is off. Fix it (match on `args?.singleOrNull() is Player.Commands`) before enabling R8.
