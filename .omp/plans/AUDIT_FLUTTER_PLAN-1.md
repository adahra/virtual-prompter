# Flutter Audit Plan (audit-flutter-lengkap, 5 phases)

Repo: /home/tovi/Projects/virtual-prompter
Flutter 3.50.3, Dart 3.14.3
Constraint: READ-ONLY audit. No modifications to lib/, test/, android/, pubspec.yaml. Only new file: AUDIT_FLUTTER.md at root.

## Phase 1 — Dependency & tooling audit
- dart pub outdated (dependency staleness)
- flutter analyze: clean (verified, 1.8s, no issues)
- analysis_options.yaml: no strict-* rules; only flutter_lints/flutter.yaml
- Secrets scan: none found in lib/ + android/

## Phase 2 — Dart & Kotlin architecture review
- MethodChannel contract: overlay_channel.dart (8 methods) vs MainActivity.kt handlers
- PrompterProvider: script, library persistence, overlay actions, feedback
- overlay_service.dart: start/update/stop + storage permission + files dir
- script_file_parser.dart: txt/docx/pdf extraction, FormatException on unsupported

## Phase 3 — Native overlay + tests
- PrompterOverlayService.kt (902 lines): drag/scale/auto-scroll/notification lifecycle, Handler/Timer leaks
- test/: overlay_service_test.dart, prompter_provider_test.dart, script_file_parser_test.dart, widget_test.dart — coverage inventory

## Phase 4 — Findings compilation
- P1 Critical: path+line, root cause, fix example
- P2 Medium: architecture, rebuild, error handling
- P3 Low: clean code, const, deps

## Phase 5 — Report & close
- Write AUDIT_FLUTTER.md (Exec Summary with health score 1–10, stack, analyze count; P1/P2/P3; Actionable Checklist batched)
- Antislop contrast check on report
- Print severity summary; ask user which phase/batch first

## Already verified
- flutter analyze --no-fatal-infos → No issues found
- Grep hardcoded secrets → none
