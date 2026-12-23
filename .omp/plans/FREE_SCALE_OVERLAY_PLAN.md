# Rencana: Free Scale / Resize Window Overlay

## Context
Permintaan: fitur "free scale" atau resize window overlay — user bisa mengubah lebar dan tinggi card overlay secara independen (tidak terkunci rasio aspek), seperti resize window desktop. Saat ini overlay hanya punya uniform pinch-to-scale (`uniformScale`, rasio aspek kartu tetap). Target: handle di 4 sudut card; drag untuk resize lebar dan/atau tinggi; min 200dp; maks ukuran layar; posisi dicopot ke layar setelah resize.

## Approach

### Step 1 — Tambah state variabel resize
**File:** `android/app/src/main/kotlin/com/tovi/adahra/virtual_prompter/PrompterOverlayService.kt`
**Lokasi:** sekitar baris 78-82 (sebelum `private val dragStartX`), bersama state drag/scale lainnya.

Tambah variabel:
```kotlin
private var isResizing = false
private var resizeStartX = 0f
private var resizeStartY = 0f
private var resizeStartWidth = 0
private var resizeStartHeight = 0
private var resizeCorner: String? = null // "TL","TR","BL","BR"
```

### Step 2 — Buat 4 view handle resize di sudut card
**File:** `PrompterOverlayService.kt`
**Lokasi:** dalam `createOverlay()`, setelah `cardView` dibuat dan sebelum `cardView.addView(inner)` (sekitar baris 248-290).

Setiap handle: `View` berukuran ~20dp, background lingkaran setengah transparan, diletakkan di sudut card via `FrameLayout.LayoutParams` dengan `gravity` sesuai sudut (TOP|START, TOP|END, BOTTOM|START, BOTTOM|END) dan margin ~4dp. Setiap handle dapat `setOnTouchListener(resizeTouchListener)`.

Simpan referensi handle dalam properti jika perlu untuk GC safety (opsional; handle di-attach ke cardView sehingga ikut turun bersama card).

### Step 3 — Implement `resizeTouchListener`
**File:** `PrompterOverlayService.kt`
**Lokasi:** setelah `minimizedDragListener` (sekitar baris 720-738), sebelum `ScaleListener`.

```kotlin
private val resizeTouchListener = View.OnTouchListener { _, event ->
    when (event.action) {
        MotionEvent.ACTION_DOWN -> {
            isResizing = true
            resizeStartX = event.rawX
            resizeStartY = event.rawY
            resizeStartWidth = cardView?.width ?: 0
            resizeStartHeight = cardView?.height ?: 0
            resizeCorner = (tag as? String) ?: null
            true
        }
        MotionEvent.ACTION_MOVE -> {
            if (!isResizing || cardView == null || overlayParams == null) return@OnTouchListener false
            val density = resources.displayMetrics.density
            val minDp = (minSizeDp * density).toInt()
            val metrics = resources.displayMetrics
            val dx = (event.rawX - resizeStartX).toInt()
            val dy = (event.rawY - resizeStartY).toInt()

            var newWidth = resizeStartWidth
            var newHeight = resizeStartHeight

            when (resizeCorner) {
                "BR" -> { // kanan-bawah: lebar += dx, tinggi += dy
                    newWidth = (resizeStartWidth + dx).coerceIn(minDp, metrics.widthPixels)
                    newHeight = (resizeStartHeight + dy).coerceIn(minDp, metrics.heightPixels)
                }
                "BL" -> { // kiri-bawah: lebar -= dx (geser kiri = perbesar), tinggi += dy
                    newWidth = (resizeStartWidth - dx).coerceIn(minDp, metrics.widthPixels)
                    newHeight = (resizeStartHeight + dy).coerceIn(minDp, metrics.heightPixels)
                    // geser x agar tepi kiri menempel di jarak drag
                    val deltaX = resizeStartWidth - newWidth
                    overlayParams?.x = (overlayParams?.x ?: 0) + deltaX
                }
                "TR" -> { // kanan-atas: lebar += dx, tinggi -= dy
                    newWidth = (resizeStartWidth + dx).coerceIn(minDp, metrics.widthPixels)
                    newHeight = (resizeStartHeight - dy).coerceIn(minDp, metrics.heightPixels)
                    val deltaY = resizeStartHeight - newHeight
                    overlayParams?.y = (overlayParams?.y ?: 0) + deltaY
                }
                "TL" -> { // kiri-atas: lebar -= dx, tinggi -= dy
                    newWidth = (resizeStartWidth - dx).coerceIn(minDp, metrics.widthPixels)
                    newHeight = (resizeStartHeight - dy).coerceIn(minDp, metrics.heightPixels)
                    val deltaX = resizeStartWidth - newWidth
                    val deltaY = resizeStartHeight - newHeight
                    overlayParams?.x = (overlayParams?.x ?: 0) + deltaX
                    overlayParams?.y = (overlayParams?.y ?: 0) + deltaY
                }
            }

            cardView.layoutParams.width = newWidth
            cardView.layoutParams.height = newHeight

            clampOverlayToScreen(overlayParams, newWidth, newHeight)
            windowManager?.updateViewLayout(overlayView, overlayParams)
            true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
            isResizing = false
            resizeCorner = null
            true
        }
        else -> false
    }
}
```

Catatan: handle di-attach ke `cardView`, sehingga `event.rawX/Y` relatif layar, sama seperti drag listener yang ada. Perubahan `overlayParams.x/y` untuk TL/TR/BL memastikan sudut yang di-drag menempel di jarak sentuhan.

### Step 4 — Pasang handle ke cardView
**File:** `PrompterOverlayService.kt`
**Lokasi:** dalam `createOverlay()`, setelah pembuatan `cardView` dan sebelum `cardView.addView(inner)`.

Buat 4 handle dengan tag "TL","TR","BL","BR", masing-masing dapat `resizeTouchListener`, tambahkan ke `cardView` sebelum `inner` (agar handle di atas konten, atau setelah — pilih setelah untuk berada di lapisan atas dalam card).

### Step 5 — Pastikan clamp dipanggil setelah resize
Sudah tercover di Step 3 (`clampOverlayToScreen` dipanggil di ACTION_MOVE). Tidak perlu edit tambahan.

### Step 6 — Verifikasi build dan tes
**Commands:**
```
cd /home/tovi/Projects/virtual-prompter
flutter analyze --no-fatal-infos
flutter test
```
Prerequisites: Flutter 3.50.3 / Dart 3.14.3 terinstall, `flutter pub get` sudah dijalankan. Tidak ada device diperlukan (Kotlin hanya dikompilasi via analyze; tidak ada unit test untuk native overlay).

## Critical files & anchors
| Path | Symbol/region | Alasan |
|------|---------------|--------|
| `PrompterOverlayService.kt:68-79` | `origCardWidth`, `origCardHeight`, `uniformScale`, `minScale` | State terkait ukuran card |
| `PrompterOverlayService.kt:248-251` | `cardView` FrameLayout pembuatan | Tempasang handle resize |
| `PrompterOverlayService.kt:740-772` | `dragTouchListener` | Pola OnTouchListener yang akan dicopy untuk resize |
| `PrompterOverlayService.kt:840-870` | `scaled()`, `clampOverlayToScreen()` | Digunakan untuk min size dan clamp posisi |
| `PrompterOverlayService.kt:817-839` | `ScaleListener.onScale` | Skala exististing yang tidak boleh kena efek resize |

## Verification
- `flutter analyze --no-fatal-infos` → No issues found
- `flutter test` → semua test lulus (46/46, tidak ada test baru untuk native Kotlin)
- Edge case yang dicek secara visual/manual pada device (tidak tersedia di sini): drag handle setiap sudut mengubah lebar/tinggi; min 200dp mencegah susut terlalu kecil; card tidak keluar layar setelah resize; drag pindah posisi masih bekerja setelah resize.

## Assumptions & contingencies
- User memilih independent width/height (4 sudut handle). Jika ternyata ingin edge handle juga (atas/bawah/kiri/kanan tambahan), tambahkan handle serupa di tengah tepi dengan logika satu dimensi — ini adalah perkembangan, bukan bagian dari plan ini.
- `uniformScale` untuk ukuran font/tombol tidak diubah oleh resize; user masih bisa pinch-to-scale untuk menyesuaikan teks. Tidak ada coupling baru antara ukuran card dan ukuran teks.
- Tidak ada unit test untuk native Kotlin overlay (dikonfirmasi AGENTS.md: 0 unit tests untuk `PrompterOverlayService`). Verifikasi hanya via analyze + test Dart yang ada.