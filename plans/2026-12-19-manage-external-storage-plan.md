# MANAGE_EXTERNAL_STORAGE Implementation Plan

> **For agentic workers:** implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Allow reading `.txt/.docx/.pdf` script files on Android 12+ devices that lack a system Document Provider for `ACTION_OPEN_DOCUMENT`, by adding `MANAGE_EXTERNAL_STORAGE` (All files access) as a user-opted fallback in the file-picker flow.

**Architecture:** Keep existing SAF picker as primary path. On picker failure, check `MANAGE_EXTERNAL_STORAGE`; if not granted, show a SnackBar leading to the system Settings page; once granted, let the user enter a file path manually and read it directly by path. Dart + Kotlin channel extended with two new methods; no new dependencies; existing `SYSTEM_ALERT_WINDOW` flow untouched.

**Tech Stack:** Kotlin (`MainActivity.kt`), Dart MethodChannel (`overlay_channel.dart`, `overlay_service.dart`), Flutter UI (`prompter_home_page.dart`), `file_picker` (already installed).

**Spec:** `docs/specs/2026-12-19-manage-external-storage-design.md`

## Global Constraints
- Android ≥ 11 (API 30): `MANAGE_EXTERNAL_STORAGE` available via `Environment.isExternalStorageManager()`
- Android ≤ 10: `READ_EXTERNAL_STORAGE` suffices (already granted by SAF) — no code path for it
- Channel name unchanged: `com.tovi.adahra.virtual_prompter/overlay`
- Existing channel methods unchanged: `hasPermission`, `requestPermission`, `startOverlay(script)`, `stopOverlay`
- New methods: `hasManageExternalStorage`, `requestManageExternalStorage`
- UI strings Indonesian
- Material UI import: `package:material_ui/material_ui.dart`
- No new dependencies; no `QUERY_ALL_PACKAGES`; no change to overlay flow
- Permission must be user-enabled manually in Settings → Special app access → All files access
- Play Store risk: declare use-case in Play Console; likely needs appeal (non-code task)

## Open Decisions (flagged, not blocked)
- Exact Indonesian SnackBar/dialog wording — propose in Task 5, confirm with operator
- Auto-retry picker after grant vs. show path input dialog — design picks path input dialog
- Play Console declaration text — docs-only, not code

---

### Tracer-Bullet Vertical Slices

| Slice | Scope | Verifies |
|-------|-------|----------|
| Slice 1 | Permission plumbing: Manifest + Kotlin channel methods + Dart channel methods | `hasManageExternalStorage`/`requestManageExternalStorage` round-trip via mocked MethodChannel; permission added to manifest |
| Slice 2 | Service layer: `OverlayService` wrappers | Wrappers delegate to channel; unit-tested |
| Slice 3 | UI fallback flow: `_pickFile` catch → SnackBar → settings → path input dialog → read by path | Widget test covers picker failure → SnackBar shown |
| Slice 4 | Polish + device verification: Indonesian wording, Play Console text, device test with permission granted | `flutter test` green; `flutter analyze` clean; manual device test on MANAGE_EXTERNAL_STORAGE device |

---

### Phase 0 — Baseline checks

**Files:** none (read-only)

- [ ] **Step 1: Confirm current state**
Run:
```bash
grep -n "MANAGE_EXTERNAL_STORAGE\|manageExternalStorage" -r . --include="*.kt" --include="*.dart" --include="*.xml" --include="*.md" | grep -v build/ | grep -v .dart_tool
```
Expected: no matches (feature not started)

- [ ] **Step 2: Confirm tests green before touching anything**
Run: `flutter test`
Expected: all existing tests pass (widget + 8 overlay service tests)

- [ ] **Step 3: Confirm analyze clean**
Run: `flutter analyze`
Expected: no issues

- [ ] **Step 4: Commit baseline**
```bash
git add -A
git commit -m "chore: baseline before MANAGE_EXTERNAL_STORAGE feature"
```
Only if working tree has unrelated changes; otherwise skip.

---

### Task 1: Add `MANAGE_EXTERNAL_STORAGE` permission to AndroidManifest.xml

**Files:**
- Modify: `android/app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: none
- Produces: `<uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE" tools:ignore="ScopedStorage" />` in manifest

- [ ] **Step 1: Write the failing check**
```bash
grep -n "MANAGE_EXTERNAL_STORAGE" android/app/src/main/AndroidManifest.xml
```
Expected: no match (permission absent)

- [ ] **Step 2: Run check to verify it fails**
Run: `grep -n "MANAGE_EXTERNAL_STORAGE" android/app/src/main/AndroidManifest.xml`
Expected: exit code 1, no output

- [ ] **Step 3: Implement permission declaration**
Add inside `<manifest>` root (before `<application>`):
```xml
<uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE"
    tools:ignore="ScopedStorage" />
```

- [ ] **Step 4: Run check to verify it passes**
Run: `grep -n "MANAGE_EXTERNAL_STORAGE" android/app/src/main/AndroidManifest.xml`
Expected: one match showing the declared permission

- [ ] **Step 5: Commit**
```bash
git add android/app/src/main/AndroidManifest.xml
git commit -m "build(android): add MANAGE_EXTERNAL_STORAGE permission"
```

---

### Task 2: Add Kotlin channel methods in MainActivity.kt

**Files:**
- Modify: `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/MainActivity.kt`

**Interfaces:**
- Consumes: MethodChannel calls `hasManageExternalStorage`, `requestManageExternalStorage`
- Produces: `hasManageExternalStorage()` → `Environment.isExternalStorageManager()`; `requestManageExternalStorage()` → `startActivity(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))`

- [ ] **Step 1: Write the failing check**
```bash
grep -n "hasManageExternalStorage\|requestManageExternalStorage\|MANAGE_APP_ALL_FILES_ACCESS\|isExternalStorageManager" android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/MainActivity.kt
```
Expected: no matches

- [ ] **Step 2: Run check to verify it fails**
Run: same grep; expected exit code 1

- [ ] **Step 3: Implement the two methods**
Add to the `when (call.method)` handler:
```kotlin
"hasManageExternalStorage" -> {
    result.success(hasManageExternalStorage())
}

"requestManageExternalStorage" -> {
    requestManageExternalStorage()
    result.success(null)
}
```

Add private methods:
```kotlin
private fun hasManageExternalStorage(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        false
    }
}

private fun requestManageExternalStorage() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val intent = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }
}
```

Add import: `import android.os.Environment`

- [ ] **Step 4: Run check to verify it passes**
Run: same grep; expected matches for all four symbols

- [ ] **Step 5: Commit**
```bash
git add android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/MainActivity.kt
git commit -m "feat(android): add MANAGE_EXTERNAL_STORAGE channel methods"
```

---

### Task 3: Add Dart channel methods in overlay_channel.dart

**Files:**
- Modify: `lib/src/channel/overlay_channel.dart`

**Interfaces:**
- Consumes: channel methods `hasManageExternalStorage`, `requestManageExternalStorage`
- Produces: `Future<bool> hasManageExternalStorage()`; `Future<void> requestManageExternalStorage()`

- [ ] **Step 1: Write the failing check**
```bash
grep -n "hasManageExternalStorage\|requestManageExternalStorage" lib/src/channel/overlay_channel.dart
```
Expected: no matches

- [ ] **Step 2: Run check to verify it fails**
Run: same grep; expected exit code 1

- [ ] **Step 3: Implement the two methods**
Add to `OverlayChannel` class:
```dart
Future<bool> hasManageExternalStorage() async {
  return await _channel.invokeMethod<bool>('hasManageExternalStorage') ?? false;
}

Future<void> requestManageExternalStorage() async {
  await _channel.invokeMethod<void>('requestManageExternalStorage');
}
```

- [ ] **Step 4: Run check to verify it passes**
Run: same grep; expected two matches

- [ ] **Step 5: Extend unit tests + run `flutter test test/overlay_service_test.dart`**
Add two tests to `OverlayChannel` group in `test/overlay_service_test.dart` mirroring `hasPermission`/`requestPermission` tests, with mock handler cases `'hasManageExternalStorage'` → true/false and `'requestManageExternalStorage'` → null, plus `default: throw MissingPluginException(...)`.
Run: `flutter test test/overlay_service_test.dart`
Expected: all channel tests pass (10 total after adding 2)

- [ ] **Step 6: Commit**
```bash
git add lib/src/channel/overlay_channel.dart test/overlay_service_test.dart
git commit -m "feat(dart): add MANAGE_EXTERNAL_STORAGE channel methods + tests"
```

---

### Task 4: Add service wrappers in overlay_service.dart

**Files:**
- Modify: `lib/src/service/overlay_service.dart`

**Interfaces:**
- Consumes: `OverlayChannel.hasManageExternalStorage()`, `OverlayChannel.requestManageExternalStorage()`
- Produces: `Future<bool> hasManageExternalStorage()`; `Future<void> requestManageExternalStorage()`

- [ ] **Step 1: Write the failing check**
```bash
grep -n "hasManageExternalStorage\|requestManageExternalStorage" lib/src/service/overlay_service.dart
```
Expected: no matches

- [ ] **Step 2: Run check to verify it fails**
Run: same grep; expected exit code 1

- [ ] **Step 3: Implement the two wrappers**
Add to `OverlayService` class:
```dart
Future<bool> hasManageExternalStorage() async {
  return await _channel.hasManageExternalStorage();
}

Future<void> requestManageExternalStorage() async {
  await _channel.requestManageExternalStorage();
}
```

- [ ] **Step 4: Run check to verify it passes**
Run: same grep; expected two matches

- [ ] **Step 5: Extend unit tests + run `flutter test test/overlay_service_test.dart`**
Add service-level tests in `OverlayService` group mirroring `startOverlay` permission tests: `hasManageExternalStorage` delegates to channel; `requestManageExternalStorage` invokes channel method.
Run: `flutter test test/overlay_service_test.dart`
Expected: all service tests pass

- [ ] **Step 6: Commit**
```bash
git add lib/src/service/overlay_service.dart test/overlay_service_test.dart
git commit -m "feat(dart): add MANAGE_EXTERNAL_STORAGE service wrappers + tests"
```

---

### Task 5: Wire UI fallback flow in prompter_home_page.dart

**Files:**
- Modify: `lib/src/ui/prompter_home_page.dart`

**Interfaces:**
- Consumes: `OverlayService.hasManageExternalStorage()`, `OverlayService.requestManageExternalStorage()`
- Produces: updated `_pickFile()`:
  1. `pickFile(type: custom, allowedExtensions: ['txt','docx','pdf'])`
  2. on any error → `pickFile(type: any)`
  3. on any error → if `!hasManageExternalStorage`: SnackBar "Izinkan akses semua berkas?" with action "Izinkan" → `requestManageExternalStorage()`
  4. else → `AlertDialog` "Masukkan path berkas:" with `TextField`; on confirm, read file by path (`File(path).readAsBytes()`), parse via `extractTextFromFileBytes`, set controller text
- Errors: `FormatException` (parser), `PlatformException`, generic catch — snackbar messages as existing

**Wording (Indonesian, to confirm):**
- SnackBar: "Izinkan akses semua berkas?" / action: "Izinkan"
- Dialog title: "Masukkan path berkas:" / hint: "/storage/emulated/0/Download/script.txt" / buttons: "Buka", "Batal"

- [ ] **Step 1: Write the failing check**
```bash
grep -n "hasManageExternalStorage\|requestManageExternalStorage\|AlertDialog\|TextEditingController" lib/src/ui/prompter_home_page.dart
```
Expected: no `hasManageExternalStorage`/`requestManageExternalStorage` matches (dialog controller may exist only as `_controller`)

- [ ] **Step 2: Run check to verify it fails**
Run: same grep; expected exit code 1 for the new symbols

- [ ] **Step 3: Implement `_pickFile` fallback**
Replace `_pickScriptFile` usage flow in `_pickFile` with the 4-step flow above; add a path-input `TextEditingController` (dispose in `dispose()`); add `AlertDialog` build; keep existing `FormatException`/`PlatformException`/generic catch handling.

- [ ] **Step 4: Run check to verify it passes**
Run: same grep; expected matches for the two new service calls

- [ ] **Step 5: Add widget test + run `flutter test`**
Add a widget test in `test/widget_test.dart` (or new file `test/prompter_home_page_test.dart`) that pumps `PrompterHomePage`, taps "Pilih berkas", forces picker failure, and asserts the SnackBar with action appears. Keep it mock-light: use real `OverlayService` against mocked channel (pattern from `overlay_service_test.dart`).
Run: `flutter test`
Expected: all tests pass

- [ ] **Step 6: Commit**
```bash
git add lib/src/ui/prompter_home_page.dart test/...
git commit -m "feat(ui): add MANAGE_EXTERNAL_STORAGE fallback flow in file picker"
```

---

### Task 6: Polish, Play Console text, device verification

**Files:**
- Modify: `lib/src/ui/prompter_home_page.dart` (wording confirmation)
- Create: `docs/plans/...` no; docs-only: Play Console declaration text note in this plan (see below)
- No code files necessarily; wording polish if operator feedback

**Play Console declaration (non-code, for operator):**
When submitting to Play Store, declare `MANAGE_EXTERNAL_STORAGE` use-case:
- Core functionality: file-based script loading for teleprompter on devices without system file picker
- Permissions used: `MANAGE_EXTERNAL_STORAGE` (All files access)
- Justification: app reads user-selected script files by path when SAF `ACTION_OPEN_DOCUMENT` has no handler; user must manually grant in Settings; no background file access
- Likely needs appeal; teleprompter is not in Google's allowed list (file manager, backup, antivirus)

- [ ] **Step 1: Confirm wording**
Review `_pickFile` SnackBar/dialog strings with operator; adjust if needed

- [ ] **Step 2: Run full test suite**
Run: `flutter test`
Expected: all tests pass

- [ ] **Step 3: Run analyzer**
Run: `flutter analyze`
Expected: no issues

- [ ] **Step 4: Device verification (manual, on Android 12+ device lacking Document Provider)**
1. Install debug APK: `flutter build apk --debug` then `adb install`
2. Deny All files access in Settings; pick a file → expect SnackBar "Izinkan akses semua berkas?"
3. Tap "Izinkan" → Settings → All files access opens; grant it; return to app
4. Pick file again → falls to path input dialog → enter path to `.txt/.docx/.pdf` → script loads into editor
5. Confirm overlay flow (`SYSTEM_ALERT_WINDOW`) still works unchanged

- [ ] **Step 5: Commit**
```bash
git add -A
git commit -m "feat: polish MANAGE_EXTERNAL_STORAGE flow + device verification"
```
If only wording changed and Step 1 required edits, commit those; otherwise this step is a no-op commit skip.

---

## Definition of Done (per phase / overall)

**Phase 0 (baseline):** `flutter test` green, `flutter analyze` clean, baseline commit exists.

**Slice 1 (Task 1):** Manifest declares permission; grep check passes; committed.

**Slice 1 (Task 2):** Kotlin `hasManageExternalStorage`/`requestManageExternalStorage` implemented; grep check passes; app still compiles (Kotlin errors surface via `flutter build apk --debug` — optional, run if device available); committed.

**Slice 1+2 (Task 3):** Dart channel methods implemented; 2 new channel unit tests pass; `flutter test test/overlay_service_test.dart` green; committed.

**Slice 2 (Task 4):** Service wrappers implemented; delegating tests pass; `flutter test test/overlay_service_test.dart` green; committed.

**Slice 3 (Task 5):** UI fallback flow implemented (custom → any → permission check → SnackBar/settings → path dialog → read by path); widget test covers picker failure → SnackBar; full `flutter test` green; committed.

**Slice 4 (Task 6):** `flutter test` green, `flutter analyze` clean, manual device test completed on MANAGE_EXTERNAL_STORAGE device, Play Console declaration text drafted, wording confirmed, final commit.

**Overall:** All five files from design changed exactly as specified; no new dependencies; no new files (except tests); existing SAF picker remains primary path; overlay flow untouched; committed to branch with descriptive conventional commits.
