# Virtual Prompter

Aplikasi Flutter Android yang menampilkan naskah teleprompter sebagai *widget overlay* sistem yang **terapung, dapat diatur ulang posisinya (drag), dan dapat diubah ukurannya (scale)** — posisi default di **tengah layar**, sementara sisanya tetap interaktif untuk aplikasi di belakangnya (Kamera, Browser, Zoom, dll.). Dibangun untuk perangkat Android lama yang tidak memiliki fitur split-screen bawaan. Seluruh kode overlay menggunakan Kotlin native via `MethodChannel` — **tanpa paket eksternal di `pubspec.yaml`**.

## Fitur Utama

- UI Flutter dark mode (tema gelap, aksen teal) dengan `TextField` multibaris untuk menempel naskah.
- Tombol **"Mulai (Layar Kanan)"**: memeriksa izin overlay, meminta izin jika belum ada, lalu memulai overlay widget.
- Tombol **"Tutup"**: menghentikan service overlay.
- `MethodChannel` `com.tovi.adahra.virtual_prompter/overlay` dengan method:
  - `hasPermission` — cek status `SYSTEM_ALERT_WINDOW`
  - `requestPermission` — buka `Settings.ACTION_MANAGE_OVERLAY_PERMISSION`
  - `startOverlay` (argumen `script`: teks naskah) — jalankan `PrompterOverlayService`, lalu `moveTaskToBack(true)`
  - `stopOverlay` — hentikan service
- Service foreground Android (`PrompterOverlayService`):
  - Jendela `WindowManager` full screen (latar translumen), overlay **terapung di tengah** secara default
  - Tipe jendela: `TYPE_APPLICATION_OVERLAY` (Android 8+ / API 26+), fallback `TYPE_PHONE` (API ≤ 25)
  - `FLAG_NOT_FOCUSABLE` + `FLAG_NOT_TOUCH_MODAL` — sentuhan di luar widget tembus ke aplikasi di belakang (*touch passthrough*)
  - **Drag handle** (lingkaran 24dp, kiri atas widget): geser widget ke mana saja di layar
  - **Pinch-to-scale**: jempol dua jari pada kartu naskah untuk ubah ukuran (min 200dp, max 90% layar)
  - Header dengan tanggal + waktu (`EEE, dd MMM HH:mm`, locale Indonesia), diperbarui setiap menit
  - `ScrollView` + `TextView` naskah, auto-scroll via `Handler` + `Runnable` (~16 ms)
  - Bar kontrol (media-style): **✕ Tutup**, **⏮ Paragraf Sebelum**, **▶/⏸ Main/Jeda**, **⏭ Parabraf Berikutnya**, **↻ Mulai Ulang**, **⚙️ Pengaturan**
  - Panel pengaturan: ukuran huruf (seekbar), kecepatan scroll (seekbar)
  - Modal skrip selesai: "Skrip selesai" + hitung mundur 5 detik, tombol [Mulai lagi] [Akhir], auto-restart 5 detik
  - Notifikasi foreground (API 26+) agar overlay tetap hidup di background
  - Pembersihan aman di `onDestroy()`: hapus callback, hapus view dari `WindowManager`
- Izin `SYSTEM_ALERT_WINDOW` + `FOREGROUND_SERVICE` dideklarasikan di `AndroidManifest.xml`
- `foregroundServiceType="specialUse"` dideklarasikan di `AndroidManifest.xml` (API 14+, diabaikan di Android lama)
- Widget test: memverifikasi render `TextField` dan kedua tombol kontrol

## Prasyarat & Instalasi

### Prasyarat

- [Flutter SDK](https://docs.flutter.dev/get-started/install) kompatibel dengan Dart SDK `^3.14.3` (lihat `environment` di `pubspec.yaml`)
- Android SDK / Android Studio + toolchain Android
- Perangkat/emulator Android (minimal API 21, teruji pada API 24+)
- Izin *Draw over other apps* (`SYSTEM_ALERT_WINDOW`) diaktifkan manual via pengaturan sistem saat pertama kali menekan "Mulai (Layar Kanan)"

### Instalasi dependensi

```bash
flutter pub get
```

**Dependensi runtime** (dari `pubspec.yaml`):
- `flutter` (SDK)
- `material_ui: ^1.1.0` — **gunakan `package:material_ui/material_ui.dart`, bukan `flutter/material.dart`**
- `cupertino_icons: ^2.0.0`

**Dependensi development**:
- `flutter_test` (SDK)
- `flutter_lints: ^6.0.0`

Tidak ada paket eksternal untuk fitur overlay; seluruh kode native ditulis di Kotlin.

## Konfigurasi

- Tidak ada file `.env` / `.env.example` di proyek ini.
- Tidak ada environment variable khusus.

**Build Android** (`android/app/build.gradle.kts`):
- `namespace` / `applicationId`: `com.tovi.adahra.virtual_prompter`
- `minSdk`: **21** (dipin eksplisit di `defaultConfig`)
- `compileSdk` / `targetSdk`: mengikuti Flutter
- Java/Kotlin target: Java 17

**Manifest** (`android/app/src/main/AndroidManifest.xml`):
- Izin: `android.permission.SYSTEM_ALERT_WINDOW`, `android.permission.FOREGROUND_SERVICE`
- Activity: `.MainActivity` (`exported="true"`, `launchMode="singleTop"`, `android:resizeableActivity="true"`)
- Service: `.PrompterOverlayService` (`enabled="true"`, `exported="false"`, `foregroundServiceType="specialUse"`)
- Query: `PROCESS_TEXT` intent

## Cara Menjalankan & Pengujian

Jalankan dari root proyek.

### Menjalankan aplikasi

```bash
flutter run
```

### Build APK Android (debug)

```bash
flutter build apk --debug
```

Hasil: `build/app/outputs/flutter-apk/app-debug.apk`

### Menjalankan test

```bash
flutter test                       # semua test
flutter test test/widget_test.dart # file tertentu
flutter test --plain-name 'Prompter UI renders input and control buttons' # berdasarkan nama
```

Test memverifikasi `TextField`, tombol "Mulai (Layar Kanan)", dan tombol "Tutup" dirender benar. **Tidak ada coverage otomatis untuk overlay native** — verifikasi manual di perangkat: prompt izin, overlay apung di tengah, drag handle, pinch-to-scale, touch passthrough, auto-scroll, modal skrip selesai, notifikasi foreground.

### Analisis kode statis

```bash
flutter analyze
```

Mengikuti `analysis_options.yaml` (`package:flutter_lints/flutter.yaml`, mengecualikan `build/**` dan `android/**`; masalah Kotlin hanya muncul via Gradle build).

## Struktur Direktori Utama

```text
.
├── lib/
│   └── main.dart                          # Entry point & UI Flutter (tema gelap, TextField, tombol)
├── test/
│   ├── widget_test.dart                   # Widget test smoke (TextField + 2 tombol)
│   └── overlay_service_test.dart          # Unit tests untuk OverlayChannel & OverlayService (8 test)
├── android/
│   ├── app/
│   │   ├── build.gradle.kts               # Config Android (namespace, applicationId, minSdk = 21)
│   │   └── src/main/
│   │       ├── AndroidManifest.xml        # Izin overlay, foreground service, deklarasi service
│   │       └── kotlin/com/tovi/adahra/virtual_prompter/
│   │           ├── MainActivity.kt        # FlutterActivity + MethodChannel handler
│   │           └── PrompterOverlayService.kt # Foreground service + jendela overlay terapung
│   ├── build.gradle.kts                   # Project-level (AGP 9.3.1, Kotlin 2.4.20, Java 17)
│   └── settings.gradle.kts
├── pubspec.yaml                           # Metadata & dependensi
├── pubspec.lock                           # Lockfile dependensi
├── analysis_options.yaml                  # Konfigurasi Dart analyzer
├── CLAUDE.md                              # Panduan agent (arsitektur, constraint, command)
├── README.md                              # Dokumentasi proyek (file ini)
└── PROMPT.md                              # Spesifikasi implementasi (stale di beberapa bagian)
```

---

**Perubahan terbaru (redesign overlay):**

- Overlay sekarang **terapung di tengah layar** (bukan sisi kanan 50%), bisa di-drag dan di-scale
- Header baru: tanggal + waktu (Indonesia) tanpa cuaca
- Bar kontrol baru: media-style (✕, ⏮, ▶/⏸, ⏭, ↻, ⚙️) mengganti kontrol lama (Spd-/Spd+, A-/A+)
- Panel pengaturan & modal skrip selesai ditambahkan
- `minSdk` dipin eksplisit ke 21
- `foregroundServiceType="specialUse"` ditambahkan di manifest
