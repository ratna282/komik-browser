# Desain: Terjemahan Otomatis In-Place (Panel Ringkas)

Tanggal: 2026-12-31
Branch: `feature/android-browser-komik`
Status: menunggu persetujuan pengguna

## Intent dan alasan

Fitur terjemahan halaman sekarang dirasa belum selesai: sebagian teks halaman
tidak ikut terjemah, dan hasil terjemahan terasa muncul di dalam panel
(bottom bar), bukan langsung terlihat di teks/gambar halaman web-nya.

Penyebab yang terverifikasi di kode saat ini:

1. `PageScripts.collectTextScript` berhenti di **80 blok / 8.000 karakter**
   (`PageScripts.kt:54`), jadi blok setelah itu tidak pernah dikumpulkan.
2. Selector teks terbatas (`h1–h6,p,li,blockquote,figcaption,td,th,dt,dd`
   ditambah daun `div/span`); teks di `a`, `button`, `label`, `summary`,
   dan teks langsung pada elemen bercampur anak bisa terlewat.
3. Penerapan hasil teks ke halaman hanya berjalan saat panel terbuka
   (`BrowserScreen.kt:413–422`, syarat `showPageTranslator`).
4. Panel setinggi 460dp menutupi halaman, dan hasil justru ditampilkan
   ulang sebagai daftar di panel (`PageTranslatorPanel.kt:218–227`),
   termasuk preview gambar satu-per-satu (`ComicOverlay` di panel).
5. Belum ada mode otomatis; mode Semua pun menuntut tombol terpisah
   untuk teks dan gambar.

## Tujuan

- Satu switch **Otomatis** di panel.
- Satu tombol utama **Terjemahkan**; saat ditekan, hasil langsung terlihat
  **di halaman** (teks tertimpa in-place, gambar tertutup overlay) untuk
  mode aktif (Teks/Gambar/Semua).
- Panel menciut menjadi bar status kecil saat terjemahan berjalan/selesai,
  supaya halaman terlihat; hasil tidak lagi ditampilkan sebagai daftar
  di dalam panel.
- Semua blok teks halaman ikut dikumpulkan (paging), bukan berhenti di 80.

## Bukan tujuan (di luar cakupan)

- Terjemah otomatis pada **setiap** navigasi/pemuatan halaman tanpa membuka
  panel (pendekatan terpisah yang ditolak pengguna untuk sekarang).
- Menerjemahkan atribut (`placeholder`, `aria-label`, `title`, `alt`) dan
  teks di dalam canvas; tetap di luar cakupan v23.
- Mengubah translator manual (pilih gambar dari galeri) dan prompt AI.

## Pendekatan yang dipertimbangkan

1. **Panel ringkas + in-place (DIPILIH pengguna).** Switch Otomatis +
   satu tombol Terjemahkan di panel; hasil diterapkan langsung di halaman
   per batch; panel menciut jadi bar status; daftar hasil & preview gambar
   di panel dihapus; pengumpulan teks dibuat paging sampai habis.
   - Untung: sesuai permintaan; halaman terlihat selama proses; progres
     per batch tetap terlihat di bar kecil.
   - Harga: perubahan UI signifikan; beberapa test UI lama harus ditulis
     ulang (bukan sekadar ditambah).
2. **Perbaikan minimal.** Panel dan daftar hasil tetap ada, panel auto-ciut
   setelah selesai, batas 80 dinaikkan, switch auto-jalan saat panel dibuka.
   - Ditolak: hasil tetap terasa "di popup", sesuai keluhan pengguna.
3. **Auto-translate setiap halaman dimuat (global persisten).**
   - Ditolak untuk sekarang: memanggil AI di setiap halaman (biaya,
     baterai, halaman yang tidak selalu ingin diterjemahkan) dan perlu
     guard khusus SPA/mutasi DOM. Bisa menjadi fase lanjutan.

## Keputusan desain (pilihan pengguna + keputusan builder)

### Switch Otomatis

- Baris switch di panel dengan tag `page-translator-auto-toggle`, label
  "Otomatis". Callback panel baru: `onAutoToggleChange: (Boolean) -> Unit`.
- Nilai **dipersistenkan** di `BrowserSettings.autoTranslatePages`
  (default `false`, encode/decode di `AppSettingsStore`), dibaca controller
  saat `openPanel()` (flag tidak ikut ter-reset seperti state lain) dan
  ditulis saat switch diubah.
- Switch ON berarti: langsung jalankan terjemahan untuk mode aktif
  (Teks, Gambar, atau Semua) — termasuk saat panel dibuka, saat mode
  diganti, dan saat switch dinyalakan. Switch OFF: hanya tombol
  Terjemahkan yang menjalankan.
- Otomatis **tidak** berjalan pada navigasi/hal­aman baru tanpa panel
  dibuka (sesuai pilihan pendekatan 1, bukan 3).
- Guard: tidak menjalankan apa pun jika blok/gambar kosong atau batch
  teks/gambar sedang berjalan (state `isLoading`/`imageBatchRunning`).

### Satu tombol Terjemahkan

- Tag tetap `page-translator-translate`; label mengikuti mode:
  "Terjemahkan Teks" / "Terjemahkan Gambar" / "Terjemahkan Semua".
- Mode Teks → `translateText()`. Mode Gambar → batch gambar dengan cakupan
  dari toggle Hanya Terlihat yang sudah ada (`page-translator-image-visible-toggle`
  tetap dipertahankan). Mode Semua → teks dan gambar (gambar sesuai toggle).
- Tombol lama `page-translator-image-translate-visible` dan
  `page-translator-image-translate-all` dihapus dari panel (test terkait
  diperbarui). Tombol Batal batch (`page-translator-image-cancel`), progres
  teks (`page-translator-text-progress`), progres gambar
  (`page-translator-image-progress`), dan error (`page-translator-error`)
  tetap ada.

### Hasil langsung di halaman, panel menciut

- Panel punya dua bentuk: terurai (penuh, untuk memilih mode/tema/zoom)
  dan mini (bar status kecil, tag `page-translator-mini-bar`) berisi teks
  status/progres, tombol Batal (saat batch gambar berjalan), tombol
  **Kembalikan teks asli** (`page-translator-restore`, sekarang juga tampil
  untuk hasil gambar DONE), serta tombol untuk menguraikan kembali.
- Panel otomatis beralih ke bentuk mini segera setelah Terjemahkan
  (manual atau otomatis) dimulai. State `panelCollapsed` hidup di UI
  `BrowserScreen`/`PageTranslatorPanel`, bukan di controller terjemahan.
- **Dihapus dari panel:** daftar pasangan teks
  (`page-translator-result`), daftar teks hasil gambar
  (`page-translator-image-result`), preview `ComicOverlay` di panel, dan
  daftar tombol per gambar. Ringkasan gambar cukup berupa hitungan
  selesai/gagal pada bar status.
- Penerapan ke halaman tidak lagi mensyaratkan panel terbuka:
  `LaunchedEffect` teks di `BrowserScreen` kehilangan syarat
  `showPageTranslator`; hasil per batch tetap diterapkan segera
  (`applied=false` tiap update). Menutup panel di tengah jalan tidak
  membatalkan terjemahan teks yang sedang berjalan; navigasi/ganti tab
  tetap membatalkan lewat jalur yang ada (`openPanel()`).
- Restore menjalankan `restoreTextScript` + `removeImageOverlayScript`
  dan mereset hasil gambar, seperti sekarang.

### Pengumpulan teks lengkap (paging)

- `PageScripts` mendapat fungsi paging, misalnya
  `collectTextBatchScript(offset: Int)` (nama final mengikuti pola repo):
  berjalan deterministik atas daftar kandidat yang sama setiap panggilan,
  melewati elemen yang sudah bertanda `data-kb-tr`, dan mengambil batch
  berikutnya (tetap 80 per panggilan agar JS ringan).
- `id` pada `data-kb-tr` adalah indeks global sesuai urutan dokumen, bukan
  indeks lokal per batch, agar cocok dengan blok yang disimpan controller.
- `BrowserScreen.collectPageText` memanggil batch berikutnya berurutan
  sampai batch kosong (dengan batas pengaman total blok, misalnya 2.000),
  lalu menyerahkan seluruh blok ke controller dalam satu `onTextBlocks`.
  Alur halaman teks polos (`preparePlainTextScript`) tidak berubah.
- Selector diperluas ke `a,button,label,summary,legend` (selain yang sudah
  ada), tetap: elemen terlihat saja, skip `script/style/noscript/textarea/
  pre/code`, skip isi `#kb-tr-overlay-root` dan `#kb-reader`, dedupe
  ancestor/descendant seperti sekarang.

### Controller

- Tambah state `autoTranslate: Boolean` dan `setAutoTranslate(on: Boolean)`
  pada `PageTranslationController`; `setAutoTranslate` sekalian menyimpan
  ke `BrowserSettings` lewat `AppSettingsStore` yang sudah diinjeksi.
- `openPanel()` mempertahankan flag `autoTranslate` dari settings.
- Tidak ada perubahan pada batching teks (40 blok/3.500 karakter lewat
  `PageTextChunker`), cache, slicing gambar, timeout 8 detik, dan
  fallback hotlink — semua itu sudah bekerja dan tetap dipakai jalur baru.

## Batasan keras yang tetap berlaku

- Semua label/error UI dalam Bahasa Indonesia; rahasia tidak pernah di-log.
- Tanpa dependensi baru; tanpa NDK/native; test lama selain yang memang
  berubah perilaku harus tetap hijau.
- Tag test yang dipertahankan: `page-translator-panel`, `-close`, `-mode-*`,
  `-translate`, `-restore`, `-error`, `-loading`, `-text-progress`,
  `-image-progress`, `-image-cancel`, `-image-visible-toggle`,
  `-image-count`, chip `.txt`, `txt-theme-*`, `txt-zoom-*`.
  Tag yang berubah/hilang disengaja: `page-translator-result`,
  `page-translator-image-result`, `page-translator-image-translate-visible`,
  `page-translator-image-translate-all`, `page-translator-image-$index`.
  Tag baru: `page-translator-auto-toggle`, `page-translator-mini-bar`.

## Dampak ke test yang ada (akan ditulis ulang, bukan dihapus diam-diam)

- `PageTranslatorPanelTest`: test yang mengharapkan daftar pasangan dan
  preview gambar di panel diganti dengan test mini-bar, switch otomatis
  (callback + auto-run), dan tidak-adanya daftar hasil.
- `PageScriptsTest`: test token paging script baru + selector baru.
- `PageTranslationControllerTest`: test `autoTranslate` (default dari
  settings, persist saat diubah, selamat dari `openPanel()`), progres
  dan sebagian hasil tetap seperti sebelumnya.
- `AppSettingsStore`/settings test: round-trip `autoTranslatePages`.
- Test panel terurai untuk tema `.txt` tidak berubah perilakunya.

## Yang diserahkan ke builder

- Nama persis fungsi paging JS dan bentuk JSON-nya.
- Cara state `panelCollapsed` dibagikan antara `BrowserScreen` dan panel.
- Batas pengaman total blok paging dan teks status mini-bar.
