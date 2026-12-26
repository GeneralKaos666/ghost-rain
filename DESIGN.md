---
name: Ghost Rain
description: Digital-rain live wallpapers with a phosphor HUD and expressive Material 3 controls.
colors:
  void-black: "#000000"
  phosphor-green: "#00FF66"
  phosphor-panel: "#C8000A00"
  phosphor-preview-panel: "#3300FF66"
  xmb-original-tint: "#2559B3"
  xmb-ocean-night: "#149FB0"
typography:
  headline-small:
    fontFamily: "Roboto, system sans-serif"
    fontSize: "24sp"
    fontWeight: 400
    lineHeight: "32sp"
  title-medium:
    fontFamily: "Roboto, system sans-serif"
    fontSize: "16sp"
    fontWeight: 500
    lineHeight: "24sp"
  title-small:
    fontFamily: "Roboto, system sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
  body-large:
    fontFamily: "Roboto, system sans-serif"
    fontSize: "16sp"
    fontWeight: 400
    lineHeight: "24sp"
  body-medium:
    fontFamily: "Roboto, system sans-serif"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "20sp"
  body-small:
    fontFamily: "Roboto, system sans-serif"
    fontSize: "12sp"
    fontWeight: 400
    lineHeight: "16sp"
  label-medium:
    fontFamily: "Roboto, system sans-serif"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: "16sp"
  label-large:
    fontFamily: "Roboto, system sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
  hud-readout:
    fontFamily: "VT323, monospace"
    fontSize: "13sp base × 1.05 × fontSizeMul × hudScale"
    lineHeight: 1.35
  rain-glyph:
    fontFamily: "monospace"
    fontSize: "12sp (13sp cell × 0.92)"
rounded:
  xs: "4dp"
  hue-thumb: "10dp"
  tint-thumb: "8dp"
  swatch: "9999dp"
spacing:
  xxs: "4dp"
  sm: "8dp"
  md: "12dp"
  lg: "16dp"
  touch-target: "48dp"
  nav-row-height: "64dp"
  preview-height: "400dp"
  picker-max-height: "400dp"
components:
  hud-panel-legacy:
    backgroundColor: "{colors.phosphor-panel}"
    textColor: "{colors.phosphor-green}"
    typography: "{typography.hud-readout}"
    rounded: "0dp"
  hud-panel-preview:
    backgroundColor: "{colors.phosphor-preview-panel}"
    textColor: "{colors.phosphor-green}"
    typography: "{typography.hud-readout}"
    rounded: "0dp"
  rain-surface:
    backgroundColor: "{colors.void-black}"
    typography: "{typography.rain-glyph}"
---

# Design System: Ghost Rain

## Overview

**Creative North Star: "Phosphor Console"**

Ghost Rain puts a live phosphor instrument on a pure-black surface, then wraps it in calm Material You controls. The wallpaper is the performance: monospace rain columns and a VT323 readout glow against `#000000`, while the settings app stays a quiet control room that never shades the preview. Mood: tactile phosphor, quietly expressive, live. Controls should feel responsive under a finger without turning into decoration.

This is an operating tool for people who tune wallpapers. Material 3 Expressive supplies the structure, shape, and spring motion; the product palette supplies the black canvas, electric phosphor green, and wallpaper-derived accent. Dynamic Material You color belongs to app chrome and opted-in HUD accents, never to the black wallpaper ground.

Reject arcade-cyberpunk clutter: no neon gradient text, fake HUD noise, glitch decoration, or enterprise analytics glass. The system was confirmed as "Phosphor Console" with a "Tactile phosphor, no neon clutter" voice and "Phosphor on Void" color character. Depth direction is **Lifted preview panels**: the shared `PreviewSection` card is the single lifted layer (4dp tonal `CardDefaults.cardElevation`); settings rows, cards, and dialogs stay flat tonal.

**Key Characteristics:**
- Pure-black `#000000` canvas for Rain and XMB waves; previews share the same pixels as the wallpaper.
- Phosphor green `#00FF66` legacy HUD on a translucent dark panel; Material You dynamic colors only when "Match system color" is on.
- VT323 for HUD readouts, monospace for rain glyphs, Material 3 Roboto roles for Compose UI chrome.
- Expressive but stock Material 3 components: button groups, switches, sliders, numeric edit dialogs, inline pickers, cards, snackbars; no custom chrome icons or decorative illustration.
- Single-column, compact settings with 8dp gutters, capped at 600dp (medium) and 720dp (expanded); shared `PreviewSection` (default open, Show/Hide toggle) leads every detail screen with a 400dp live preview.
- Tactile motion limited to two touches: slider label pop (1.12×) and hue thumb swell (1.35×), both skipped when system animations are disabled.
- Trust-first flows: navigation precedes collapsed setup for returning users, picker launches wait for explicit confirmation, layout saves validate and offer Undo, and XMB reset offers Undo.

## Colors

High-contrast phosphor on void, with wallpaper-derived Material You chrome and XMB preset accents.

### Primary
- **Phosphor Green** (`#00FF66`): legacy HUD text, preview box stroke and default preview text, classic accent, legacy switch/button hue in shipped green screenshots. This is the signal color of the wallpaper side.
- **Material Primary** (`MaterialTheme.colorScheme.primary`, dynamic): filled buttons, switches, sliders, selected states, and dynamic HUD preview text. Always resolve through the theme in Compose; do not hardcode a hex.

### Secondary
- **XMB Ocean Night** (`#149FB0`): default XMB preset (`08_night`) accent; also used to publish wallpaper colors to the system palette.
- **XMB Original Tint** (`#2559B3`): RGB (37, 89, 179) default tint for the Original preset's wave.
- **XMB Preset Accents**: 24 day/night accent hex values in `XmbPrefs.PRESET_ACCENTS`; used for wallpaper rendering, published system colors, and the preset swatches in the XMB chooser, not general app chrome.

### Neutral
- **Void Black** (`#000000`): Rain renderer canvas, Compose preview backing, and XMB WebView background.
- **HUD Panel Legacy** (`#C8000A00`, ARGB `0xC8000A00`): 78% opaque near-black green panel behind engine HUD lines; square-cornered fill, no stroke in the engine.
- **HUD Panel Preview** (`#3300FF66`, ARGB `0x3300FF66`): 20% phosphor green fill behind HUD lines in the legacy Compose preview, drawn with a 1dp phosphor stroke. This differs from the engine panel; preserve each path's current values unless intentionally reconciling them.
- **Dynamic HUD (opt-in)**: engine text uses `android.R.color.system_accent1_200` with panel `system_neutral1_900` at `0xC8` alpha; Compose preview approximates with `colorScheme.primary` text and `colorScheme.surfaceVariant` at 78% alpha.
- **Error** (`MaterialTheme.colorScheme.error`): destructive dialog confirmations only (redact opt-out, reset, delete layout).

### Named Rules
**The Void First Rule.** Wallpaper and preview backgrounds stay `#000000`; glyphs, wave, and HUD provide all color. Never tint the canvas with a gradient or photo.

**The Phosphor Legacy Rule.** With "Match system color" off, HUD output must stay byte-identical to the legacy pair: `#00FF66` text and `#C8000A00` panel. Dynamic Material You HUD is an opt-in layer, not a replacement.

**The Dynamic Chrome Rule.** Settings chrome uses Material 3 color roles from the user's system scheme (light/dark). Only wallpaper-side legacy colors, HUD panel fills, and XMB accent picks are explicit.

## Typography

**Display / Body / Label-Mono Fonts:** Compose UI inherits Material 3 Roboto roles from `MaterialExpressiveTheme` (no custom font family). Wallpaper readouts use the bundled VT323 (`app/src/main/assets/VT323-Regular.ttf`, SIL OFL) with monospace fallback; rain glyphs use platform monospace.

### Hierarchy
- **Headline Small** (24sp / 32sp, weight 400): trailing `›` chevron in main-menu navigation rows and the privacy row; cleared from accessibility semantics.
- **Top App Bar Title** (Material 3 `titleLarge` default): current route title in the single `TopAppBar`: Ghost Rain, HUD, Rain, or XMB wave. Non-main routes put Reset in the top-bar actions; detail screens do not repeat the title.
- **Title Medium** (16sp / 24sp, weight 500): XMB preview failure heading; Material dialog titles use library defaults.
- **Title Small** (14sp / 20sp, weight 500): shared `SectionHeading` (primary color, 4dp bottom inset), preview heading, engine card titles, Day/Night month group labels, and compact setup summary.
- **Body Large** (16sp / 24sp, weight 400): list item titles, switch row labels, picker row labels, reorder row labels.
- **Body Medium** (14sp / 20sp, weight 400): default text in sliders, rows, and unsupported notices.
- **Body Small** (12sp / 16sp, weight 400): supporting text, hints, current-layout/current-preset lines, privacy subtitle.
- **Label Medium / Large** (12–14sp, weight 500): Material button and control labels; do not override.
- **HUD Readout** (VT323, fallback monospace; size = `density × 13 × fontSizeMul × 1.05 × hudScale`; line height `1.35 × textSize`): centered system stats. Local padding is `0.6 × textSize` vertically and one `textSize` horizontally; no letter spacing. Default title `KEEP//HUD`; sample line shapes use label + bracketed bars, e.g. `RAM  [####····] 62%`.
- **Rain Glyph** (monospace; `textSize = 0.92 × cell`, `cell = density × 13 × fontSizeMul`): per-column glyphs. Never substitute VT323 here.

### Named Rules
**The Readout / Glyph Split Rule.** VT323 is for HUD readouts in the engine, preview, and Compose preview only; rain glyphs stay monospace; Compose UI stays in Material 3 Roboto roles. Do not cross-apply.

## Layout

- **Adaptive width cap:** compact windows fill width; medium cap content at 600dp; expanded cap at 720dp, centered top-aligned inside a full-screen `Scaffold`. Width selected by `WindowWidthSizeClass` (600dp / 720dp caps).
- **Single column, scrolling detail screens:** every destination is a plain `verticalScroll` Column, never lazy lists. Main screen scrolls the whole page; detail screens pad vertically 8dp and horizontally 8dp inside sections.
- **Main screen order:** when no wallpaper is active, FullSetup heading + status/unsupported notices and one engine card per supported engine (Rain; XMB card hidden when WebGL2 is missing), then NavRows for HUD, Rain, XMB wave, then Backup card, then Privacy policy row. When a wallpaper is active, NavRows come first, followed by a collapsed CompactSetup ("Change wallpaper" expands the engine cards); an explicit apply-confirm or update prompt sits above navigation.
- **Detail screens (shared template):** every route is a plain scrollable Column; `TopAppBar` owns the route title, the back action, and the Reset action. `PreviewSection` leads the screen with the preview heading, a Show/Hide TextButton (state description), and a default-open 400dp preview. Below it, detail content pads 8dp horizontally and 16dp between major groups. HUD places Layouts, Overlay, HUD elements (tap-to-toggle rows plus a Reorder mode), and Privacy and appearance; Rain places Presets, Color, Motion, and Glyph sets; XMB places Presets (inline chooser), Tint (Original only), Wave, and Particles. Spacing rhythm uses 4dp, 8dp, 12dp, and 16dp increments:
  - 8dp outer screen/card gutter and uniform preview gutter;
  - 12dp inside cards/PickerRow horizontal padding;
  - 16dp between major groups;
  - 4dp vertical padding on shared rows and between input blocks.
- **Touch targets:** 48dp minimum row/action height (`SwitchRow`, `PickerRow`, HueBar, reorder `IconButton`); main-menu `ListItem` rows 64dp minimum; month preset chips are at least 56dp wide and 60dp tall.
- **Live previews:** 400dp tall card in the content column; Rain/HUD preview fills width with no aspect pillarboxing; XMB preview hosts a bundled WebGL2 WebView behind a pass-through gesture observer so page scrolling is not stolen, with loading/failure overlays and an accessibility summary; XMB preview stays live while choosing presets inline.
- **Dialogs:** `AlertDialog` follows Material rules for layout load/save/delete, reset confirms, redaction, and backup import. XMB presets are inline rather than modal: four featured `PickerRow`s (Original, Ocean night, Violet night, Sunset day) and a "Browse month presets" disclosure that expands Day and Night rows of horizontally scrolling month swatch chips, in short month labels with full preset names for accessibility.
- **Color pickers:** HueBar canvas 48dp tall, 18dp bar height with 3dp horizontal edge inset; XMB tint pad full width × 160dp with 32dp circular swatch in its header row.

## Elevation & Depth

Stock `Card`, `Button`, `AlertDialog`, `TopAppBar`, and `Snackbar` use library defaults. No `shadow()` modifier, blur, backdrop blur, or glass surface exists in app code. Status cards and apply/update prompts use `surfaceVariant` container color; settings cards use default filled-card tonal color.

**Implemented preview lift.** `PreviewSection` wraps its live card with `CardDefaults.cardElevation(defaultElevation = 4.dp)` — the only custom elevation token in the app. Every other settings surface, row, and dialog stays flat tonal. Depth in wallpaper content still comes from layering: black canvas → rain glyphs → translucent HUD panel → VT323 text.

**Shadow Vocabulary:** `4dp` tonal card elevation, scoped to the preview card in `PreviewSection`. Library-default overlay elevation applies to Material dialogs and snackbars.

### Named Rules
**The Preview Lift Rule.** Only live preview panels may rise above the tonal plane. Settings cards and rows stay flat; do not add drop shadows or glass to rows for decoration.

**The Canvas Stacks Rule.** On the wallpaper, stacking order is fixed: Void Black canvas → rain/wave → translucent HUD panel → readout. Never put an opaque panel behind the HUD or draw HUD text under rain glyphs.

## Shapes

- **Material chrome:** `MaterialExpressiveTheme` supplies default Material 3 Expressive shape roles to buttons, button groups, switches, sliders, text fields, cards, snackbars, and dialogs. No custom `RoundedCornerShape` overrides exist for standard components.
- **Selected picker rows:** clip to `MaterialTheme.shapes.medium`; selected fill is `secondaryContainer`, unselected is transparent.
- **HUD panel:** square rectangle (`0dp` radius). Engine draws a plain fill; legacy preview draws the same rectangle with a 1dp stroke.
- **HueBar:** bar is a rounded rectangle with 4dp corner radius; thumb is circular with 10dp radius; inner selected-color dot is 0.45× the thumb radius.
- **XMB tint picker:** pad is an unclipped rectangle (full width × 160dp); thumb is circular with 8dp radius plus 2dp outline; swatch is a 32dp circle.
- **Switches / sliders / fields:** stock pill and circular Material shapes; never imitate Cupertino controls.

### Named Rules
**The Square Readout Rule.** The HUD readout panel stays square-cornered on the wallpaper and its preview. Reserve rounded shapes for app chrome and touch handles.

**The Thumb Is the Handle Rule.** Direct-manipulation color controls show selection on a circular surface thumb with `onSurface` outline and an inner color cue; the touch area extends beyond the visual thumb to at least 48dp where the control is a bar.

## Components

### Primary Button
Full-width filled Material 3 button for the action that moves the user forward: setting a wallpaper in each engine card. Character: confident, quiet, stock Material Expressive pill. Uses `colorScheme.primary` container and `onPrimary` text; 48dp minimum height where used in XMB trigger, otherwise library default with full-width modifier; pressed/hover/focus states come from Material; disabled is library default.

### Text Button
Low-emphasis action for Reset, preview Show/Hide, dialog confirm/cancel, and Later. Character: light text action that never competes with the preview. Uses theme primary text on transparent background by default; destructive dialog confirms override `contentColor` to `colorScheme.error`; no custom padding. Disabled/disabled-color follows Material defaults.

### Action Group (ButtonGroup)
Expressive connected row for small sets of actions or preset choices: Backup Export/Import, Layouts New/Save as…/Delete, Rain presets Classic/Amber/Ice. Character: compact segmented control that overflows into a menu instead of clipping. Full width; items use `weight = 1f`; items come from Material `ButtonGroup` (`clickableItem` for actions, `toggleableItem` for presets with `checked` when Hue+Shimmer match). Presets: Classic (120°, 60%), Amber (35°, 70%), Ice (200°, 50%). Delete item disables when no layout is loaded. Overflow indicator is `ButtonGroupDefaults.OverflowIndicator`.

### Switch Row
Shared toggle row for HUD overlay, every HUD element, redact IP, dynamic HUD color, and rain glyph sets. Character: whole-row tap target with generous 48dp height. Label uses Body Large; optional supporting line uses Body Small; trailing stock Material 3 Switch. Row is `toggleable` with `Role.Switch`; entire label toggles. 4dp vertical padding. Turning redaction off never toggles directly: it opens the warning dialog with error-colored "Show it anyway" and neutral "Keep redacted".

### HUD Reorder Mode
The HUD elements section shows `SwitchRow` items by default with supporting hint "Tap a row to show or hide it, or use Reorder to change the order." A Reorder text button swaps the rows for `HudReorderRow` items: label plus stock 48dp up/down `IconButton`s with "Move %1$s up/down" content descriptions and disabled endpoints; Done returns to toggle rows. Reorder saves merge through `HudPrefs.mergeOrderOnSave` so unknown order tokens survive.

### Slider Row
Integer and float settings sliders (`HudSlider`, `XmbFloatSlider`). Character: live, precise tuning control that follows the finger. Label row reads `Label: value suffix` with an Edit text button; stock Material Slider full width with Label Small min/max bounds underneath; integers snap via `rememberSliderState`, floats snap to configured step and show fixed decimals with `Locale.US`; semantics use the label as content description, state description for the current value, and discrete steps for TalkBack. Edit opens a numeric `AlertDialog` showing the allowed range, validating input inline and disabling Save until the value parses inside the range. Expressive feedback: integer slider label springs to 1.12× from the left edge while pressed (`Spring.StiffnessMedium`) and settles to 1.0; skipped when system animator scale is 0. Sliders re-sync from prefs when changed externally (reset, preset, layout, undo). HUD sliders cover position 0–100%, size 50–200%; and float XMB ranges snap to each registry step.

### Picker Row
Single-select row shared by the saved-layout load dialog and the inline XMB featured presets. Character: calm radio list with clear selected tint. Full-width, minimum 48dp height, 12dp horizontal and 4dp vertical padding, clipped to `MaterialTheme.shapes.medium`; selected background = `secondaryContainer`; leading stock RadioButton (non-clickable; row owns selection), optional 24dp circular color swatch with outline hairline, optional supporting Body Small line. Role `RadioButton`. Row unselects nothing; layout taps load and dismiss, XMB taps write the preset immediately while the preview stays live above.

### XMB Preset Chooser
Inline preset gallery under the Presets heading: current preset summary (`Current preset: …`), four featured `PickerRow`s with swatches — Original (live RGB tint swatch, supporting "Custom color tint"), Ocean night (`08_night`), Violet night (`09_night`), Sunset day (`12_day`) — and a "Browse month presets" text disclosure. Expanded, it shows Day and Night groups as horizontally scrolling rows of compact month chips: 24dp accent swatch circle over a Label Small short month name, clipped to `shapes.medium`, selected fill `secondaryContainer`, `selectable` with `Role.RadioButton`, full readable preset name as content description. Selections write `xmbPreset` and recompose the live preview; the 24 month presets stay secondary behind the disclosure. Readable names use existing strings where available and full month names otherwise.

### Navigation Row & Top Bar
Main-menu destinations are list rows: title + supporting line + trailing `›` (Headline Small, cleared from semantics), minimum 64dp height, clickable with ripple. The privacy row is a `ListItem` with supporting text, the same trailing chevron, 64dp min height, opens the policy URL or shows a snackbar fallback. Detail destinations use `TopAppBar` with stock back `IconButton` on non-main routes and a Reset TextButton action with a descriptive content label; all routes top-level `launchSingleTop`. Main route title is "Ghost Rain"; detail titles are "HUD", "Rain", "XMB wave". Detail screens do not repeat the route title.

### Preview Card (Rain / HUD / XMB)
The signature surface: a 400dp live card owned by `PreviewSection` at the top of every detail screen. Character: the wallpaper itself, not a mockup. `PreviewSection` renders the "Preview" Title Small heading plus a Show/Hide TextButton with a state description, defaulting open (saveable) with a uniform 8dp horizontal gutter; the card lifts 4dp above the tonal plane. Content is `RainPreview` (Canvas driving shared `RainRenderer` + HUD sample lines drawn with VT323) via `PreviewBridge` or `XmbPreview` (WebView on black, bundled `file:///android_asset/xmb/index.html`, paused when hidden/backgrounded/left, pass-through gesture observer for scroll). Rain preview uses `0x3300FF66` HUD fill and 1dp phosphor text/stroke in legacy mode; dynamic mode uses `primary` text and `surfaceVariant` at 78% alpha. HUD preview shows sample lines according to current element order/toggles and redaction rules. Previews expose concise accessibility summaries: rain reports hue, speed, and visible HUD line count; XMB reports preset name, speed, and loading/ready/unavailable state. `XmbPreview` starts on black with a loading indicator, and a failed readiness probe, page error, or 10s timeout shows a "Preview unavailable" fallback explaining settings still apply.

### HueBar
Signature color control for Rain hue (0–360°). Character: direct, saturated spectrum strip with a tactile floating thumb. 48dp tall Canvas; 18dp high rounded bar (4dp corners) filled with seven HSV stops (0°/60°/120°/180°/240°/300°/360°), gray `outline` hairline 0.5dp, horizontal inset 3dp from thumb radius; thumb is a 10dp-radius circle filled `surface` with 1.5dp `onSurface` stroke and a 0.45× radius inner dot in the selected HSV color; thumb scales to 1.35× on press (`Spring.StiffnessMedium`), skipped when reduced motion. Touch/drag maps x-position to 0–360°; semantics expose ProgressBarRangeInfo 0–360 and `setProgress`.

### XMB Tint Picker
Signature color control for the Original XMB preset. Character: compact 2D color pad with a visible swatch. Header row: "Tint" label + 32dp circular swatch showing current RGB (`clip(CircleShape)`). Below: full-width × 160dp square pad — horizontal 7-stop hue gradient with vertical Transparent→Black value gradient; circular 8dp-radius `surface` thumb with 2dp `onSurface` outline. Saturation uses an `XmbFloatSlider` (0–1, step 0.01, 2 decimals) below the pad. Dragging/tapping emits one batched RGB write per change; custom accessibility actions adjust hue ±10° and brightness ±5%; state descriptions announce hue/value and RGB. Only shown for Original preset.

## Do's and Don'ts

### Do:
- Do use stock Material 3 Expressive components and `MaterialTheme.colorScheme` roles for settings chrome; let Material You supply primary/surface roles.
- Do keep wallpaper and preview canvases pure black `#000000`; render rain glyphs in monospace and HUD readouts in VT323.
- Do preserve the legacy HUD values exactly when dynamic HUD is off: `#00FF66` text and `#C8000A00` panel; legacy preview keeps `#3300FF66` fill plus 1dp phosphor stroke.
- Do honor `animationsReduced`: skip the 1.12× slider-label spring and 1.35× hue-thumb swell when system animator scale is 0.
- Do keep 48dp minimum touch height, 8dp gutters, 400dp preview height, and 600dp/720dp content caps.
- Do keep HUD panels square and centered with the shared `HudLayout` geometry and `textSize` formula so engine and preview match.
- Do confirm risky redaction changes with an `AlertDialog` whose destructive action uses `colorScheme.error`.
- Do keep the 4dp preview elevation scoped to `PreviewSection`; keep Settings cards and rows flat tonal.

### Don't:
- Don't add neon gradient text, glitch decoration, arcade chrome, fake HUD noise, or glassmorphism to settings cards and rows.
- Don't use VT323 in Compose UI chrome or in rain glyph rendering; don't use Roboto for wallpaper HUD readout.
- Don't hardcode fixed colors in standard Compose controls; dynamic Material You is the source for app chrome.
- Don't use Material 3 Slider value-based thumb/track slots (experimental/deprecated with internal opt-in here); keep stock Slider and animate the separate label/thumb.
- Don't round the HUD panel, blur the rain, or put an opaque bar behind HUD text.
- Don't replace plain scrollable detail Columns with lazy lists; the live previews rely on the single composition scope for immediate value refresh.
- Don't introduce glass/shadow tokens on multiple surfaces; the 4dp preview lift stays scoped to the preview card only.
- Don't replace the redaction confirmation with an immediate toggle or hide the error-colored destructive action.
