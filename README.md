# LZMusic

An Android music player.

## Notes

The following plans are TBD:

1. M1 (done)
2. M3, M4 and M8 (done)
3. M5, M6 and the sync part of M7
4. Restoring playback state from M7, M9
5. M10

## Known small issues (left over from Plan 2)

None of these block use; the Plan 2 final review rated all of them "can wait".

### Playback and queue

- Sleep timer: resuming from a finished or stopped queue (play pressed while `playWhenReady` is already true) skips `onPlayWhenReadyChanged`, so `SleepTimer.onPlaybackStarted()` is not called. Also call it from `onIsPlayingChanged(true)` (idempotent).
- `reshuffleFromCurrent` builds the queued block in list-index order, not play order; a user-reordered shuffled queue could be re-sorted.
- `ShufflingPlayer`: adding into an empty queue with shuffle on gives sequential order; `moveMediaItems`/`replaceMediaItems` are not overridden; the unflagged insert-at-current+1 branch has no caller since "Play next" was removed.
- Shuffle guard (13a) stays armed until the first media item transition (single-item queue); its KDoc should call it speculative. `CommandsRelay` briefly re-sends the raw command set before the augmented one.
- `moveInPlayOrder` takes list positions (queue entries skip non-library items); send player indices instead. `canUseSleepTimerCommands` also guards the move command (rename).
- Error-skip streak is not reset on queue replacement and keeps counting while paused; no direct test for the decoder-error skip range.
- "Go to album/artist" on queue items from other apps opens an empty screen.
- `clearUserQueue` removes items one by one (brief intermediate queue states); its toast shows even if the controller is disconnected.
- `MediaControllerPlayerConnection`: a failed connect drops queued commands without a log; command queue/release logic has no unit tests; the position ticker keeps running with a frozen value after `onStop`.
- `queueEntries()` is recomputed on every timeline change on the main thread; not measured on 10k-song queues.
- Notification heart can flash the previous song's state for one frame on song change.

### Library and sync

- Rename rescan (13h): one `scanFile` call per song (batch them); no `OnScanCompletedListener` logging when the scan is refused; `@Suppress("DEPRECATION")` missing on `Media.DATA`; dead `CancellationException` catch; full-library maps built on every sync; missing tests (throwing rescanner, blank path, filter-rejected rename).
- `LibraryUiState.rootSongs` is recomputed on every `copy()` (now also on each favorite toggle).
- `AlbumDetailScreen` still resolves the tapped song's index in the screen lambda (other lists do it in the ViewModel).
- Share: `contentResolver.getType` is still a main-thread MediaStore call from the UI; carry the MIME type in `Song` instead.
- `ArtworkColorSource` caches a transient load failure as "no artwork" forever; no `runCatching` around Palette/bitmap work.

### Player UI

- Now Playing: collapse only from the header; artwork drag blocks scroll at large font; bottom inset read in composition recomposes the nav host per frame during the animation; sheet rows lack `Role.Button`; sheet hide skips the exit animation.
- Landscape in narrow split screen leaves a thin right column (cap artwork width at ~50%).
- Queue screen: highlight may jump during a drag; the list may snap back on drop before the player updates; a dragging flag could stick if the row leaves composition; a second remove before the queue updates uses a stale index; the overlay root lets taps in the hint/status-bar strips fall through; no move up/down accessibility actions; `queue_now_playing` string unused.
- Sleep timer UI: "0:00" can flash for one frame; remaining time is truncated (a fresh 15 min shows 14:59); indicator text has no max lines (large font); custom field hint hard-codes "1 to 720"; no IME Done.
- Equalizer: a `SecurityException` shows the misleading "no equalizer app" toast; an extras update without the key overwrites the known audio session id with null.
- Swipe to queue: the haptic repeats on back-and-forth threshold crossings; the row fill uses `colorScheme.background` (seam on other surfaces).
- Song options sheet: closes on rotation; lower rows can sit below the fold at very large font sizes; header has no heading semantics; "Added to queue" toast is duplicated between swipe and sheet (shared helper).
- Light theme: queue tint contrast and `onTertiary` untested (app defaults to dark).

### Code and tests

- Favorite marker spacing is repeated in three rows (helper); `QueueRow` has no Compose test; `QueueViewModel` seeds favorites with an empty set.
- Missing or weak tests: session `onConnect`/`onCustomCommand`, Now Playing ViewModel actions, `seekTo` with duration 0, sleep timer callback wiring and 720-minute boundary, landscape composable wiring, accent bar drawing/RTL, swipe offset/toast.
- Cleanup: double blank lines in four ViewModels; `UserQueue.kt` KDoc on a constant; duplicated `button_shuffle` string; `isAlbumArtUri` uses `Char::isDigit` (use '0'..'9'); possibly unneeded `@OptIn(ExperimentalFoundationApi::class)`; long lines; import order; fully qualified names in tests; `assertTrue(!x)` instead of `assertFalse`.
