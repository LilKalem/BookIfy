# Panduan Design (Design Guide) — BookIfy

Dokumen ini mengikat seluruh implementasi UI **BookIfy** ke sistem visual resmi **[Warm Parchment 3D Reader](assets/DESIGN.md)** dan referensi visual **[Screenshot Token & Komponen](assets/Screenshot%202026-11-28%20113327.png)**.

---

## 1. Aturan Interpretasi untuk Agent (Terstruktur & Pragmatis)

1. **Wajib Inspeksi Visual**: Agent wajib membaca [DESIGN.md](assets/DESIGN.md) dan [Screenshot referensi](assets/Screenshot%202026-11-28%20113327.png) sebelum membangun komponen UI.
2. **Standar Material 3 Android (`impeccable`)**:
   - Gunakan komponen Material 3 resmi (`NavigationBar` / `NavigationRail`, `FloatingActionButton`, `ModalBottomSheet`, `AlertDialog`, `Snackbar`) yang di-theme menggunakan token Warm Parchment.
   - Hormati **System Back / Predictive Back**, **edge-to-edge window insets** (`statusBarsPadding`, `navigationBarsPadding`, `imePadding`), **touch target minimal `48dp`**, dan **Reduce Motion** sistem (`ANIMATOR_DURATION_SCALE == 0f` → ganti animasi flip 3D dengan crossfade).
   - **Dilarang**: label eyebrow/kicker di atas judul, kartu bersarang (*nested cards*), emoji sebagai ikon UI (gunakan vector drawable konsisten), teks gradien, dan font size fixed `px` (wajib `sp`).

---

## 2. Profil Design System & Token Visual (`[KETAT]`)

- **Design System Dasar**: Warm Parchment 3D Reader di atas Jetpack Compose Material 3
- **Mode Tema**: **Warm Parchment Dark** sebagai default utama + **Warm Parchment Light** (krem hangat, bukan putih menyilaukan) + **Ikuti Sistem**
- **Nuansa Visual**: *Tactile Skeuomorphism* berpadu *Refined Editorial Minimalism* — tenang, hangat, fokus keterbacaan jangka panjang.

### Palet Warna Utama

| Peran Token | Dark Mode (Default — `[KETAT]`) | Light Mode (Warm Cream) | Fungsi |
| :--- | :--- | :--- | :--- |
| `background` / `surface` | `#14130e` | `#f4efe6` | Latar utama aplikasi & kanvas gelap buku |
| `surfaceContainerLow` | `#1d1c16` | `#ede7db` | Kartu rak buku, panel konten dasar |
| `surfaceContainer` | `#21201a` | `#e6dfd1` | Kartu interaktif & container utama |
| `surfaceContainerHigh` | `#2b2a24` | `#dfd7c7` | Bottom sheet, dialog, HUD hover |
| `onSurface` / `onBackground` | `#e7e2d9` | `#261f18` | Teks utama hangat, kontras tinggi |
| `onSurfaceVariant` | `#d4c3b7` | `#5c5045` | Subjudul, metadata halaman, ikon sekunder |
| `primary` | `#f1bc8c` | `#8c6239` | Aksi primer, indikator aktif, thumb scrubber |
| `primaryContainer` | `#8c6239` | `#ffdcbf` | Tombol utama berisi teks, pil aktif |
| `secondary` | `#f0bd8b` / `#D4A373` | `#73502b` | Aksen amber, progress scrubber, badge |
| `tertiary` | `#abcebe` / `#4A6B5D` | `#4a6b5d` | Bookmark, status positif, ikon edit |
| `outlineVariant` | `#50453b` | `#cdc1b2` | Garis pemisah tipis & bevel tepi halaman |
| `error` | `#ffb4ab` | `#ba1a1a` | Pesan error & konfirmasi hapus |

### Palet Anotasi & Filter Kertas PDF

- **4 Warna Stabilo (`DESIGN.md`)**:
  - Solar Yellow: `#73FFE66D` (`rgba(255, 230, 109, 0.45)`)
  - Mint Wash: `#73A8E6CF` (`rgba(168, 230, 207, 0.45)`)
  - Coral Rose: `#73FFAAA5` (`rgba(255, 170, 165, 0.45)`)
  - Soft Lavender: `#73DAC3E6` (`rgba(218, 195, 230, 0.45)`)
- **4 Warna Kertas Sticky Note**: Amber Parchment (`#3A332A` / `#F3DFC1`), Sage Leaf (`#2D3C35` / `#DCECE4`), Terracotta Blush (`#422E2A` / `#F5D6D0`), Ivory Cream (`#3B3830` / `#F8F2E4`).
- **3 Filter Kertas Halaman PDF**:
  1. **Warm Parchment (Default)**: Tint multiply hangat `#F4EFE6` untuk menghilangkan silau putih murni PDF.
  2. **Night**: Inversi gelap hangat (latar `#151412`, teks `#E6E0D4`) untuk membaca malam.
  3. **Original**: Warna asli dokumen PDF.

### Tipografi & Bentuk (`[KETAT]`)

- **Split Tipografi**:
  - **Judul & Konten Buku (`Merriweather` — Light 300, Regular 400, Bold 700)**: Dipakai untuk Display, Headline, Title, Body teks, dan isi Sticky Note.
  - **Kontrol & Chrome UI (`Plus Jakarta Sans` — Regular 400, Medium 500, SemiBold 600, Bold 700)**: Dipakai untuk Label, tombol, badge halaman, search bar, dan navigasi.
- **Radius Sudut**:
  - Halaman PDF: `0.dp` pada tepi luar (dengan bevel halus `1.dp`)
  - Thumbnail & Sticky Note: `4.dp` (`rounded-sm`)
  - Tombol & Input: `12.dp` (`rounded-md`)
  - Kartu & Floating Dock / Sheet: `16.dp`–`24.dp` (`rounded-lg` / `rounded-xl`)
  - Kontrol & Swatch Warna: `9999.dp` (`CircleShape`)

---

## 3. Inventaris Layar v1.0 (P0)

| No | Nama Layar | Referensi Desain | Tingkat Keketatan | Catatan Implementasi |
| :---: | :--- | :--- | :---: | :--- |
| 01 | **Rak Buku (`BookshelfScreen`)** | `DESIGN.md` + `Screenshot 2026-11-28 113327.png` | `[KETAT]` | Top header `Merriweather`, search bar, kartu "Lanjutkan Membaca", grid sampul adaptif (2 kolom HP / 3–4 tablet), single FAB `+ Tambah PDF`, bottom pill nav (compact) / rail (tablet). |
| 02 | **3D Flipbook Reader (`ReaderScreen`)** | `DESIGN.md` (Components #1–#6) | `[KETAT]` | Kanvas buku gelap `#14130e`, spine crease gradient, animasi flip 3D (`graphicsLayer`), hotspot sudut `48dp`, floating frosted HUD pill atas & bawah, scrubber `Hal X / Y`, panel thumbnail, popover stabilo & sheet sticky note. |
| 03 | **Pengaturan (`SettingsScreen`)** | `DESIGN.md` + Material 3 | `Pragmatis` | Pemilihan Tema UI (Gelap/Terang/Sistem), Filter Kertas Default, Mode Halaman Default, dan kartu Tentang BookIfy (100% offline). |

---

## 4. Matriks State UI Wajib (Default Global)

- **Loading**: `CircularProgressIndicator` berwarna `primary` terpusat di layar dengan teks status singkat (`"Membuka buku..."`).
- **Empty State**: Ikon vector geometris rapi + judul `Merriweather` + 1 kalimat jelas + tombol aksi utama (`"Tambah PDF Pertama"`).
- **Error State**: Pesan error yang menjelaskan masalah dan langkah pemulihan (mis. PDF ber-password, file rusak, gagal akses storage) — bukan stacktrace.
- **Missing File (SAF URI Hilang)**: Kartu buku tetap tampil bersama catatan/anotasi, diberi badge peringatan dan tombol langsung **"Tautkan Ulang File"**.

---

## 5. Pola Komponen & Interaksi Global

- **Navigasi**: Bottom Navigation Bar di `< 600dp`, Navigation Rail di `>= 600dp` untuk layar utama (`Rak Buku`, `Settings`). Reader fullscreen tanpa bottom navigation bar, kembali via tombol Back atau sistem Back.
- **Feedback Aksi**: `Snackbar` untuk konfirmasi dan aksi `Urungkan` (Undo hapus highlight); `AlertDialog` hanya untuk aksi destruktif (hapus buku dari rak) atau loncat halaman.
- **Aksesibilitas**: Area sentuh minimal `48dp x 48dp`, seluruh ikon bermakna memiliki `contentDescription` Bahasa Indonesia, kontras teks minimal `4.5:1`.
