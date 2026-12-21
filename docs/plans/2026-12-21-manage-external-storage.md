# MANAGE_EXTERNAL_STORAGE Permission Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add `MANAGE_EXTERNAL_STORAGE` permission channel and UI fallback so users on Android 12+ devices without a SAF file picker can still read `.txt/.docx/.pdf` scripts by manually entering a file path.

**Architecture:** Kotlin `MainActivity` handles two new MethodChannel methods (`hasManageExternalStorage`, `requestManageExternalStorage`) using `Environment.isExternalStorageManager()` and `Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`. Dart `OverlayChannel`/`OverlayService` expose async wrappers. `PrompterHomePage._pickFile()` falls back through SAF picker (custom then any), then offers a SnackBar to grant all-files access or a path-input dialog to read by path.

**Tech Stack:** Flutter SDK ^3.14.3, Dart, Kotlin 2.4.20, Android API 30+, `file_picker` package, `material_ui` package.

**Spec:** `docs/specs/2026-12-19-manage-external-storage-design.md`

## Global Constraints

- Android 11+ (API 30): `MANAGE_EXTERNAL_STORAGE` available
- Android ≤ 10: `READ_EXTERNAL_STORAGE` suffices (already granted by SAF)
- Play Store: must declare use-case in Play Console; likely needs appeal
- User must manually enable in Settings → Special app access → All files access
- No new dependencies
- Keep existing SAF picker as primary path
- No `QUERY_ALL_PACKAGES` or other restricted permissions
- No changes to existing `SYSTEM_ALERT_WINDOW` permission flow

## Review Focus

- Permission denial on Android ≤ 10: `hasManageExternalStorage()` must return `false`, never crash
- `ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION` intent on pre-R APIs: must be guarded by `Build.VERSION.SDK_INT >= Build.VERSION_CODES.R`
- Empty/null path input from dialog: must not attempt file read, return silently
- File read failure (missing path, bad format): must show SnackBar error, not crash
- Concurrent `_pickFile` taps while loading: `_loadingFile` flag disables the button

---

### Task 1: AndroidManifest permission
**Review:** none
**Files:**
- Modify: `android/app/src/main/AndroidManifest.xml`
**Interfaces:**
- Consumes: none
- Produces: `<uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE" />` in manifest
- [x] **Step 1: Add permission line**
```xml
<uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE" />
```
- [x] **Step 2: Verify manifest parses** — `flutter analyze` reports no manifest errors

### Task 2: Kotlin channel handlers in MainActivity.kt
**Review:** per-task — concurrency (service start/stop race not introduced; permission check is read-only)
**Files:**
- Modify: `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/MainActivity.kt`
**Interfaces:**
- Consumes: `Environment.isExternalStorageManager()`, `Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION`
- Produces: `hasManageExternalStorage(): Boolean`, `requestManageExternalStorage(): Unit`, two `when` branches in `setMethodCallHandler`
- [x] **Step 1: Add `hasManageExternalStorage()` method** — guarded by `Build.VERSION_CODES.R`
- [x] **Step 2: Add `requestManageExternalStorage()` method** — guarded by `Build.VERSION_CODES.R`
- [x] **Step 3: Add channel `when` branches** for `hasManageExternalStorage` and `requestManageExternalStorage`
- [x] **Step 4: Verify Kotlin compiles** — `flutter build apk --debug` succeeds

### Task 3: Dart channel methods
**Review:** none
**Files:**
- Modify: `lib/src/channel/overlay_channel.dart`
**Interfaces:**
- Consumes: MethodChannel `_channel` with methods `hasManageExternalStorage`, `requestManageExternalStorage`
- Produces: `Future<bool> hasManageExternalStorage()`, `Future<void> requestManageExternalStorage()`
- [x] **Step 1: Add `hasManageExternalStorage()`** — `invokeMethod<bool>` with `?? false` fallback
- [x] **Step 2: Add `requestManageExternalStorage()`** — `invokeMethod<void>`
- [x] **Step 3: Run channel unit tests** — `flutter test test/overlay_service_test.dart` passes (4 channel tests)

### Task 4: Dart service wrappers
**Review:** none
**Files:**
- Modify: `lib/src/service/overlay_service.dart`
**Interfaces:**
- Consumes: `OverlayChannel` instance
- Produces: `Future<bool> hasManageExternalStorage()`, `Future<void> requestManageExternalStorage()` delegating to channel
- [x] **Step 1: Add `hasManageExternalStorage()` wrapper**
- [x] **Step 2: Add `requestManageExternalStorage()` wrapper**
- [x] **Step 3: Run service unit tests** — `flutter test test/overlay_service_test.dart` passes (2 service tests)

### Task 5: UI fallback flow in PrompterHomePage
**Review:** none
**Files:**
- Modify: `lib/src/ui/prompter_home_page.dart`
**Interfaces:**
- Consumes: `_overlayService.hasManageExternalStorage()`, `_overlayService.requestManageExternalStorage()`, `File(path).readAsBytes()`
- Produces: updated `_pickFile()`, `_showManageExternalStorageSnackBar()`, `_showPathInputDialog()`, `_loadFileByPath(String)`
- [x] **Step 1: Rewrite `_pickFile()`** — try `custom` picker, then `any` picker, then check permission and show SnackBar or path dialog
- [x] **Step 2: Add `_showManageExternalStorageSnackBar()`** — Indonesian wording "Izinkan akses semua berkas?" with "Izinkan" action
- [x] **Step 3: Add `_showPathInputDialog()`** — `AlertDialog` with `TextField` hint "/storage/emulated/0/Download/script.txt", "Buka"/"Batal" actions
- [x] **Step 4: Add `_loadFileByPath(String)`** — `File(path).readAsBytes()`, `extractTextFromFileBytes`, FormatException and generic catch with SnackBar messages
- [x] **Step 5: Run widget test** — `flutter test test/widget_test.dart` passes

## Self-Review

1. **Spec coverage:** All 5 files from spec ("Files to Change") have tasks. All 6 numbered sections of spec ("How It Gets Built") map to tasks 1-5.
2. **Step scan:** Each step has exactly one action with a checkable result. No TBDs.
3. **Type consistency:** `hasManageExternalStorage()` returns `Future<bool>` consistently across channel, service, and UI. `requestManageExternalStorage()` returns `Future<void>` consistently.
4. **Review Focus:** Each focus item maps to a task: Task 2 guards pre-R APIs; Task 5 handles empty path, read failure, and loading state.
5. **Proportion:** Plan is ~2x the spec size; all code blocks are signatures or single lines, not full implementations.
6. **Review marks:** Task 2 marked `per-task — concurrency`; all others unmarked.

---

**Verification status (all complete):**
- `flutter test` — 17 tests pass
- `flutter analyze` — No issues found
- Working tree clean at commit `acc3b79`