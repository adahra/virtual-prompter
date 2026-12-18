Saya sudah menjalankan `flutter create` untuk proyek aplikasi Android bernama **virtual_prompter**. Sekarang implementasikan fitur lengkap **Virtual-Prompter** langsung ke dalam proyek ini tanpa membuat proyek baru dari awal dan tanpa menambah package eksternal di `pubspec.yaml` (gunakan **MethodChannel + Kotlin native overlay** agar ringan dan kompatibel dengan Android versi lama).

### Tujuan Utama
Membuat efek "layar belah" (split-screen) virtual untuk perangkat Android lama (Android 5.0–6.0 ke bawah) yang belum memiliki fitur Split-Screen bawaan sistem. Panel teleprompter tampil di **sisi kanan layar** (50% lebar layar), sementara **sisi kiri layar** tetap bebas dan bisa disentuh untuk mengoperasikan aplikasi lain di belakangnya (Kamera, Browser, Zoom, dll.).

### Tugas yang Harus Dikerjakan di Proyek Ini
1. **Periksa `package` dan `build.gradle` / `build.gradle.kts`:**
   - `minSdk` menggunakan `flutter.minSdkVersion` (saat ini 24 dengan Flutter terpasang). Pin `minSdk = 21` eksplisit di `android/app/build.gradle.kts` jika dukungan API 21 benar-benar diperlukan.
   - Pastikan nama `package` di file Kotlin baru sama persis dengan `package` di `MainActivity.kt` yang sudah ada (`com.tovi.adahra.virtual_prompter`).
2. **Update `android/app/src/main/AndroidManifest.xml`:**
   - Tambahkan izin `SYSTEM_ALERT_WINDOW` dan `FOREGROUND_SERVICE`.
   - Daftarkan `<service android:name=".PrompterOverlayService" android:enabled="true" android:exported="false" />`.
   - **Jangan** gunakan `foregroundServiceType="specialUse"` atau `FOREGROUND_SERVICE_SPECIAL_USE` agar tidak *crash* di Android versi lama.
   - Tambahkan `android:resizeableActivity="true"` pada `MainActivity`.
3. **Buat `PrompterOverlayService.kt` (di folder yang sama dengan `MainActivity.kt`):**
   - Kompatibilitas versi Android:
     - Android 8.0+ (`Build.VERSION_CODES.O` ke atas): gunakan `TYPE_APPLICATION_OVERLAY` dan `startForegroundNotification()` dengan `NotificationChannel`.
     - Android 7.1 ke bawah: gunakan `TYPE_PHONE`.
   - Wajib gunakan `WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE` agar sentuhan di sisi kiri layar tembus ke aplikasi di belakangnya.
   - Posisi overlay: `Gravity.END or Gravity.TOP`, lebar `widthPixels / 2`, tinggi `MATCH_PARENT`, latar belakang `#CC000000`, teks putih kontras tinggi.
   - Area teks di dalam `ScrollView` dengan **auto-scroll** halus menggunakan `Handler`.
   - Baris tombol kontrol ringkas di bagian bawah panel: **Play / Pause**, kecepatan scroll (**Spd- / Spd+**), ukuran font (**A- / A+**), dan **Tutup** (`stopSelf()`).
   - Bersihkan callback `Handler` dan hapus view dari `WindowManager` dengan aman di `onDestroy()`.
4. **Update `MainActivity.kt`:**
   - Tambahkan `MethodChannel` (`com.tovi.adahra.virtual_prompter/overlay`) dengan method: `hasPermission`, `requestPermission`, `startOverlay` (terima argumen `script`, jalankan service sesuai versi Android, lalu panggil `moveTaskToBack(true)`), dan `stopOverlay`.
   - Gunakan `package:material_ui/material_ui.dart` untuk Material components, **bukan** `package:flutter/material.dart`.
5. **Update `lib/main.dart`:**
   - UI dark mode sederhana dengan `TextField` multi-baris untuk menempel naskah, tombol **"Mulai (Layar Kanan)"**, dan tombol **"Tutup"**.
   - Cek izin overlay sebelum menjalankan service dan tampilkan `SnackBar` jika izin belum aktif atau terjadi `PlatformException`.
   - Arsitektur dipisah: `lib/src/channel/overlay_channel.dart`, `lib/src/service/overlay_service.dart`, `lib/src/ui/prompter_home_page.dart`.
6. **Verifikasi:**
   - Jalankan `flutter build apk --debug` untuk memastikan tidak ada error kompilasi.
   - `flutter analyze` → 0 issue.
   - `flutter test` → semua lulus.