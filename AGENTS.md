# Repository Guidelines

## Project Overview

Flutter app for Android that displays a teleprompter script as a **floating widget overlay, centered by default**, which the user can **drag** anywhere and **scale** (pinch-to-zoom). The rest of the screen stays interactive (camera, browser, etc.). Designed for old Android devices lacking native split-screen. All native overlay code is plain Kotlin using platform APIs — no external packages for the overlay feature.

## Architecture & Data Flow

```
lib/main.dart (Dart)  ──MethodChannel──▶  MainActivity.kt  ──startService──▶  PrompterOverlayService.kt
```

- **Dart layer** (`lib/main.dart`): `MyApp` / `PrompterHomePage` — dark Material UI with multi-line `TextField`, "Mulai (Layar Kanan)" button (checks overlay permission, then calls `startOverlay`), "Tutup" button (`stopOverlay`). UI strings are Indonesian.
- **MethodChannel**: `com.tovi.adahra.virtual_prompter/overlay` — methods: `hasPermission`, `requestPermission`, `startOverlay` (arg key `script`), `stopOverlay`. Native error code: `NO_PERMISSION`.
- **Kotlin Activity** (`MainActivity.kt`): `FlutterActivity` registering the channel, handling four methods, starting the foreground service, then calling `moveTaskToBack(true)` so the app gets out of the way.
- **Kotlin Service** (`PrompterOverlayService.kt`): Foreground `Service` building the entire overlay UI in native Android views (no Flutter engine). Full-screen `WindowManager` root (`TYPE_APPLICATION_OVERLAY` on Android O+, `TYPE_PHONE` below), `FLAG_NOT_FOCUSABLE` + `FLAG_NOT_TOUCH_MODAL` for touch passthrough. Inside: floating card (~80% × 60% of screen, centered default, `#88000000`, 16dp radius) with drag handle (24dp circle top-left), date/time header, `ScrollView` + `TextView` script, 6-button media control bar, settings panel, script-finished modal. Auto-scroll via `Handler` + `Runnable` every ~16 ms. `onDestroy` cleans up callbacks and removes the view.

## Key Directories

|Directory|Purpose|
|---|---|
|`lib/`|Dart UI — `main.dart` entry + `src/` (channel, service, ui)|
|`android/`|Native Android code (Gradle, Kotlin Activity/Service, manifests, resources)|
|`test/`|Flutter widget + unit tests (widget_test.dart: 1 test; overlay_service_test.dart: 8 tests)|
|`integration_test/`|On-device integration tests (`overlay_test.dart`)|
|`docs/`|Design specs and implementation plans (specs/ + plans/)|
|`README.md`|User-facing documentation|
|`build/`|Generated build output (ignored by analyzer)|

## Development Commands

```bash
flutter pub get                    # install dependencies
flutter run                        # run on connected device/emulator
flutter build apk --debug          # output: build/app/outputs/flutter-apk/app-debug.apk
flutter test                       # all tests (widget + unit service)
flutter test test/widget_test.dart # single file
flutter test test/overlay_service_test.dart # unit tests
flutter test integration_test/overlay_test.dart # on-device (needs device + ADB)
flutter analyze                    # static analysis (excludes build/ and android/)
```

Dart analyzer excludes `build/**` and `android/**` (see `analysis_options.yaml`); Kotlin issues only surface through Gradle build (`flutter build apk --debug`).

## Code Conventions & Common Patterns

- **Material import**: Use `package:material_ui/material_ui.dart`, NOT `package:flutter.material.dart` (decoupled official Flutter Material library).
- **Language**: UI strings are Indonesian.
- **Channel name**: `com.tovi.adahra.virtual_prompter/overlay` — keep Dart and Kotlin in sync.
- **Overlay constraints**: No external packages for overlay; `FLAG_NOT_FOCUSABLE` prevents focus stealing; touches outside overlay pass through; overlay buttons remain tappable.
- **Foreground service**: Required from Android O+; created only on O+; declares `android:foregroundServiceType="specialUse"` in manifest (required on Android 14+/API 34+, ignored on older API levels — no crash risk).
- **Permissions**: `SYSTEM_ALERT_WINDOW` must be granted manually; app routes to `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` and reports via `hasPermission`.
- **Window type**: `TYPE_APPLICATION_OVERLAY` on API 26+, `TYPE_PHONE` on ≤ 25 (using O+ type on older crashes).
- **Package name**: Kotlin files use `com.tovi.adahra.virtual_prompter` — must match `MainActivity.kt`.

## Important Files

|File|Role|
|---|---|
|`lib/main.dart`|Flutter entry point + UI|
|`lib/src/channel/overlay_channel.dart`|MethodChannel wrapper|
|`lib/src/service/overlay_service.dart`|Overlay start/stop service calls|
|`lib/src/ui/prompter_home_page.dart`|Home page widget|
|`android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/MainActivity.kt`|Channel handler, permission check, service lifecycle|
|`android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt`|Native floating overlay UI, drag/scale, auto-scroll, state machine, window management|

## Runtime / Tooling Preferences

|Tool|Version / Constraint|
|---|---|
|Flutter SDK|`^3.14.3` (from `pubspec.yaml`)|
|Dart|Bundled with Flutter|
|Kotlin|2.4.20 (from `build.gradle.kts`)|
|Java|17 (`sourceCompatibility`, `targetCompatibility`, `jvmTarget`)|
|AGP|9.3.1|
|Package manager|`flutter pub` (uses `pubspec.lock`)|
|IDE metadata|`.idea/`, `virtual_prompter.iml` (IntelliJ/Android Studio)|

## Known Issues (from AUDIT_FLUTTER.md)

- **minSdk**: Currently `flutter.minSdkVersion` (resolves to **24**) in `android/app/build.gradle.kts`. Spec requires `minSdk = 21` explicitly — pin this to avoid install blocks on API 21–23 devices.
- **Overlay native tests**: 0 unit tests for `PrompterOverlayService` or `MainActivity`; only `flutter_test` widget + 8 OverlayChannel/service unit tests exist. Manual device verification needed for drag, pinch, modal countdown, touch passthrough.
- **Date/time header**: Format `EEE, dd MMM HH:mm` in Indonesian `Locale("id", "ID")`, refreshed every minute via `Handler`.

## Testing & QA

- **Framework**: `flutter_test` with `material_ui` import (per project convention).
- **Files**: `test/widget_test.dart` (1 test: pumps `MyApp`, asserts `TextField`, "Mulai (Layar Kanan)", "Tutup"); `test/overlay_service_test.dart` (8 unit tests for channel/service layer).
- **No mocks/helpers**: Pure tests; no native overlay mocking, no `mockito`.
- **Run**: `flutter test` (all), single files via path, single test via `--plain-name`.
- **Coverage**: No automated coverage of native overlay — must be verified on device (permission prompt, floating widget centered, drag handle, pinch-to-scale, touch passthrough, auto-scroll, finished modal countdown, foreground notification).

## Notes

- `docs/` contains `specs/2026-12-19-overlay-redesign-design.md` and `plans/2026-12-19-overlay-redesign.md`.
- `SYSTEM.md` and `AUDIT_FLUTTER.md` exist in project root (audit and system context).
- `img_desain/` directory **does not exist** — removed from documentation table.
- minSdk pin: change `minSdk = flutter.minSdkVersion` to `minSdk = 21` in `android/app/build.gradle.kts` defaultConfig.