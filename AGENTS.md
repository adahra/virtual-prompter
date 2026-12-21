# Repository Guidelines

## Project Overview

Flutter app for Android that shows a teleprompter script in a floating overlay widget — centered by default, draggable, pinch-to-scalable — while apps behind it (camera, browser, meeting) stay interactive. Targets old Android devices without native split-screen. Overlay UI is pure Kotlin (`WindowManager` + foreground `Service`); Dart layer is dark Material 3 UI with `provider` state management.

## Architecture & Data Flow

```
lib/main.dart (Dart) ──MethodChannel──▶ MainActivity.kt ──startService──▶ PrompterOverlayService.kt
```

- **Channel**: `com.tovi.adahra.virtual_prompter/overlay` — Dart `OverlayChannel` ↔ Kotlin `MainActivity`. Methods: `hasPermission`, `requestPermission`, `hasManageExternalStorage`, `requestManageExternalStorage`, `startOverlay` (arg `script`), `updateScript` (arg `script`), `stopOverlay`, `getAppFilesDirPath`. Native error code: `NO_PERMISSION`. Keep Dart and Kotlin in sync.
- **MainActivity**: `FlutterActivity` registering the channel, starting the foreground service, then `moveTaskToBack(true)`.
- **PrompterOverlayService**: foreground Service building the overlay in native views (`TYPE_APPLICATION_OVERLAY` API 26+, `TYPE_PHONE` ≤25; `FLAG_NOT_FOCUSABLE` + `FLAG_NOT_TOUCH_MODAL` for touch passthrough). Floating card (~80% × 60%), drag handle, Indonesian date/time header, `ScrollView` + `TextView` script with `Handler` auto-scroll, 6-button media bar, settings panel, minimize mode, foreground notification. `onDestroy` removes the view.
- **Dart state**: `PrompterProvider` holds script text, library (`scripts_library.json` in app files dir), overlay active flag, feedback messages. `OverlayService` wraps the channel.

## Key Directories

|Directory|Purpose|
|---|---|
|`lib/`|Dart: `main.dart` entry + `src/{channel,provider,service,ui}`|
|`android/`|Gradle, `AndroidManifest.xml`, `MainActivity.kt`, `PrompterOverlayService.kt`, res|
|`test/`|`flutter_test` widget + unit tests (no mockito)|
|`integration_test/`|`overlay_test.dart` on-device (needs Android device + ADB)|
|`docs/`|Specs (`specs/`) and plans (`plans/`)|
|`plans/`|Implementation plans at repo root|
|`assets/`|`icon.svg`|
|`build/`|Generated output, analyzer-excluded|

## Development Commands

```bash
flutter pub get                    # install dependencies (pubspec.lock)
flutter run                        # run on connected device/emulator
flutter build apk --debug          # output: build/app/outputs/flutter-apk/app-debug.apk
flutter analyze                    # static analysis (excludes build/**, android/**)
flutter test                       # all widget + unit tests
flutter test test/<file>.dart      # single test file
flutter test integration_test/overlay_test.dart  # on-device, device + ADB required
```

Analyzer config: `analysis_options.yaml` (`flutter_lints`), excludes `build/**` and `android/**`. Kotlin issues surface only via Gradle build.

## Code Conventions & Common Patterns

- **Material import**: `package:material_ui/material_ui.dart`, NOT `package:flutter.material.dart`.
- **Language**: UI strings Indonesian.
- **Dependencies**: `material_ui`, `cupertino_icons`, `provider`, `file_picker`, `docx_to_text`, `syncfusion_flutter_pdf`; dev: `flutter_test`, `integration_test`, `flutter_lints`. Dart SDK `^3.12.0` (`pubspec.yaml` environment). Java 17, Kotlin via Flutter Gradle Plugin, packageId `com.tovi.adahra.virtual_prompter`.
- **Overlay**: no external packages; `SYSTEM_ALERT_WINDOW` + `MANAGE_EXTERNAL_STORAGE` granted manually via Settings intents; reported via `hasPermission`/`hasManageExternalStorage`.
- **File import**: `.txt`, `.docx`, `.pdf` via `lib/src/service/script_file_parser.dart` (`extractTextFromFileBytes` throws `FormatException` for unsupported formats).
- **Tests**: pure `flutter_test`; no mocks/helpers; existing files: `widget_test.dart`, `overlay_service_test.dart`, `prompter_provider_test.dart`, `script_file_parser_test.dart`.

## Important Files

|File|Role|
|---|---|
|`lib/main.dart`|Entry point (`ChangeNotifierProvider` + `MaterialApp`)|
|`lib/src/channel/overlay_channel.dart`|MethodChannel wrapper|
|`lib/src/service/overlay_service.dart`|Overlay start/update/stop + storage permission + files dir path|
|`lib/src/service/script_file_parser.dart`|Text extraction from `.txt`/`.docx`/`.pdf` bytes|
|`lib/src/provider/prompter_provider.dart`|Script text, library persistence, overlay actions, feedback|
|`lib/src/ui/prompter_home_page.dart`|Home screen: `TextField`, file pick, save, library, start/stop/update|
|`android/app/src/main/AndroidManifest.xml`|Permissions, activity, `PrompterOverlayService` (`foregroundServiceType="specialUse"`)|
|`android/app/src/main/kotlin/.../MainActivity.kt`|Channel handler, permission intents, service lifecycle|
|`android/app/src/main/kotlin/.../PrompterOverlayService.kt`|Native overlay UI, drag/scale, auto-scroll, controls|

## Notes

- `docs/` holds `specs/2026-12-19-overlay-redesign-design.md`, `specs/2026-12-19-manage-external-storage-design.md`, `plans/2026-12-19-overlay-redesign.md`, `plans/2026-12-19-manage-external-storage.md`, `plans/2026-12-21-live-update-script-library.md`, `plans/2026-12-21-manage-external-storage.md`.
- `AUDIT_FLUTTER.md` and `CHANGE_ANALYSIS.json` exist in root; no `SYSTEM.md` or `img_desain/`.
- `minSdk` currently follows `flutter.minSdkVersion` (not pinned to 21 in repo files).
- 0 unit tests for native overlay (`PrompterOverlayService`/`MainActivity`); drag, pinch, touch passthrough, auto-scroll, and notification verified manually on device.
