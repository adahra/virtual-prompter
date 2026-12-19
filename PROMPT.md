Saya sudah menjalankan `flutter create` untuk proyek aplikasi Android bernama **virtual_prompter**. Sekarang implementasikan fitur lengkap **Virtual-Prompter** langsung ke dalam proyek ini tanpa membuat proyek baru dari awal dan tanpa menambah package eksternal di `pubspec.yaml` (gunakan **MethodChannel + Kotlin native overlay** agar ringan dan kompatibel dengan Android versi lama).

### Tujuan Utama
Membuat **widget overlay terapung** (floating widget) yang menampilkan naskah teleprompter di **tengah layar secara default**, bisa **di-drag** ke mana saja dan **di-scale** (pinch-to-zoom) — sehingga pengguna bisa menempatkannya di sisi manapun layar. Sisanya layar tetap interaktif untuk aplikasi di belakangnya (Kamera, Browser, Zoom, dll.). Dibangun untuk perangkat Android lama (min SDK 21) yang tidak memiliki fitur split-screen bawaan sistem. Seluruh kode overlay menggunakan Kotlin native via `MethodChannel` — **tanpa paket eksternal di `pubspec.yaml`**.

### Tugas yang Harus Dikerjakan di Proyek Ini
1. **Periksa `package` dan `build.gradle` / `build.gradle.kts`:**
   - `minSdk` dipin eksplisit ke **21** di `android/app/build.gradle.kts` (`defaultConfig { minSdk = 21 }`).
   - Pastikan nama `package` di file Kotlin baru sama persis dengan `package` di `MainActivity.kt` yang sudah ada (`com.tovi.adahra.virtual_prompter`).
2. **Update `android/app/src/main/AndroidManifest.xml`:**
   - Tambahkan izin `SYSTEM_ALERT_WINDOW` dan `FOREGROUND_SERVICE`.
   - Daftarkan `<service android:name=".PrompterOverlayService" android:enabled="true" android:exported="false" android:foregroundServiceType="specialUse" />`.
   - Tambahkan `android:resizeableActivity="true"` pada `MainActivity`.
3. **Buat `PrompterOverlayService.kt` (di folder yang sama dengan `MainActivity.kt`):**
   - Kompatibilitas versi Android:
     - Android 8.0+ (`Build.VERSION_CODES.O` ke atas): gunakan `TYPE_APPLICATION_OVERLAY` dan `startForegroundNotification()` dengan `NotificationChannel`.
     - Android 7.1 ke bawah: gunakan `TYPE_PHONE`.
   - Wajib gunakan `WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE` **|** `FLAG_NOT_TOUCH_MODAL` agar sentuhan di luar widget tembus ke aplikasi di belakangnya.
   - Posisi overlay: **full-screen `WindowManager.LayoutParams` (MATCH_PARENT x MATCH_PARENT)** — overlay adalah *root view* yang mengisi seluruh layar (latar belakang translumen), di dalamnya widget kartu terapung di tengah (default), lebar ~80% layar, tinggi ~60% layar, bisa di-drag & di-scale.
   - Latar belakang kartu: `#88000000` (semi-hitam), corner radius 16dp.
   - **Drag handle**: lingkaran 24dp di kiri-atas kartu (selalu visible), bisa di-drag ke mana saja.
   - **Pinch-to-scale** pada kartu: min 200dp, max 90% lebar/tinggi layar.
   - **Header bar**: tanggal + waktu format `EEE, dd MMM HH:mm` locale Indonesia (`Locale("id", "ID")`), diperbarui tiap menit via `Handler`. **Tidak ada cuaca.**
   - `ScrollView` + `TextView` untuk naskah, auto-scroll halus via `Handler` + `Runnable` (~16 ms frame).
   - **Bar kontrol (media-style)** di bawah naskah, 6 tombol ikon:
     - **✕ Tutup** — `stopSelf()` (hentikan service & overlay)
     - **⏮ Paragraf Sebelum** — lompat ke paragraf sebelumnya (split `\n\n`)
     - **▶/⏸ Main/Jeda** — toggle auto-scroll (PLAYING ↔ PAUSED)
     - **⏭ Paragraf Berikutnya** — lompat ke paragraf berikutnya
     - **↻ Mulai Ulang** — kembali ke awal naskah, mulai auto-scroll
     - **⚙️ Pengaturan** — toggle panel pengaturan (ukuran huruf, kecepatan scroll)
   - **Panel pengaturan** (GONE default, muncul saat ⚙️ diklik):
     - Seekbar "Ukuran huruf" (12–36 sp)
     - Seekbar "Kecepatan scroll" (1–10 px/frame)
     - Tombol "Tutup" untuk sembunyikan panel
   - **Modal skrip selesai** (GONE default, muncul saat auto-scroll sampai akhir):
     - Overlay gelap semi-transparan (`#66000000`) di belakang
     - Kartu modal: "Skrip selesai", countdown "Akan memulai lagi dalam 5 detik"
     - Tombol [Mulai lagi] (hijau #00E676) → restart dari awal
     - Tombol [Akhir] (merah #FF5252) → hentikan service
     - Auto-restart 5 detik jika tidak diklik
   - **State machine**: `IDLE → PLAYING → PAUSED → FINISHED → (restart/end)`
   - Notifikasi foreground (API 26+) dengan channel `virtual_prompter_overlay`, importance LOW.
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
