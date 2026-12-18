# TODO

Open work. Remove an item when it is fixed.

## Before the first release

1. Phone checks that still count: restore after a reboot, and Bluetooth or car resume after a reboot.
2. LGPL 2.1 section 6 for JAudioTagger: ship the LGPL 2.1 text and the JAudioTagger notice with the APK (a licenses file plus a Settings row).
3. Dry-run the `Release` workflow with a test tag, then delete the test release and tag.

R8 stays off for the first release (fix the `ShufflingPlayer` proxy match first, see Cleanups).

## Next

- Crossfade duration setting (number of seconds): start the next song early by that duration. If playback stops during a crossfade, treat the outgoing song as complete so resume plays only the incoming song. Needs its own plan: a real crossfade needs a second player instance (session, queue saving, play counts and the equalizer all assume one).
- Wear OS verification as its own plan (spec: `.superpowers/specs/2026-12-16-unsalted-wear-verification-design.md`, not yet approved).
- Google Play: needs its own plan (closed testing first, research the requirements).
- Homepage at `unsalted.thelukez.com`. GitHub Releases is the download page until then.
- Optional: hybrid RSA plus ML-DSA signing key later.

## Bugs

- Status bar icon switch uses the 0.5 sheet progress, not the moment the dark sheet reaches the bar, and the first frame after rotation or a first song load uses the theme style (short flicker).
- Playing a song from the notification or a Bluetooth button while its tags are being saved still restarts the preparation (in-app play waits).
- After removing a cover, the per-song fallback thumbnail from Android may stay stale for a while (unverified).
- Once All songs took a couple of seconds to open and froze the UI. It did not reproduce (only a ~0.5 s frame drop at cold start in a debug build). Watch for it.
- Queue screen: the highlight may jump during a drag.
- The sheet can stay slightly open after a grab during a settle followed by a horizontal drag (seek bar or queue row swipe); the next vertical drag settles it.
- Sheet animations started in code (back collapse, tap on the mini-player) and foundation flings are not owned by the sheet settler, so a grab during them may still jitter.
- A trackpad two-finger scroll may not register as a mouse wheel, so it can still pull the sheet at the top.
- Settings shows the default values (Dark, 30 s) for one frame before the stored ones load.

## Phone checks not done yet

- Largest font size on Settings, the song options sheet and the sleep timer.
- Restore after a reboot, and Bluetooth or car resume after a reboot. A dropped Bluetooth resume puts shuffle and repeat back and does not skip the start restore (unit-tested only).
- Car test: ID3 tags edited with the tag editor read correctly in the car; the equalizer stays applied across connect, skip and reconnect without opening its screen.
- Song list scroll after a cold start in a release build (the song list may stutter briefly after a cold start in the debug build, each row reads its file's cover).
- System bar icons with Now Playing expanded in the light theme, and with the options and sleep timer sheets open.
- `queueEntries()` is recomputed on every timeline change on the main thread; not measured on 10k-song queues.

## Cleanups and test gaps

- Share from the Now Playing sheet still reads the MIME type with `contentResolver.getType` (a main-thread MediaStore call), because `QueueItem` carries no MIME type.
- `QueueViewModel` seeds favorites with an empty set; give `FavoritesRepository` a `StateFlow` of ids (`favoriteIds` is a plain `Flow`, so this needs a repository API change).
- About 220 lines over 120 characters remain, outside `playback/`, `ui/player/` and `ui/components/`.
- `ShufflingPlayer` matches `onAvailableCommandsChanged` by `method.name`; match on `args?.singleOrNull() is Player.Commands` before enabling R8.
- Lower minSdk than 33 needs a `READ_EXTERNAL_STORAGE` branch in `AudioPermission.kt`.
- Tests to add: a real-ExoPlayer test that `seekToNextMediaItem` reports SEEK, `ErrorSkipPolicy` clearing on Stop, `EditRecovery` with a throwing `hasRow`, grab-stops-settle and mouse wheel on the new player touch chains, `AppearanceGate` applying the bar style, a text-on-surfaceContainer pair in `ThemeContrastTest`, `PlayCountTrackerTest` with separate scopes, tab-order Move up/down actions.
- Possible splits: `QueueScreen.kt` drag tracker into `QueueDrag.kt`, the pointer and settle code of `SheetNestedScroll.kt` into `SheetGestures.kt`.
- Sync: `LibrarySyncer` depends on `TagEditCoordinator` only for `rescanTimeoutMs` (move it next to `MediaRescanner`); the sync lock can be held up to 30 s on a hung scanner.
- Tag edit: the backup sweep matches by normalized absolute path; a verified write with a failed journal close leaves Room stale until the next sync; an INFO year with a full date rejects the edit (fails safe).
- CI: cold-cache dependency downloads flake now and then (foojay plugin, Maven Central 429). Rerun the job.
