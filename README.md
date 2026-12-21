# Virtual Prompter

Aplikasi Flutter Android untuk menampilkan naskah teleprompter sebagai *overlay* mengambang di atas aplikasi lain. Overlay dapat digeser dan diubah ukurannya (pinch-to-scale), dengan posisi awal di tengah layar. Saat overlay aktif, aplikasi di belakangnya tetap bisa dipakai (misalnya kamera, browser, atau aplikasi meeting). Proyek ini ditujukan untuk perangkat Android lama yang tidak memiliki fitur split-screen bawaan.

Fitur overlay dibangun dengan kode native Kotlin (`WindowManager` + foreground `Service`) melalui `MethodChannel`. Tidak ada paket Flutter eksternal untuk fitur overlay.

## Fitur Utama

- UI Flutter mode gelap (Material 3, tema teal) dengan `TextField` multibaris untuk menulis/menempel naskah.
- Tombol **Mulai**: memeriksa izin overlay (`SYSTEM_ALERT_WINDOW`), membuka pengaturan izin bila belum aktif, lalu menjalankan overlay saat izin sudah diberikan.
- Tombol **Tutup**: menghentikan service overlay.
- Tombol **Pilih berkas**: memuat naskah dari berkas `.txt`, `.docx`, atau `.pdf` (`file_picker` + parser di `lib/src/service/script_file_parser.dart`).
- Tombol **Simpan** / **Pustaka**: menyimpan dan memuat naskah lokal ke `scripts_library.json` di direktori file aplikasi.
- Tombol **Perbarui**: mengirim teks naskah terbaru ke overlay yang sedang aktif.
- State UI dikelola dengan `provider` (`PrompterProvider`).
- `MethodChannel` `com.tovi.adahra.virtual_prompter/overlay` (Dart ↔ Kotlin):
  - `hasPermission` / `requestPermission` — cek/buka izin overlay.
  - `hasManageExternalStorage` / `requestManageExternalStorage` — cek/buka izin akses semua berkas (dipakai untuk alur akses berkas).
  - `startOverlay` (`script`) — jalankan `PrompterOverlayService` lalu `moveTaskToBack(true)`.
  - `updateScript` (`script`) — perbarui naskah overlay yang aktif.
  - `stopOverlay` — hentikan service.
  - `getAppFilesDirPath` — ambil path direktori file aplikasi untuk pustaka naskah.
- Overlay native (`PrompterOverlayService.kt`):
  - `WindowManager` overlay (`TYPE_APPLICATION_OVERLAY` untuk Android O+, fallback `TYPE_PHONE` untuk versi lebih lama), flag `FLAG_NOT_FOCUSABLE` + `FLAG_NOT_TOUCH_MODAL` agar sentuhan di luar widget diteruskan ke aplikasi di belakang.
  - Kartu overlay default ~80% lebar × 60% tinggi layar, posisi awal tengah, latar semi-transparan.
  - *Drag handle* untuk memindah posisi; pinch-to-scale untuk ubah ukuran kartu.
  - Header tanggal/waktu format Indonesia (`EEE, dd MMM HH:mm`, locale `id_ID`), diperbarui berkala.
  - Area naskah `ScrollView` + `TextView` dengan auto-scroll berbasis `Handler`.
  - Kontrol: **✕** (tutup), **⚙** (pengaturan), **➖** (minimize), **⏮/▶/⏭/↻** (navigasi/play-pause/mulai ulang).
  - Panel pengaturan: ukuran huruf (12–36 sp) dan kecepatan scroll (1–10).
  - Mode minimize: kartu menjadi lingkaran kecil; bisa digeser dan ditap untuk mengembalikan overlay.
  - Foreground notification (Android O+) untuk menjaga service tetap aktif.
  - Saat `onDestroy()`, callback dilepas dan view overlay dihapus dari `WindowManager`.

## Prasyarat & Instalasi

### Prasyarat

- [Flutter SDK](https://docs.flutter.dev/get-started/install) yang sesuai dengan constraint proyek (`environment.sdk: ^3.12.0` di `pubspec.yaml`).
- Android SDK / Android Studio + toolchain Android.
- Perangkat/emulator Android.
- Izin *Display over other apps* (`SYSTEM_ALERT_WINDOW`) harus diberikan manual saat diminta.

### Instalasi dependensi

```bash
flutter pub get
```

Dependensi runtime (`pubspec.yaml`): `flutter`, `material_ui`, `cupertino_icons`, `provider`, `file_picker`, `docx_to_text`, `syncfusion_flutter_pdf`.

Dependensi pengembangan: `flutter_test`, `integration_test`, `flutter_lints`.

## Konfigurasi

- Tidak ada file `.env` / `.env.example` dan tidak ada environment variable runtime khusus di repository ini.
- Konfigurasi Android utama:
  - `android/app/src/main/AndroidManifest.xml`: permission `SYSTEM_ALERT_WINDOW`, `MANAGE_EXTERNAL_STORAGE`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`; activity `MainActivity`; service `PrompterOverlayService` (`foregroundServiceType="specialUse"`).
  - `android/app/build.gradle.kts`: `namespace`/`applicationId` `com.tovi.adahra.virtual_prompter`, Java/Kotlin target 17, `minSdk`/`targetSdk`/`compileSdk` mengikuti nilai Flutter.
- Nilai versi aplikasi: `pubspec.yaml` (`version: 1.0.0+1`).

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

### Analisis statis

```bash
flutter analyze
```

Konfigurasi analyzer: `analysis_options.yaml` (`flutter_lints`), mengecualikan `build/**` dan `android/**`.

### Test

```bash
flutter test                                    # semua unit/widget test
flutter test test/widget_test.dart              # test UI utama
flutter test test/overlay_service_test.dart     # test channel/service overlay
flutter test test/script_file_parser_test.dart  # test parser berkas naskah
```

Catatan:
- `integration_test/overlay_test.dart` butuh perangkat/emulator Android + ADB. Jalankan dengan `flutter test integration_test/overlay_test.dart` (opsional set `ADB_PATH` bila `adb` tidak ada di `PATH`; default `adb`).
- Belum ada cakupan otomatis untuk perilaku overlay native di atas aplikasi lain (drag/pinch nyata, passthrough sentuhan, auto-scroll nyata, notifikasi foreground). Verifikasi fitur tersebut perlu dilakukan manual di perangkat Android.

## Struktur Direktori Utama

```text
.
├── lib/
│   ├── main.dart                          # Entry point (Provider + MaterialApp)
│   └── src/
│       ├── channel/overlay_channel.dart   # Wrapper MethodChannel
│       ├── provider/prompter_provider.dart# State naskah/pustaka/aksi overlay
│       ├── service/overlay_service.dart   # Cek izin + start/update/stop overlay
│       ├── service/script_file_parser.dart# Ekstrak teks .txt/.docx/.pdf
│       └── ui/prompter_home_page.dart     # Layar utama
├── android/app/src/main/
│   ├── AndroidManifest.xml                # Permission, activity, service
│   └── kotlin/com/tovi/adahra/virtual_prompter/
│       ├── MainActivity.kt                # Handler MethodChannel + lifecycle service
│       └── PrompterOverlayService.kt      # Overlay native (drag/scale/scroll/kontrol)
├── test/                                  # Widget + unit tests
├── integration_test/                      # Integration test (perangkat + ADB)
├── docs/                                  # Spesifikasi & rencana implementasi
├── assets/icon.svg                        # Aset ikon
├── pubspec.yaml                           # Metadata & dependensi
├── analysis_options.yaml                  # Konfigurasi analyzer/lint
└── README.md
```
