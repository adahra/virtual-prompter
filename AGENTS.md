# Repository Guidelines

## Project Overview

Flutter app for Android that displays a teleprompter script as a **floating widget overlay, centered by default**, which the user can **drag** anywhere and **scale** (pinch-to-zoom). The rest of the screen stays interactive with whatever app is underneath (camera, browser, etc.). Designed for old Android devices lacking native split-screen. All native overlay code is plain Kotlin using platform APIs — no external packages for the overlay feature.

## Architecture & Data Flow

```
lib/main.dart (Dart)  ──MethodChannel──▶  MainActivity.kt  ──startService──▶  PrompterOverlayService.kt
```

- **Dart layer** (`lib/main.dart`): `MyApp` / `PrompterHomePage` — dark Material UI with multi-line `TextField`, "Mulai (Layar Kanan)" button (checks overlay permission, then calls `startOverlay`), "Tutup" button (`stopOverlay`). UI strings are Indonesian.
- **MethodChannel**: `com.tovi.adahra.virtual_prompter/overlay` — methods: `hasPermission`, `requestPermission`, `startOverlay` (arg key `script`), `stopOverlay`.
- **Kotlin Activity** (`MainActivity.kt`): `FlutterActivity` registering the channel, handling four methods, starting the foreground service, then calling `moveTaskToBack(true)` so the app gets out of the way.
- **Kotlin Service** (`PrompterOverlayService.kt`): Foreground `Service` building the entire overlay UI in native Android views (no Flutter engine). Full-screen `WindowManager` root (`TYPE_APPLICATION_OVERLAY` on Android O+, `TYPE_PHONE` below), `FLAG_NOT_FOCUSABLE` + `FLAG_NOT_TOUCH_MODAL` for touch passthrough. Inside: floating card (~80% × 60% of screen, centered default, `#88000000`, 16dp radius) with drag handle (24dp circle top-left), date/time header, `ScrollView` + `TextView` script, 6-button media control bar, settings panel, script-finished modal. Auto-scroll via `Handler` + `Runnable` every ~16 ms. `onDestroy` cleans up callbacks and removes the view.

## Overlay Specification

Requirements this overlay must satisfy (source: original PROMPT.md, merged here):

- **Position**: full-screen `MATCH_PARENT` root view (translucent); card floats centered by default, draggable anywhere, pinch-to-scale (min 200dp, max 90% of screen dimensions).
- **Drag handle**: 24dp circle, top-left of card, always visible.
- **Header**: date + time, format `EEE, dd MMM HH:mm`, `Locale("id", "ID")`, refreshed every minute via `Handler`. No weather.
- **Control bar** (media-style, 6 icon buttons):
  - ✕ Tutup — `stopSelf()` (stop service + overlay)
  - ⏮ Paragraf Sebelum — jump to previous paragraph (split on `\n\n`)
  - ▶/⏸ Main/Jeda — toggle auto-scroll (PLAYING ↔ PAUSED)
  - ⏭ Paragraf Berikutnya — jump to next paragraph
  - ↻ Mulai Ulang — restart from top, start auto-scroll
  - ⚙️ Pengaturan — toggle settings panel
- **Settings panel** (GONE by default): seekbar "Ukuran huruf" (12–36 sp), seekbar "Kecepatan scroll" (1–10 px/frame), "Tutup" button.
- **Script-finished modal** (GONE by default): semi-transparent backdrop (`#66000000`), card with "Skrip selesai", countdown "Akan memulai lagi dalam 5 detik", [Mulai lagi] (green #00E676) restarts, [Akhir] (red #FF5252) stops service, auto-restarts after 5s if untouched.
- **State machine**: `IDLE → PLAYING → PAUSED → FINISHED → (restart/end)`.
- **Foreground notification** (API 26+): channel `virtual_prompter_overlay`, importance LOW.
- **Cleanup**: `Handler` callbacks removed and view removed from `WindowManager` safely in `onDestroy()`.

## Key Directories

| Directory | Purpose |
|-----------|---------|
| `lib/` | Dart UI — `main.dart` entry + `src/` (channel, service, ui) |
| `android/` | Native Android code (Gradle, Kotlin Activity/Service, manifests, resources) |
| `test/` | Flutter widget + unit tests |
| `docs/` | Design specs and implementation plans |
| `img_desain/` | Design reference screenshots |
| `build/` | Generated build output (ignored by analyzer) |
| `.dart_tool/` | Flutter SDK tooling artifacts |

## Development Commands

```bash
flutter pub get                    # install dependencies
flutter run                        # run on connected device/emulator
flutter build apk --debug          # output: build/app/outputs/flutter-apk/app-debug.apk
flutter test                       # all tests
flutter test test/widget_test.dart # single file
flutter test test/overlay_service_test.dart # unit tests
flutter test --plain-name 'Prompter UI renders' # single test by name
flutter analyze                    # static analysis (excludes build/ and android/)
```

Dart analyzer excludes `build/**` and `android/**` (see `analysis_options.yaml`); Kotlin issues only surface through Gradle build (`flutter build apk --debug`).

## Code Conventions & Common Patterns

- **Material import**: Use `package:material_ui/material_ui.dart`, NOT `package:flutter/material.dart` (decoupled official Flutter Material library).
- **Language**: UI strings are Indonesian.
- **Channel name**: `com.tovi.adahra.virtual_prompter/overlay` — keep Dart and Kotlin in sync.
- **Overlay constraints**: No external packages for overlay; `FLAG_NOT_FOCUSABLE` prevents focus stealing; touches outside overlay pass through; overlay buttons remain tappable.
- **Foreground service**: Required from Android O+; created only on O+; declares `android:foregroundServiceType="specialUse"` in manifest (required on Android 14+/API 34+, ignored on older API levels — no crash risk).
- **Permissions**: `SYSTEM_ALERT_WINDOW` must be granted manually; app routes to `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` and reports via `hasPermission`.
- **Window type**: `TYPE_APPLICATION_OVERLAY` on API 26+, `TYPE_PHONE` on ≤ 25 (using O+ type on older crashes).
- **Package name**: Kotlin files use `com.tovi.adahra.virtual_prompter` — must match `MainActivity.kt`.

## Important Files

| File | Role |
|------|------|
| `lib/main.dart` | Flutter entry point + UI |
| `lib/src/channel/overlay_channel.dart` | MethodChannel wrapper |
| `lib/src/service/overlay_service.dart` | Overlay start/stop service calls |
| `lib/src/ui/prompter_home_page.dart` | Home page widget |
| `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/MainActivity.kt` | Channel handler, permission check, service lifecycle |
| `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt` | Native floating overlay UI, drag/scale, auto-scroll, state machine, window management |
| `test/widget_test.dart` | Widget smoke test (TextField + both buttons render) |
| `test/overlay_service_test.dart` | Unit tests for OverlayChannel & OverlayService (8 tests) |
| `pubspec.yaml` | Dependencies (`material_ui: ^1.1.0`, `cupertino_icons: ^2.0.0`, `flutter_lints: ^6.0.0`) |
| `android/app/build.gradle.kts` | App-level Gradle (namespace, applicationId, `minSdk = 21` pinned explicitly in `defaultConfig`) |
| `android/build.gradle.kts` / `settings.gradle.kts` | Project-level Gradle (AGP 9.3.1, Kotlin 2.4.20, Java 17) |
| `analysis_options.yaml` | Dart analyzer config (includes `flutter_lints`, excludes `build/**` and `android/**`) |
| `README.md` | User-facing documentation |
|`android/app/build.gradle.kts`|App-level Gradle (namespace, applicationId, `minSdk = 24` pinned explicitly in `defaultConfig`)|

## Runtime / Tooling Preferences

| Tool | Version / Constraint |
|------|----------------------|
| Flutter SDK | `^3.14.3` (from `pubspec.yaml`) |
| Dart | Bundled with Flutter |
| Kotlin | 2.4.20 (from `build.gradle.kts`) |
| Java | 17 (`sourceCompatibility`, `targetCompatibility`, `jvmTarget`) |
| AGP | 9.3.1 |
| Package manager | `flutter pub` (uses `pubspec.lock`) |
| IDE metadata | `.idea/`, `virtual_prompter.iml` (IntelliJ/Android Studio) |

## Testing & QA

- **Framework**: `flutter_test` with `material_ui` import (per project convention).
- **Files**: `test/widget_test.dart` (smoke: pumps `MyApp`, asserts `TextField`, "Mulai (Layar Kanan)", "Tutup"); `test/overlay_service_test.dart` (8 unit tests for channel/service layer).
- **No mocks/helpers**: Pure tests; no native overlay mocking, no `mockito`.
- **Run**: `flutter test` (all), single files via path, single test via `--plain-name`.
- **Coverage**: No automated coverage of native overlay — must be verified on device (permission prompt, floating widget centered, drag handle, pinch-to-scale, touch passthrough, auto-scroll, finished modal countdown, foreground notification).
