# BookIfy

Pembaca PDF Android yang sepenuhnya offline dengan tampilan buku fisik, animasi balik halaman interaktif, stabilo, dan catatan tempel model page-flag.

---

## Kenapa BookIfy Dibuat

Kebanyakan pembaca PDF di ponsel cuma menumpuk halaman sebagai guliran datar. BookIfy memperlakukan PDF layaknya buku cetak: ada tumpukan kertas di sisi kiri dan kanan, lipatan jilid di tengah saat mode dua halaman, dan halaman yang melengkung mengikuti tarikan jari saat dibalik.

Semua data—daftar buku, progres baca, stabilo, dan catatan—disimpan lokal di perangkat. Tidak ada akun, tidak ada cloud sync, dan tidak butuh koneksi internet.

---

## Fitur Utama

- **Rak Buku Lokal (`Rak Buku`)**: Tambah file PDF lewat pemilih dokumen sistem (Storage Access Framework) tanpa menyalin ulang file PDF aslinya. Dilengkapi pencarian judul, kartu **Lanjutkan Membaca**, dan fitur **Tautkan Ulang** jika file PDF dipindah atau izin aksesnya dicabut.
- **Tampilan Buku 1 & 2 Halaman**: Mode potret otomatis memakai 1 halaman, sementara layar lebar atau lanskap memakai 2 halaman berdampingan dengan jilid tengah. Tata letak bisa diganti manual langsung dari bilah atas reader.
- **Animasi Balik Halaman & Suara Kertas**: Halaman melengkung dengan bayangan lipatan dan efek tembus cahaya balik kertas, disertai suara gesekan kertas prosedural yang bisa dimatikan dari reader maupun pengaturan.
- **Pinch-to-Zoom & Pan Halus**: Zoom `1x–4x` lewat cubitan dua jari atau ketuk dua kali, lalu render ulang PDF beresolusi tajam setelah zoom berhenti.
- **Filter Kertas**: Pilih **Perkamen Hangat**, **Malam**, atau **Asli** untuk menyesuaikan kenyamanan mata.
- **Stabilo Hibrida**:
  - **Pilih Teks**: Ekstraksi koordinat kata per halaman menggunakan `pdfbox-android` untuk menandai teks secara rapi.
  - **Coret Manual**: Coretan bebas untuk PDF hasil scan atau halaman tanpa lapisan teks.
  - Mendukung 4 warna stabilo, ganti warna, hapus dengan *Undo*, dan tombol sembunyikan/tampilkan anotasi.
- **Sticky Note Model Arrow Page-Flag**:
  - Tersedia 5 warna flag panah yang bisa di-drag langsung dari tray ke tepi kiri atau kanan halaman.
  - Hanya menampilkan judul ringkas di tepi buku; ketuk untuk melihat atau mengedit isi catatan, dan geser untuk memindahkan posisinya.

---

## Stack Teknis

- **Bahasa & UI**: Kotlin `2.3.20`, Jetpack Compose (Material 3, Compose BOM `2026.03.01`), Navigation 3
- **Arsitektur**: MVVM per fitur (`ui/`, `domain/`, `data/`) dengan `StateFlow` dan injeksi dependensi manual
- **PDF Engine**: Hybrid `android.graphics.pdf.PdfRenderer` (rendering halaman) + `com.tom-roush:pdfbox-android:2.0.27.0` (ekstraksi teks)
- **Penyimpanan Lokal**: `SQLiteOpenHelper` (rak buku, highlight, sticky note) dan `SharedPreferences` (pengaturan aplikasi)
- **Target SDK**: `minSdk = 24`, `compileSdk = 36`, `targetSdk = 36`, JVM 17

---

## Menjalankan Proyek

1. Buka folder proyek di Android Studio atau pastikan JDK 17 dan Android SDK (API 36) sudah terpasang.
2. Jalankan unit test dan build APK debug:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

3. Pasang APK hasil build ke perangkat atau emulator:

```powershell
adb install -r -t app\build\outputs\apk\debug\app-debug.apk
```

---

## Lisensi

Lihat berkas [LICENSE](LICENSE) untuk detail lisensi proyek ini.
# BookIfy

Aplikasi pembaca PDF Android yang berjalan 100% offline dengan nuansa membaca buku fisik. Halaman bisa dibalik dengan animasi lengkungan kertas, diperbesar hingga 4x tanpa patah-patah, dan dicoret atau ditempeli pembatas catatan langsung di tepi halaman.

## Download APK

- **[Download BookIfy v1.0 (APK - 22 MB)](https://github.com/LilKalem/BookIfy/raw/main/apk/BookIfy-v1.0.apk)**

Untuk Android 7.0 (API 24) ke atas. Jika muncul peringatan pemasangan dari sumber luar, izinkan instalasi dari browser/file manager yang kamu pakai.

## Fitur Utama

- **Tampilan Buku Fisik & Page Curl**  
  Menggunakan kanvas kustom dengan animasi balik halaman (*page curl*), bayangan lipatan tengah buku (*spine*), serta tumpukan tepi kertas yang menyesuaikan jumlah halaman.
- **Mode 1 & 2 Halaman Adaptif**  
  Otomatis menampilkan 1 halaman di layar portrait dan 2 halaman berdampingan di layar lebar/landscape, lengkap dengan tombol ganti mode manual di reader.
- **Zoom & Pan Halus (`1x–4x`)**  
  Pinch-to-zoom dan double-tap zoom berjalan di layer GPU, lalu merender ulang halaman PDF dengan resolusi lebih tajam setelah gestur berhenti.
- **Filter Kertas & Suara Balik Kertas**  
  Tersedia tiga filter kertas (*Perkamen Hangat*, *Malam*, dan *Asli*) serta suara gesekan kertas offline yang bisa dinyalakan atau dimatikan dari reader maupun pengaturan.
- **Stabilo Teks & Coret Manual**  
  Mendukung seleksi teks otomatis (lewat PDFBox) maupun coretan bebas untuk PDF hasil scan. Tersedia 4 warna stabilo, opsi ganti warna, dan hapus dengan *Undo*.
- **Arrow Sticky Flags**  
  Pembatas catatan berbentuk panah dalam 5 warna yang menempel di sisi kiri atau kanan halaman. Tarik langsung dari tray warna ke tepi buku untuk menambahkan, ketuk untuk membaca atau mengedit detailnya, dan geser posisinya kapan saja.
- **Rak Buku Lokal (SAF)**  
  File PDF diakses langsung menggunakan *Storage Access Framework* (*persistent URI*) tanpa menyalin ulang seluruh file besar ke memori aplikasi. Jika file dipindahkan, kamu bisa menautkannya ulang tanpa kehilangan stabilo atau catatan.

## Tech Stack

- **Bahasa & UI**: Kotlin `2.3.20`, Jetpack Compose (BOM `2026.03.01`), Material 3, Navigation 3
- **Arsitektur**: MVVM per fitur (`ViewModel` + `StateFlow` + `collectAsStateWithLifecycle`)
- **PDF Engine**: Hybrid `android.graphics.pdf.PdfRenderer` untuk render halaman dan `com.tom-roush:pdfbox-android:2.0.27.0` untuk ekstraksi koordinat teks
- **Penyimpanan Lokal**: SQLite (`SQLiteOpenHelper`) untuk buku, stabilo, dan catatan tempel; `SharedPreferences` untuk preferensi tampilan
- **Target SDK**: Android `minSdk 24` – `targetSdk 36`, JVM `17`

## Struktur Proyek

```text
app/src/main/kotlin/com/bookify/app/
├── data/
│   ├── db/         # SQLite helper & repository buku/anotasi
│   ├── pdf/        # Engine render PdfRenderer & ekstraksi teks PDFBox
│   └── settings/   # SharedPreferences untuk tema, filter kertas, layout, dan suara
├── domain/
│   ├── annotation/ # Model highlight, sticky flag, dan resolver seleksi teks
│   └── reader/     # Fisika page curl, kalkulasi stage buku, dan geometri sticky flag
└── ui/
    ├── bookshelf/  # Rak buku, pencarian, tambah PDF, dan lanjutkan membaca
    ├── reader/     # FlipBookCanvas, HUD, kontrol zoom, thumbnail, & dialog catatan
    ├── settings/   # Pengaturan tema, default reader, dan suara
    └── theme/      # Palet Midnight Charcoal & Botanical Sage, tipografi, dan shapes
```

## Menjalankan Proyek

Pastikan Android SDK dan JDK 17 sudah terpasang, lalu jalankan perintah berikut dari root proyek:

```bash
# Menjalankan unit test
./gradlew testDebugUnitTest

# Build APK debug
./gradlew assembleDebug
```

Di Windows PowerShell, gunakan `.\gradlew.bat`:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

## Lisensi

Proyek ini dirilis di bawah lisensi [MIT](LICENSE).

