# Repository Guidelines

## Project Overview

Flutter app for Android that displays a teleprompter script as a system overlay on the **right half** of the screen while the left half remains interactive with whatever app is underneath (camera, browser, etc.). Designed for old Android devices lacking native split-screen. All native overlay code is plain Kotlin using platform APIs — no external packages for the overlay feature.

## Architecture & Data Flow

```
lib/main.dart (Dart)  ──MethodChannel──▶  MainActivity.kt  ──startService──▶  PrompterOverlayService.kt
```

- **Dart layer** (`lib/main.dart`): `MyApp` / `PrompterHomePage` — dark Material UI with multi-line `TextField`, "Mulai (Layar Kanan)" button (checks overlay permission, then calls `startOverlay`), "Tutup" button (`stopOverlay`). UI strings are Indonesian.
- **MethodChannel**: `com.tovi.adahra.virtual_prompter/overlay` — methods: `hasPermission`, `requestPermission`, `startOverlay` (arg key `script`), `stopOverlay`.
- **Kotlin Activity** (`MainActivity.kt`): `FlutterActivity` registering the channel, handling four methods, starting the foreground service, then calling `moveTaskToBack(true)` so the app gets out of the way.
- **Kotlin Service** (`PrompterOverlayService.kt`): Foreground `Service` building the entire overlay UI in native Android views (no Flutter engine). A `WindowManager` overlay (`TYPE_APPLICATION_OVERLAY` on Android O+, `TYPE_PHONE` below), `FLAG_NOT_FOCUSABLE`, right-half width, full height. Contains `ScrollView` + `TextView` for script, two button rows (Play/Pause, Spd−/Spd+, A−/A+, Tutup), auto-scroll via `Handler` + `Runnable` every ~16 ms. `onDestroy` cleans up callbacks and removes the view.

## Key Directories

| Directory | Purpose |
|-----------|---------|
| `lib/` | Dart UI — single file `main.dart` |
| `android/` | Native Android code (Gradle, Kotlin Activity/Service, manifests, resources) |
| `test/` | Flutter widget tests |
| `build/` | Generated build output (ignored by analyzer) |
| `.dart_tool/` | Flutter SDK tooling artifacts |

## Development Commands

```bash
flutter pub get                    # install dependencies
flutter run                        # run on connected device/emulator
flutter build apk --debug          # output: build/app/outputs/flutter-apk/app-debug.apk
flutter test                       # all tests
flutter test test/widget_test.dart # single file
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

## Important Files

| File | Role |
|------|------|
| `lib/main.dart` | Flutter entry point + UI |
| `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/MainActivity.kt` | Channel handler, permission check, service lifecycle |
| `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt` | Native overlay UI, auto-scroll, window management |
| `test/widget_test.dart` | Widget smoke test (TextField + both buttons render) |
| `test/overlay_service_test.dart` | Unit tests for OverlayChannel & OverlayService (8 tests) |
| `pubspec.yaml` | Dependencies (`material_ui: ^1.1.0`, `cupertino_icons: ^2.0.0`, `flutter_lints: ^6.0.0`) |
| `android/app/build.gradle.kts` | App-level Gradle (namespace, applicationId, minSdk via `flutter.minSdkVersion`) |
| `android/build.gradle.kts` / `settings.gradle.kts` | Project-level Gradle (AGP 9.3.1, Kotlin 2.4.20, Java 17) |
| `analysis_options.yaml` | Dart analyzer config (includes `flutter_lints`, excludes `build/**` and `android/**`) |
| `README.md` / `PROMPT.md` | Documentation (stale in places — see below) |

### Known Documentation Drift

- `README.md` / `PROMPT.md` claim `minSdk = 21`; `android/app/build.gradle.kts` uses `flutter.minSdkVersion` (currently **24** with installed Flutter). Pin `minSdk = 21` explicitly if API 21 support is required.
- `PROMPT.md` names channel `com.example.virtual_prompter/overlay`; implemented channel is `com.tovi.adahra.virtual_prompter/overlay`.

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
- **Test file**: `test/widget_test.dart` — single smoke test: pumps `MyApp`, asserts `TextField`, "Mulai (Layar Kanan)" button, "Tutup" button render.
- **No mocks/helpers**: Pure widget test; no native overlay mocking, no `mockito`.
- **Run**: `flutter test` (all), `flutter test test/widget_test.dart` (widget smoke test), `flutter test test/overlay_service_test.dart` (unit tests for channel/service layer).
- **Coverage**: No automated coverage of native overlay — must be verified on device (permission prompt, overlay on right half, touch passthrough, auto-scroll, foreground notification).