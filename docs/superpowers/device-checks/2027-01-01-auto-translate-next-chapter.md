# Device check — auto-translate chapter berikutnya

Tanggal: 2027-01-01
APK: `app/build/outputs/apk/debug/app-debug.apk` (build `:app:assembleDebug` sukses, unit test 647/647 lulus)
Perangkat: Android nyata dengan WebView (bukan emulator), koneksi internet + API AI valid (model vision untuk mode Semua/Gambar).

Centang tiap baris setelah terlihat langsung di perangkat. Catat URL uji dan hasil singkat bila ada yang gagal.

## Persiapan

- [ ] Pasang APK debug, isi Pengaturan > AI (URL, API key, model), lalu nyalakan **Otomatis** dengan mode **Teks** atau **Semua** di halaman chapter yang didukung.
- [ ] Siapkan situs uji: (a) chapter berikutnya lewat tautan/redirect penuh, (b) pembaca SPA/PJAX yang mengganti isi tanpa reload, (c) halaman dengan paragraf yang muncul belakangan (lazy/scroll), (d) halaman dengan jam/tanggal/counter, (e) file `.txt` lokal / `content://`.
- [ ] Buka panel terjemahan terurai untuk memantau baris diagnostik `page-translator-scan-summary` (`N blok • N batch • N gagal`) dan tombol **Pindai Ulang Sisa**.

## Skenario wajib

### 1. Chapter berikutnya — reload penuh
- [ ] Dari chapter 1 klik tautan chapter 2 (navigasi halaman penuh / redirect). Setelah DOM tenang, teks chapter 2 otomatis diterjemahkan tanpa menekan tombol.
- [ ] Panel menunjukkan jumlah blok dan batch chapter 2 (bukan angka chapter 1); tidak ada teks chapter 1 yang menempel di chapter 2.
- [ ] Kembali ke chapter 1 (navigasi baru): chapter 1 diterjemahkan ulang; header/navigasi yang sama dapat memakai cache (tanpa panggilan AI berulang untuk blok identik).

### 2. SPA / AJAX / PJAX
- [ ] Di pembaca SPA/PJAX, klik "next chapter" yang hanya mengganti konten dan `history.pushState`. Dalam ±1 detik setelah konten baru tenang, teks baru ikut diterjemahkan otomatis (observer/probe atau `doUpdateVisitedHistory`).
- [ ] Pindah rute bolak-balik beberapa kali tidak menggandakan blok atau memicu terjemahan ganda pada blok yang sama.
- [ ] Jika rute hanya berubah di fragmen (`#komentar`, anchor dalam halaman), tidak terjadi scan ulang penuh; jika isi chapter berganti lewat hash-route, perubahan tetap tertangkap lewat swap konten/observer.

### 3. Swap konten di URL yang sama
- [ ] Di halaman yang mengganti isi chapter tanpa mengubah URL (mis. tombol "next" yang menimpa DOM di URL sama), setelah konten baru masuk terdeteksi swap (≥50% id terapan hilang), pipeline mereset dan scan penuh berjalan otomatis.
- [ ] Hasil terjemahan baru tampil untuk konten baru; tidak ada sisa terjemahan chapter lama.

### 4. Back / Forward (bfcache dan dokumen baru)
- [ ] Back ke chapter yang masih di bfcache (marker `hasText`/`hasImage` lengkap di dokumen sama): hasil terjemahan tetap utuh dan tidak ada scan ulang/panggilan AI baru.
- [ ] Back/Forward ke dokumen yang dimuat ulang segar (token dokumen berubah atau marker kosong): scan penuh berjalan dan terjemahan terisi kembali (dari cache bila sama).
- [ ] Reload manual (tombol refresh / pull-to-refresh) selalu memulai load baru dan scan penuh.

### 5. Paragraf terlambat / konten bertahap
- [ ] Di halaman dengan teks yang muncul setelah beberapa detik atau saat di-scroll, paragraf baru ikut diterjemahkan otomatis (pass pasca-load +1,5 dtk/+3,5 dtk, observer mutation/scroll, atau probe 800 ms).
- [ ] Panel memperlihatkan penambahan batch tanpa mengulang batch lama: mis. `3/3` menjadi `5/5`; jumlah permintaan AI hanya untuk chunk baru (chunk lama tidak dikirim ulang; teks identik memakai cache/dedupe).
- [ ] Blok `data-kb-tr` yang sudah selesai tidak diterjemahkan ulang; node yang berubah karena auto-rescan diulang maksimal 2 kali per load.
- [ ] Konten di dalam `opacity:0` atau `content-visibility:auto` (di luar viewport) tetap terdeteksi dan diterjemahkan; elemen `display:none` yang kemudian ditampilkan tertangkap saat muncul.

### 6. Pindai Ulang Sisa (manual)
- [ ] Tombol **Pindai Ulang Sisa** (tag `page-translator-rescan-remaining`) muncul saat ada blok teks atau Otomatis ON, dan nonaktif saat `isScanningText`.
- [ ] Klik tombol pada chapter yang sebagian teksnya belum terjemahan (mis. konten baru muncul tanpa observer, atau teks di area yang dikecualikan auto-scope seperti komentar/footer): sisa teks ikut diterjemahkan, termasuk yang berada di kontainer chrome.
- [ ] Mode Otomatis OFF: klik manual tetap menambahkan blok dan menjalankan terjemahan untuk sisa teks.
- [ ] Setelah **Kembalikan Asli**, menekan **Pindai Ulang Sisa** membersihkan flag restore, menjalankan load + scan penuh dari DOM asli, dan terjemahan terisi lagi (dari cache bila sama).

### 7. Terjemahkan Ulang Semua
- [ ] Tombol **Terjemahkan Ulang Semua** (tag `page-translator-retranslate`) mengembalikan DOM ke asli lalu scan penuh dan menerjemahkan ulang semua teks dengan melewati cache (bypass cache).
- [ ] Permintaan AI baru terlihat untuk chunk yang sebelumnya sudah ada di cache; `Cache`/hitungan permintaan di panel bertambah sesuai.
- [ ] Tidak ada duplikasi blok setelah selesai.

### 8. Ulangi Gagal
- [ ] Buat kegagalan sementara (mis. matikan jaringan di tengah batch atau API key salah sementara) sehingga panel menampilkan `failedChunks > 0` dan tombol **Ulangi Gagal** (tag `page-translator-retry-failed`).
- [ ] Chunk setelah chunk yang gagal tetap diproses sampai selesai (antrean tidak berhenti di kegagalan pertama).
- [ ] Pulihkan jaringan/API lalu klik **Ulangi Gagal**: hanya chunk yang gagal dikirim ulang; chunk yang sudah selesai tidak dikirim ulang; tombol hilang setelah `failedChunks` kembali 0.

### 9. Kembalikan Asli menghentikan rescan
- [ ] Setelah **Kembalikan Asli**, DOM kembali ke teks asli, observer/probe berhenti, dan tidak ada scan/panggilan AI otomatis berikutnya di halaman yang sama (termasuk saat scroll atau mutasi DOM ringan).
- [ ] Navigasi ke chapter berikutnya tetap memulai load baru dan auto-translate berjalan normal.
- [ ] Menyalakan ulang Otomatis di halaman yang sama (setelah restore) memicu load + scan penuh dan menerjemahkan kembali.

### 10. Halaman ticker/jam tidak memicu loop AI
- [ ] Di halaman yang memiliki jam berjalan, tanggal, waktu relatif ("5 menit lalu"), counter views, atau angka+satuan ("1,2 rb", "10K"): teks ticker tidak diterjemahkan dan tidak ada scan/permintaan AI berulang saat nilainya berubah.
- [ ] Teks normal di halaman yang sama tetap diterjemahkan; teks angka/URL/email tetap ditolak filter.

### 11. `content://` dan `.txt` tidak terpengaruh
- [ ] Membuka file `.txt` lokal atau `content://` menampilkan mode pembaca teks seperti sebelumnya (chip `.txt`/Halaman teks, tema, zoom).
- [ ] Tidak ada observer/rescan, tombol **Pindai Ulang Sisa** tidak muncul, dan tidak ada scan DOM yang berjalan untuk halaman `.txt`.
- [ ] Terjemahan teks polos dan pengaturan tampilan tetap berfungsi.

### 12. Ganti model AI langsung berlaku dan bertahan
- [ ] Saat antrean teks sedang berjalan (atau setelah chapter selesai), buka Pengaturan > AI, ganti model (mis. ke `glm-5.3`), simpan. Chunk berikutnya pada halaman yang sama langsung memakai model baru tanpa restart aplikasi; chunk yang sudah selesai tetap memakai hasil lamanya.
- [ ] Banner/panel AI mengikuti status terbaru (`aiConfigured` berubah setelah API key diisi) tanpa membuat ulang sesi.
- [ ] Setelah mengganti model, ubah setting lain (mis. tema atau mode) lalu buka lagi Pengaturan > AI: model baru tetap tersimpan (tidak kembali ke nilai lama).
- [ ] Daftar model di layar AI Settings dimuat untuk URL/API key yang sedang diedit dan dikosongkan saat URL diubah.

## Catatan hasil

- Perangkat/versi Android/WebView:
- Situs uji:
- Temuan/gagal:
