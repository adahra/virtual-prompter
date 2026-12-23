# Batch 1: Native Overlay Safety — Implementation Plan

## Goal
Perbaiki 3 isu prioritas sedang di `PrompterOverlayService.kt`:
1. **Drag clamp (P2-2):** Overlay tidak bisa digeser keluar layar (card & minimized circle)
2. **Foreground update path (P2-6):** `startForegroundNotification()` dipanggil sebelum early-return `ACTION_UPDATE_SCRIPT`
3. **Tap restore (P3-1):** Return `true` di tap minimize-circle (bukan `false`)

## Files to Edit
- `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt`

## Changes (3 hunks)

### Hunk 1: Move startForegroundNotification before ACTION_UPDATE_SCRIPT early return
**Lines ~121-140** (in `onStartCommand`):
```kotlin
// BEFORE
val script = intent?.getStringExtra(EXTRA_SCRIPT) ?: ""
val action = intent?.action
if (action == ACTION_UPDATE_SCRIPT) {
    if (overlayView != null) {
        scriptView?.text = script
    }
    return START_NOT_STICKY
}
if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
    startForegroundNotification()
}

// AFTER
val script = intent?.getStringExtra(EXTRA_SCRIPT) ?: ""
val action = intent?.action

if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
    startForegroundNotification()
}

if (action == ACTION_UPDATE_SCRIPT) {
    if (overlayView != null) {
        scriptView?.text = script
    }
    return START_NOT_STICKY
}
```

### Hunk 2: Clamp drag position in dragTouchListener (card drag)
**Lines ~740-770** (in `dragTouchListener`):
```kotlin
// BEFORE
MotionEvent.ACTION_MOVE -> {
    val dx = (event.rawX - dragStartX).toInt()
    val dy = (event.rawY - dragStartY).toInt()
    val p = overlayParams
    if (p != null) {
        p.x = initialParamsX + dx
        p.y = initialParamsY + dy
        windowManager?.updateViewLayout(overlayView, p)
    }
    true
}

// AFTER
MotionEvent.ACTION_MOVE -> {
    val dx = (event.rawX - dragStartX).toInt()
    val dy = (event.rawY - dragStartY).toInt()
    val p = overlayParams
    val cv = cardView
    if (p != null && cv != null) {
        p.x = initialParamsX + dx
        p.y = initialParamsY + dy
        clampOverlayToScreen(p, cv.width, cv.height)
        windowManager?.updateViewLayout(overlayView, p)
    }
    true
}
```

### Hunk 3: Clamp drag position in minimizedDragListener (minimized circle drag)
**Lines ~776-815** (in `minimizedDragListener`):
```kotlin
// BEFORE
MotionEvent.ACTION_MOVE -> {
    val dx = (event.rawX - dragStartX).toInt()
    val dy = (event.rawY - dragStartY).toInt()
    val p = overlayParams
    if (p != null) {
        p.x = initialParamsX + dx
        p.y = initialParamsY + dy
        windowManager?.updateViewLayout(overlayView, p)
    }
    true
}

// AFTER
MotionEvent.ACTION_MOVE -> {
    val dx = (event.rawX - dragStartX).toInt()
    val dy = (event.rawY - dragStartY).toInt()
    val p = overlayParams
    val cv = cardView
    if (p != null && cv != null) {
        p.x = initialParamsX + dx
        p.y = initialParamsY + dy
        clampOverlayToScreen(p, cv.width, cv.height)
        windowManager?.updateViewLayout(overlayView, p)
    }
    true
}
```

### Hunk 4: Change tap return from false to true
**Lines ~800-815** (in `minimizedDragListener.ACTION_UP`):
```kotlin
// BEFORE
if (Math.hypot(dx.toDouble(), dy.toDouble()) < touchSlop) {
    onRestore() // Tap → restore
    false // Allow click listener to also fire
} else {
    true // Drag → consumed
}

// AFTER
if (Math.hypot(dx.toDouble(), dy.toDouble()) < touchSlop) {
    onRestore() // Tap → restore
    true // Tap consumed; no click listener attached
} else {
    true // Drag → consumed
}
```

## Verification
1. **Compile:** `cd android && ./gradlew assembleDebug` (or `flutter build apk --debug`)
2. **Manual device test:**
   - Drag overlay card ke tepi layar → tidak boleh keluar layar
   - Minimize (mode lingkaran), drag lingkaran → tidak boleh keluar layar
   - Tap lingkaran minimize → restore ke mode kartu (return true)
   - Saat overlay aktif, trigger update script dari Dart → foreground notif tetap aktif
3. **Existing tests:** `flutter analyze --no-fatal-infos` (harus bersih), `flutter test` (31/31 lulus)

## Notes
- `git status` menunjukkan modifikasi pre-existing pada file ini milik host; hanya hunk di atas yang di-stage/commit.
- `clampOverlayToScreen()` sudah ada di baris ~844, fungsi reusable.
- `cardView` non-null saat drag (state IDLE/PLAYING/PAUSED), tapi guard `cv != null` aman.