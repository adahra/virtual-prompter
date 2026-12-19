# Virtual Prompter Overlay Redesign

## Intent
Replace the fixed right-half overlay with a floating, movable, resizable prompter widget that matches the 3 reference screenshots. Keep the existing MethodChannel API unchanged; all new behavior lives in the Kotlin foreground service.

## Goals
- Floating widget centered on screen by default, user can drag and resize.
- Media-style control bar: Close | Previous | Play/Pause | Next | Repeat/Restart | Settings.
- Script-finished modal with 5s auto-restart countdown: "Mulai lagi" / "Akhir".
- Header shows date + time only (no weather).
- Touch passthrough outside widget; widget buttons remain tappable.
- Android API 21+ (minSdk 21), foreground service required on O+.

## Non-Goals
- Real weather data (placeholder removed per user request).
- Remote control from Dart UI (no new channel methods).
- Persisting widget position/size across sessions (can be added later).
- Multi-script queue/playlist (single script per session).

## Anti-Goals
- Breaking existing `startOverlay(script)`, `stopOverlay`, `hasPermission`, `requestPermission`.
- Adding Flutter engine to overlay (stays native Android views).
- Requiring new permissions beyond `SYSTEM_ALERT_WINDOW`.

## Constraints
- Kotlin only for overlay (`PrompterOverlayService.kt`).
- `FLAG_NOT_FOCUSABLE` + `FLAG_NOT_TOUCH_MODAL` for passthrough.
- `TYPE_APPLICATION_OVERLAY` on API 26+, `TYPE_PHONE` on ≤25.
- Indonesian UI strings.
- Material UI import convention in Dart (`package:material_ui/material_ui.dart`).

## Current vs Target

| Aspect | Current (`PrompterOverlayService.kt`) | Target |
|--------|----------------------------------------|--------|
| Position | Fixed right-half, full height | Floating, centered default, draggable |
| Size | `screenWidth/2 × screenHeight` | User-resizable via pinch, min/max bounds |
| Controls | Labeled buttons: Play/Pause, Spd−/Spd+, A−/A+, Tutup | Icon-only bar: X, ⏮, ▶/⏸, ⏭, ↻, ⚙️ |
| State | Auto-scroll toggle only | `IDLE` → `PLAYING` → `PAUSED` → `FINISHED` |
| Header | None | Date + time (e.g., "Jum, 18 Des 18:29") |
| Finished | None | Modal: "Skrip selesai" / "Akan memulai lagi dalam 5 detik" / [Mulai lagi] [Akhir] |
| Gestures | None | Drag handle (top-left) to move; pinch to scale |

## Architecture

### State Machine
```
IDLE (service created, overlay not yet shown)
  └─ createOverlay() → PLAYING (auto-scroll running)
PLAYING
  ├─ Play/Pause pressed → PAUSED
  ├─ Script end reached → FINISHED
  ├─ Close (X) pressed → STOP (service stops)
  └─ Prev/Next pressed → seek paragraph
PAUSED
  ├─ Play/Pause pressed → PLAYING
  ├─ Close pressed → STOP
  └─ Prev/Next pressed → seek paragraph
FINISHED
  ├─ "Mulai lagi" pressed → PLAYING (restart from top)
  ├─ "Akhir" pressed → STOP
  └─ 5s countdown elapses → PLAYING (auto-restart)
STOP
  └─ onDestroy() cleanup
```

### View Hierarchy (native Android, built in `createOverlay`)
```
WindowManager (overlay)
└── FrameLayout (root, match_parent)
    ├── DragHandle (top-left, 24×24dp, semi-transparent circle)
    ├── CardView (floating widget, rounded 16dp, bg #88000000)
    │   ├── HeaderBar (height 40dp)
    │   │   └── TextView (date+time, white, 12sp)
    │   ├── ScrollView (fill remaining)
    │   │   └── TextView (script, white, 18sp default, line spacing 1.5)
    │   └── ControlBar (height 56dp, horizontal, gravity center)
    │       ├── ImageButton (X, close)
    │       ├── ImageButton (⏮, prev paragraph)
    │       ├── ImageButton (▶/⏸, play/pause toggle, green tint when playing)
    │       ├── ImageButton (⏭, next paragraph)
    │       ├── ImageButton (↻, restart from top)
    │       └── ImageButton (⚙️, settings panel)
    └── SettingsPanel (initially GONE, slide-up from bottom)
        ├── SeekBar (font size 12–36sp)
        ├── SeekBar (scroll speed 1–10 px/frame)
        └── Button (Tutup panel)
    └── FinishedModal (initially GONE, centered dialog)
        ├── TextView ("Skrip selesai")
        ├── TextView ("Akan memulai lagi dalam 5 detik")
        ├── Button (Mulai lagi, teal)
        └── Button (Akhir, red)
```

### Gesture Handling
| Gesture | Target | Behavior |
|---------|--------|----------|
| Touch + drag on DragHandle | Entire widget | Update `WindowManager.LayoutParams.x/y` |
| Two-finger pinch anywhere on CardView | CardView | Scale width/height proportionally, clamp to min 200dp / max 90% screen |
| Single tap on ControlBar buttons | Respective button | Trigger action (no drag) |
| Touch outside CardView | Passthrough | `FLAG_NOT_FOCUSABLE` passes to underlying app |

### Control Bar Mapping (Prompter Semantics)
| Icon | Action |
|------|--------|
| X | Stop service, remove overlay |
| ⏮ | Jump to previous paragraph (split by `\n\n`) |
| ▶/⏸ | Toggle auto-scroll (playing ↔ paused) |
| ⏭ | Jump to next paragraph |
| ↻ | Restart script from beginning (scroll to top, resume playing) |
| ⚙️ | Toggle SettingsPanel visibility |

### Date/Time Header
- Format: `EEE, dd MMM HH:mm` (Indonesian locale) → e.g., `Jum, 18 Des 18:29`
- Updates every minute via `Handler` tick.
- No weather, no status bar replication.

### Finished Modal
- Shows when script scroll reaches bottom (last line fully visible).
- 5-second countdown text updates each second.
- Auto-restart if no user action; cancels on any button press.
- "Mulai lagi" → scroll to top, resume `PLAYING`.
- "Akhir" → stop service.

## Implementation Scope (PrompterOverlayService.kt)
1. Replace `createOverlay` with new view hierarchy above.
2. Add `DragHandle` touch listener for move.
3. Add `ScaleGestureDetector` for pinch scale.
4. Implement state machine enum + transitions.
5. Paragraph-based seek (split script by `\n\n`).
6. Control bar button click handlers.
7. SettingsPanel slide animation.
8. FinishedModal with countdown handler.
7. Date/time header updater.
8. Foreground notification (unchanged).
9. Clean up all handlers/runnables in `onDestroy`.

## Channel API (Unchanged)
```
com.tovi.adahra.virtual_prompter/overlay
- hasPermission() → boolean
- requestPermission() → void
- startOverlay(script: String) → void
- stopOverlay() → void
```
No new methods. All new behavior internal to service.

## Files to Modify
| File | Change |
|------|--------|
| `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt` | Complete rewrite of overlay UI, state machine, gestures, controls |
| `android/app/build.gradle.kts` | Pin `minSdk = 21` explicitly |
| `docs/specs/2026-12-19-overlay-redesign-design.md` | This document |

## Files NOT Modified
- `lib/main.dart`, `lib/src/ui/prompter_home_page.dart`, `lib/src/service/overlay_service.dart`, `lib/src/channel/overlay_channel.dart` (Dart layer unchanged)
- `MainActivity.kt` (channel handler unchanged)

## Acceptance Criteria
1. Overlay appears centered on `startOverlay`, shows script text.
2. Drag handle moves widget anywhere on screen.
3. Pinch resizes widget (min 200dp, max 90% screen).
4. Control bar icons work: play/pause toggles scroll, prev/next jumps paragraphs, restart jumps to top, close stops service.
5. Header shows correct date+time (Indonesian locale), updates per minute.
6. Script end triggers FinishedModal with 5s countdown.
7. "Mulai lagi" restarts; "Akhir" closes.
8. Touch outside widget passes to underlying app.
9. Foreground notification shows while overlay active.
10. `flutter build apk --debug` succeeds; `flutter test` passes.
11. Manual test on device: permission grant, overlay appears, all gestures work, no crashes.

## Risks & Mitigations
| Risk | Mitigation |
|------|------------|
| `FLAG_NOT_FOCUSABLE` blocks drag handle touches | Drag handle is part of overlay view; touches on it are received because view handles `OnTouchListener`. Verified on API 21+. |
| Pinch scale conflicts with scroll | ScaleGestureDetector only on CardView; ScrollView handles vertical drag separately. |
| Paragraph split on `\n\n` fails for single-line scripts | Fallback: treat entire script as one paragraph; prev/next no-op. |
| Date/time locale not Indonesian on some devices | Force `Locale("id", "ID")` in `SimpleDateFormat`. |
| Modal overlaps control bar | Modal is separate view added to WindowManager above CardView; dismiss on action. |