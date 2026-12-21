# Live Update + Named Script Library Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** (1) Update overlay script text while overlay is running. (2) Save/load/delete named scripts locally (no new Flutter deps).

**Architecture:** Feature 1 adds `updateScript` MethodChannel method forwarded by `MainActivity` to `PrompterOverlayService` (new intent action) which updates the existing `TextView`. Feature 2 stores scripts as JSON (`{"scripts":[{"name":"...","text":"..."}]}`) in app-internal storage via native `getAppFilesDirPath()` channel method; Dart reads/writes the file with `dart:io`. UI gets "Perbarui" button + "Naskah tersimpan" dialog.

**Tech Stack:** Flutter/Dart, Kotlin Android, MethodChannel, `dart:io` JSON, `flutter_test`.

## Global Constraints
- No external packages for overlay/storage.
- Keep touch passthrough / foreground service behavior unchanged.
- New channel methods: `updateScript`, `getAppFilesDirPath`.
- Stored format: `scripts_library.json` in app files dir. (New format; user approved.)
- Indonesian UI strings.

## File Structure
- Modify: `lib/src/channel/overlay_channel.dart` (add updateScript, getAppFilesDirPath)
- Modify: `lib/src/service/overlay_service.dart` (expose updateScript, getAppFilesDirPath)
- Modify: `lib/src/provider/prompter_provider.dart` (overlay active state on update, script library CRUD)
- Modify: `lib/src/ui/prompter_home_page.dart` (Perbarui button, library dialog)
- Modify: `android/.../MainActivity.kt` (handle new methods)
- Modify: `android/.../PrompterOverlayService.kt` (handle ACTION_UPDATE_SCRIPT)
- Modify: `test/overlay_service_test.dart` (channel/service tests)
- Create: `test/prompter_provider_test.dart` (library CRUD unit tests, pure Dart file IO via temp dir)

## Tasks (sequential)

### Task 1: Channel + service for updateScript & getAppFilesDirPath
**Files:** `lib/src/channel/overlay_channel.dart`, `lib/src/service/overlay_service.dart`, `test/overlay_service_test.dart`
- [ ] Add failing tests: `updateScript` invokes method with `{'script': ...}`; `getAppFilesDirPath` returns string.
- [ ] Run `flutter test test/overlay_service_test.dart` (expect FAIL).
- [ ] Implement channel methods + service wrappers (`updateScript` returns void; `getAppFilesDirPath` returns `String?`).
- [ ] Run `flutter test test/overlay_service_test.dart` (expect PASS).

### Task 2: Kotlin updateScript + getAppFilesDirPath
**Files:** `MainActivity.kt`, `PrompterOverlayService.kt`
- [ ] Add `ACTION_UPDATE_SCRIPT` + `onStartCommand` branch in service to update `textView.text` when active.
- [ ] Add MainActivity handlers: `updateScript` -> startService with ACTION_UPDATE_SCRIPT + EXTRA_SCRIPT; `getAppFilesDirPath` -> `result.success(filesDir.absolutePath)`.
- [ ] Run `flutter analyze` (expect PASS).

### Task 3: Provider live-update state + library CRUD
**Files:** `lib/src/provider/prompter_provider.dart`, `test/prompter_provider_test.dart`
- [ ] Add failing tests for library CRUD: save/load/delete/list using temp dir (inject storage path resolver for test).
- [ ] Run `flutter test test/prompter_provider_test.dart` (expect FAIL).
- [ ] Implement: `updateOverlayScript()` (calls service, sets feedback on failure/not active); library model (`ScriptEntry{name,text}`), `loadLibrary()`, `saveScript(name)`, `deleteScript(name)`, `loadScript(entry)`; storage path from `overlayService.getAppFilesDirPath()`; JSON file `scripts_library.json`.
- [ ] Run `flutter test test/prompter_provider_test.dart` (expect PASS).

### Task 4: UI buttons/dialog
**Files:** `lib/src/ui/prompter_home_page.dart`, `test/widget_test.dart`
- [ ] Update widget test expectations for new buttons ("Perbarui", "Simpan"/"Pustaka" as chosen label).
- [ ] Run `flutter test test/widget_test.dart` (expect FAIL).
- [ ] Implement: "Perbarui" button calls `provider.updateOverlayScript()` (enabled when overlay active). "Simpan" opens name dialog then saves. "Pustaka" opens dialog listing saved scripts with Muat/Hapus.
- [ ] Run `flutter test test/widget_test.dart` (expect PASS).

### Task 5: Full verification
- [ ] Run `flutter analyze` and `flutter test` (all pass).
- [ ] Manual smoke note: overlay update, save/load/delete.

## Notes / Risks
- `updateScript` when service not running is harmless (service ignores if view null) but provider should guard by `_isOverlayActive`.
- JSON corrupt/missing -> treat as empty library.
- Name collision -> overwrite after confirm (or auto-replace); simplest: overwrite.
