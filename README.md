# Virtual Prompter

Aplikasi Flutter Android yang menampilkan naskah teleprompter sebagai *overlay* sistem di **sisi kanan layar (50% lebar)**, sementara **sisi kiri layar** tetap interaktif untuk aplikasi di belakangnya (Kamera, Browser, Zoom, dll.). Dibangun untuk perangkat Android lama yang tidak memiliki fitur split-screen bawaan. Seluruh kode overlay menggunakan Kotlin native via `MethodChannel` — **tanpa paket eksternal di `pubspec.yaml`**.

## Fitur Utama

- UI Flutter dark mode (tema gelap, aksen teal) dengan `TextField` multibaris untuk menempel naskah.
- Tombol **"Mulai (Layar Kanan)"**: memeriksa izin overlay, meminta izin jika belum ada, lalu memulai overlay.
- Tombol **"Tutup"**: menghentikan service overlay.
- `MethodChannel` `com.tovi.adahra.virtual_prompter/overlay` dengan method:
  - `hasPermission` — cek status `SYSTEM_ALERT_WINDOW`
  - `requestPermission` — buka `Settings.ACTION_MANAGE_OVERLAY_PERMISSION`
  - `startOverlay` (argumen `script`: teks naskah) — jalankan `PrompterOverlayService`, lalu `moveTaskToBack(true)`
  - `stopOverlay` — hentikan service
- Service foreground Android (`PrompterOverlayService`):
  - Jendela `WindowManager` di sisi kanan: `Gravity.END | Gravity.TOP`, lebar `screenWidth/2`, tinggi `MATCH_PARENT`
  - Tipe jendela: `TYPE_APPLICATION_OVERLAY` (Android 8+ / API 26+), fallback `TYPE_PHONE` (API ≤ 25)
  - `FLAG_NOT_FOCUSABLE` — sentuhan di luar overlay tembus ke aplikasi di belakang (*touch passthrough*)
  - `ScrollView` + `TextView` naskah, auto-scroll via `Handler` + `Runnable` (~16 ms)
  - Kontrol di dalam overlay: **Play / Pause**, **Spd− / Spd+** (kecepatan scroll), **A− / A+** (ukuran font), **Tutup** (`stopSelf()`)
  - Notifikasi foreground (API 26+) agar overlay tetap hidup di background
  - Pembersihan aman di `onDestroy()`: hapus callback, hapus view dari `WindowManager`
- Izin `SYSTEM_ALERT_WINDOW` + `FOREGROUND_SERVICE` dideklarasikan di `AndroidManifest.xml`
- **Tidak** menggunakan `foregroundServiceType="specialUse"` / `FOREGROUND_SERVICE_SPECIAL_USE` (dihindari agar tidak *crash* di Android lama)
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
- `minSdk`: **menggunakan `flutter.minSdkVersion`** (saat ini = 24 dengan Flutter terpasang; dokumentasi lama menyebut 21 — pin `minSdk = 21` eksplisit jika perlu dukungan API 21)
- `compileSdk` / `targetSdk`: mengikuti Flutter
- Java/Kotlin target: Java 17

**Manifest** (`android/app/src/main/AndroidManifest.xml`):
- Izin: `android.permission.SYSTEM_ALERT_WINDOW`, `android.permission.FOREGROUND_SERVICE`
- Activity: `.MainActivity` (`exported="true"`, `launchMode="singleTop"`, `android:resizeableActivity="true"`)
- Service: `.PrompterOverlayService` (`enabled="true"`, `exported="false"`)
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

Test memverifikasi `TextField`, tombol "Mulai (Layar Kanan)", dan tombol "Tutup" dirender benar. **Tidak ada coverage otomatis untuk overlay native** — verifikasi manual di perangkat: prompt izin, overlay di kanan, touch passthrough, auto-scroll, notifikasi foreground.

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
│   └── widget_test.dart                   # Widget test smoke (TextField + 2 tombol)
├── android/
│   ├── app/
│   │   ├── build.gradle.kts               # Config Android (namespace, applicationId, minSdk via flutter.minSdkVersion)
│   │   └── src/main/
│   │       ├── AndroidManifest.xml        # Izin overlay, foreground service, deklarasi service
│   │       └── kotlin/com/tovi/adahra/virtual_prompter/
│   │           ├── MainActivity.kt        # FlutterActivity + MethodChannel handler
│   │           └── PrompterOverlayService.kt # Foreground service + jendela overlay kanan
│   ├── build.gradle.kts                   # Project-level (AGP 9.3.1, Kotlin 2.4.20, Java 17)
│   └── settings.gradle.kts
├── pubspec.yaml                           # Metadata & dependensi
├── pubspec.lock                           # Lockfile dependensi
├── analysis_options.yaml                  # Konfigurasi Dart analyzer
├── CLAUDE.md                              # Panduan agent (arsitektur, constraint, command)
└── README.md                              # Dokumentasi proyek (file ini)
```

---

**Catatan dokumentasi (drift):**  
- `PROMPT.md` menyebut `minSdk = 21` dan channel `com.example.virtual_prompter/overlay`; keduanya **stale**. Implementasi aktual: `flutter.minSdkVersion` (=24 saat ini) dan channel `com.tovi.adahra.virtual_prompter/overlay`.