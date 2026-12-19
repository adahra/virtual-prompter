# Design: MANAGE_EXTERNAL_STORAGE Permission for File Picker Fallback

## Intent & Why

Users on some Android 12+ devices lack a system Document Provider (file explorer) that handles `ACTION_OPEN_DOCUMENT` intents, causing `ActivityNotFoundException` when picking `.txt/.docx/.pdf` files via `file_picker`. The current Dart-side fallback (`FileType.any`) still uses `ACTION_OPEN_DOCUMENT` and fails on the same devices.

`MANAGE_EXTERNAL_STORAGE` (All files access) grants direct filesystem access, allowing the app to read any file by path without SAF picker. After granting, users can manually enter a file path or the app can implement a simple directory browser.

**Trade-off:** Google Play restricts this permission to file managers, backup tools, antivirus, etc. A teleprompter app risks rejection. This design documents the risk explicitly.

## Goals

- Allow file reading on devices without SAF handler
- Minimal code changes (Kotlin + Dart channel + UI)
- No new dependencies
- Keep existing SAF picker as primary path

## Non-Goals

- Full file browser UI
- Google Play policy compliance guarantee
- Background file sync / monitoring

## Anti-Goals

- Adding complexity that breaks existing overlay flow
- Requiring `QUERY_ALL_PACKAGES` or other restricted permissions
- Changing existing `SYSTEM_ALERT_WINDOW` permission flow

## Constraints

- Android 11+ (API 30): `MANAGE_EXTERNAL_STORAGE` available
- Android ≤ 10: `READ_EXTERNAL_STORAGE` suffices (already granted by SAF)
- Play Store: must declare use-case in Play Console; likely needs appeal
- User must manually enable in Settings → Special app access → All files access

## Approaches Considered

| Approach | Pros | Cons | Verdict |
|----------|------|------|---------|
| **A: MANAGE_EXTERNAL_STORAGE + manual path entry** | Works without picker app; minimal UI | Play Store risk; manual path UX | **Selected** |
| B: Native `ACTION_GET_CONTENT` channel | More device support than `OPEN_DOCUMENT` | Still needs picker app; no MIME filter | Rejected |
| C: Flutter file browser (recursive list) | Full control, no special permission | Heavy implementation; maintenance | Rejected |
| D: Stay with current fallback only | Zero risk | Fails on problem devices | Rejected |

**Selected: A** — Only approach that unblocks the failing devices. Play Store risk accepted with explicit user opt-in.

## How It Gets Built (Decided)

### 1. AndroidManifest.xml
```xml
<uses-permission android:name="android.permission.MANAGE_EXTERNAL_STORAGE"
    tools:ignore="ScopedStorage" />
```

### 2. Kotlin (MainActivity.kt) — add to existing channel
```kotlin
// hasManageExternalStorage -> Environment.isExternalStorageManager()
// requestManageExternalStorage -> startActivity(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
```

### 3. Dart Channel (overlay_channel.dart)
```dart
Future<bool> hasManageExternalStorage() async { ... }
Future<void> requestManageExternalStorage() async { ... }
```

### 4. Dart Service (overlay_service.dart)
```dart
Future<bool> hasManageExternalStorage() => _channel.hasManageExternalStorage();
Future<void> requestManageExternalStorage() => _channel.requestManageExternalStorage();
```

### 5. UI (prompter_home_page.dart) — `_pickFile()` flow
```
try pickFile(custom) 
  → catch any error
    → try pickFile(any)
      → catch any error
        → if !hasManageExternalStorage
             show SnackBar "Izinkan akses semua berkas?" action: requestManageExternalStorage()
           else
             show dialog "Masukkan path file:" → read path → parse
```

### 6. Parser (script_file_parser.dart) — unchanged

## What's Left to Builder

- Exact SnackBar/dialog wording (Indonesian)
- Whether to auto-retry picker after permission grant or show path input
- Play Console declaration text (not code)
- Test on device with `MANAGE_EXTERNAL_STORAGE` granted

## Files to Change

1. `android/app/src/main/AndroidManifest.xml` — add permission
2. `android/app/src/main/kotlin/.../MainActivity.kt` — 2 new channel methods
3. `lib/src/channel/overlay_channel.dart` — 2 new methods
4. `lib/src/service/overlay_service.dart` — 2 wrappers
5. `lib/src/ui/prompter_home_page.dart` — updated `_pickFile()` flow

No new files, no dependency changes.
