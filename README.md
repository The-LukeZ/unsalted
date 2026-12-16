# LZMusic

An Android music player.

## Notes

The following plans are TBD:

1. M1 (done)
2. M3, M4 and M8 (done)
3. M5, M6 (the sync part of M7 is done in Plan 3)
4. Restoring playback state from M7, M9 (done)
5. M10 (done)

## TODO

- Change Project name to "Unsalted" (insider joke with a few Discord friends - we are 8 people named "butter" in a Discord; 'Unsalted' fits because of this thing is "without bloat")

## Backlog

- Add a crossfade duration setting (number of seconds): start the next song early by that duration. If playback stops during a crossfade, treat the outgoing song as complete so resume plays only the incoming song.
  - Deferred to its own plan: a real crossfade needs a second player instance (session, queue saving, play counts and the equalizer all assume one).

## Plan 3 features

- Search: artists, albums and songs in grouped sections. Accent and case insensitive; every word must match, in any order. "Show all" expands a group.
- Sorting on each tab, with direction. The sort survives a force-stop. Unknown artist stays last in both directions.
- Date sorts default to newest first; the toggle reads "Oldest first".
- A-Z fast scroller on name sorts, with a letter bubble while dragging.
- Library tabs sit at the bottom, below the mini-player. Default order: Playlists, Albums, Artists, Folders. Reorder them with "Edit tab order" in Settings.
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
- A Bluetooth or headset play button (and the system resume card) resumes the saved queue at the saved position and plays, even while the app is stopped.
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
  - Save time is about 1.3 to 1.6 s per MP3, mostly the audio check (two reads of the audio samples to prove they are unchanged).
  - Car test (ID3 tags read by the car): pending, to be done with the release build.

## Plan 5 features

- Mini-player: 72 dp tall with a square 56 dp white Play/Pause block.
- Long titles and artist names scroll and fade out at the right edge, in the mini-player and on Now Playing. Text that fits stays still.
- The playing song is highlighted in song lists (All songs, albums, playlists, search): a tint, an accent title and three bars that move while playing and stand still while paused.
- Now Playing: artwork lower, seek bar right above the controls, and a compact Queue button last with a 16 dp gap below it. The controls are one joined bar with a taller white Play block in the middle (chosen from HTML mockups).
- Drag down anywhere on Now Playing to close it. The content scrolls first; leftover drag moves the sheet. Letting go past 35 % of the way closes it (or opens it from the mini-player), also after holding still.
- Checked on the phone, including the largest font size.

## Plan 6 features

### Settings

- Open Settings with the cogwheel in the library top bar. The bar shows at most three buttons: search, the sort menu (Albums, Artists and Playlists only) and the cogwheel.
- Theme: System, Light or Dark (default Dark). System follows the system dark mode switch live. System bar icons follow the theme, but turn light while Now Playing is expanded and under the docked mini-player, because the player is dark in every theme (not yet checked on a phone).
- "Use wallpaper colors" (Material You) changes the app colors only. The player always uses album colors.
- The player stays dark in the light theme: Now Playing and the mini-player keep their dark surfaces, text and controls.
- Minimum track length: Off, 10 s, 30 s (default), 1 min or 2 min. Off shows short clips.
- Excluded folders: "Add folder" browses the library folder tree one level at a time. An excluded folder and its subfolders disappear from the library. Including a folder again brings its songs back, also in their playlists and favorites.
- "Rescan library" shows progress and is disabled while a sync runs.
- "Tab order" opens the tab order dialog (it moved here from the old overflow menu). Each row has "Move up" and "Move down" actions for TalkBack.
- "Add playlist" is a floating button on the Playlists tab, above the mini-player.

### Player and sheets

- Grabbing Now Playing while it settles stops the animation (no jitter). A mouse wheel at the top does not pull the sheet. The step that marks the sheet closed runs at high priority.
- Touches outside the player (library, tabs, status bar strip) are not blocked by the player layer.
- The playing bars in song lists animate in the draw phase only. The highlight is there from the first frame. In selection mode the playing row is announced as "Now playing".
- Long titles restart their scrolling when the next song has the same title.
- Now Playing controls stay at least 48 dp in narrow landscape windows (the bar scrolls). Landscape artwork is at most half the width. Sheet rows have the button role. The seek bar is 5 % narrower. Artwork no longer blocks scrolling at large font sizes.
- Queue: "Move up" and "Move down" actions, removal by song instead of index, a dropped order stays until the player shows it, and the drag flag clears when a row leaves.
- Sleep timer: a fresh 15 min shows 15:00, 0:00 never shows before the end, the indicator is one line, and the custom field confirms with Done (hint built from the 720 minute maximum). The timer also starts when play resumes from a finished or stopped queue.
- Equalizer: a denied permission shows "Equalizer could not open" instead of "no equalizer app". An extras update without the audio session id keeps the known id.
- Swipe to queue: the haptic fires once per threshold crossing, the row fill follows the list background, and swipe and sheet share one "Added to queue" message.
- Song options sheet: scrolls at large font sizes, survives rotation and has heading semantics.

### Playback, restore and library

- Shuffle: moving or reshuffling keeps the play order of dragged songs, adding to an empty queue shuffles, and clearing the queue removes songs in one batch.
- Restore: clearing the queue is saved at once.
- Playback: the error skip streak resets when the queue is replaced or a song is picked. The notification heart shows the right state right after a song change. A failed controller connection is logged. The player is hidden entirely for songs from other apps, so "Go to album" and "Go to artist" are never reachable for them.
- Library: renamed songs are rescanned in one call, the album screen starts playing at the tapped song, sharing from song lists makes no MediaStore call, a failed cover color load is retried, playlist reorder survives a failed save and a second drag, select all stops at 2000 songs, and the Playlists tab stays visible with an empty library.
- Tag editing: backups that no journal entry names are deleted at start, a song deleted before recovery closes its journal entry, a failed journal close after a verified write keeps the edit, and WAV files with an INFO chunk get the same fields there.
- Play counts have unit tests, and a count crossed right before the service stops is still written.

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

## Open checks (not yet done on a phone)

- Largest font size on Settings and on the song options sheet.
- Restore after a reboot, and Bluetooth or car resume after a reboot.
- A Bluetooth resume that gets dropped puts shuffle and repeat back and does not skip the start restore (unit-tested only).
- Car test: ID3 tags edited in Plan 4 read correctly in the car; the equalizer stays applied across connect, skip and reconnect without opening its screen.
- Song list scroll after a cold start in a release build (the Plan 4 stutter item).
- Other release-build checks, once release signing exists.
- Wear OS verification is a separate future plan (spec: `.superpowers/specs/2026-12-16-lzmusic-wear-verification-design.md`).

## Small issues (Plan 4)

None of these block use. Fix if needed later.

- The song list may stutter briefly after a cold start in the debug build (each row reads its file's cover). Recheck on a release build (see Open checks).
- Pressing play in the app while a song's tags are being saved waits until the save ends. Play from the notification or a Bluetooth button still restarts that song's preparation.
- After removing a cover, the per-song fallback thumbnail from Android may stay stale for a while (unverified).

## Small issues (Plan 3)

None of these block use. Fix if needed later.

- The old Songs screen showed 100 songs; All songs shows 126, and the phone has about 133 music files in MediaStore. Not investigated.
- Owner once saw All songs take a couple of seconds to open and freeze the UI. It did not reproduce later (only a ~0.5 s frame drop at cold start in a debug build). Watch for it.

## Known small issues (left over from Plan 2)

None of these block use; the Plan 2 final review rated all of them "can wait".

### Playback and queue

- `queueEntries()` is recomputed on every timeline change on the main thread; not measured on 10k-song queues.

### Library and sync

- Share from the Now Playing sheet still reads the MIME type with `contentResolver.getType` (a main-thread MediaStore call), because `QueueItem` carries no MIME type. Song lists use `Song.mimeType`.

### Player UI

- Queue screen: the highlight may jump during a drag.
