---
name: Unsalted Web
description: Local-only Android music player marketing site (provisional pre-rewrite visual baseline).
colors:
  espresso-bg: "#14110e"
  roast-elevated: "#1c1814"
  walnut-surface: "#221d18"
  umber-high: "#2c2620"
  cream-text: "#f6efd9"
  oat-secondary: "#bfb59f"
  driftwood-muted: "#9a907d"
  butter-accent: "#f2da8a"
  coral-primary: "#ff8a65"
  coral-hover: "#ff9c7d"
  on-coral-dark: "#260a02"
  sky-verified: "#4fc3f7"
typography:
  display:
    fontFamily: "ui-sans-serif, system-ui, -apple-system, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif"
    fontSize: "4.35rem"
    fontWeight: 800
    lineHeight: 1.12
    letterSpacing: "-0.035em"
  headline:
    fontFamily: "ui-sans-serif, system-ui, -apple-system, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif"
    fontSize: "2.5rem"
    fontWeight: 750
    lineHeight: 1.12
    letterSpacing: "-0.025em"
  title:
    fontFamily: "ui-sans-serif, system-ui, -apple-system, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif"
    fontSize: "1.25rem"
    fontWeight: 700
    lineHeight: 1.12
    letterSpacing: "-0.015em"
  body:
    fontFamily: "ui-sans-serif, system-ui, -apple-system, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif"
    fontSize: "1rem"
    fontWeight: 400
    lineHeight: 1.6
  mono:
    fontFamily: "ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace"
    fontSize: "0.88em"
    fontWeight: 400
rounded:
  sm: "10px"
  md: "16px"
  lg: "24px"
  pill: "999px"
spacing:
  container: "1120px"
  gutter-min: "1.25rem"
  gutter-max: "2.5rem"
components:
  button-primary:
    backgroundColor: "{colors.coral-primary}"
    textColor: "{colors.on-coral-dark}"
    rounded: "{rounded.pill}"
    padding: "0.8rem 1.35rem"
  button-primary-hover:
    backgroundColor: "{colors.coral-hover}"
    textColor: "{colors.on-coral-dark}"
  button-secondary:
    backgroundColor: "{colors.walnut-surface}"
    textColor: "{colors.cream-text}"
    rounded: "{rounded.pill}"
    padding: "0.8rem 1.35rem"
  button-secondary-hover:
    backgroundColor: "{colors.umber-high}"
    textColor: "{colors.cream-text}"
  pill-butter:
    textColor: "{colors.butter-accent}"
    rounded: "{rounded.pill}"
    padding: "0.34rem 0.78rem"
  pill-sky:
    textColor: "{colors.sky-verified}"
    rounded: "{rounded.pill}"
    padding: "0.34rem 0.78rem"
---

# Design System: Unsalted Web

> **Provisional baseline.** The current visual design and styling in `web/` are temporary and not final; a full visual rewrite is planned. This document records the incumbent tokens and components accurately as a pre-rewrite snapshot.

## Overview

**Creative North Star: "Warm Tape Deck"**

The current site pairs espresso-dark neutral surfaces with warm butter and cream typography, reserving soft coral for primary actions and cool sky blue for offline/verification states. The mood is calm, tactile, and restrained—reflecting a local Android music player that stays out of the way and avoids third-party network calls.

Rather than loading external web fonts, analytics, or fake interactive demos, the baseline stays completely static and relies on native system typography, generous breathing room, and non-interactive HTML/CSS/SVG device snapshots.

**Key Characteristics:**
- Warm espresso-dark ground with soft tonal stepping across elevated panels and cards
- Zero external font CDN requests; native system sans-serif and monospace stacks
- High-contrast coral primary action buttons with dark espresso-maroon ink
- Cool sky blue strictly reserved for offline-verification and safe-write badges
- Non-interactive device snapshot frames illustrating real app screens without simulating playback

## Colors

Warm dark neutrals anchored by the butter note icon, with coral for actions and sky blue for verified-offline metadata.

### Primary
- **Coral Primary** (`#ff8a65`): Primary call-to-action buttons (`Download APK`, `Go to downloads`). Transitions to **Coral Hover** (`#ff9c7d`) on pointer hover, paired with **On Coral Dark** (`#260a02`) text for strong contrast.

### Tertiary
- **Butter Accent** (`#f2da8a`): Brand highlight, inline text links, active navigation underline, bullet dots, and key requirement pills (`Android 13+`).
- **Sky Verified** (`#4fc3f7`): Verification and offline-status indicators (`No network permission`, `Absent` manifest rows, safe tag write badge).

### Neutral
- **Espresso Bg** (`#14110e`): Main page canvas, layered with two subtle top radial glows (butter at 8% opacity and coral at 6%).
- **Roast Elevated** (`#1c1814`): Full-width band background for the CI offline guarantee and release history list.
- **Walnut Surface** (`#221d18`): Secondary button fill, release card surface, and closing CTA container.
- **Umber High** (`#2c2620`): Secondary button hover state.
- **Cream Text** (`#f6efd9`): Primary headings, body emphasis, and active navigation text.
- **Oat Secondary** (`#bfb59f`): Supporting body copy, lead text, subtitles, and metadata.
- **Driftwood Muted** (`#9a907d`): Captions and release history dates.

### Named Rules
**The Two-Signal Accent Rule.** Use butter for identity, links, and requirements, coral for primary actions, and sky blue only for verification and offline guarantees.

**The No-External-Noise Rule.** Keep the site's palette self-contained and avoid decorative gradients on text.

## Typography

**Display / Body Font:** System sans-serif stack (`ui-sans-serif, system-ui, -apple-system, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif`) for instant zero-network rendering.
**Label-Mono Font:** System monospace stack (`ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace`) used exclusively for Android permission names, filenames, and technical identifiers.

### Hierarchy
- **Display** (weight 800, `clamp(2.5rem, 6vw, 4.35rem)`, line-height `1.12`, tracking `-0.035em`): Hero product title (`Unsalted`).
- **Headline** (weight 750, `clamp(1.75rem, 3.6vw, 2.5rem)`, line-height `1.12`, tracking `-0.025em`): Section headings and download page title.
- **Title** (weight 700, `1.25rem`, line-height `1.12`, tracking `-0.015em`): Card titles and closing CTA heading.
- **Body** (weight 400, `1rem`, line-height `1.6`, measure capped at `44ch`–`68ch`): Feature prose, release notes, and requirements.
- **Mono** (weight 400, `0.88em`–`0.9em`): Permission strings (`android.permission.INTERNET`) and APK filename patterns.

All numeric version strings, dates, file sizes, and snapshot timestamps use tabular numerals (`font-variant-numeric: tabular-nums`).

## Layout

Centered single-column container capped at `1120px` with responsive horizontal gutters (`clamp(1.25rem, 4vw, 2.5rem)`). Sections breathe with `clamp(3.75rem, 7vw, 6.25rem)` vertical padding (tight sections use `clamp(2.5rem, 5vw, 4rem)`).

- **Hero:** Two-column grid (`1.15fr / 0.85fr`) pairing copy and CTAs with the Now Playing snapshot.
- **Feature Splits:** Two-column alternating grids (`1fr / 0.9fr`) pairing concise bullet points with Library and Tag Editor snapshots.
- **Guarantee & Info Grids:** Balanced two-column layouts (`1fr / 1fr` and `1.15fr / 0.85fr`).
- **Breakpoints:** Grids collapse cleanly to a single column at `860px` (`820px` on the download info grid). Below `600px`, the header tightens to `3.85rem` height and hides the external GitHub link to prevent crowding.

## Elevation & Depth

Layered dark surfaces combine crisp hairline borders (`rgba(246, 239, 217, 0.11)` and `0.2`) with soft offset ambient shadows.

**Shadow Vocabulary:**
- **Soft Lift** (`0 18px 48px rgba(0, 0, 0, 0.42)`): Device snapshot frames and the primary latest-release card.
- **Card Depth** (`0 10px 28px rgba(0, 0, 0, 0.28)`): The verified manifest policy panel.
- **Coral Action Glow** (`0 8px 24px rgba(255, 138, 101, 0.18)`): Primary download buttons.

The sticky site header uses translucent espresso backing (`rgba(20, 17, 14, 0.82)`) with `backdrop-filter: blur(12px)` and a bottom hairline border.

## Shapes

Rounded hardware-inspired geometry with three container steps plus full pills:
- **Small (`10px`)**: Compact internal elements and rounded image frames.
- **Medium (`16px`)**: Manifest policy panel, release history list, and hero brand icon (`64px`).
- **Large (`24px`)**: Latest release card and closing CTA container.
- **Device Snapshot Frame**: `34px` outer bezel with `24px` inner screen corner radius.
- **Pill (`999px`)**: All buttons and metadata tags.

## Components

### Primary Button
High-contrast pill action reserved for downloading the APK or navigating to `/download/`.
- **Shape & Padding:** Full pill (`999px`), `0.8rem 1.35rem`.
- **Color:** Coral background (`#ff8a65`) with dark text (`#260a02`) and soft coral offset shadow.
- **States:** Lightens to `#ff9c7d` on hover, shifts `1px` down on active press, and shows a `2px` butter focus-visible outline (`3px` offset).

### Secondary Button
Balanced companion pill for source links and release pages.
- **Shape & Padding:** Full pill (`999px`), `0.8rem 1.35rem` (`0.55rem 1rem` for `.btn-sm`).
- **Color:** Walnut surface (`#221d18`) with cream text (`#f6efd9`) and `1px` strong hairline border.
- **States:** Shifts to umber high (`#2c2620`) and brighter border on hover.

### Metadata Pill
Compact inline labels for platform requirements, license tags, and verification states.
- **Shape & Padding:** Full pill (`999px`), `0.34rem 0.78rem`, `0.84rem` medium text.
- **Variants:** Neutral hairline, Butter (`rgba(242, 218, 138, 0.12)` fill with `#f2da8a` text), and Sky (`rgba(79, 195, 247, 0.12)` fill with `#4fc3f7` text).

### Site Header & Navigation
Sticky top bar (`4.25rem` min-height) with the `30px` butter note icon, bold wordmark, and concise links (`Showcase`, `Download`, `GitHub`). Active page uses a `2px` butter underline offset below the label.

### Non-Interactive UI Snapshot Frame
Decorative phone mockup (`max-width: 310px`, `aria-hidden="true"`) wrapped in a semantic `<figure>` with an explicit `<figcaption>` clarifying it is an illustrative mockup. Inner screen (`#141417`) reflects Unsalted's real Android dark theme tokens.

### Latest Release Card
Elevated walnut container displaying release title, optional pre-release pill, tabular date/filename/size metadata, primary APK download CTA, and safely parsed Markdown release notes.

## Do's and Don'ts

### Do:
- **Do** use tabular numerals (`font-variant-numeric: tabular-nums`) for versions, dates, file sizes, and durations.
- **Do** pair primary coral buttons (`#ff8a65`) strictly with dark ink (`#260a02`) to preserve WCAG AA+ contrast.
- **Do** keep UI snapshots clearly labeled as illustrative non-interactive mockups inside `<figure>`/`<figcaption>`.
- **Do** honor `prefers-reduced-motion` on all transitions and smooth scrolling.

### Don't:
- **Don't** load external font CDNs, tracking scripts, or client-side GitHub API calls.
- **Don't** place one-sided colored border bars inside rounded cards.
- **Don't** treat this baseline styling as locked; expect a full visual rewrite in future work.
- **Don't** fabricate download counts, testimonials, ratings, or press quotes.
