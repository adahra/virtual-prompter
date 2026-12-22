# Rencana: Sistem Skalabilitas Responsif Ikon Overlay

## Pendekatan

### 1. Simpan Dimensi Asli (Base) Setiap Elemen
Saat kartu dibuat pertama kali di `createOverlay()`:
- Simpan `origCardWidth`, `origCardHeight` dari parameter awal (0.6 × 0.75 layar untuk portrait)
- Simpan dimensi asli tiap elemen UI yang diskala: `origBtnSize`, `origIconTextSize`, `origDragHandleSize`, `origMinCircleSize`, `origHeaderTextSize`, `origSettingTextSize`
- Semua disimpan sebagai field `private var` di `PrompterOverlayService`

### 2. Hitung Faktor Skala Seragam (Uniform Scale)
Di `ScaleListener.onScale()` dan saat resize:
```
scaleX = currentCardWidth / origCardWidth
scaleY = currentCardHeight / origCardHeight
uniformScale = min(scaleX, scaleY).coerceIn(minScale, 1.0f)
```
- `minScale` = 0.3 (mencegah terlalu kecil)
- Ceiling `1.0f` mencegah melebihi ukuran asli → tidak ada distorsi/pemotongan
- Faktor skala **tidak melebihi rasio dimensi asli** (aspek ratio terjaga)

### 3. Terapkan Skala ke Semua Elemen Krom UI
Ganti ukuran tetap dengan ukuran berbasis skala:
- **Tombol kontrol** (⏮▶⏭↻ ⚙➖✕): `btnSize = (origBtnSize * uniformScale).toInt()`
- **Teks ikon tombol**: `textSize = origIconTextSize * uniformScale`
- **Drag handle** (↔): `size = (origDragHandleSize * uniformScale).toInt()`
- **Lingkaran minimize**: `size = (origMinCircleSize * uniformScale).toInt()`
- **Header tanggal/waktu**: `textSize = origHeaderTextSize * uniformScale`
- **Panel pengaturan** (label, seekbar): `textSize = origSettingTextSize * uniformScale`
- Update via `windowManager?.updateViewLayout(overlayView, params)` setelah semua diubah

### 4. Ubah Default Kartu ke Potret
Di `createOverlay()`:
```kotlin
val cardWidth = (screenWidth * 0.6f).toInt()   // 60% lebar
val cardHeight = (screenHeight * 0.75f).toInt() // 75% tinggi
```
Alas: tinggi > lebar → orientasi potret. Posisi tengah tetap.

### 5. Modifikasi `ScaleListener`
- Hapus resize independen `width`/`height` kartu
- Terapkan `uniformScale` ke `cardView` DAN semua elemen krom
- `cardView.layoutParams.width = (origCardWidth * uniformScale).toInt()`
- `cardView.layoutParams.height = (origCardHeight * uniformScale).toInt()`

### 6. `onRestore()` & `onMinimize()` Juga Ikut Skala
Saat restore/minimize, elemen kembali pakai `uniformScale` terkini (bukan nilai asli mentah).

## File Kritis & Anker

| File | Simbol/Wilayah | Alasan |
|------|----------------|--------|
| `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt` | `createOverlay()` (~L320-420) | Inisialisasi dimensi asli, ganti default ke potret |
| `PrompterOverlayService.kt` | `ScaleListener.onScale()` (~L640-660) | Ganti logika resize jadi uniform scale + terapkan ke semua elemen |
| `PrompterOverlayService.kt` | `buttonSizePx()`, `makeIconButton()` (~L455-480) | Hapus clamp tetap, pakai `origBtnSize * uniformScale` |
| `PrompterOverlayService.kt` | `buildSettingsPanel()` (~L520-590) | Ukuran teks label/seekbar ikut skala |
| `PrompterOverlayService.kt` | Field declarations (~L50-80) | Tambah field `orig*`, `uniformScale`, `minScale` |

## Verifikasi

### Perintah Build & Jalankan
```bash
cd /home/tovi/Projects/virtual-prompter
flutter build apk --debug
adb install -r build/app/outputs/flutter-apk/app-debug.apk
```

### Pemeriksaan Manual (di Perangkat/Emulator)
1. **Default potret**: Buka app → tekan "Mulai" → overlay muncul kartu tinggi > lebar (potret)
2. **Pinch scale**: Pinch in/out pada kartu
   - Ikon tombol, drag handle, lingkaran minimize, teks header/setting → semua mengikuti proporsi seragam
   - Tidak ada distorsi (lingkaran tetap bulat, teks tidak gepeng)
   - Skala maksimal = ukuran asli (tidak bisa di-zoom lebih besar dari awal)
   - Skala minimal ~30% dari asli
3. **Minimize/Restore**: Tekan ➖ → lingkaran minimize proporsional; tekan lingkaran → restore, ukuran mengikuti skala terakhir
4. **Touch passthrough**: Area di luar kartu tetap interaktif ke aplikasi di belakangnya

### Tes Otomatis (Jika Ada)
```bash
flutter test
flutter analyze
```

## Asumsi & Kontinjensi

| Asumsi | Jika Gagal → Fallback |
|--------|----------------------|
| `ScaleGestureDetector` tersedia di semua API target | Min SDK sudah ≥ 8 (API 26+), aman |
| `WindowManager.updateViewLayout()` menerima perubahan berulang | Sudah dipakai di kode existing, aman |
| `uniformScale ≤ 1.0` mencegah clipping di layar kecil | Jika kartu melebihi layar, `coerceIn` pada `cardWidth/Height` di `createOverlay` sudah batasi 90% layar |
| Teks naskah (script) tetap pakai `fontSizeSp` dari SeekBar (tidak ikut `uniformScale`) | By design: naskah punya kontrol terpisah; jika user mau naskah ikut skala, tambah opsi di panel setting nanti |

## Ukuran & Non-Goals

| Goal | Non-Goal |
|------|----------|
| Ikon/elemen krom UI (tombol, handle, minimize, header, setting) diskala seragam proporsional | Teks naskah ikut skala (sudah ada SeekBar terpisah) |
| Default kartu potret (60% × 75%) | Rotasi layar otomatis (tidak di-scope) |
| Batas skala ≤ 1.0 (tidak melebihi asli) | Animasi transisi skala (snap langsung) |
| Tanpa distorsi/pemotongan | Persistensi skala antar sesi (bisa ditambah nanti) |

## Urutan Implementasi

1. Tambah field `orig*` + `uniformScale` + `minScale` di deklarasi field (~L50-80)
2. Di `createOverlay()`: hitung & simpan `origCardWidth/Height`, `origBtnSize`, `origIconTextSize`, `origDragHandleSize`, `origMinCircleSize`, `origHeaderTextSize`, `origSettingTextSize`; set default kartu potret
3. Ganti `buttonSizePx()` jadi pakai `origBtnSize * uniformScale`
4. Di `makeIconButton()`: set `textSize = origIconTextSize * uniformScale`
5. Di `buildSettingsPanel()`: ukuran teks label/seekbar pakai `origSettingTextSize * uniformScale`
6. Tulis ulang `ScaleListener.onScale()`: hitung `uniformScale`, resize kartu + update semua elemen krom sekaligus
7. `onRestore()`/`onMinimize()` pakai ukuran terkini (sudah diskala)
8. Build, install, verifikasi manual