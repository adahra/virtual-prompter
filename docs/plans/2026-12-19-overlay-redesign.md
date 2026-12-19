# Overlay Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace fixed right-half overlay with floating, movable, resizable prompter widget matching 3 reference screenshots.

**Architecture:** Complete rewrite of `PrompterOverlayService.kt` overlay UI, state machine, and gestures. Keep existing MethodChannel API unchanged. All new behavior in Kotlin service.

**Tech Stack:** Kotlin, Android WindowManager, View system (no Flutter engine in overlay), Handler/Looper for auto-scroll, ScaleGestureDetector for pinch.

**Spec:** `docs/specs/2026-12-19-overlay-redesign-design.md`

## Global Constraints
- minSdk = 21 (pin explicitly in `android/app/build.gradle.kts`)
- Kotlin only for overlay (`PrompterOverlayService.kt`)
- `FLAG_NOT_FOCUSABLE` + `FLAG_NOT_TOUCH_MODAL` for passthrough
- `TYPE_APPLICATION_OVERLAY` on API 26+, `TYPE_PHONE` on ≤25
- Indonesian UI strings
- Material UI import in Dart: `package:material_ui/material_ui.dart`
- Existing channel methods unchanged: `hasPermission`, `requestPermission`, `startOverlay(script)`, `stopOverlay`

## Review Focus
1. **Drag handle touch while `FLAG_NOT_FOCUSABLE`** — verify drag handle receives touches on all API levels; test on API 21 and 34.
2. **Pinch scale + scroll conflict** — verify ScaleGestureDetector doesn't steal vertical scroll gestures; test two-finger pinch vs one-finger scroll.
3. **Paragraph seek on malformed scripts** — single-line script, no `\n\n`; prev/next should no-op gracefully.
4. **Finished modal countdown cancellation** — user presses "Mulai lagi" or "Akhir" before 5s; countdown stops, no double restart.
5. **Date/time locale Indonesian** — force `Locale("id", "ID")`; verify on device with non-Indonesian system locale.

---

### Task 1: Pin minSdk = 21 in Gradle

**Files:**
- Modify: `android/app/build.gradle.kts`

**Interfaces:**
- Produces: `minSdk = 21` for all subsequent tasks

- [ ] **Step 1: Write the failing check**
```bash
grep -n "minSdk" android/app/build.gradle.kts
# Should show flutter.minSdkVersion (currently resolves to 24)
```

- [ ] **Step 2: Run check to verify it fails**
Run: `grep -n "minSdk" android/app/build.gradle.kts`
Expected: Shows `flutter.minSdkVersion`, not explicit `21`

- [ ] **Step 3: Implement explicit minSdk**
```kotlin
// In android/app/build.gradle.kts, defaultConfig block:
minSdk = 21
```

- [ ] **Step 4: Run check to verify it passes**
Run: `grep -n "minSdk" android/app/build.gradle.kts`
Expected: Shows `minSdk = 21`

- [ ] **Step 5: Commit**
```bash
git add android/app/build.gradle.kts
git commit -m "build: pin minSdk = 21 explicitly"
```

---

### Task 2: Rewrite `createOverlay` with new view hierarchy

**Review:** per-task — security (WindowManager overlay permissions, touch passthrough)

**Files:**
- Modify: `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt:createOverlay` (replace entire method)

**Interfaces:**
- Consumes: `script: String` from `onStartCommand`
- Produces: `overlayView: View` (root FrameLayout), `cardView: View`, `dragHandle: View`, `controlBar: View`, `settingsPanel: View`, `finishedModal: View`, `headerText: TextView`, `scriptText: TextView`, `scrollView: ScrollView`

- [ ] **Step 1: Write the failing test**
```kotlin
// Test: createOverlay builds correct view hierarchy
@Test
fun `createOverlay builds all required views`() {
    val service = PrompterOverlayService()
    // Need to mock Context, WindowManager, etc.
    // Verify overlayView is FrameLayout with children:
    // - dragHandle (top-left)
    // - cardView with header, scrollView, controlBar, settingsPanel, finishedModal
}
```
*Note: Full unit test needs Robolectric; for now manual device test in Step 4.*

- [ ] **Step 2: Verify current build fails with new code**
Run: `flutter build apk --debug`
Expected: FAIL (method signature changes, missing fields)

- [ ] **Step 3: Implement new `createOverlay`**
Key structure (pseudo-code, exact implementation in file):
```kotlin
private fun createOverlay(script: String) {
    windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
    val screenWidth = windowManager.defaultDisplay.width
    val screenHeight = windowManager.defaultDisplay.height

    // Root FrameLayout (match_parent)
    val root = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT) }

    // Drag handle (24dp circle, top-left margin 8dp)
    val dragHandle = View(this).apply {
        layoutParams = FrameLayout.LayoutParams(24.dp, 24.dp).apply { gravity = Gravity.TOP or Gravity.START; setMargins(8.dp, 8.dp, 0, 0) }
        background = CircleDrawable(Color.parseColor("#88FFFFFF"))
        setOnTouchListener(dragTouchListener)
    }

    // CardView (centered initially, 80% width, 60% height)
    val cardWidth = (screenWidth * 0.8).toInt()
    val cardHeight = (screenHeight * 0.6).toInt()
    val cardView = CardView(this).apply {
        layoutParams = FrameLayout.LayoutParams(cardWidth, cardHeight).apply { gravity = Gravity.CENTER }
        radius = 16.dp
        cardBackgroundColor = Color.parseColor("#88000000")
        // Vertical LinearLayout inside
        val inner = LinearLayout(this).apply { orientation = VERTICAL; layoutParams = LayoutParams(MATCH_PARENT, MATCH_PARENT) }

        // Header bar (40dp)
        val header = TextView(this).apply {
            layoutParams = LayoutParams(MATCH_PARENT, 40.dp)
            gravity = Gravity.CENTER
            textSize = 12f
            textColor = Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
        }
        updateDateTimeHeader(header)
        inner.addView(header)

        // ScrollView + TextView (fill)
        val scrollView = ScrollView(this).apply { layoutParams = LayoutParams(MATCH_PARENT, 0).apply { weight = 1f } }
        val scriptText = TextView(this).apply {
            layoutParams = LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            text = script
            textSize = 18f
            textColor = Color.WHITE
            lineSpacingMultiplier = 1.5f
            padding = 16.dp
        }
        scrollView.addView(scriptText)
        inner.addView(scrollView)

        // Control bar (56dp)
        val controlBar = LinearLayout(this).apply {
            layoutParams = LayoutParams(MATCH_PARENT, 56.dp)
            gravity = Gravity.CENTER
            orientation = HORIZONTAL
            // 6 ImageButtons: X, Prev, Play/Pause, Next, Restart, Settings
        }
        inner.addView(controlBar)

        // Settings panel (initially GONE)
        val settingsPanel = buildSettingsPanel()
        inner.addView(settingsPanel)

        // Finished modal (initially GONE, overlay on top)
        val finishedModal = buildFinishedModal()
        inner.addView(finishedModal)

        addView(inner)
    }

    root.addView(dragHandle)
    root.addView(cardView)

    // WindowManager params
    val params = WindowManager.LayoutParams(
        MATCH_PARENT, MATCH_PARENT,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) TYPE_APPLICATION_OVERLAY else TYPE_PHONE,
        FLAG_NOT_FOCUSABLE or FLAG_NOT_TOUCH_MODAL or FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    windowManager.addView(root, params)
    overlayView = root
    this.cardView = cardView
    this.dragHandle = dragHandle
    this.scrollView = scrollView
    this.scriptText = scriptText
    this.headerText = header
    // ... store all references

    // Start header updater
    startDateTimeUpdater()
    // Start auto-scroll
    startAutoScroll()
}
```

- [ ] **Step 4: Run build to verify it compiles**
Run: `flutter build apk --debug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 5: Manual device test**
Install APK, grant overlay permission, tap "Mulai (Layar Kanan)". Verify:
- Widget appears centered
- Header shows date+time (Indonesian)
- Script text visible
- Control bar with 6 icons visible
- Touch outside passes through
- Drag handle visible top-left

- [ ] **Step 6: Commit**
```bash
git add android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt
git commit -m "feat: new overlay view hierarchy with header, scroll, control bar"
```

---

### Task 3: Implement drag handle move gesture

**Review:** per-task — security (touch passthrough, overlay positioning)

**Files:**
- Modify: `PrompterOverlayService.kt` (add `dragTouchListener`, update `WindowManager.LayoutParams`)

**Interfaces:**
- Consumes: `cardView: View`, `windowManager: WindowManager`, `overlayParams: WindowManager.LayoutParams`
- Produces: `dragTouchListener: View.OnTouchListener`

- [ ] **Step 1: Write the failing test**
```kotlin
@Test
fun `drag handle moves card view`() {
    // Mock MotionEvent DOWN at (100,100), MOVE to (150,150), UP
    // Verify cardView.layoutParams.x/y updated by delta
}
```

- [ ] **Step 2: Verify current behavior** (no drag yet)
Run: manual test — drag handle should not move widget

- [ ] **Step 3: Implement `dragTouchListener`**
```kotlin
private val dragTouchListener = View.OnTouchListener { v, event ->
    when (event.action) {
        MotionEvent.ACTION_DOWN -> {
            dragStartX = event.rawX
            dragStartY = event.rawY
            initialParamsX = overlayParams.x
            initialParamsY = overlayParams.y
            true
        }
        MotionEvent.ACTION_MOVE -> {
            val dx = (event.rawX - dragStartX).toInt()
            val dy = (event.rawY - dragStartY).toInt()
            overlayParams.x = initialParamsX + dx
            overlayParams.y = initialParamsY + dy
            windowManager.updateViewLayout(overlayView, overlayParams)
            true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> true
        else -> false
    }
}
```

- [ ] **Step 4: Run manual test**
Install, drag handle → widget moves smoothly. Verify:
- No jitter
- Stays within screen bounds (clamp if needed)
- Other touches still pass through

- [ ] **Step 5: Commit**
```bash
git add android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt
git commit -m "feat: drag handle moves overlay widget"
```

---

### Task 4: Implement pinch-to-scale gesture

**Files:**
- Modify: `PrompterOverlayService.kt` (add `ScaleGestureDetector`, scale logic)

**Interfaces:**
- Consumes: `cardView: View`, `overlayParams: WindowManager.LayoutParams`, `windowManager: WindowManager`
- Produces: `scaleGestureDetector: ScaleGestureDetector`

- [ ] **Step 1: Write the failing test**
```kotlin
@Test
fun `pinch scales card view within bounds`() {
    // Simulate two-finger pinch in/out
    // Verify cardView width/height change, clamped to min 200dp / max 90% screen
}
```

- [ ] **Step 2: Verify current behavior** (no scale yet)
Run: manual test — pinch should not resize

- [ ] **Step 3: Implement scale detector**
```kotlin
private val scaleGestureDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
    override fun onScale(detector: ScaleGestureDetector): Boolean {
        val scaleFactor = detector.scaleFactor
        val newWidth = (cardView.width * scaleFactor).toInt().coerceIn(minWidth, maxWidth)
        val newHeight = (cardView.height * scaleFactor).toInt().coerceIn(minHeight, maxHeight)
        cardView.layoutParams.width = newWidth
        cardView.layoutParams.height = newHeight
        windowManager.updateViewLayout(overlayView, overlayParams)
        return true
    }
})

// Attach to cardView:
cardView.setOnTouchListener { _, event ->
    scaleGestureDetector.onTouchEvent(event)
    true // consume for scale, but allow other touches
}
```
*Calculate `minWidth/maxWidth` from screen dimensions (200dp min, 90% screen max).*

- [ ] **Step 4: Run manual test**
Install, pinch on widget → resizes smoothly. Verify:
- Min 200dp, max 90% screen
- Content reflows (script text wraps)
- No conflict with vertical scroll (one finger scrolls, two fingers pinch)

- [ ] **Step 5: Commit**
```bash
git add android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt
git commit -m "feat: pinch-to-scale overlay widget"
```

---

### Task 5: Implement state machine and control bar actions

**Files:**
- Modify: `PrompterOverlayService.kt` (add `enum class State`, control bar button click handlers, paragraph seek logic)

**Interfaces:**
- Consumes: `scriptText: TextView`, `scrollView: ScrollView`, `script: String`, `handler: Handler`, `scrollRunnable: Runnable`
- Produces: `state: State`, `paragraphs: List<String>`, `currentParagraphIndex: Int`, `scrollSpeedPx: Int`, `fontSizeSp: Float`

- [ ] **Step 1: Write the failing test**
```kotlin
@Test
fun `play/pause toggles auto-scroll`() {
    service.setState(State.PLAYING)
    service.onPlayPauseClick()
    assertEquals(State.PAUSED, service.state)
    service.onPlayPauseClick()
    assertEquals(State.PLAYING, service.state)
}

@Test
fun `prev/next seeks paragraphs`() {
    service.paragraphs = listOf("P1", "P2", "P3")
    service.currentParagraphIndex = 1
    service.onPrevClick()
    assertEquals(0, service.currentParagraphIndex)
    service.onNextClick()
    assertEquals(1, service.currentParagraphIndex)
}
```

- [ ] **Step 2: Implement state enum and transitions**
```kotlin
private enum class State { IDLE, PLAYING, PAUSED, FINISHED }

private var state = State.IDLE

private fun setState(newState: State) {
    state = newState
    when (newState) {
        State.PLAYING -> startAutoScroll()
        State.PAUSED -> stopAutoScroll()
        State.FINISHED -> showFinishedModal()
        State.IDLE -> { stopAutoScroll(); hideFinishedModal() }
    }
    updatePlayPauseButton()
}
```

- [ ] **Step 3: Implement paragraph splitting and seek**
```kotlin
private fun splitParagraphs(script: String): List<String> {
    return script.split("\n\n").filter { it.trim().isNotEmpty() }
        .ifEmpty { listOf(script) } // fallback: whole script as one paragraph
}

private fun seekToParagraph(index: Int) {
    currentParagraphIndex = index.coerceIn(0, paragraphs.size - 1)
    val targetY = calculateParagraphY(currentParagraphIndex)
    scrollView.smoothScrollTo(0, targetY)
}
```

- [ ] **Step 4: Wire control bar buttons**
```kotlin
btnClose.setOnClickListener { stopSelf() }
btnPrev.setOnClickListener { if (state != State.FINISHED) seekToParagraph(currentParagraphIndex - 1) }
btnPlayPause.setOnClickListener { setState(if (state == State.PLAYING) State.PAUSED else State.PLAYING) }
btnNext.setOnClickListener { if (state != State.FINISHED) seekToParagraph(currentParagraphIndex + 1) }
btnRestart.setOnClickListener { seekToParagraph(0); setState(State.PLAYING) }
btnSettings.setOnClickListener { toggleSettingsPanel() }
```

- [ ] **Step 5: Run manual test**
Install, verify:
- Play/Pause toggles scroll (green highlight on play)
- Prev/Next jumps paragraphs
- Restart jumps to top and plays
- Settings toggles panel
- Close stops service

- [ ] **Step 6: Commit**
```bash
git add android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt
git commit -m "feat: state machine and control bar actions"
```

---

### Task 6: Implement settings panel (font size, scroll speed)

**Files:**
- Modify: `PrompterOverlayService.kt` (buildSettingsPanel, toggleSettingsPanel, apply settings)

**Interfaces:**
- Consumes: `scriptText: TextView`, `fontSizeSp: Float`, `scrollSpeedPx: Int`
- Produces: `settingsPanel: View`, `fontSeekBar: SeekBar`, `speedSeekBar: SeekBar`

- [ ] **Step 1: Write the failing test**
```kotlin
@Test
fun `settings panel updates font size and scroll speed`() {
    service.fontSeekBar.progress = 24 // 24sp
    service.onFontChanged()
    assertEquals(24f, service.fontSizeSp)
    assertEquals(24f, service.scriptText.textSize)
}
```

- [ ] **Step 2: Implement settings panel**
```kotlin
private fun buildSettingsPanel(): LinearLayout {
    val panel = LinearLayout(this).apply {
        orientation = VERTICAL
        visibility = GONE
        padding = 16.dp
        backgroundColor = Color.parseColor("#CC000000")
        // Font size seekbar (12-36sp)
        // Scroll speed seekbar (1-10 px/frame)
        // Close button
    }
    return panel
}

private fun toggleSettingsPanel() {
    settingsPanel.visibility = if (settingsPanel.visibility == VISIBLE) GONE else VISIBLE
}
```

- [ ] **Step 3: Run manual test**
Install, tap ⚙️ → panel slides up. Adjust seekbars → font size and scroll speed change live. Tap close → panel hides.

- [ ] **Step 4: Commit**
```bash
git add android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt
git commit -m "feat: settings panel with font size and scroll speed"
```

---

### Task 7: Implement finished modal with 5s countdown

**Review:** per-task — concurrency (countdown handler vs user action)

**Files:**
- Modify: `PrompterOverlayService.kt` (buildFinishedModal, show/hide, countdown logic)

**Interfaces:**
- Consumes: `handler: Handler`, `state: State`
- Produces: `finishedModal: View`, `countdownRunnable: Runnable`, `countdownSeconds: Int`

- [ ] **Step 1: Write the failing test**
```kotlin
@Test
fun `finished modal shows and counts down`() {
    service.showFinishedModal()
    assertEquals(VISIBLE, service.finishedModal.visibility)
    assertEquals(5, service.countdownSeconds)
    // Advance time 1s
    assertEquals(4, service.countdownSeconds)
}

@Test
fun `mulai lagi restarts and cancels countdown`() {
    service.showFinishedModal()
    service.onMulaiLagiClick()
    assertEquals(State.PLAYING, service.state)
    assertEquals(GONE, service.finishedModal.visibility)
    // countdownRunnable should be removed from handler
}
```

- [ ] **Step 2: Implement finished modal**
```kotlin
private fun buildFinishedModal(): FrameLayout {
    val modal = FrameLayout(this).apply {
        visibility = GONE
        // Semi-transparent backdrop
        // Centered card with text and two buttons
    }
    return modal
}

private fun showFinishedModal() {
    setState(State.FINISHED)
    countdownSeconds = 5
    updateCountdownText()
    handler.post(countdownRunnable)
}

private val countdownRunnable = object : Runnable {
    override fun run() {
        if (state != State.FINISHED) return
        countdownSeconds--
        updateCountdownText()
        if (countdownSeconds <= 0) {
            onMulaiLagiClick() // auto-restart
        } else {
            handler.postDelayed(this, 1000)
        }
    }
}

private fun onMulaiLagiClick() {
    handler.removeCallbacks(countdownRunnable)
    seekToParagraph(0)
    setState(State.PLAYING)
}

private fun onAkhirClick() {
    handler.removeCallbacks(countdownRunnable)
    stopSelf()
}
```

- [ ] **Step 3: Run manual test**
Install, let script scroll to end → modal appears, counts 5→0. Verify:
- "Mulai lagi" restarts from top, resumes scroll
- "Akhir" closes overlay
- Auto-restart at 0 works
- Pressing any button cancels countdown

- [ ] **Step 4: Commit**
```bash
git add android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt
git commit -m "feat: finished modal with 5s countdown and auto-restart"
```

---

### Task 8: Implement date/time header updater

**Files:**
- Modify: `PrompterOverlayService.kt` (updateDateTimeHeader, start/stop updater)

**Interfaces:**
- Consumes: `headerText: TextView`, `handler: Handler`
- Produces: `dateTimeRunnable: Runnable`

- [ ] **Step 1: Write the failing test**
```kotlin
@Test
fun `header shows Indonesian date and time`() {
    service.updateDateTimeHeader(headerText)
    val text = headerText.text.toString()
    // Should match pattern: "EEE, dd MMM HH:mm" in Indonesian
    assertTrue(text.matches(Regex("\\w{3}, \\d{2} \\w{3} \\d{2}:\\d{2}")))
}
```

- [ ] **Step 2: Implement header updater**
```kotlin
private fun updateDateTimeHeader(textView: TextView) {
    val sdf = SimpleDateFormat("EEE, dd MMM HH:mm", Locale("id", "ID"))
    textView.text = sdf.format(Date())
}

private fun startDateTimeUpdater() {
    handler.post(dateTimeRunnable)
}

private val dateTimeRunnable = object : Runnable {
    override fun run() {
        updateDateTimeHeader(headerText)
        handler.postDelayed(this, 60000) // every minute
    }
}

override fun onDestroy() {
    handler.removeCallbacks(dateTimeRunnable)
    // ... other cleanup
    super.onDestroy()
}
```

- [ ] **Step 3: Run manual test**
Install, verify header shows e.g., `Jum, 18 Des 18:29`. Wait 1 minute → updates. Change system locale → still Indonesian.

- [ ] **Step 4: Commit**
```bash
git add android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt
git commit -m "feat: Indonesian date/time header with minute updater"
```

---

### Task 9: Cleanup, verify build, run tests

**Files:**
- Modify: `PrompterOverlayService.kt` (ensure `onDestroy` cleans all handlers, runnables, views)
- Test: `flutter test`, `flutter build apk --debug`

**Interfaces:**
- Consumes: All previous tasks
- Produces: Working APK

- [ ] **Step 1: Verify onDestroy cleanup**
Check all `handler.removeCallbacks` for: `scrollRunnable`, `dateTimeRunnable`, `countdownRunnable`, `scaleGestureDetector` (if any).

- [ ] **Step 2: Run unit tests**
Run: `flutter test`
Expected: All pass (existing widget_test.dart + overlay_service_test.dart)

- [ ] **Step 3: Run build**
Run: `flutter build apk --debug`
Expected: BUILD SUCCESSFUL, APK at `build/app/outputs/flutter-apk/app-debug.apk`

- [ ] **Step 4: Manual device test (full acceptance)**
Install APK on device (API 21+). Test:
1. Grant overlay permission
2. Enter script, tap "Mulai (Layar Kanan)"
3. Widget centered, header shows date/time
4. Drag handle moves widget
5. Pinch resizes widget
6. Play/Pause toggles scroll
7. Prev/Next jumps paragraphs
8. Restart jumps to top
9. Settings panel opens/closes, seekbars work
10. Script end → modal, 5s countdown
11. "Mulai lagi" restarts, "Akhir" closes
12. Touch outside passes to camera/browser
13. Foreground notification visible
14. No crashes, no ANR

- [ ] **Step 5: Commit**
```bash
git add android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt
git commit -m "chore: cleanup onDestroy, final verification"
```

---

### Task 10: Update documentation (README/PROMPT.md if needed)

**Files:**
- Modify: `README.md`, `PROMPT.md` (only if they reference old right-half behavior or channel name)

**Interfaces:**
- Consumes: Design doc decisions
- Produces: Updated docs

- [ ] **Step 1: Check docs for drift**
Read `README.md`, `PROMPT.md`. Note any references to:
- "sisi kanan layar" / right half
- Old channel name `com.example.virtual_prompter/overlay`
- Old control descriptions (Spd−/Spd+, A−/A+)

- [ ] **Step 2: Update if needed**
Replace with: "widget mengambang di tengah layar, bisa digeser dan diubah ukuran", correct channel name, new control descriptions.

- [ ] **Step 3: Commit**
```bash
git add README.md PROMPT.md
git commit -m "docs: update overlay description to match redesign"
```

---

## Execution Notes

**Method:** Subagent-driven-development (8 independent tasks after Task 1). Tasks 2-8 can run in parallel with shared file `PrompterOverlayService.kt` — use sequential or coordinate via subagent handoff. Tasks 9-10 sequential after 2-8.

**Branch:** `feature/overlay-redesign` (new branch in this checkout).

**Calls I made for you:**
- Approach A (all logic in Kotlin service, channel unchanged)
- Drag handle (Option B: always-visible top-left)
- Pinch-to-scale (two-finger, min 200dp/max 90% screen)
- Media control mapping: X, ⏮, ▶/⏸, ⏭, ↻ (restart), ⚙️
- Header: date+time only, Indonesian locale, no weather
- Finished modal: 5s countdown, auto-restart, "Mulai lagi"/"Akhir"
- minSdk = 21 explicit

**Approve with:** "Approved, run Subagent-driven on branch feature/overlay-redesign" or `/wt feature/overlay-redesign` for worktree.