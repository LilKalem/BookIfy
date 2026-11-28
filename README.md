<div align="center">

<img src="assets/logo.svg" width="88" alt="BookIfy Logo" />

# BookIfy

---

**Pembaca PDF Android 100% offline dengan tampilan buku fisik, page curl, stabilo, dan arrow sticky flags.**

![Version](https://img.shields.io/badge/Version-v1.0-1E4D40?style=flat-square&labelColor=1C2120)
![Platform](https://img.shields.io/badge/Platform-Android%207.0+-226352?style=flat-square&labelColor=1C2120)
![Engine](https://img.shields.io/badge/Engine-Compose%20%7C%20PDFBox-244647?style=flat-square&labelColor=1C2120)
![License](https://img.shields.io/badge/License-MIT-D4A373?style=flat-square&labelColor=1C2120)

[Download APK](#download-apk) • [Fitur](#fitur) • [Tech Stack](#tech-stack) • [Build](#build) • [Lisensi](#lisensi)

</div>

---

## Download APK

<div align="center">

[![Download APK](https://img.shields.io/badge/Download%20APK-BookIfy%20v1.0%20(22%20MB)-226352?style=for-the-badge&logo=android&logoColor=white)](https://github.com/LilKalem/BookIfy/raw/main/apk/BookIfy-v1.0.apk)

</div>

- **Link langsung**: [BookIfy-v1.0.apk](https://github.com/LilKalem/BookIfy/raw/main/apk/BookIfy-v1.0.apk)
- **Kompatibilitas**: Android 7.0 (API 24) ke atas, berjalan penuh offline tanpa login atau koneksi internet.

## Fitur

- **Animasi Page Curl Realistis**: Balik halaman dengan lengkungan kertas dinamis, bayangan lipatan tengah (*spine*), serta tumpukan tepi halaman yang menyesuaikan progres baca.
- **Mode 1 & 2 Halaman Adaptif**: Otomatis menampilkan 1 halaman di portrait dan 2 halaman berdampingan di layar lebar/landscape, plus tombol ganti mode instan di reader.
- **Pinch Zoom & Pan GPU (`1x–4x`)**: Zoom dengan dua jari atau ketuk dua kali berjalan mulus di layer GPU, lalu merender ulang halaman pada resolusi tajam setelah gestur berhenti.
- **Filter Kertas & Suara Balik Kertas**: Tiga mode kertas (*Perkamen Hangat*, *Malam*, *Asli*) serta suara gesekan kertas offline yang bisa diatur dari reader maupun pengaturan.
- **Stabilo Teks & Coret Manual**: Seleksi teks otomatis via PDFBox untuk PDF teks, atau coretan bebas untuk PDF scan, lengkap dengan 4 pilihan warna dan *Undo* saat dihapus.
- **Arrow Sticky Flags**: Pembatas catatan berbentuk panah dalam 5 warna di tepi kiri atau kanan halaman. Tarik langsung dari tray warna ke tepi buku untuk menempelkan, ketuk untuk membuka detail/edit, dan geser posisinya kapan saja.
- **Rak Buku Lokal (SAF)**: Membuka PDF lewat *Storage Access Framework* (*persistent URI*) tanpa menyalin file besar ke penyimpanan aplikasi, dilengkapi fitur *Tautkan Ulang* bila file dipindah.

## Tech Stack

- **Bahasa & UI**: Kotlin `2.3.20`, Jetpack Compose (BOM `2026.03.01`), Material 3, Navigation 3
- **Arsitektur**: MVVM per fitur (`ViewModel` + `StateFlow` + `collectAsStateWithLifecycle`)
- **PDF Engine**: Hybrid `android.graphics.pdf.PdfRenderer` + `com.tom-roush:pdfbox-android:2.0.27.0`
- **Penyimpanan**: SQLite (`SQLiteOpenHelper`) untuk rak buku, stabilo, dan sticky flag; `SharedPreferences` untuk preferensi tampilan
- **Target SDK**: `minSdk 24`, `compileSdk 36`, `targetSdk 36`, JVM `17`

## Build

Pastikan Android SDK dan JDK 17 sudah terpasang di mesin kamu:

```bash
# Jalankan unit test
./gradlew testDebugUnitTest

# Build APK debug
./gradlew assembleDebug
```

Di Windows PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

## Lisensi

Dirilis di bawah lisensi [MIT](LICENSE).
