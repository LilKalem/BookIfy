# Feature Spec: [ID] [Nama Fitur]

<!--
Gunakan template ini dengan menyalinnya ke `docs/features/<nama-fitur>.md`
khusus untuk fitur yang kompleks agar `docs/PRD.md` tetap ringkas.
-->

- **ID Fitur**: `F-XX`
- **Prioritas**: `P0 / P1 / P2`
- **Status**: `Draft / Ready / In Progress / Done`
- **Referensi PRD**: `docs/PRD.md` (Section 5)

---

## 1. Tujuan & User Story

- **User Story**: Sebagai `[tipe user]`, saya ingin `[melakukan aksi]`, supaya `[manfaat yang didapat]`.
- **Masuk Scope**:
  - `[Poin yang wajib dikerjakan di fitur ini]`
- **Di Luar Scope**:
  - `[Poin yang sengaja ditunda agar tidak melebar]`

---

## 2. User Flow & Edge Cases

### Happy Path
1. `[User membuka layar ...]`
2. `[User menekan / mengisi ...]`
3. `[Sistem memproses dan menampilkan ...]`

### Edge Cases & Failure Modes
- **Data Kosong (Empty State)**: `[Apa yang ditampilkan + CTA jika ada]`
- **Input Tidak Valid**: `[Aturan validasi + pesan error yang diharapkan]`
- **Gagal / Offline / Timeout**: `[Bagaimana error ditampilkan & cara retry]`
- **Interupsi / Rotasi / Back Navigation**: `[Apa yang terjadi pada input/state sementara]`

---

## 3. Referensi Design

<!-- Taruh gambar sketsa/screenshot di `docs/design/assets/` dan tautkan di bawah -->

- **Layar / Sketsa**:
  - `docs/design/assets/[01-nama-screen.png]` — `[Catatan singkat; beri label [KETAT] jika elemen/layout harus persis]`
- **Aturan Visual Tambahan**: `[Kosongkan jika cukup mengikuti docs/design/DESIGN_GUIDE.md]`

---

## 4. Kontrak Data & State

- **Input**: `[Field, tipe, wajib/opsional, batas panjang/nilai]`
- **State Layar**: `[Loading / Content / Empty / Error / Submitting]`
- **Penyimpanan / API**: `[Lokal / In-memory / DB / Endpoint — sebutkan jika butuh dependency baru]`

---

## 5. Acceptance Criteria (Terukur)

- [ ] **Given** `[kondisi awal]`, **When** `[aksi user]`, **Then** `[hasil yang dapat diuji]`.
- [ ] **Given** `[kondisi error / input invalid]`, **When** `[aksi user]`, **Then** `[pesan error muncul & data tidak korup]`.
- [ ] **Given** `[kondisi data kosong]`, **When** `[layar dibuka]`, **Then** `[empty state tampil dengan jelas]`.

---

## 6. Catatan Teknis (Opsional)

- `[Batasan performa, interaksi dengan fitur lain, atau catatan khusus untuk agent]`
