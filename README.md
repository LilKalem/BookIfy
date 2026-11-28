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
