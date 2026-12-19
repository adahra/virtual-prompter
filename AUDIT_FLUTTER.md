# AUDIT FLUTTER — virtual_prompter

## 1. Ringkasan Eksekutif

| Item | Nilai |
|------|-------|
| Skor kesehatan keseluruhan | **8/10** |
| Tech stack | Flutter 3.x / Dart 3.14.3 |
| State management | Manual (StatefulWidget + OverlayService) |
| Routing | Tanpa router deklaratif (single page) |
| Networking | Tanpa HTTP API (naskah dikirim via MethodChannel) |
| Code generation | Tidak ada |
| Masalah `flutter analyze` | **0** |
| Dependensi | `material_ui ^1.1.0`, `cupertino_icons ^2.0.0`, `flutter_lints ^6.0.0` |

Proyek bersih secara statis: tidak ada error/warning/info dari `flutter analyze`. Struktur `lib/src` telah dibagi menjadi `channel/`, `service/`, dan `ui/`, yang merupakan pemisahan tanggung jawab yang baik. Overlay baru (floating centered widget dengan drag & pinch-to-scale) sudah diimplementasikan sepenuhnya di sisi Kotlin.

## 2. Temuan Kritis (Prioritas 1)

Tidak ditemukan temuan prioritas 1 (tidak ada potensi crash, memory leak, atau celah keamanan yang teridentifikasi).

## 3. Temuan Sedang (Prioritas 2)

### 3.1 Arsitektur: logika native belum diuji secara otomatis

- **File**: `test/`, `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt`
- **Masalah**: Overlay native Kotlin (drag handle, pinch-to-scale, state machine, modal selesai, countdown) hanya divalidasi melalui build Gradle + pengujian manual di perangkat. Tidak ada unit test untuk `PrompterOverlayService` atau `MainActivity`.
- **Dampak**: Regression pada overlay (misalnya finish modal countdown, touch passthrough, foreground notification) tidak akan terdeteksi sebelum rilis.
- **Solusi ringkas**: Tambahkan unit test di `test/` yang mencakup metode-channel dan logika state machine (mock channel), atau integrasi test untuk layanan overlay.

### 3.2 Arsitektur: `MainActivity.kt` channel handler di file tunggal

- **File**: `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/MainActivity.kt`
- **Masalah**: Semua handler channel (`hasPermission`, `requestPermission`, `startOverlay`, `stopOverlay`) ditulis dalam satu `FlutterActivity` tunggal. Mempertahankan file yang besar dan sulit diuji terisolasi.
- **Solusi ringkas**: Pisahkan handler channel menjadi helper class tersendiri, atau gunakan pattern factory agar `MainActivity` tetap ringkas.

### 3.3 Tampilan UI: dokumen menyesatkan tentang posisi overlay lama

- **File**: `AGENTS.md`, `README.md` (sudah diperbarui dalam commit terakhir)
- **Masalah**: Dokumentasi lama menyebutkan "overlay di sisi kanan" (`right-half`). Implementasi baru adalah floating widget di tengah layar.
- **Dampak**: Developer baru membaca dokumentasi yang tidak sesuai implementasi.
- **Solusi**: Sudah diperbarui — verifikasi kembali tidak ada sisa referensi "right-half" di `docs/` atau `img_desain/`.

## 4. Temuan Rendah (Prioritas 3)

### 4.1 `android/app/build.gradle.kts`: `minSdk` belum dipin eksplisit

- **File**: `android/app/build.gradle.kts`
- **Masalah**: `minSdk = flutter.minSdkVersion` (saat ini **24** sesuai AGENTS.md), padahal target proyek mendukung API 21. Dokumentasi menyebutkan `minSdk = 21` dipin, tetapi file Gradle masih menggunakan variabel Flutter.
- **Risiko**: Pada perangkat API 21-23, `flutter.minSdkVersion` (24) akan memblokir instalasi meskipun kompatibilitas Kodlin sudah ditangani.
- **Solusi**: Ganti `minSdk = flutter.minSdkVersion` menjadi `minSdk = 21` di `defaultConfig`.

### 4.2 `PrompterOverlayService.kt`: impor `android.text.format.DateFormat` tidak terpakai

- **File**: `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt`
- **Masalah**: Impor `android.text.format.DateFormat` tidak digunakan (date/time menggunakan `SimpleDateFormat` dari `java.text`).
- **Solusi**: Hapus impor yang tidak terpakai.

### 4.3 Konten `Script` diparsi dengan split sederhana pada `\n\n`

- **File**: `PrompterOverlayService.kt`
- **Masalah**: Paragraf dibagi dengan `split("\n\n")`. Jika naskah kosong atau hanya berisi whitespace, fallback akan digunakan (`ifEmpty { listOf(script) }`), namun whitespace-only akan tetap dianggap sebagai satu paragraf kosong.
- **Solusi**: Trim setiap paragraf setelah split dan buang yang kosong.

## 5. Rencana Eksekusi Bertahap

Berikut adalah batch perbaikan yang dianjurkan, dieksekusi satu per satu:

| Batch | Aksi | File yang terlibat |
|-------|------|-------------------|
| 1 | Pin `minSdk = 21` eksplisit di `build.gradle.kts` | `android/app/build.gradle.kts` |
| 2 | Hapus impor tidak terpakai `DateFormat` | `PrompterOverlayService.kt` |
| 3 | Perbaiki split paragraf (trim + buang kosong) | `PrompterOverlayService.kt` |
| 4 | Tambahkan unit test untuk `OverlayService` & channel | `test/` |
| 5 | Verifikasi ulang `flutter analyze` + `flutter build apk --debug` | Semua |

### Rekomendasi lanjutan (opsional)

- Pertimbangkan manajemen state yang lebih terstruktur (misalnya `Riverpod` atau `Bloc`) jika fitur overlay bertambah kompleks.
- Tambahkan pengujian integrasi untuk alur "izin overlay → mulai overlay → tutup" menggunakan `integration_test/`.
- Tambahkan dokumentasi pengujian perangkat untuk overlay native (permission prompt, drag handle, pinch-to-scale, modal selesai) karena tidak dapat diuji otomatis dengan `flutter_test`.

---

**Kesimpulan**: Proyek dalam kondisi baik, tanpa masalah statis atau kritis. Perbaikan utama adalah menyelaraskan `minSdk` Gradle dengan dokumentasi (API 21) dan menambahkan cakupan uji untuk logika overlay native.
