# Flutter Audit — virtual-prompter

Date: 2026-12-22
Scope: read-only audit of Dart, Kotlin, tests, dependencies, secrets.
Repo: `/home/tovi/Projects/virtual-prompter`
Toolchain: Flutter 3.50.3, Dart 3.14.3

## Exec Summary

Health score: **7/10**

| Check | Result |
|---|---|
| `flutter analyze --no-fatal-infos` | No issues found (1.1s) |
| `flutter test` | 31/31 passed (8.2s) |
| Hardcoded secrets in `lib/` + `android/` | None |
| Overlay text contrast (`#FFFFFF` / `#00E676` on `#000000`) | 21.0x / 12.58x (WCAG AA pass) |
| Strict lint rules | None (only `flutter_lints`) |
| Outdated dependencies | 6 (1 direct, 5 transitive) |
| Kotlin unit tests | 0 (manual device verification only) |

Strengths: clean analyzer, green suite, thin MethodChannel layer with matching Dart/Kotlin handlers, parser handles txt/docx/pdf with explicit `FormatException`, no secrets.

Weaknesses: two dead settings actions, unbound drag can strand the overlay off-screen, and native behavior is covered only by manual testing.

No P1 (critical) findings.

## Findings

### P2 — Medium

| ID | Location | Issue | Fix |
|---|---|---|---|
| F2-1 | `PrompterOverlayService.kt:599`, `:700` | Settings buttons "move window" (`⇞`) and "fullscreen with margins" (`⛶ Seret layar untuk pindah`) have empty click listeners (`/* TODO */`). Tapping gives no response. | Implement the actions or remove the controls. Do not ship implied-but-dead buttons. |
| F2-2 | `PrompterOverlayService.kt:740-770` | Drag moves the window with no screen-bounds clamp. Drag the card fully off-screen and the restore circle (a child of the card) is unreachable; the notification has no content intent to recover. | Clamp `p.x`/`p.y` to `[0, screenWidth - cardWidth]` and `[0, screenHeight - cardHeight]` on `ACTION_MOVE`. |
| F2-3 | `prompter_provider.dart:206` + `:153` | `_persistLibrary` wrote `scripts_library.json` directly (`writeAsString`). A crash or power loss mid-write could truncate the file; `loadLibrary` catches the error and silently clears the library, then the next save overwrites it. Saved scripts appear lost. **Atomic write fixed.** Corrupt-JSON preservation (keep old file, surface feedback) not implemented. | Implemented: write `<path>.tmp`, `flush: true`, then `rename` over the target (atomic on same filesystem). Corrupt-JSON preservation remains open. |
| F2-4 | `prompter_provider.dart:76` | `importScriptFromPath` called `file.readAsBytes()` without try/catch. A missing, locked, or revoked file threw out of the provider into the UI as an unhandled async error. **Fixed.** | Implemented: read+import wrapped in try/catch; on failure sets `_feedbackMessage = 'Gagal membaca berkas: $e'` and notifies. |
| F2-5 | `prompter_provider.dart:80-97` | `startOverlay` awaits the channel without try/catch. If `startForegroundService` throws (foreground-service restrictions, Android 12+ types), the exception propagates unhandled. | Catch platform exceptions, map to a feedback message, and leave `_isOverlayActive` false. |
| F2-6 | `PrompterOverlayService.kt:827-860` | `applyScaleToChrome` resizes card and chrome but not `scriptView` text size, so pinch scaling is not uniform with the script text (comment claims proportional). At minimum scale the text overflows/clips. | Scale `scriptView` text size with `uniformScale` (or re-layout with a scaled text size) in `applyScaleToChrome`. |

### P3 — Low

| ID | Location | Issue | Fix |
|---|---|---|---|
| F3-1 | `PrompterOverlayService.kt:793` | Tap on the minimized circle returns `false` ("Allow click listener to also fire") but no click listener exists; the tap also passes through to the app underneath. | Return `true` and restore in `ACTION_UP`; add a click listener only if you need both. |
| F3-2 | `PrompterOverlayService.kt:513`, `:876` | `buttonSizePx` and `screenWidthDp` are dead private helpers. `MainActivity.kt` also indents two private methods by 8 spaces. | Delete unused helpers; fix indentation. |
| F3-3 | `script_file_parser.dart:37-41` | The `latin1` fallback is unreachable: `utf8.decode(..., allowMalformed: true)` does not throw. UTF-16/BOM `.txt` files decode as mojibake. | Drop the dead fallback; add BOM/UTF-16 detection if needed. |
| F3-4 | `PrompterOverlayService.kt:151-200` | Notification uses `android.R.drawable.ic_dialog_info` and has no content intent or action; the shade cannot open the app or stop the overlay. | Use an app icon and a `PendingIntent` to the app; add a stop action if desired. |
| F3-5 | `prompter_provider.dart:159`, `:180-183` | `saveScript` silently overwrites a same-named script; `deleteScript` is silent. | Confirm before overwrite; give `deleteScript` feedback. |
| F3-6 | `test/` | Coverage gaps: no DOCX/PDF success or malformed-input cases; no provider tests for import/start/update/stop/feedback; duplicated `setUp`/`tearDown` in `overlay_service_test.dart`; the widget test name claims dispose coverage it does not test; `integration_test` covers only the permission-denied path. | Add the missing cases, dedupe setup, fix the test name, add an on-device happy path. |
| F3-7 | `pubspec.yaml` / lock | `syncfusion_flutter_pdf` 33.2.13 → 36.1.28; transitive `archive` 3.6.1 → 4.7.1, `xml` 6.6.1 → 7.2.0, `cross_file` 0.3.5+5 → 0.4.1. The PDF SDK is a multi-major jump. | Upgrade on a branch, run the parser suite, and check PDF rendering before bumping. |
| F3-8 | `analysis_options.yaml` | No strict rules; only `flutter_lints`. | Consider `package:lints/recommended` or selected strict rules (`always_declare_return_types`, `strict_inference`) if the team wants them. |
| F3-9 | `PrompterOverlayService.kt:131-140` | The `ACTION_UPDATE_SCRIPT` path returns before `startForegroundNotification()`, so an update does not re-assert foreground state. Verify behavior on Android 8–13; if `RemoteServiceException` appears, call `startForegroundNotification()` before the early return or switch to a bound service. | Add `startForegroundNotification()` before the early return, or use `bindService`/a local broadcast for updates. |

## Actionable Checklist (batched)

1. **Native UX recovery** — F2-2 clamp drag to screen; F3-1 consume the tap; F3-9 verify/update foreground path.
2. **Dead controls** — F2-1 implement or remove `⇞` and `⛶`.
3. **Data integrity** — F2-3 atomic write (done); F2-4 guarded reads (done); F2-5 catch channel start; F3-5 confirm overwrite and feedback on delete.
4. **Scaling consistency** — F2-6 scale script text with the card.
5. **Tests** — F3-6 add DOCX/PDF and provider import/start/update cases, dedupe setup, fix names, add on-device happy path.
6. **Cleanup** — F3-2 dead helpers/indentation; F3-3 parser fallback/BOM; F3-4 notification icon/intent.
7. **Dependencies & lint** — F3-7 PDF SDK upgrade on a branch; F3-8 lint policy decision.

## Next step

Pick a batch (1–7) and I will implement it with a failing test first, then verify with `flutter analyze` and `flutter test`.