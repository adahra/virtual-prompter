# AUDIT_FLUTTER.md — virtual-prompter

**Tanggal audit:** 2026-12-18
**Auditor:** Lead Flutter Auditor (audit-flutter-lengkap)
**Scope:** `lib/`, `test/`, `android/`, `pubspec.yaml`, `pubspec.lock`, `AGENTS.md`, `README.md`, `PROMPT.md`

---

## 1. Ringkasan Eksekutif

| Aspek | Nilai |
|-------|-------|
| Skor kesehatan keseluruhan | 7 / 10 |
| State management | `setState` lokal di `_PrompterHomePageState` (tidak ada paket eksternal) |
| Routing | Tidak ada router deklaratif; `MaterialApp` dengan `home` tunggal |
| Networking | Tidak ada HTTP; komunikasi Dart↔Kotlin via `MethodChannel` |
| Code generation | Tidak ada (`*.g.dart`, `*.freezed.dart` tidak ada) |
| Masalah `flutter analyze` | 0 error, 0 warning, 0 info |
| Dependensi usang (transitif) | `material_color_utilities` 0.13.0 → 0.13.1; `test_api` 0.7.14 → 0.7.16 |

Proyek kecil, bersih dari masalah statis, tetapi arsitektur monolitik (satu file `lib/main.dart` berisi UI + logika channel + state), dokumentasi (README/PROMPT.md) berselisih dengan implementasi (channel name, minSdk), dan tidak ada uji unit di luar smoke test widget.

---

## 2. Temuan Kritis (Prioritas 1 — Crash, Memory Leak, Keamanan)

### P1-1: `PrompterOverlayService.kt` — Tidak ada verifikasi ulang izin overlay di service
**File:** `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt:54-63`
**Masalah:** `onStartCommand` membuat overlay berdasarkan `EXTRA_SCRIPT` dari intent tanpa memeriksa apakah `SYSTEM_ALERT_WINDOW` masih aktif saat service berjalan. Izin bisa dicabut pengguna saat overlay sudah berjalan (melalui Settings), lalu service mencoba `windowManager.addView` → `WindowManagerBadTokenException` atau crash analog.
**Solusi contoh:** Panggil `Settings.canDrawOverlays(this)` di awal `onStartCommand` (untuk API ≥ M); jika false, hentikan service dengan `stopSelf()` dan jangan membuat view.

### P1-2: `PrompterOverlayService.kt` — Handler callback tak terbatas saat scroll aktif
**File:** `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt:31-38`
**Masalah:** `scrollRunnable` mem-post dirinya sendiri setiap 16 ms selagi `scrolling == true`. Jika `onDestroy` tidak dipanggil (process killed, ANR, atau `stopSelf()` gagal), handler menahan referensi ke `scrollView`/`scriptView` sehingga tidak bisa kena GC — potensi memory leak.
**Solusi contoh:** `onDestroy` sudah `handler.removeCallbacks(scrollRunnable)` — baik. Tambahkan `handler.removeCallbacksAndMessages(null)` sebagai belt-and-suspenders di `onDestroy`.

### P1-3: `PrompterOverlayService.kt` — `TYPE_PHONE` di API ≤ 25 (deprecated, but crash-prone)
**File:** `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt:165-169`
**Masalah:** `TYPE_PHONE` di API ≤ 25 tidak akan crash langsung tetapi digantikan oleh `TYPE_APPLICATION_OVERLAY` hanya di API ≥ 26. AGENTS.md menyebut "using O+ type on older crashes" — kode saat ini benar menggunakan `TYPE_PHONE` di bawah API 26, jadi ini adalah **P2**, bukan P1. Catat sebagai catatan kompatibilitas saja.

### P1-4: Tidak ada hardcoded API key / token
**Status:** Tidak ditemukan. Tidak ada P1 terkait rahasia terpaparkan.

---

## 3. Temuan Sedang (Prioritas 2 — Arsitektur, State Management, Error Handling)

### P2-1: Arsitektur monolitik — logika bisnis dicampur dengan UI
**File:** `lib/main.dart`
**Masalah:** `MethodChannel`, permintaan izin, memulai/berhenti service, dan rendering UI semuanya dalam satu kelas `_PrompterHomePageState`. Tidak ada pemisahan lapisan data/business logic dari widget. Sulit diuji secara terisolasi (hanya widget smoke test yang ada).
**Solusi contoh:** Ekstrak `OverlayService` (Dart class) yang menangani channel + state izin, dipanggil oleh widget. Biarkan widget hanya menangani UI.

### P2-2: Nama channel MethodChannel hardcoded di dua tempat, risiko drift
**File:** `lib/main.dart:13` (`com.tovi.adahra.virtual_prompter/overlay`) dan `MainActivity.kt:12`
**Masalah:** String channel ditulis ulang di Dart dan Kotlin. Jika satu berubah dan yang lain tidak, overlay akan gagal tanpa pesan error yang bermakna.
**Solusi contoh:** Definisikan konstanta tunggal (mis. di file terpisah atau komentar berpasangan) dan dipertahankan sinkron. Tidak ada mekanisme otomatis di Flutter untuk ini — disiplin pengembang.

### P2-3: Tidak ada penanganan ketika izin dicabut selama overlay aktif
**File:** `PrompterOverlayService.kt` (lihat P1-1) dan `lib/main.dart` (`_startOverlay`)
**Masalah:** Saat izin dicabut setelah overlay aktif, service tetap berjalan dan mencoba memelihara view. Tidak ada mekanisme notifikasi balik ke Dart agar UI bisa memperingatkan pengguna.
**Solusi contoh:** Broadcast atau MethodChannel event dari Kotlin ke Dart saat `WindowManagerBadTokenException` ditangkap, atau periodik permission check.

### P2-4: `startForegroundNotification` menggunakan `START_STICKY`
**File:** `PrompterOverlayService.kt:63`
**Masalah:** `START_STICKY` akan membuat sistem memulai ulang service jika dipatikan oleh sistem. Untuk overlay prompter yang diinisialisasi pengguna, ini bisa dianggap perilaku yang tidak diinginkan (overlay muncul kembali setelah crash tanpa sengaja). Pertimbangkan `START_NOT_STICKY`.

---

## 4. Temuan Rendah (Prioritas 3 — Clean Code, Modernisasi, Dependensi)

### P3-1: Dokumentasi README/PROMPT.md berselisih dengan implementasi
**File:** `README.md`, `PROMPT.md`
**Masalah:** (a) Claim `minSdk = 21` sedangkan build.gradle.kts menggunakan `flutter.minSdkVersion` (saat ini 24 dengan Flutter terinstal). (b) `PROMPT.md` menyebut channel `com.example.virtual_prompter/overlay`; implementasi nyata `com.tovi.adahra.virtual_prompter/overlay`.
**Solusi contoh:** Perbarui README/PROMPT.md agar cocok dengan kode, atau pin `minSdk = 21` secara eksplisit di `android/app/build.gradle.kts` jika dukungan API 21 benar-benar diinginkan.

### P3-2: Dependensi transitif usang
**File:** `pubspec.lock`
**Masalah:** `material_color_utilities` 0.13.0 (terbaru 0.13.1), `test_api` 0.7.14 (terbaru 0.7.16). Semua direct dependencies up-to-date.
**Solusi contoh:** `flutter pub upgrade` (tidak akan merusak direkt karena semuanya dalam range yang kompatibel).

### P3-3: Tidak ada uji unit untuk logika channel / state
**File:** `test/widget_test.dart` (hanya smoke test widget)
**Masalah:** Tidak ada uji untuk `_startOverlay`, `_stopOverlay`, atau logika izin. Native overlay tidak bisa di-uji secara unit di Flutter, tetapi logika Dart yang mengelola channel bisa.
**Solusi contoh:** Tambahkan `flutter_test` uji untuk metode channel dengan mock `MethodChannel` (bisa menggunakan `MethodChannel` dummy atau `TestDefaultBinaryMessengerBinding`).

### P3-4: `Expanded` di dalam `Column` tanpa batas ukuran yang eksplisit
**File:** `lib/main.dart:48-72`
**Masalah:** `TextField` dibungkus `Expanded` di dalam `Column` — valid, tetapi jika layout akhir ditambah widget lain di bawah tombol, bisa menyebabkan overflow vertical pada layar kecil.
**Solusi contoh:** Saat ini aman karena `Column` adalah anak tunggal di `Padding` di dalam `Scaffold.body`. Tidak perlu tindakan segera.

### P3-5: Tidak ada `const` constructor pada widget statis yang memungkinkan
**File:** `lib/main.dart`
**Masalah:** `Text`, `SizedBox`, `InputDecoration` beberapa dapat `const` tetapi tidak ditandai. Dampak mikro, tidak kritis.
**Solusi contoh:** Tambahkan `const` di mana memungkinkan saat refactor P2-1.

---

## 5. Rencana Eksekusi Bertahap (Actionable Checklist)

Setiap batch dapat dieksekusi secara independen dan diikuti uji.

### Batch A — Dokumentasi (risiko rendah)
- [ ] Sinkronkan `README.md` / `PROMPT.md`: channel name, minSdk aktual.
- [ ] Verifikasi `AGENTS.md` sudah mencakup channel dan minSdk yang benar.
- **Verifikasi:** Baca file, pastikan string cocok dengan kode.

### Batch B — Pemisahan lapisan (arsitektur)
- [ ] Ekstrak kelas `OverlayService` di `lib/overlay_service.dart` yang memegang `MethodChannel`, state izin, dan metode `start`/`stop`.
- [ ] Ubah `_PrompterHomePageState` untuk menggunakan `OverlayService` melalui instance.
- **Verifikasi:** `flutter analyze` tetap 0 issue; `flutter test test/widget_test.dart` lolos.

### Batch C — Hardening service native (P1-1, P1-2)
- [ ] Tambahkan pengecekan `Settings.canDrawOverlays(this)` di awal `onStartCommand`; jika false, `stopSelf()`.
- [ ] Tambahkan `handler.removeCallbacksAndMessages(null)` di `onDestroy`.
- [ ] Pertimbangkan ganti `START_STICKY` → `START_NOT_STICKY` (keputusan produk).
- **Verifikasi:** Build APK debug (`flutter build apk --debug`) lolos kompilasi Kotlin.

### Batch D — Uji tambahan (P3-3)
- [ ] Tambah uji widget untuk tombol "Mulai" dan "Tutup" yang memverifikasi pemanggilan channel (mock channel atau verifikasi snackbar).
- **Verifikasi:** `flutter test` seluruhnya lolos.

### Batch E — Dependensi (P3-2)
- [ ] Jalankan `flutter pub upgrade` dan periksa `flutter analyze` + `flutter test` setelahnya.
- **Verifikasi:** Semua masih hijau.

---

**Selanjutnya:** Batch mana yang ingin dieksekusi terlebih dahulu? (A–E, atau kombinasi)