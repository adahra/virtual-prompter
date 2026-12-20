# Virtual Prompter

Aplikasi Flutter Android yang menampilkan naskah teleprompter sebagai *widget overlay* sistem yang terapung di atas aplikasi lain. Overlay bisa digeser (drag) dan diubah ukurannya (pinch-to-scale), dengan posisi awal di tengah layar. Saat overlay aktif, aplikasi di belakangnya tetap bisa dipakai (mis. kamera, browser, Zoom). Proyek ini ditujukan untuk perangkat Android lama yang tidak memiliki fitur split-screen bawaan.

Fitur overlay dibangun dengan kode native Kotlin (`WindowManager` + foreground `Service`) melalui `MethodChannel`; tidak ada paket Flutter eksternal khusus untuk fitur overlay.

## Fitur Utama

- UI Flutter mode gelap (tema teal) dengan `TextField` multibaris untuk menempel/menulis naskah.
- Tombol **"Mulai (Layar Kanan)"**: cek izin overlay, minta izin jika belum diberikan, lalu mulai overlay.
- Tombol **"Tutup"**: menghentikan service overlay.
- Tombol **"Pilih Berkas"**: ambil naskah dari file `.txt`, `.docx`, atau `.pdf` via file picker; jika picker tidak tersedia di perangkat, fallback pakai izin *All files access* (`MANAGE_EXTERNAL_STORAGE`) dengan entri path manual.
- `MethodChannel` (`com.tovi.adahra.virtual_prompter/overlay`) dengan method:
  - `hasPermission` — cek status izin `SYSTEM_ALERT_WINDOW`.
  - `requestPermission` — buka halaman pengaturan izin overlay (`Settings.ACTION_MANAGE_OVERLAY_PERMISSION`).
  - `startOverlay` (argumen `script`: teks naskah) — jalankan `PrompterOverlayService`, lalu memanggil `moveTaskToBack(true)`.
  - `stopOverlay` — hentikan service overlay.
- Overlay native (`PrompterOverlayService`):
  - Jendela overlay `WindowManager` tipe `TYPE_APPLICATION_OVERLAY` (Android 8+/API 26+) dengan fallback `TYPE_PHONE` (API lebih lama).
  - Flag `FLAG_NOT_FOCUSABLE` + `FLAG_NOT_TOUCH_MODAL` agar sentuhan di luar widget tetap diteruskan ke aplikasi di belakang.
  - Kartu overlay mengambang (default ~80% lebar x 60% tinggi layar, tengah layar), latar semi-transparan.
  - *Drag handle* (lingkaran kecil kiri atas) untuk memindahkan posisi overlay.
  - *Pinch-to-scale* pada kartu untuk mengubah ukuran (minimum 200dp, maksimum 90% lebar/tinggi layar).
  - Header tanggal + waktu format Indonesia (`EEE, dd MMM HH:mm`, locale `id_ID`), diperbarui berkala.
  - Area naskah `ScrollView` + `TextView` dengan auto-scroll berbasis `Handler`.
  - Kontrol: **✕ Tutup**, **⏮ Paragraf sebelumnya**, **▶/⏸ Main/Jeda**, **⏭ Paragraf berikutnya**, **↻ Mulai ulang**, **➖ Minimize**, **⚙ Pengaturan**.
  - Panel pengaturan: ubah ukuran huruf (12–36 sp) dan kecepatan scroll (1–10).
  - Mode minimize: kartu disembunyikan menjadi lingkaran kecil; tap lingkaran untuk mengembalikan overlay, bisa juga digeser.
  - Foreground notification (Android O+) untuk menjaga service tetap aktif.
  - Pembersihan saat `onDestroy()`: callback handler dilepas dan view overlay dihapus dari `WindowManager`.
- Pemeriksaan izin overlay juga dilakukan di sisi native sebelum service menampilkan overlay (`canDrawOverlays`); jika izin tidak ada, service berhenti.

## Prasyarat & Instalasi

### Prasyarat

- [Flutter SDK](https://docs.flutter.dev/get-started/install) yang kompatibel dengan constraint proyek: Dart/Flutter `^3.14.3` (`pubspec.yaml`).
- Android SDK / Android Studio + toolchain Android.
- Perangkat/emulator Android. `minSdk` aplikasi di-set ke 24 (`android/app/build.gradle.kts`).
- Izin *Display over other apps* / `SYSTEM_ALERT_WINDOW` harus diberikan manual dari pengaturan sistem saat diminta.

### Instalasi dependensi

```bash
flutter pub get
```

Dependensi runtime (`pubspec.yaml`):
- `flutter` (SDK)
- `material_ui: ^1.1.0` (UI Material; kode Dart mengimpor `package:material_ui/material_ui.dart`)
- `cupertino_icons: ^2.0.0`
- `file_picker: ^13.6.3` (ambil berkas naskah)
- `docx_to_text: ^1.0.1` (ekstrak teks dari `.docx`)
- `syncfusion_flutter_pdf: ^33.2.13` (ekstrak teks dari `.pdf`)

Dependensi development:
- `flutter_test` (SDK)
- `integration_test` (SDK)
- `flutter_lints: ^6.0.0`

## Konfigurasi

- Tidak ada file `.env` / `.env.example` di repository ini.
- Tidak ada environment variable runtime khusus.

Konfigurasi Android penting:

- `android/app/build.gradle.kts`
  - `namespace` / `applicationId`: `com.tovi.adahra.virtual_prompter`
  - `minSdk = 24`
  - `compileSdk` / `targetSdk`: mengikuti nilai Flutter
  - Java/Kotlin target: Java 17
- `android/app/src/main/AndroidManifest.xml`
  - Permission: `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`
  - Activity utama: `.MainActivity` (`exported=true`, `launchMode=singleTop`, `resizeableActivity=true`)
  - Service: `.PrompterOverlayService` (`exported=false`, `foregroundServiceType="specialUse"`)
  - Query `PROCESS_TEXT` (dipakai plugin proses teks Flutter)

Nilai versi aplikasi diambil dari `pubspec.yaml` (`version: 1.0.0+1`).

## Cara Menjalankan & Pengujian

Jalankan perintah dari root proyek.

### Menjalankan aplikasi

```bash
flutter run
```

### Build APK debug

```bash
flutter build apk --debug
```

Output: `build/app/outputs/flutter-apk/app-debug.apk`

### Test

```bash
flutter test                                    # semua unit/widget test
flutter test test/widget_test.dart              # test widget UI utama
flutter test test/overlay_service_test.dart     # unit test channel/service overlay
flutter test test/script_file_parser_test.dart  # unit test parser berkas naskah
flutter test --plain-name 'Prompter UI renders input and control buttons'
```

Test yang tersedia:
- `test/widget_test.dart` — smoke test: `TextField` dan tombol "Mulai (Layar Kanan)" / "Tutup" ter-render.
- `test/overlay_service_test.dart` — unit test `OverlayChannel` dan `OverlayService` dengan `MethodChannel` melalui *test binary messenger*.
- `test/script_file_parser_test.dart` — unit test parser `.txt`, `.docx`, `.pdf`.

Integration test (butuh perangkat/emulator Android + ADB; test ini memakai path ADB hardcoded `/home/tovi/Apps/scrcpy/adb` dan package name `com.tovi.adahra.virtual_prompter`):

```bash
flutter test integration_test/overlay_test.dart
```

Cakupan integration test:
- UI utama ter-render.
- Input naskah bisa diisi dan tombol mulai dapat ditemukan.
- Saat izin overlay ditolak, aplikasi menampilkan SnackBar "Izin overlay belum aktif...".

Catatan: tidak ada coverage otomatis untuk perilaku overlay native di atas aplikasi lain (drag/pinch, passthrough sentuhan, auto-scroll nyata, notifikasi foreground). Verifikasi fitur tersebut perlu dilakukan manual di perangkat Android.

### Analisis statis

```bash
flutter analyze
```

Konfigurasi analyzer ada di `analysis_options.yaml` (`package:flutter_lints/flutter.yaml`), dengan pengecualian `build/**` dan `android/**`.

## Struktur Direktori Utama

```text
.
├── lib/
│   ├── main.dart                              # Entry point Flutter (MaterialApp, tema gelap)
│   └── src/
│       ├── channel/overlay_channel.dart       # Wrapper MethodChannel overlay
│       ├── service/overlay_service.dart       # Logika cek izin + start/stop overlay
│       ├── service/script_file_parser.dart    # Ekstrak teks naskah dari `.txt`, `.docx`, `.pdf`
│       └── ui/prompter_home_page.dart         # Layar utama (input naskah + tombol)
├── android/
│   ├── app/
│   │   ├── build.gradle.kts                   # Konfigurasi Android app (minSdk 24, Java 17)
│   │   └── src/main/
│   │       ├── AndroidManifest.xml            # Permission, activity, deklarasi service
│   │       └── kotlin/com/tovi/adahra/virtual_prompter/
│   │           ├── MainActivity.kt            # Handler MethodChannel + start/stop service
│   │           └── PrompterOverlayService.kt # Service overlay native (UI, drag, scale, scroll)
│   ├── build.gradle.kts                       # Konfigurasi Gradle level proyek
│   └── settings.gradle.kts
├── assets/
│   └── icon.svg                               # Aset ikon
├── test/
│   ├── widget_test.dart                       # Widget test
│   └── overlay_service_test.dart              # Unit test channel/service
├── integration_test/
│   └── overlay_test.dart                      # Integration test di perangkat (ADB)
├── docs/
│   ├── plans/                                 # Dokumen rencana implementasi
│   └── specs/                                 # Spesifikasi desain
├── pubspec.yaml                               # Metadata proyek & dependensi
├── analysis_options.yaml                      # Konfigurasi analyzer/lint
├── AGENTS.md                                  # Panduan kerja agent untuk repo ini
└── README.md
```
