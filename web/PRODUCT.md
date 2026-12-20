# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Stack

Static Astro site deployed on Cloudflare Workers (Static Assets) at `unsalted.thelukez.com`. Release data is fetched statically at build time from the GitHub Releases API for `The-LukeZ/unsalted`.

## Users

People who keep local audio files (MP3, FLAC, and other on-device formats) on Android and want a clean, offline, no-account music player with safe tag editing.

Visitors arrive from GitHub, recommendations, or search—either on Android looking to sideload the signed APK directly, or on desktop checking features, known limitations, and license terms before installing.

## Product Purpose

Present Unsalted clearly, explain how it protects both listener privacy (verified zero network permissions) and audio files (backup-and-verify tag writes), and provide a fast, reliable download page for the signed APK.

## Positioning

A local-only Android music player whose merged release manifest is CI-verified to contain no `INTERNET` or `ACCESS_NETWORK_STATE` permission, combined with an on-device library, album-colored Now Playing sheet, and a safe backup-and-verify tag editor.

## Operating Context

- Android 13 (API 33) or newer; requires the audio permission to read the local library.
- Sideloaded via signed APK (`unsalted-X.Y.Z.apk`) from GitHub Releases; Android prompts once to allow installs from the browser or file manager used.
- No account, no cloud sync, no streaming, and no telemetry.
- License: PolyForm Noncommercial 1.0.0 (source-available, free for noncommercial use).

## Capabilities and Constraints

- Library by songs, albums, artists, folders, and playlists, with search, sorting, and user-reorderable tabs.
- Now Playing sheet with album-based colors, reorderable queue, shuffle and repeat modes, and sleep timer (minutes or end of track).
- Favorites, playlists, and play counts stored in an on-device Room database.
- Tag editor for title, artist, album, album artist, track, disc, year, genre, and cover art, written through a safe flow that keeps a backup and verifies the result.
- Media notification, Bluetooth and car controls, resume after restart, system equalizer support, light and dark themes, optional wallpaper colors.
- Known limitations to keep visible and honest:
    - OGG files cannot be edited (tag library cannot write them); AAC and Opus are not supported.
    - Album views show the album cover from MediaStore, so an old cover may remain after editing; songs show their own embedded cover.
    - Other apps (for example Xiaomi Music) may show old tags until they rescan their library.
    - Below Android 13 the audio permission does not exist, so the library cannot load.
    - Light theme currently has some primary/tertiary text pairs around 4.0–4.3 contrast, below WCAG AA (4.5).
- Website constraints:
    - Release metadata on `/download` is fetched at build time from GitHub Releases—zero client-side API rate limits and instant static HTML.
    - A GitHub Actions workflow rebuilds and deploys `web/` to Cloudflare Workers whenever a release is published or `web/**` changes on `main`.
    - No raw app screenshots are rendered on the page; UI visuals are non-interactive HTML/CSS/SVG snapshot mockups modeled after screenshots supplied by the project owner.
    - **Visual design status**: The current visual design and styling in `web/` are temporary and not final—the whole visual aspect is planned for a full rewrite.

## Brand Commitments

- Name: Unsalted
- Domain: `unsalted.thelukez.com`
- Repository: `https://github.com/The-LukeZ/unsalted`
- Existing brand assets:
    - Butter note icon: `raw_icons/Butter_Ico.png`, `raw_icons/Butter_Ico.svg`, `raw_icons/Butter_Ico_square.svg`
    - Social preview image: `.github/social-preview.png`
- Existing Android theme palette reference (`app/src/main/java/com/thelukez/unsalted/ui/theme/Color.kt`): dark warm-neutral surfaces with coral primary (`#FF8A65`) and light-blue tertiary (`#4FC3F7`), paired with the warm butter/gold icon.

## Evidence on Hand

- Verified feature list, install flow, build requirements, release workflow, and known limitations from `README.md` and `.github/workflows/release.yml`.
- Brand icon (`raw_icons/Butter_Ico.png`) and social preview (`.github/social-preview.png`).
- **Pending input**: Reference screenshots from the owner to shape the non-interactive UI snapshot mockups accurately.
- **Absences (do not fabricate)**: user testimonials, download counts, press quotes, ratings, Play Store listings, or performance benchmarks.

## Product Principles

1. **Show the real product honestly**: Present both capabilities and known limitations plainly—never exaggerate support or invent social proof.
2. **Frictionless, trustworthy download**: Make the latest signed APK, its version, Android 13+ requirement, and sideload steps obvious in seconds.
3. **Static and private by default**: Reflect the app's offline ethos on the web—instant static HTML, no client-side GitHub API calls, no trackers.
4. **Snapshot clarity over fake interactivity**: Use clean, non-interactive HTML/CSS/SVG mockups that clearly illustrate real app screens without pretending to be a playable web app.

## Accessibility & Inclusion

- Target WCAG AA contrast (`>= 4.5:1` for body text, `>= 3:1` for large text) across the marketing site.
- Provide visible keyboard focus styles, semantic landmarks, meaningful labels on icons/links, and respect `prefers-reduced-motion`.
