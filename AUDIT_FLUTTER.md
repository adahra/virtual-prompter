# AUDIT FLUTTER — virtual-prompter

Tanggal audit: 2026-12-23  
Lingkup: read-only (`lib/`, `android/`, `test/`, `integration_test/`, `pubspec.yaml`, `analysis_options.yaml`)  
Toolchain: Flutter 3.50.3 • Dart 3.14.3 • DevTools 2.55.1  
Catatan repo: `git status` menunjukkan perubahan lokal yang sudah ada pada `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt` (tidak disentuh audit ini).

## 1. Ringkasan Eksekutif

- **Skor kesehatan: 7/10.** Fondasi bersih (analyzer hijau, 31 tes lulus, channel Dart↔Kotlin sinkron, parser file punya guard `FormatException`, tidak ada secret hardcoded). Risiko utama ada di perilaku native overlay yang belum punya guard batas layar/fallback error channel dan belum diuji otomatis.
- **Tech stack:** Flutter Material 3 (`package:material_ui/material_ui.dart`) + state `provider` (`ChangeNotifierProvider`/`PrompterProvider`). Routing deklaratif: tidak ada (single `MaterialApp` + `home`). Networking/HTTP: tidak ada (`flutter-use-http-package` tidak relevan). Persistensi lokal: JSON file `scripts_library.json` via `dart:io` (tanpa code-gen). Parsing file: `docx_to_text`, `syncfusion_flutter_pdf`. Overlay native: Kotlin `WindowManager` + foreground `Service`, `MethodChannel` `com.tovi.adahra.virtual_prompter/overlay`.
- **`flutter analyze --no-fatal-infos`:** `No issues found! (ran in 2.0s)`.
- **Tes:** `flutter test` → `00:01 +31: All tests passed!` (8.2s). Cakupan native Kotlin = 0 (hanya verifikasi manual device).

| Cek | Hasil |
|---|---|
| Analyzer | Bersih (0 issue) |
| Unit/widget test | 31/31 lulus |
| Secret hardcoded (`lib/`, `android/`) | Tidak ditemukan (scan `api[_-]?key/token/secret/password/private_key`) |
| Kontras overlay (`#FFFFFF` / `#00E676` di `#000000`) | 21.0:1 / 12.58:1 (lulus WCAG AA) |
| Dependency outdated (`flutter pub outdated`) | 1 direct + 5 transitive punya versi latest lebih baru; `Resolvable` sudah terbaru (major bump diblokir constraint) |
| Aturan lint ketat | Belum (`flutter_lints` saja, tanpa strict-casts/inference) |

## 2. Temuan Kritis (Prioritas 1 — Crash, Memory Leak, Keamanan)

Tidak ada temuan P1 yang terkonfirmasi pada kode saat ini.

- **Memory leak/dispose:** aman untuk komponen Flutter yang ada. Satu-satunya controller lokal (`TextEditingController`) dibuat di `lib/src/ui/prompter_home_page.dart:15-27` dan di-`dispose()` pada `dispose()`. Tidak ada `StreamSubscription`/`Timer`/`AnimationController` di Dart.
- **Async `BuildContext`:** tidak ada penggunaan `BuildContext` setelah `await` tanpa guard `mounted` yang terkonfirmasi. `_pickFile`/`_openLibrary`/`_saveScript` memeriksa `mounted` sebelum memakai `context` pasca-`await` (`prompter_home_page.dart:31-48`, `86-145`).
- **Keamanan manifest/build:** tidak ada API key/token di source. Izin sensitif tetap perlu justifikasi produk: `MANAGE_EXTERNAL_STORAGE` (`android/app/src/main/AndroidManifest.xml:3`) adalah izin broad-scope; `FOREGROUND_SERVICE_SPECIAL_USE` + `foregroundServiceType="specialUse"` (`AndroidManifest.xml:4,45-49`) perlu kepatuhan kebijakan Android 14+ (subtype/property justifikasi). `release` masih signed dengan debug key (`android/app/build.gradle.kts:36-41`) — aman untuk dev, bukan konfigurasi rilis produksi.

## 3. Temuan Sedang (Prioritas 2 — Arsitektur, State, Performa UI)

| ID | Lokasi | Dampak | Akar masalah | Solusi ringkas |
|---|---|---|---|---|
| P2-1 | `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt:599`, `:700` | UX mati: dua kontrol settings tampak aktif tapi tidak bereaksi. | Tombol `⇞` dan baris `⛶ Seret layar untuk pindah` punya `setOnClickListener { /* TODO */ }` kosong. | Implementasi aksi nyata (pindah/fullscreeen margin) atau hapus kontrol sampai siap; jangan biarkan affordance palsu. |
| P2-2 | `PrompterOverlayService.kt:740-770`, `:776-815` | Overlay bisa "hilang" di luar layar; mode minimize sulit dipulihkan. | `ACTION_MOVE` drag (card & minimized circle) menggeser `p.x/p.y` tanpa clamp batas layar. `clampOverlayToScreen()` hanya dipakai saat scale (`:847-867`). | Clamp posisi saat drag (`x/y` ke `[0, screenWidth-width]`/`[0, screenHeight-height]`) dan saat restore/minimize. |
| P2-3 | `lib/src/provider/prompter_provider.dart:92-110` | Crash/unhandled async error saat start overlay gagal di layer platform (foreground restriction/Android 12+). | `startOverlay()` men-`await _overlayService.startOverlay()` tanpa try/catch; exception `PlatformException`/service start akan lolos ke zone UI. | Tangkap `PlatformException`/`Exception`, set `_feedbackMessage` yang bisa dipahami user, pastikan `_isOverlayActive` tetap `false`, `notifyListeners()`. |
| P2-4 | `lib/src/provider/prompter_provider.dart:112-127` | Update script bisa melempar error tak tertangani saat channel gagal. | `updateOverlayScript()` men-`await _overlayService.updateScript()` tanpa try/catch. | Guard try/catch + feedback error; jangan klaim "Naskah overlay diperbarui" jika call gagal. |
| P2-5 | `lib/src/provider/prompter_provider.dart:129-133` | Stop overlay gagal diam-diam/uncaught. | `stopOverlay()` tanpa try/catch; state lokal langsung `false` meski native stop gagal. | Tangkap error, tetap sinkronkan state aman, tampilkan feedback bila perlu. |
| P2-6 | `PrompterOverlayService.kt:131-140`, `:151-200` | Potensi `RemoteServiceException`/foreground tidak konsisten pada jalur update (Android 8–13, tergantung timing). | Aksi `ACTION_UPDATE_SCRIPT` melakukan early return sebelum `startForegroundNotification()` ketika overlay sudah ada. | Panggil `startForegroundNotification()` sebelum early-return update, atau pindah update ke mekanisme local/bound yang tidak memicu startForegroundService berulang. |
| P2-7 | `lib/src/ui/prompter_home_page.dart:50-84` | User mendapat snackbar sukses meski simpan gagal (nama kosong / naskah kosong). | `_saveScript()` tidak menunggu hasil `provider.saveScript()`, lalu selalu menampilkan `SnackBar('Naskah disimpan.')`. | `await provider.saveScript(name)`; tampilkan snackbar sesuai `provider.feedbackMessage`/hasil nyata, bukan asumsi sukses. |
| P2-8 | `PrompterOverlayService.kt:817-914` | Pinch-scale tidak proporsional terhadap teks naskah; teks bisa overflow/terlalu kecil relatif kartu. | `applyScaleToChrome()` menskala tombol/header/settings/minimized circle, tapi tidak `scriptView` text size (`fontSizeSp` hanya dipakai init & seekbar). | Skala ukuran teks script dengan `uniformScale` (simpan base font) atau hitung ulang layout teks saat scale. |
| P2-9 | `android/app/src/main/AndroidManifest.xml:3`, `android/app/build.gradle.kts:36-41` | Risiko kepatuhan rilis: izin storage luas + signing debug. | `MANAGE_EXTERNAL_STORAGE` broad permission; build `release` memakai `signingConfigs.debug`. | Batasi izin ke kebutuhan minimum / jelaskan justifikasi; siapkan signing release terpisah sebelum distribusi. |

## 4. Temuan Rendah (Prioritas 3 — Clean Code, Modernisasi, Dependensi)

| ID | Lokasi | Temuan | Saran |
|---|---|---|---|
| P3-1 | `PrompterOverlayService.kt:793-815` | Tap minimize-circle mengembalikan `false` dengan komentar "Allow click listener to also fire", tapi tidak ada click listener; touch bisa jatuh ke app di belakang. | Kembalikan `true` saat tap terdeteksi (restore sudah dipanggil) atau pasang click listener eksplisit. |
| P3-2 | `PrompterOverlayService.kt:513-515`, `:876-878`; `MainActivity.kt:95-112` | Kode mati/inkonsistensi gaya: `buttonSizePx()` dan `screenWidthDp()` tidak dipakai; indentasi method private MainActivity tidak konsisten. | Hapus helper mati, rapikan indentasi Kotlin. |
| P3-3 | `lib/src/service/script_file_parser.dart:37-44` | Fallback `latin1` di `_decodeTxt` tidak reachable karena `utf8.decode(..., allowMalformed: true)` tidak melempar. | Hapus fallback mati; jika perlu dukung UTF-16/BOM, tambahkan deteksi BOM eksplisit. |
| P3-4 | `PrompterOverlayService.kt:172-200` | Notifikasi foreground pakai ikon sistem generik, tanpa content intent/action. | Pakai ikon app, tambah `PendingIntent` buka app, pertimbangkan action stop. |
| P3-5 | `lib/src/provider/prompter_provider.dart:173-198` | `saveScript()` menimpa nama sama tanpa konfirmasi; `deleteScript()` tanpa feedback. | Konfirmasi overwrite/beri undo ringan; set feedback setelah hapus agar UI konsisten. |
| P3-6 | `lib/src/provider/prompter_provider.dart:140-171` | Persistensi library atomik sudah ada, tapi JSON korup diperlakukan sebagai library kosong lalu bisa ditimpa save berikutnya. | Saat decode gagal, pertahankan file lama (`.bak`/jangan overwrite), surface error ke user. |
| P3-7 | `test/` | Gap cakupan: parser hanya txt + negative case (belum DOCX/PDF valid/malformed); provider belum menguji start/update/stop overlay dan error channel; `overlay_service_test.dart` punya setup duplikatif; widget test tidak benar-benar menguji dispose controller; integration test hanya path permission-denied. | Tambah test targeted per gap (lihat batch 4). |
| P3-8 | `pubspec.yaml`, `pubspec.lock` | Outdated: `syncfusion_flutter_pdf` 33.2.13→36.1.28 (major). Transitive latest: `archive` 4.8.0, `cross_file` 0.4.1, `material_color_utilities` 0.13.1, `test_api` 0.7.16, `xml` 7.2.0. Resolvable saat ini sudah mentok di constraint. | Upgrade `syncfusion_flutter_pdf` di branch terpisah + jalankan parser tests/manual PDF; pertimbangkan bump constraint minor/major bertahap. |
| P3-9 | `analysis_options.yaml` | Lint minim (`flutter_lints` saja), belum ada strict type/lint guard tambahan. | Pertimbangkan `strict-casts/inference/raw-types` dan rule kecil (`always_declare_return_types`, `avoid_print`, dsb.) sesuai gaya repo. |
| P3-10 | `lib/src/service/overlay_service.dart` | `OverlayService` membuat `OverlayChannel` hardcoded (`new` di field), menyulitkan unit test service-level tanpa channel injection. | Suntikkan `OverlayChannel` opsional via constructor (default channel) agar test bisa mock channel. |

## 5. Rencana Eksekusi Bertahap (Actionable Checklist)

- [ ] **Batch 1 — Native overlay safety (Kotlin, device-test).** Perbaiki P2-2 (clamp drag + clamp restore), P2-6 (foreground start pada update path), P3-1 (tap restore/minimize). Verifikasi manual di device: drag keluar layar, minimize/restore, update script saat overlay aktif.
- [ ] **Batch 2 — Kontrol mati & scaling (Kotlin).** Putuskan P2-1: implementasi atau hapus `⇞`/`⛶`. Perbaiki P2-8 (scale `scriptView` text). Verifikasi manual pinch/zoom + tombol settings.
- [ ] **Batch 3 — Error handling Dart (TDD).** Tulis test dulu untuk P2-3/P2-4/P2-5 (channel throws → feedback + state aman) dan P2-7 (save gagal tidak tampil sukses). Lalu perbaiki `prompter_provider.dart` + `prompter_home_page.dart`. Jalankan `flutter test test/prompter_provider_test.dart test/widget_test.dart`.
- [ ] **Batch 4 — Integritas data & parser cleanup.** P3-6 (jangan timpa library korup; simpan backup/surface error), P3-5 (feedback overwrite/delete), P3-3 (BOM/UTF-16 atau hapus fallback mati). Tulis test parser/provider dulu, lalu implementasi. Jalankan `flutter test`.
- [ ] **Batch 5 — Test coverage.** P3-7: tambah kasus DOCX/PDF valid+malformed (fixture kecil), provider start/update/stop/feedback, rapikan setup duplikat `overlay_service_test.dart`, perbaiki nama test widget yang menyesatkan, tambah happy-path integration test device untuk start/update/stop overlay.
- [ ] **Batch 6 — Cleanup & dependency/lint policy.** P3-2/P3-4/P3-10 cleanup kecil; evaluasi P2-9 (izin/signing) bersama owner produk; P3-8 upgrade `syncfusion_flutter_pdf` di branch terpisah + regression parser; P3-9 putuskan lint strict bertahap. Akhiri dengan `flutter analyze --no-fatal-infos` dan `flutter test`.

## Catatan Verifikasi

- Perintah yang dijalankan (read-only): `flutter analyze --no-fatal-infos`, `flutter test`, `flutter pub outdated`, `git status --short`, `rg` scan secret/TODO.
- Tidak ada perubahan kode produksi/tes/config aplikasi; hanya laporan audit ini yang diperbarui.
- Temuan native overlay (drag/pinch/foreground lifecycle/notifikasi) butuh konfirmasi device Android nyata untuk status final.
