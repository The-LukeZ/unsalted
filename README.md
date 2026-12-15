# LZMusic

An Android music player.

## Notes

The following plans are TBD:

1. M1 (done)
2. M3, M4 and M8 (done)
3. M5, M6 (the sync part of M7 is done in Plan 3)
4. Restoring playback state from M7, M9 (done)
5. M10

## TODO

### Mini-player

- Increase the mini-player bar height and make its Pause/Play button slightly larger.
- For long titles and artist names, scroll the text horizontally and fade it out at the right edge. Apply this to both the mini-player and expanded Now Playing view.

### Now Playing screen

- Make the controls clearer and position them closer to the bottom. Place Queue last, with only a small gap below it.
- Prepare HTML/CSS layout examples to compare before choosing the design.

### Settings

- Add a settings menu in a new view or activity. Include a crossfade duration setting (number of seconds): start the next song early by that duration. If playback stops during a crossfade, treat the outgoing song as complete so resume plays only the incoming song.

### Song list

- Animate a highlight on the currently playing song row, with a visualizer-like state during playback and a distinct idle state while paused.

## Plan 3 features

- Search: artists, albums and songs in grouped sections. Accent and case insensitive; every word must match, in any order. "Show all" expands a group.
- Sorting on each tab, with direction. The sort survives a force-stop. Unknown artist stays last in both directions.
- Date sorts default to newest first; the toggle reads "Oldest first".
- A-Z fast scroller on name sorts, with a letter bubble while dragging.
- Library tabs sit at the bottom, below the mini-player. Default order: Playlists, Albums, Artists, Folders. Reorder them with "Edit tab order" in the overflow menu.
- Playlists: create, rename (duplicate names are rejected), delete, reorder, add songs, remove songs.
- Built-in playlists: All songs (permanent, first in the list), Favorites, Recently added, Most played, Recently played.
- Multi-select on song lists and on album, artist and folder screens: play, add to queue, add to playlist. The toast counts duplicates.
- Favorites: the song options sheet has Add to or Remove from favorites at the top. The notification heart works too.
- Play counts: a song counts after half of it or 4 minutes, whichever comes first.
- Incremental library sync using MediaStore generations. Deleted and added files update without a rescan.
- Back never pops the root screen.

## Plan 4 features

### Restore

- The queue, the current song, the position, shuffle (with its exact order) and repeat are saved. After a force-stop or reboot the app opens on the last song, paused, at its saved position. Nothing plays and no notification shows until play is pressed.
- A Bluetooth or headset play button (and the system resume card) resumes the saved queue at the saved position and plays, even while the app is stopped. With the app stopped, the play button on a headset or car starts the saved queue.
- Songs that are gone from the library are dropped. If the current song is gone, the next surviving song becomes current at position 0.
- Phone check: restore after a force-stop was tested. Restore after a reboot and Bluetooth or car resume after a reboot were not tested on the phone yet; fix if issues appear.

### Tag editing

- Open it from "Edit tags" in the song options sheet, in the Now Playing "more" sheet (library songs only), and in the selection action bar of the album, artist, folder, playlist and search screens.
- Editable formats: MP3, FLAC, M4A and WAV. OGG is not editable: the spike showed JAudioTagger cannot write it, so the editor reports those files as unsupported. AAC and Opus are not supported either.
- Fields: title, artist, album, album artist, track, disc, year, genre, cover art (replace or remove) and, for a single song, the file name. With several songs selected, fields with different values show "multiple values" and stay unchanged unless you edit them.
- Every write is all-or-nothing per file: a backup, the edit on a copy, a check that nothing else in the file changed, then the write back. A failed check restores the original. The duration of the edited copy may differ from the original by at most 50 ms.
- Limits: at most 500 songs per edit (a longer selection shows a toast), cover art is saved as JPEG quality 90 with the longest side at most 1200 px, a file name is at most 200 characters and cannot match another file in the same folder.
- One system permission dialog per batch. If you deny it, nothing changes and the editor stays open.
- Editing the playing song pauses it for about a second, then it continues at the same spot.
- No undo. The editor closes if the app process was killed while it was open.
- Phone check (24090RA29G, Android 16, 2026-12-14/15):
  - First real write (MP3 title + rename): pass.
  - MP3: title and cover pass. M4A: pass (cover, track 3/12 kept, rename). FLAC: title and cover pass after a fix. WAV: title pass; the cover is not offered because WAV cannot store a cover.
  - Multi-select album artist: pass. Rename and duplicate-name rejection: pass.
  - Editing the playing or the paused song: pass (short pause, continues at the same spot). Denying the system dialog: pass.
  - Each song shows its own cover after a cover edit: pass.
  - Save time is about 1.3 to 1.6 s per MP3, mostly the audio check (two decodes of the audio to prove it is unchanged).
  - Car test (ID3 tags read by the car): pending, to be done with the release build.

## Tag editing notes (Plan 4)

- MediaStore keeps one cover per album. After a cover edit, the other songs of that album show whatever MediaStore returns after the rescan, which may still be the old cover or the new one.

## Small issues (Plan 4)

None of these block use. Fix if needed later.

- Clearing the queue and pressing play on a Bluetooth device within about a second can resume the old queue (the save is debounced by 1 s).
- If a Bluetooth resume is dropped half way, shuffle and repeat stay changed and the start restore is skipped until the next app start.
- A WAV file that has both an INFO chunk and an ID3 tag only gets the ID3 tag edited; the INFO title may stay old in other players.
- FLAC cover pictures are written without width and height (0x0). Most players do not care.
- A kill during the first steps of a tag write can leave a backup in `filesDir/tag-backups/` that is never swept.
- A journal entry of a song that was deleted before recovery fails on every app start and blocks that song's ID from editing.
- If closing the journal fails after a verified write, the next recovery restores the old file and the edit is lost.
- After a cover edit, the player background colour can stay old until the song changes, and the other queue items of the same album keep the old cover in the notification.
- The song list may stutter briefly after a cold start in the debug build (each row reads its file's cover). Recheck on a release build.
- The album grid, album header and playlist tiles show the album cover, not a per-song cover (by design).
- Other apps (for example Xiaomi Music) may show old tags until they rescan their own library.
- Pressing play while a song's tags are being saved restarts that song's preparation.
- After removing a cover, the per-song fallback thumbnail from Android may stay stale for a while (unverified).
- OGG files are not editable.

## Small issues (Plan 3)

None of these block use. Fix if needed later.

- The old Songs screen showed 100 songs; All songs shows 126, and the phone has about 133 music files in MediaStore. Not investigated.
- Owner once saw All songs take a couple of seconds to open and freeze the UI. It did not reproduce later (only a ~0.5 s frame drop at cold start in a debug build). Watch for it.
- Playlist reorder: `PlaylistDetailViewModel.move` has no try/catch, so a failed save (disk error) crashes the app. Picker writes already log and toast instead.
- Playlist reorder: a second drag started before Room saves the first one snaps back; the user has to redo it.
- `PlayCountTracker` has no unit test (fake `Player` + virtual clock). A count could in theory be lost if the service is torn down right as the threshold is crossed.
- Select all in All songs saves every selected id in saved state; a very large library could hit `TransactionTooLargeException`. Consider a cap.
- With an empty library the empty screen replaces every tab, user playlists included.
- Edit tab order dialog: drag only, no accessibility move up/down actions.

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
