# Product Requirements Document (PRD)

<!--
Single Source of Truth ringkas & terarah untuk BookIfy.
-->

## 1. Ringkasan Produk & Masalah

- **Nama Produk**: BookIfy
- **Versi / Fase**: v1.0
- **Ringkasan 1 Kalimat**: Aplikasi pembaca PDF Android 100% offline dengan tampilan buku interaktif seperti AnyFlip/FlipHTML5 (bolak-balik halaman 3D, zoom in/out, ramah mata), dilengkapi stabilo/highlight teks maupun manual serta sticky note per halaman.
- **Masalah yang Diselesaikan**:
  - Membaca PDF terasa seperti memegang buku fisik, bukan sekadar guliran slide datar.
  - Mendukung aktivitas belajar langsung di buku melalui stabilo dan catatan tempel per halaman.

---

## 2. Goals & Non-Goals

### Goals (Target yang Wajib Tercapai)

1. Menyajikan PDF dalam tampilan buku fisik interaktif (Single/Double spread adaptif + efek balik halaman 3D).
2. Tampilan nyaman dilihat mata (tema Warm Parchment + filter kertas anti-silau sejak v1.0).
3. Memungkinkan pengguna menandai teks/stabilo (otomatis & manual) serta menempel catatan per halaman.
4. Pengalaman membaca PDF yang responsif, rapi untuk ragam ukuran halaman, dan nyaman satu tangan.

### Non-Goals (Eksplisit Di Luar Scope — Cegah Scope Creep)

- Hanya mendukung format dokumen PDF (EPUB/DOCX/dll di luar scope).
- Aplikasi berjalan 100% offline (tanpa login, tanpa cloud sync, tanpa library berbayar).
- Tanpa ekspor modifikasi ulang biner file PDF di v1.0 (anotasi disimpan non-destruktif di database lokal).

---

## 3. Target Pengguna & Konteks Penggunaan

- **Pengguna Utama**: Pembaca dan pelajar yang ingin membaca buku PDF dengan nuansa buku nyata tanpa cepat lelah.
- **Konteks Penggunaan**: Dipakai cepat satu tangan (portrait HP) maupun santai dua halaman berdampingan (landscape/tablet).

---

## 4. Profil Teknis & Batasan

- **Platform & Stack**: Android — Jetpack Compose (Material 3), Kotlin `2.3.20`, Navigation 3, ViewModel + `StateFlow`
- **Package & App ID**: `com.bookify.app`
- **Target Perangkat / OS**: Android API 24+ (`minSdk = 24`, `compileSdk = 36`, `targetSdk = 36`, JVM 17)
- **Engine PDF**: Hybrid `android.graphics.pdf.PdfRenderer` (render bitmap cepat & tajam) + `com.tom-roush:pdfbox-android:2.0.27.0` (ekstraksi koordinat teks per halaman secara lazy untuk *select text*)
- **Penyimpanan Data**: Lokal SQLite (`SQLiteOpenHelper`: buku, highlight, sticky note) + `SharedPreferences` (konfigurasi aplikasi); akses PDF menggunakan **Persistent SAF URI** (`takePersistableUriPermission`) + cache cover thumbnail lokal agar hemat storage, dilengkapi alur **"Tautkan Ulang File"** jika file dipindah
- **Kebutuhan Offline**: Wajib jalan penuh offline (termasuk font lokal `Merriweather` & `Plus Jakarta Sans`)
- **Batasan Khusus**: Ukuran APK ringan, tanpa library berbayar

---

## 5. Peta Fitur & Prioritas

| ID   | Nama Fitur                                             | Prioritas | Status | Ringkasan Goal                                                                                                                                                              | Spec Detail |
| :--- | :----------------------------------------------------- | :-------: | :----: | :-------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | :---------- |
| F-01 | Konfigurasi Tema & Settings Inti                       |    P0     | Ready  | Pengaturan Tema UI (Warm Parchment Dark default / Light / Sistem), default filter kertas PDF, default mode halaman (Otomatis / 1 Halaman / 2 Halaman), serta info aplikasi. | `—`         |
| F-02 | Add PDF File & Rak Buku                                |    P0     | Ready  | Pilih PDF via SAF (persistent URI), simpan ke rak lokal, kartu "Lanjutkan Membaca" (halaman terakhir), cari judul, hapus dari rak, serta "Tautkan Ulang File" bila hilang.  | `—`         |
| F-03 | List Halaman & Pagination                              |    P0     | Ready  | Scrubber halaman interaktif, dialog loncat langsung ke nomor halaman, dan panel thumbnail halaman untuk navigasi cepat.                                                     | `—`         |
| F-04 | Tampilan Buku Dinamis Multi-Ukuran & Mode Spread       |    P0     | Ready  | Portrait = 1 halaman, Landscape/Tablet = 2 halaman berdampingan (+ toggle manual Single/Double). Halaman landscape lebar tampil penuh sendiri; efek lipatan & flip 3D.      | `—`         |
| F-05 | Text Highlighting (Hybrid Teks & Manual)               |    P0     | Ready  | Select teks otomatis (PDFBox) + fallback stabilo manual (PDF scan/pilihan), 4 warna DESIGN.md, ubah warna, hapus (+ Undo), sembunyikan/tampilkan semua anotasi, persisten.   | `—`         |
| F-06 | Sticky Note Per Halaman                                |    P0     | Ready  | Tambah catatan tempel di koordinat bebas `0..1` tanpa mengubah ukuran halaman, tampil judul ringkas, tap buka detail/edit, drag pindah posisi, 4 warna & 2 ukuran preset.    | `—`         |
| F-07 | Zoom In & Zoom Out + Pan                               |    P0     | Ready  | Pinch-to-zoom (`1x–4x`) & double-tap zoom, geser area (pan) otomatis saat zoom > 1x (tanpa salah flip halaman), serta re-render resolusi tajam setelah zoom.                 | `—`         |
| F-08 | Kontrol Kecerahan & Kehangatan Layar Reader            |    P1     | Draft  | Melengkapi 3 filter kertas P0 (Warm Parchment, Night, Original) dengan slider dimmer kecerahan dan tingkat sepia/warmth halus di reader.                                     | `—`         |
| F-09 | Penyempurnaan Rak Buku & Status Baca                   |    P1     | Draft  | Status baca eksplisit (*Akan Dibaca / Sedang Dibaca / Sudah Dibaca*), filter & pengurutan rak buku.                                                                         | `—`         |
| F-10 | Penyempurnaan Detail Buku 3D                           |    P1     | Draft  | Tekstur kertas halus, ketebalan tumpukan halaman di tepi buku sesuai progres baca, dan pencahayaan dinamis pada lengkungan flip.                                              | `—`         |
| F-11 | Studio Desain Sticky Note                              |    P2     | Draft  | Kustomisasi ragam bentuk, ukuran, dan warna sticky note lanjutan yang tersimpan sebagai preset pengguna.                                                                    | `—`         |
| F-12 | Studio Desain Highlighter                              |    P2     | Draft  | Kustomisasi ragam gaya penanda (stabilo transparan, pena merah, garis bawah) yang tersimpan sebagai preset.                                                                 | `—`         |
| F-13 | Menu List Catatan Lintas Buku                          |    P2     | Draft  | Tab daftar seluruh catatan yang pernah dibuat lengkap dengan detail buku & nomor halaman, klik langsung melompat ke halaman terkait.                                        | `—`         |
| F-14 | Settings Lanjutan & Dukungan PDF Terenkripsi           |    P2     | Draft  | Pilihan bahasa ID/EN, pengingat baca lokal terjadwal, keep-screen-on, backup/ekspor catatan, serta dialog buka PDF ber-password.                                            | `—`         |

---

## 6. Alur Pengguna Utama (Core User Journey)

1. User membuka aplikasi dan langsung masuk ke layar **Rak Buku** (dengan navigasi bawah/rail bersih ke **Rak Buku** dan **Settings** di P0–P1; tab **Catatan** & **Studio Desain** ditambahkan di P2).
2. Jika rak kosong, tampil ajakan menambah PDF pertama; tombol utama **FAB `+ Tambah PDF`** membuka pemilih dokumen sistem untuk memilih file PDF.
3. File PDF tervalidasi langsung masuk ke Rak Buku dan terbuka dalam tampilan buku **Warm Parchment 3D Reader** (tersedia kartu **Lanjutkan Membaca** untuk buku terakhir).
4. Di dalam Reader, user dapat membalik halaman dengan geser/tap sudut (animasi 3D flip), pinch/double-tap untuk zoom & pan, mengganti mode 1 atau 2 halaman, mengganti filter kertas (*Warm Parchment*, *Night*, *Original*), atau melompat halaman lewat scrubber & thumbnail strip.
5. User mengaktifkan alat **Stabilo** (otomatis select teks atau manual pada PDF scan) dan **Catatan Tempel** (menempel bebas di halaman, menampilkan judul, tap untuk isi lengkap, drag untuk pindah posisi), serta menyembunyikan/menampilkan seluruh anotasi kapan saja.
6. Di layar **Settings**, user mengatur Tema UI (Gelap Perkamen / Terang Perkamen / Sistem), default filter kertas, default mode halaman, dan melihat informasi privasi offline aplikasi.

---

## 7. Aturan Bisnis & Edge Cases Global

- **Validasi Input PDF**: Cek izin akses SAF (`takePersistableUriPermission` bila didukung), nama file, dan header `%PDF-` + struktur halaman valid (`pageCount > 0`).
- **PDF Ber-password / Korup**: PDF terenkripsi password ditolak secara ramah di v1.0 (*"PDF terkunci password belum didukung di v1.0"* — masuk backlog P2); PDF korup atau 0 halaman menampilkan pesan error spesifik tanpa crash.
- **PDF Duplikat**: Memilih file PDF dengan URI yang sudah ada di rak langsung membuka buku tersebut tanpa membuat entri ganda.
- **File Dipindah / Izin Hilang**: Jika URI PDF tidak lagi dapat diakses, buku tetap bertahan di rak beserta seluruh highlight dan sticky note-nya dengan status *"File tidak ditemukan"* dan tombol **"Tautkan Ulang File"**.
- **Hapus Buku dari Rak**: Membutuhkan dialog konfirmasi; hanya menghapus entri rak, cover cache, dan anotasi lokal — **tidak** menghapus file PDF asli di penyimpanan HP pengguna.
- **Koordinat Anotasi**: Seluruh rect highlight, titik coretan manual, dan posisi `(normX, normY)` sticky note disimpan dalam rentang ternormalisasi `0.0..1.0` relatif terhadap halaman agar konsisten di semua ukuran layar dan level zoom.
- **Kepemilikan Data & Privasi**: 100% lokal di perangkat tanpa tracking atau koneksi jaringan.

---

## 8. Kriteria Sukses (Acceptance Criteria Produk v1.0 / P0)

- [ ] `F-01`: Tema Warm Parchment Dark/Light dan preferensi default baca tersimpan persisten dan langsung diterapkan ke seluruh layar.
- [ ] `F-02`: User dapat menambah PDF valid, membukanya kembali di halaman terakhir, mencari buku, menautkan ulang file yang hilang, dan menghapus buku dengan aman.
- [ ] `F-03`: Scrubber, dialog loncat halaman, dan panel thumbnail memindahkan posisi baca secara akurat tanpa crash.
- [ ] `F-04`: PDF dengan ukuran/orientasi halaman campuran dirender proporsional tanpa distorsi; mode Single/Double spread beradaptasi sesuai orientasi & toggle.
- [ ] `F-05`: Select text highlight (PDF berbasis teks) dan manual highlight (PDF scan) tersimpan persisten, dapat diubah warna, dihapus (+ Undo), dan disembunyikan/ditampilkan.
- [ ] `F-06`: Sticky note dapat dibuat, dipindah (drag), dibuka/diedit detailnya, dipilih warna/ukurannya, dihapus, dan disembunyikan/ditampilkan tanpa mengganggu dimensi halaman.
- [ ] `F-07`: Pinch-to-zoom dan double-tap zoom bekerja halus dengan pan terkunci pada batas halaman serta re-render tajam.
- [ ] Seluruh unit test JVM dan debug build (`assembleDebug`) lulus bersih.
