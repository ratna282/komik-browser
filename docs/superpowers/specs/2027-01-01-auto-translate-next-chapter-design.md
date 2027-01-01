# Auto-Translate Next Chapter — Desain Lengkap (Scan Teks Tuntas & Append Batch)

Tanggal: 2027-01-01
Proyek: Komik Browser (`C:\Users\RafiRamadhan\ApkProjects\komik-browser`)
Branch: `feature/android-browser-komik`
Sumber ide: `gemini-code-1798783059953.txt` (rencana 7 task) + keputusan brainstorming.

## 1. Maksud dan Kenapa

Saat pengguna berpindah ke chapter berikutnya (klik Next Chapter, swipe, URL berubah,
reload, Back/Forward, atau konten diganti via AJAX di URL yang sama), auto-translate
harus memindai **seluruh** teks chapter — bukan hanya batch awal — dan paragraf yang
baru muncul belakangan harus **menyambung antrean batch** (`3/3` → `5/5`) tanpa
mengulang atau menerjemahkan ulang batch yang sudah selesai.

Pengguna saat ini harus refresh manual lalu menekan terjemahkan ulang ketika chapter
hanya terbaca sebagian. Tujuan desain ini adalah menghapus kebutuhan itu.

## 2. Tujuan, Non-Tujuan, Anti-Tujuan

**Tujuan**
- Scan teks 100% tuntas untuk chapter baru di semua jalur navigasi di atas.
- Konten yang muncul bertahap (AJAX, lazy-render, fade-in, scroll) menambah batch
  secara inkremental; batch lama tidak dikirim ulang ke AI.
- Aksi pemulihan 1 ketuk: "Pindai Ulang Sisa", "Terjemahkan Ulang Semua", "Ulangi Gagal".
- Diagnostik ringan yang membedakan "3/3 terscan" vs "5 batch terscan tapi berhenti di 3".
- Tidak ada loop request AI pada halaman dengan jam/ticker/iklan beranimasi.

**Non-tujuan**
- Tidak mengubah mode Gambar (overlay, slicer, vision) dan tidak mengubah alur `.txt`.
- Tidak menambah dependensi baru; tetap WebView + Kotlin + Compose yang ada.
- Tidak memperbaiki situs yang memblokir WebView atau memuat teks di dalam canvas.

**Anti-tujuan**
- Menghabiskan kuota AI karena memindai footer, komentar, rekomendasi, atau ticker.
- Mengulang terjemahan blok yang sudah selesai setiap kali rescan.
- Memperlambat pembukaan halaman lebih dari ~3 detik karena menunggu DOM.
- Mengirim sinyal yang tidak perlu ke halaman (bridge JS baru yang membuka permukaan serang).

## 3. Batasan

- Kotlin + Compose/Material 3, Rust core tidak tersentuh, minSdk 26.
- UI dan error berbahasa Indonesia; pertahankan `Modifier.testTag(...)` yang ada;
  tag baru ditambahkan, bukan mengganti yang lama.
- Semua pekerjaan teks berjalan di `viewModelScope` / sesi per-tab yang sudah ada
  (`TabTranslationSession`); pindah tab, buka menu, atau buka panel tidak boleh
  membatalkan `textJob`.
- Tidak ada perangkat Android/emulator di mesin lokal: verifikasi lokal = unit test +
  Robolectric; perilaku WebView nyata (SPA, bfcache, `content-visibility`,
  `MutationObserver`) hanya bisa diverifikasi lewat checklist perangkat.
- Tidak ada commit file log di root repo.

## 4. Pendekatan dan Keputusan

### 4.1 Cakupan rescan otomatis (dipilih: A)

- **A (dipilih):** rescan otomatis hanya aktif saat Otomatis ON di mode yang mencakup
  Teks, pada tab aktif, dan **melewati** selector umum (`footer`, `nav`,
  `[role=navigation]`, `[role=contentinfo]`, komentar, rekomendasi, sidebar) serta teks
  angka/jam. Teks di luar itu (mis. spoiler/expand) diambil lewat tombol manual
  "Pindai Ulang Sisa" yang tidak memakai daftar kecualian.
- B: hanya memindai kontainer teks terbesar — lebih hemat tapi rapuh antar situs.
- C: pindai semua teks terlihat — paling sederhana, risiko token paling tinggi.

Alasan memilih A: biaya token terlindungi tanpa mengorbankan paragraf chapter yang
berada di kontainer tak lazim (scan awal dan scan manual tetap tanpa kecualian).

### 4.2 Sinyal JS → Kotlin untuk observer (dipilih: polling probe)

- **Dipilih:** `MutationObserver` + listener scroll di JS hanya menyalakan flag
  (`window.__kbTrDirty = true`, di-throttle 800–1000 ms). Loop Kotlin ringan per tab
  aktif (tiap 800 ms) memanggil `textRescanProbeScript()` yang mengembalikan
  `{dirty, href}`. Hanya bila `dirty` atau `href` berubah, Kotlin menjalankan pass scan.
- Ditolak: `addJavascriptInterface` bridge — menambah permukaan serang dan jalur
  lifecycle baru, padahal pola loop + observer JS sudah dipakai untuk gambar dinamis
  (`dynamicImageObserverScript` + loop 1200 ms).
- Efek samping menguntungkan: probe membawa `location.href`, jadi perubahan URL SPA
  yang lolos dari `doUpdateVisitedHistory` tetap terdeteksi saat loop berjalan.

### 4.3 Identitas blok (dipilih: id monotonik = indeks daftar blok)

- **Dipilih:** pertahankan `data-kb-tr="<id>"` sebagai satu-satunya id; id monotonik
  global per dokumen (`window.__kbTrNextId`), tidak pernah dipakai ulang. `applyTranslationsScript`
  tetap mencocokkan `translations[id]`, dan controller menyimpan blok berindeks `id`
  (indeks array Kotlin == id JS). Karena setiap id baru dikembalikan tepat sekali oleh
  pass yang membuatnya dan berurutan, indeks tetap padat.
- Ditolak: id opaque (UUID/hash) + map di Kotlin — lebih tahan terhadap reset, tapi
  memaksa rombak `applyTranslationsScript`, `filled` array, dan semua test apply tanpa
  manfaat nyata karena reset penuh selalu diikuti scan ulang dari id 0.
- Aturan keras: `reset=true` hanya untuk dokumen baru / "Terjemahkan Ulang Semua";
  rescan inkremental selalu `reset=false` sehingga id lama tidak bergeser.
- Atribut UI (`includeAttrs`) dan judul (`includeTitle`) memakai kolam id yang sama,
  jadi blok atribut/judul **ikut dikembalikan di `newBlocks`** (dengan `id` dan teksnya)
  dan ikut dihitung dalam budget 80 node / 8.000 karakter per panggilan. Dengan begitu
  id di `newBlocks` selalu berurutan dan indeks Kotlin tetap sama dengan id JS.
- Bila Kotlin menolak sebuah pass (id tidak berurutan, generation basi, atau
  `restoredForCurrentLoad`), pass itu tidak boleh dibiarkan membuat DOM dan controller
  tidak sinkron: Kotlin menjadwalkan satu `beginLoad` + scan `reset=true` penuh (yang
  membuka semua pembungkus `data-kb-tr` dari pass ditolak) — kecuali bila penolakan
  karena `restoredForCurrentLoad`, yang berarti rescan memang harus berhenti.

## 5. Desain

### 5.1 Kontrak penanda DOM (`PageScripts.kt`)

Setiap text node yang diterjemahkan dibungkus `<span data-kb-tr="id" data-kb-tr-state="queued">`
dengan properti JS `__kbTrWrapped`, `__kbTrOriginalText`. Tambahan state global:

- `window.__kbTrApplied` — map `id → teks terjemahan yang terakhir ditulis`.
- `window.__kbTrAutoRetryCount` — map **teks asli ternormalisasi → berapa kali node itu
  diterjemahkan ulang oleh auto-rescan** (guard ticker, maks 2 auto per load). Kunci
  memakai teks, bukan id, karena node dirty dibungkus ulang dengan id baru; hitungan
  ikut terbawa melewati rewrap. `applyTranslationsScript` menaikkan hitungan untuk teks
  asli node (dari `__kbTrOriginalText`), bukan untuk id.
- `window.__kbTrApplying` — true selama `applyTranslationsScript` menulis DOM.
- `window.__kbTrDocToken` — token acak per dokumen yang dipasang saat script pertama
  kali jalan; dipakai probe untuk membedakan dokumen baru (token hilang) dari SPA di
  dokumen yang sama.
- `window.__kbTrOriginal`, `__kbTrDedupe`, `__kbTrNextId` — seperti sekarang.

Script yang berubah / baru:

1. `scanTextScript(reset, includeAttrs, includeTitle, autoScope) -> JSON`
   Menggantikan `collectTextScript`. Payload:
   `{"newBlocks":[{"id":12,"text":"..."}],"stats":{"scanned":n,"skipped":{"hidden":n,"alreadyDone":n,"nonText":n,"tooShort":n,"excludedTag":n,"excludedChrome":n,"limitReached":n},"dirty":n,"replaced":n,"href":"..."},"more":true|false}`
   - `reset=true`: unwrap semua span kembali ke text node asli, pulihkan atribut/title,
     kosongkan semua map + `nextId=0`, lalu walk penuh. (Perilaku sama seperti reset sekarang.)
   - `reset=false` (inkremental): walk DOM; node tanpa pembungkus → bungkus dengan id baru;
     node ber-state `done` yang `textContent`-nya ≠ `__kbTrApplied[id]` → **dirty**:
     lepaskan pembungkus lama, bungkus ulang dengan id baru, masukkan ke `newBlocks`.
     Bila teks barunya lolos filter ticker dan `__kbTrAutoRetryCount[teks] >= 2`, node
     tidak dibungkus ulang (dibiarkan apa adanya) — kecuali pass manual yang mengabaikan
     batas ini (dan mereset hitungannya). Node yang sudah `data-kb-tr` dilewati. Dedupe
     teks (`__kbTrDedupe`) tetap: teks identik dengan id lama tidak dikembalikan lagi;
     teks terjemahannya otomatis menempel saat `applyTranslationsScript` berikutnya
     dijalankan.
   - `autoScope=true`: lewati elemen yang cocok daftar kecualian (lihat 5.4). Filter
     teks ticker (jam, tanggal, waktu relatif, counter) berlaku **di semua mode scan**
     termasuk manual; `autoScope` hanya mengatur daftar selector chrome. Teks
     angka/URL/email tetap ditolak `isTranslatable`.
   - Batas per panggilan tetap 80 node / 8.000 karakter (melindungi bridge Android–JS);
     `more=true` bila budget habis dan masih ada kandidat → Kotlin memanggil lagi.
     Tidak ada batas keras lintas panggilan (konstanta `MAX_COLLECTED_TEXT_BLOCKS`
     dihapus; pengaman loop: maks 200 panggilan per pass).
   - Walk tetap masuk iframe same-origin dan open Shadow DOM; hanya membungkus text node
     sehingga `<a>`, `<b>`, `<i>`, `<br>` tidak rusak.
2. `applyTranslationsScript(translations: List<String?>) -> Boolean`
   Signature dan arti indeks tidak berubah. Tambahan: set `window.__kbTrApplying=true`
   di awal dan `false` di `finally`; untuk setiap span yang ditulis, isi
   `__kbTrApplied[id]=teks`, naikkan `__kbTrAutoRetryCount[teks asli ternormalisasi]`,
   set `data-kb-tr-state="done"` (scan manual mereset hitungan ini sebelum append).
   Atribut/title mengikuti `__kbTrAttrMap`/`__kbTrTitleId` seperti sekarang.
3. `restoreTextScript()` — seperti sekarang, ditambah membersihkan `__kbTrApplied`,
   `__kbTrAutoRetryCount`, `__kbTrApplying`, `__kbTrDirty`, dan memanggil cleanup observer teks.
4. `domSignatureScript()` — probe DOM-settle: `{href, token, ready, candidates, textLen}`
   dihitung dari elemen kandidat (`h1..h6,p,li,blockquote,figcaption,td,th,dt,dd,a,button,label,summary,legend`)
   yang belum ber-`data-kb-tr`, tidak di overlay/reader. `candidates` = jumlah elemen
   dengan teks tidak kosong; `textLen` = total panjang teks ternormalisasi; `token` =
   `__kbTrDocToken` atau `null` bila dokumen baru (probe juga memasang token bila belum ada).
5. `domMarkerScript()` — tetap seperti sekarang (`[data-kb-tr]` → hasText, overlay → hasImage).
6. `textRescanObserverScript(throttleMs)` / `removeTextRescanObserverScript()`
   `MutationObserver` pada `document.body` (`childList`, `subtree`, `characterData`;
   array `attributes` tidak perlu) yang mengabaikan target di dalam `#kb-tr-overlay-root`,
   `#kb-reader`, atau saat `__kbTrApplying`. Listener `scroll` (passive, capture) dan
   `load`. Semua hanya menyetel `window.__kbTrDirty=true` setelah throttle 800 ms
   (scroll 1000 ms). Cleanup disimpan di `window.__kbTextObserverCleanup`.
7. `textRescanProbeScript()` — `{dirty: bool, href: string, token: string|null}`;
   dengan `consume=true` sekaligus mereset flag dirty. `token` dipakai untuk mendeteksi
   dokumen baru (token berbeda/hilang) walau URL sama (reload, restore tab).

Visibilitas (`visible(el)` di scan):
- Mode teks: elemen dianggap layak bila **tidak** ada leluhur (sampai `body`) dengan
  `display:none`, `visibility:hidden|collapse`, atau atribut `hidden`. `opacity:0`,
  `content-visibility:auto`, dan posisi di luar viewport **tidak** menggugurkan.
  `getClientRects().length` tidak lagi menjadi syarat untuk teks.
- Elemen `display:none` eksplisit tetap dilewati; jika nanti muncul saat dibuka/di-scroll,
  observer/rescan menangkapnya.
- Tag yang selalu dilewati: `SCRIPT, STYLE, NOSCRIPT, TEMPLATE, TEXTAREA, SVG, PRE, CODE,
  CANVAS, VIDEO, AUDIO`; `#kb-tr-overlay-root`, `#kb-reader`.

### 5.2 Pipeline pemicu (`BrowserScreen.kt` + `AutoTranslateTriggers.kt`)

Semua pass scan memakai satu fungsi inti:
`runTextScan(tabId, view, controller, generation, reset, autoScope, trigger, onDone)`:
loop `scanTextScript` → kumpulkan `newBlocks` + statistik → bila `reset=false`, panggil
`controller.appendScannedBlocks(generation, blocks)`; bila `reset=true`, panggil
`controller.beginLoad(trigger)` dulu lalu append dengan generation baru. Hasil dengan
generation lama dibuang.

Jenis pemicu dan `beginLoad` (naikkan `loadGeneration` + reset antrean teks):

| Pemicu | Deteksi | Aksi |
|---|---|---|
| Reload penuh / navigasi baru | `onPageFinished` (main frame) | `beginLoad`, tunggu DOM-settle, scan `reset=true` |
| SPA / PJAX | `doUpdateVisitedHistory` (debounce 800 ms) **atau** `href` (tanpa fragmen) dari probe/scan berbeda dari URL sesi, token dokumen sama | `beginLoad`, tunggu DOM-settle, scan `reset=true` |
| Back/Forward | `onPageFinished`/`doUpdateVisitedHistory` + `domMarkerScript` | **bfcache** (marker `hasText` lengkap di dokumen yang sama) → `NONE`, DOM sudah terterjemah; **dokumen baru** (token hilang/berubah atau marker kosong) → `beginLoad`, tunggu settle, scan `reset=true`, cache yang mengisi ulang |
| Dokumen baru di URL sama (reload/restore tab) | token dokumen dari probe berubah | `beginLoad`, tunggu settle, scan `reset=true` |
| Swap konten URL sama | `stats.replaced` (lihat 5.3) | `beginLoad`, reset penanda JS, tunggu settle, scan `reset=true` |
| Konten bertahap | DOM-settle timeout, pass +1,5 dtk/+3,5 dtk, observer, scroll | scan inkremental `reset=false`, `autoScope=true` |
| Manual "Pindai Ulang Sisa" | tombol panel | scan inkremental `reset=false`, `autoScope=false`, abaikan batas 2x auto (filter ticker tetap aktif) |
| Manual "Terjemahkan Ulang Semua" | tombol panel | `beginLoad`, reset penanda JS, scan `reset=true`, `autoScope=false`, terjemahkan `bypassCache=true` |

- Pass pasca-load: setelah scan awal selesai dan terjemahan dimulai, dua scan inkremental
  terjadwal +1.500 ms dan +3.500 ms (hanya tab aktif, Otomatis ON, mode mencakup Teks,
  bukan `.txt`, bukan `restoredForCurrentLoad`).
- Loop probe: `LaunchedEffect` per tab aktif selama syarat di atas; tiap 800 ms panggil
  `consume` probe; `href` berubah → perlakuan SPA; `dirty` → satu pass scan. Observer
  dipasang setelah scan awal; dilepas saat tab nonaktif/pindah, restore, Otomatis OFF,
  mode tanpa Teks, reload, atau composable dispose.
- Tab kembali aktif: jalankan satu pass inkremental untuk mengejar perubahan yang
  terlewat saat tab di latar.
- Perbandingan URL untuk deteksi rute memakai URL **tanpa fragmen** (`#...` diabaikan).
  Klik anchor dalam halaman tidak memicu `beginLoad`; pembaca ber-hash-route
  (`#/chapter/2`) yang isinya berganti tetap tertangkap lewat swap konten/observer,
  dan `doUpdateVisitedHistory` tetap menjadi pemicu rute bila WebView melaporkannya.
- Setelah "Kembalikan Asli" (`restoredForCurrentLoad=true`): observer dan pass otomatis
  berhenti. Bila pengguna kemudian menekan "Pindai Ulang Sisa" atau menyalakan lagi
  Otomatis di halaman yang sama, flag dibersihkan dan pipeline menjalankan
  `beginLoad` + scan `reset=true` (DOM sudah asli, cache yang mengisi ulang); chapter
  berikutnya selalu memulai load baru. Tanpa aksi pengguna itu, tidak ada rescan sampai
  navigasi berikutnya.
- `BrowserScreen` tetap memegang WebView; `AppViewModel`/sesi tidak perlu tahu detail
  scan. Controller hanya menerima blok + generation.
- `collectTextInto` lama diganti `runTextScan`; jalur `.txt` (`preparePlainTextScript` →
  `onTextBlocks`) tidak berubah dan tidak ikut observer/rescan.

### 5.3 DOM-settle dan deteksi swap (`translator/TextRescanPolicy.kt`, baru)

Kelas murni (tanpa Android) agar mudah diuji:

- `DomSettleTracker(quietMs = 700, timeoutMs = 3000, pollMs = 150)`:
  `offer(signature, nowMs): SettleResult { WAIT, SCAN }`. Stabil bila `candidates` dan
  `textLen` tidak berubah selama `quietMs`; `SCAN` juga saat `timeoutMs` tercapai atau
  `ready` belum lengkap lewat batas. Kotlin memanggil `domSignatureScript()` tiap `pollMs`.
- `isTickerText(text)` / `isTranslatable` filter tambahan: pola jam (`12:30`, `12.30 PM`),
  tanggal, waktu relatif (`5 menit lalu`), angka+satuan (`1,2 rb`, `3K`), counter views.
- `shouldTreatAsContentSwap(appliedMissing, appliedTotal, newBlocks)`: true bila
  `appliedTotal >= 4 && appliedMissing * 2 >= appliedTotal` (≥50% id yang pernah
  diterapkan sudah hilang dari DOM). `appliedMissing` dihitung di scan JS dengan
  membandingkan kunci `__kbTrApplied` terhadap span yang ada di dokumen.
- `RescanSchedule`: jeda pasca-load `[1500, 3500]` ms, interval probe 800 ms, throttle
  observer 800 ms, throttle scroll 1000 ms.
- Daftar selector chrome (5.4) sebagai konstanta string yang disuntikkan ke script.

### 5.4 Kecualian rescan otomatis (keputusan A)

Hanya berlaku saat `autoScope=true`. Elemen dengan leluhur yang cocok salah satu:

```
footer, nav, [role="navigation"], [role="contentinfo"],
[class*="comment"], [id*="comment"], [class*="komentar"],
[class*="recommend"], [id*="recommend"], [class*="related"],
[class*="sidebar"], [class*="widget"], [class*="ads"], [class*="advert"]
```

- Tidak berlaku untuk scan awal dan "Pindai Ulang Sisa" (`autoScope=false`) supaya
  chapter yang kebetulan berada di kontainer ber-class aneh tetap terbaca.
- Teks ticker/angka/jam ditolak oleh filter teks di semua mode scan (termasuk manual).
- Guard per node: node `done` yang berubah karena auto-rescan hanya diterjemahkan ulang
  maksimal **2 kali per load**, dihitung per teks asli ternormalisasi
  (`__kbTrAutoRetryCount`) sehingga tetap berlaku walau node dibungkus ulang dengan id
  baru; setelah itu perubahan diabaikan sampai "Terjemahkan Ulang Semua" / "Pindai
  Ulang Sisa" manual (yang mereset hitungan) / chapter baru.

### 5.5 Antrean append & versi (`PageTranslationController.kt`)

Model antrean per controller (satu per tab):

- `loadGeneration: Int` — naik hanya di `beginLoad(trigger)`: batalkan worker teks
  (`textVersion++`), kosongkan `textBlocks`, `translations`, antrean, `failedChunks`,
  `restoredForCurrentLoad=false`, reset diagnostik. Mode/pengaturan/tabPaused tetap.
- `textBlocks: List<String>` — indeks == id JS.
- `translationsById: MutableMap<Int, String>` — hasil terjemahan semua blok.
- `chunks: List<QueuedChunk>` dengan status `PENDING | IN_FLIGHT | DONE | FAILED` dan
  `TextChunk` (indeks, blok, konteks). `progressTotal = chunks.size`,
  `progressChunk = jumlah DONE` (termasuk chunk yang terpenuhi cache),
  `failedChunks = jumlah FAILED`.

Operasi:

- `appendScannedBlocks(generation: Int, blocks: List<ScannedTextBlock>): Int`
  - Tolak (return 0) bila `generation != loadGeneration`, `tabPaused`, atau
    `restoredForCurrentLoad`.
  - Tambahkan teks ke `textBlocks` (id berurutan; bila ada celah, tolak pass sebagai
    tidak valid). Pecah blok **baru** dengan `PageTextChunker` (40 blok / 3.500 karakter,
    konteks 2 baris dari chunk sebelumnya). Untuk tiap chunk, blok yang ada di cache
    langsung diisi (`translationsById`), blok yang belum diantrikan ke AI; chunk yang
    semua bloknya cache-hit langsung `DONE`.
  - Tambahkan chunk ke ekor antrean; `progressTotal` otomatis naik (`3` → `5`).
  - Bila worker teks tidak aktif, jalankan worker.
  - Kembalikan jumlah blok yang ditambahkan.
- `beginLoad(trigger)` — dipanggil sebelum scan `reset=true`; mengembalikan generation baru.
- `translateText(bypassCache)` (tombol terjemahkan / nonton teks penuh) tetap ada:
  `invalidateText` versi lama diganti `resetTextQueue(bypassCache)` yang mengosongkan
  antrean & `translationsById` lalu mengantrikan semua `textBlocks` (cache dihormati
  kecuali `bypassCache`). Perilaku test lama dipertahankan.
- Worker teks (`ensureTextWorker`): selama antrean punya `PENDING`, ambil satu, tandai
  `IN_FLIGHT`, panggil `translateChunkAdaptive` (split JSON rusak yang sudah ada).
  - Sukses: tulis hasil ke `translationsById` + cache, chunk `DONE`, update state
    `translations`, `applied=false` (pemicu apply DOM), `progressChunk`, diagnostik.
  - Gagal setelah retry/split: chunk `FAILED`, `failedChunks++`, `error = pesan terakhir`,
    **lanjut ke chunk berikutnya**. Retry HTTP 429/5xx + `Retry-After` sudah ada di
    `AiClient` dan tetap dipakai; tidak ada retry tambahan di controller.
  - Saat antrean habis: `textJob=null`, `isLoading=false`; bila `failedChunks>0` error
    berisi ringkasan kegagalan, selain itu `error=null`.
- `retryFailedTextChunks()`: ubah chunk `FAILED` → `PENDING` (posisi tetap),
  `failedChunks=0`, `error=null`, jalankan worker. Hanya chunk gagal yang dikirim ulang.
- `restore()`: seperti sekarang (batalkan, `restoredForCurrentLoad=true`), tambah
  mengosongkan antrean & status. Append dari rescan ditolak selama flag true.
- Append **tidak** menaikkan `loadGeneration` maupun membatalkan chunk `IN_FLIGHT`;
  ini kunci agar Batch 1–3 tidak menjadi stale saat Batch 4–5 masuk.

State `PageTranslationState` tambahan: `failedChunks: Int = 0`,
`isScanningText: Boolean = false`, `scanDiagnostics: ScanDiagnostics? = null`,
`totalBlocks: Int` (bisa `textBlocks.size`). `textWarnings` dipertahankan artinya
(jumlah chunk gagal) untuk kompatibilitas test/UI lama.

### 5.6 Diagnostik (`ScanDiagnostics` di `TranslationModels.kt`)

Data class ringan yang disimpan di state (bukan log Android agar aman di JUnit murni):

```
ScanDiagnostics(
  url, loadGeneration,
  lastTrigger: ScanTrigger,   // PAGE_FINISHED, SPA_ROUTE, DOM_SETTLE, MUTATION, SCROLL, MANUAL, RELOAD, TOGGLE_ON, BACK_FORWARD
  scannedNodes, skipped: Map<String, Int>,
  initialChunks, totalChunks, completedChunks, failedChunks,
  stopReason: ScanStopReason? // DONE, CANCELLED, STALE_GENERATION, ERROR, EMPTY_PASS
)
```

- Diperbarui oleh controller saat append/worker selesai; trigger & `skipped` berasal dari
  `stats` hasil scan.
- Ditampilkan di panel terurai sebagai satu baris: `"142 blok • 5 batch • 0 gagal"`
  (tag `page-translator-scan-summary`).

### 5.7 UI panel (`PageTranslatorPanel.kt`)

- Mini-bar: status memakai `progressChunk/progressTotal` yang sudah ada; saat
  `isScanningText` dan belum ada batch baru, `miniStatusText` menampilkan
  "Memindai teks baru…". Tombol "Ulangi Gagal" (tag lama `page-translator-retry-failed`)
  muncul bila `failedChunks > 0 || imageProgressFailed > 0`.
- Panel terurai (bagian teks, hanya bila bukan `.txt`):
  - **"Pindai Ulang Sisa"** — tag `page-translator-rescan-remaining`; tersedia saat
    `textBlocks.isNotEmpty()` atau Otomatis ON. Memanggil callback baru
    `onRescanRemaining` (dari BrowserScreen: scan inkremental `autoScope=false`, lalu
    append; worker jalan walau Otomatis OFF).
  - **"Terjemahkan Ulang Semua"** — pertahankan tombol yang ada (tag yang ada dibiarkan);
    handler di BrowserScreen diarahkan ke pipeline reset penuh untuk halaman non-`.txt`.
  - **"Ulangi Gagal"** — di panel terurai memanggil `retryFailedTextChunks()` untuk teks
    dan `retryFailedImages` untuk gambar; hanya yang gagal.
  - Baris diagnostik `page-translator-scan-summary`.
- Callback baru `onRescanRemaining: () -> Unit = {}` ditambahkan ke signature
  `PageTranslatorPanel` dengan default agar test lama tetap kompilasi.

### 5.8 Cache

`TranslationCache` tidak berubah: kunci sudah memuat teks, bahasa target, instruksi
gaya, model, dan `PROMPT_VERSION`. Header/navigasi berulang antar chapter otomatis
cache-hit; chunk yang seluruhnya cache-hit langsung `DONE` tanpa panggilan AI.

## 6. Yang Diserahkan ke Builder

- Urutan implementasi diusulkan mengikuti 7 task rencana sumber (diagnostik →
  DOM-settle/pemicu → paging marker & filter DOM → rescan inkremental & append →
  ketahanan batch/versi → UI → regresi & checklist perangkat), dengan test lebih dulu
  di tiap task sesuai `test-driven-development`.
- Nama fungsi/script pada dokumen ini adalah kontrak yang diusulkan; builder boleh
  menyesuaikan nama selama perilaku dan tag test tetap.
- Nilai ambang (700 ms settle, 800 ms probe/observer, 1000 ms scroll, 1500/3500 ms pass,
  maks 2 auto-retranslate per node, 50% swap, 40 blok/3.500 karakter) sudah final
  kecuali test menunjukkan perlu penyesuaian.
- File yang disentuh: `translator/PageScripts.kt`, `translator/PageTranslationController.kt`,
  `translator/TranslationModels.kt`, `translator/AutoTranslateTriggers.kt`,
  `translator/TextRescanPolicy.kt` (baru), `ui/BrowserScreen.kt`,
  `ui/translator/PageTranslatorPanel.kt`; test: `PageScriptsTest`,
  `PageTranslationControllerTest`, `TranslatorAutoGuardsTest`, `PageTranslatorPanelTest`,
  `TranslationCacheTest`, `TextRescanPolicyTest` (baru).
- Di luar jangkauan builder: checklist perangkat nyata (SPA, bfcache, `content-visibility`,
  animasi fade-in, jam/iklan bergerak, tombol "Kembalikan asli") dicatat sebagai langkah
  manual pengguna setelah CI hijau.
- Wajib ikut dikerjakan: perbaikan setting langsung berlaku (§8) dan lima bug tambahan
  beserta test-nya (§9).

## 7. Verifikasi

- Unit/UI test lokal: `.\gradlew.bat :app:testDebugUnitTest --rerun --console=plain` hijau.
- Skenario wajib di `PageTranslationControllerTest`:
  1. Pass 1: 100 blok → 3 batch; pass 2 saat batch 2 selesai: 65 blok baru → total 5
     batch; Batch 1–3 tidak dipanggil ulang; akhir 165 blok terjemah semua.
  2. Pass 2 tanpa blok baru → 0 panggilan AI.
  3. Ticker berubah berulang → dibatasi (≤2 auto per id), tidak loop.
  4. Chunk 4 gagal → chunk 5 tetap selesai; `failedChunks=1`; "Ulangi Gagal" hanya
     mengirim chunk 4.
  5. Append tidak menaikkan generation / tidak membuat chunk lama stale; hasil scan
     generation lama ditolak; `restore()` menghentikan append.
  6. Chunk cache-hit menaikkan `progressChunk` tanpa panggilan AI.
- `PageScriptsTest`: DOM menyisip di atas saat paging tidak menggeser/mengulang; node
  ditimpa teks chapter baru terdeteksi dirty; `opacity:0` / `content-visibility:auto`
  ikut; `<br><br>` terpecah per text node; guard `__kbTrApplying` mencegah loop; selector
  chrome hanya dilewati saat `autoScope`; ticker ditolak.
- `TranslatorAutoGuardsTest`/`TextRescanPolicyTest`: settle waiter, swap 50%, jadwal pass,
  debounce SPA, guard tab/restore/auto-off.
- `PageTranslatorPanelTest`: tombol/tag baru, baris diagnostik, batch count naik.
- `assembleDebug` hijau; push → CI; checklist perangkat dicatat terpisah.

## 8. Perubahan Setting Langsung Berlaku Tanpa Restart

### 8.1 Masalah yang dilaporkan

Mengganti model AI (mis. `plan` → `glm-5.3`) lalu menyimpan: menu Pengaturan dan
terjemahan masih memakai `plan`; model baru baru terlihat setelah aplikasi ditutup
paksa dan dibuka lagi.

### 8.2 Penyebab (hasil audit kode)

- Ada **dua sumber kebenaran**: `AppViewModel.settings` (snapshot saat ViewModel dibuat,
  hanya diperbarui lewat `AppViewModel.updateSettings`) dan `AppSettingsStore` di
  SharedPreferences.
- `TranslatorController.updateAiSettings` (dipanggil layar AI Settings) menulis `ai`
  langsung ke `settingsStore` tanpa memperbarui `AppViewModel.settings`. Akibatnya:
  - Subtitle di `SettingsScreen` (`settings.ai.model`, "Aktif • plan") dan semua
    turunan `viewModel.settings` tetap menampilkan model lama sampai app dibuka ulang.
  - Perubahan setting berikutnya dari menu Pengaturan memakai
    `viewModel.settings.copy(...)` (salinan dengan model lama) lalu menimpa balik model
    baru di store — *lost update*.
- Sebaliknya `PageTranslationController.updateSettings` (Otomatis, mode, tema reader,
  zoom, visibleOnly, includeUiAttributes, translateTitle, skipLikelyNonComic) menulis
  langsung ke store sehingga `viewModel.settings` basi untuk field-field itu.
- `PageTranslationController` menghitung `aiConfigured`/`nonVisionModel` sekali di
  `initialState()` dan worker menangkap `ai` sekali di awal `translateText`, jadi model
  baru tidak tercermin di banner panel maupun chunk yang sedang berjalan.

### 8.3 Desain perbaikan

1. **`AppSettingsStore` menjadi satu-satunya sumber kebenaran reaktif.**
   - Tambah `private val _state = MutableStateFlow(loadFromStore())`,
     `val state: StateFlow<BrowserSettings> = _state.asStateFlow()`.
   - `load()` mengembalikan `_state.value` (tetap sinkron dengan store karena semua
     penulisan lewat `save`).
   - `save(settings)` menulis ke `KeyValueStore` lalu memperbarui `_state`.
   - Tambah `update(transform: (BrowserSettings) -> BrowserSettings)` yang menerapkan
     transform ke `_state.value` terbaru lalu `save` — tidak pernah ada penulisan
     berbasis salinan basi.
2. **`AppViewModel`**
   - `settings` tetap `mutableStateOf` untuk Compose, tetapi disinkronkan dengan
     `settingsStore.state` (collect di `viewModelScope`), bukan hanya diisi saat init.
   - `updateSettings(transform: (BrowserSettings) -> BrowserSettings)` mendelegasikan ke
     `settingsStore.update(transform)`. Semua pemanggil di `KomikBrowserApp.kt`
     (`viewModel.settings.copy(...)` → `viewModel.updateSettings { it.copy(...) }`)
     diubah; `onSettingsChange` dari BrowserScreen memakai transform.
3. **`TranslatorController`**
   - `updateAiSettings(next)` memakai `settingsStore.update { it.copy(ai = next) }`; tidak
     menulis store sendiri.
   - `state.ai` disinkronkan dari `settingsStore.state` (collect di scope) sehingga layar
     AI Settings selalu dibuka dengan nilai tersimpan terbaru; input yang sedang diedit
     tetap memakai `rememberSaveable`.
4. **`PageTranslationController` (semua sesi tab berbagi `settingsStore`)**
   - Saat init, collect `settingsStore.state` dan perbarui field turunan di state tanpa
     menyentuh hasil/progress: `aiConfigured`, `nonVisionModel`, `autoTranslate`,
     `includeUiAttributes`, `translateTitle`, `skipLikelyNonComic`, `visibleOnly`,
     `readerTheme`, `readerZoom`, `imageConcurrency`; `mode` ikut nilai tersimpan.
   - Fungsi `set*` yang sekarang menulis store tetap ada tetapi memakai
     `settingsStore.update` (sehingga menu utama ikut berubah langsung).
   - Worker teks membaca `settingsStore.state.value.ai` **per chunk**; worker gambar /
     deteksi membaca per slice/gambar. Chunk yang sudah selesai tetap memakai kunci
     cache model lamanya; chunk berikutnya memakai model/bahasa/gaya baru.
   - `restartTranslation`/`beginLoad` tidak membuat ulang controller, jadi perubahan
     setting berlaku di sesi yang sudah ada.
5. **Komponen lain** yang sudah memakai provider `settingsStore.load().ai` (proxy, DNS
   adblock) otomatis mengikuti karena `load()` kini membaca state reaktif.

### 8.4 Test wajib

- `SettingsLiveUpdateTest` (baru) / test yang sesuai:
  1. `translatorController.updateAiSettings(model = "glm-5.3")` →
     `viewModel.settings.ai.model`, `settingsStore.state.value.ai.model`, dan
     `SettingsScreen` subtitle langsung "Aktif • glm-5.3" tanpa membuat ulang ViewModel.
  2. Setelah ganti model, ubah setting lain (mis. tema) → model tetap `glm-5.3`
     (regresi lost-update).
  3. `PageTranslationController` dengan fake gateway: antrean 2 chunk berjalan, model
     diubah setelah chunk 1 → chunk 2 dikirim dengan model baru; `aiConfigured` berubah
     `false → true` setelah API key diisi tanpa membuat controller baru.
  4. `PageTranslationController.setAutoTranslate(true)` / `setMode(...)` terlihat di
     `viewModel.settings` / `settingsStore.state` segera.
  5. Layar AI Settings dibuka ulang setelah simpan menampilkan model baru (UI test).
- File yang disentuh: `settings/AppSettingsStore.kt`, `translator/TranslatorController.kt`,
  `translator/PageTranslationController.kt`, `ui/AppViewModel.kt`,
  `ui/KomikBrowserApp.kt`, `ui/SettingsScreen.kt` (bila perlu), test terkait.

## 9. Bug Lain dari Audit Systematic Debugging

Audit Phase 1–2 (baca alur, telusuri asal nilai, bandingkan jalur yang bekerja)
menemukan lima bug tambahan. Semuanya nyata di kode sekarang dan perbaikannya
dimasukkan ke rencana yang sama.

### 9.1 Cache terjemahan tidak pernah aktif di aplikasi

- **Bukti:** `TranslationCache` hanya didefinisikan; tidak ada satu pun pemanggilan
  `TranslationCache(...)` di kode produksi. `PageTranslationController` punya
  `cache: TranslationCache? = null`, dan `AppViewModel` membuat controller sesi
  (`translationSessions`, baris 132–139) tanpa mengisi `cache`. Akibatnya di aplikasi
  nyata `cache == null` selalu: `sessionCacheHits` selalu 0, tombol "Hapus Cache (0)"
  tidak menghapus apa pun, setiap "Terjemahkan Ulang"/chapter berulang mengirim ulang
  semua teks & gambar ke AI, dan jalur cache-hit pada desain append (§5.5) tidak akan
  pernah aktif.
- **Perbaikan:** `AppViewModel` membuat satu `val translationCache = TranslationCache(store)`
  dan memberikannya ke semua controller sesi lewat parameter `cache = translationCache`
  (satu cache bersama, bukan per tab, agar hitungan dan "Hapus Cache" konsisten).
  Panggil `translationCache.flush()` di `onCleared()` dan `onAppBackground()` agar
  antrean persist tidak hilang saat proses dimatikan. `PageTranslationController.clearCache()`
  tetap memanggil `cache.clearCache()`; sesi lain menyegarkan `cacheEntryCount` saat
  panel dibuka (`attachOrOpenPanel`) / `syncSessionCounters`.
- **Test:** `TranslationCacheWiringTest` (baru) atau di `SettingsLiveUpdateTest`:
  dua sesi/controller dari `AppViewModel` berbagi cache; terjemahkan blok yang sama
  di sesi kedua → 0 panggilan gateway (cache hit) dan `sessionCacheHits` naik;
  `clearCache()` di satu controller membuat sesi lain tidak lagi mendapat hit.

### 9.2 `textWarnings` tidak pernah di-reset

- **Bukti:** `onTextBlocks` (baris 238–254) tidak menyalin `textWarnings = 0`, dan
  `translateText` hanya menulis `textWarnings` di jalur gagal (baris 336, 369, 373);
  jalur sukses tidak pernah menulis 0. `restartTranslation()` memang mengatur ulang
  lewat `initialState()`, tetapi perpindahan chapter yang lewat `onTextBlocks`
  (SPA, COLLECT, toggle Otomatis) tidak memanggilnya. Akibatnya "1 gagal" dan tombol
  "Ulangi Gagal" dari chapter sebelumnya menempel terus walau chapter baru sukses
  semua, dan tetap muncul walau retry berhasil.
- **Perbaikan:** reset `textWarnings = 0` di `onTextBlocks` dan di awal setiap
  `translateText`/`appendScannedBlocks` (state baru memakai `failedChunks` sebagai
  sumber utama; `textWarnings` disamakan dengan `failedChunks` agar test/UI lama
  tetap benar). Saat antrean selesai tanpa kegagalan, `failedChunks = 0` dan
  `textWarnings = 0`; `error = null`.
- **Test:** gagal 1 chunk di chapter A → scan chapter B semua sukses →
  `textWarnings == 0`, `failedChunks == 0`, `error == null`; setelah retry sukses,
  hitungan dan tombol "Ulangi Gagal" hilang.

### 9.3 "Ulangi Gagal" teks mengirim ulang semua blok

- **Bukti:** `BrowserScreen.kt` `onRetryFailed` (baris 1823–1825) memanggil
  `translator.translateText()` setiap `textBlocks` tidak kosong dan tidak loading.
  Itu memulai ulang seluruh antrean (semua blok, bukan hanya yang gagal); digabung
  dengan §9.1 (cache null) artinya seluruh chapter dikirim ulang ke AI.
- **Perbaikan:** hubungkan tombol "Ulangi Gagal" ke `retryFailedTextChunks()` (§5.5)
  untuk teks; gambar tetap `retryFailedImages`. `onRetryFailed` tidak lagi memanggil
  `translateText()`. Panel tetap memakai tag `page-translator-retry-failed`.
- **Test:** 5 chunk, chunk 2 dan 4 gagal → retry hanya memanggil gateway untuk
  isi chunk 2 dan 4; chunk 1, 3, 5 tidak dikirim ulang.

### 9.4 `restartTranslation()` menghapus "Jeda di tab ini" dan mereset penghitung sesi

- **Bukti:** `restartTranslation()` (baris 170–173) menimpa seluruh state dengan
  `initialState()`. `initialState()` tidak mengisi `tabPaused` (jadi kembali `false`)
  dan bukan sumber `sessionRequests`/`sessionCacheHits` (jadi tampil 0 sampai sync
  berikutnya). `BrowserScreen` memanggil `restartTranslation()` di LaunchedEffect
  navigasi (baris 722–743) dan di `autoCollectForTab` untuk `RESET_AND_COLLECT`, jadi
  tab yang sengaja dijeda otomatis aktif lagi begitu pindah chapter/SPA dan langsung
  ikut scan + kirim ke AI.
- **Perbaikan:** jangan membangun ulang state dari nol. Ganti dengan
  `resetForNewLoad()`/`beginLoad()` yang hanya mengosongkan hasil teks/gambar,
  progress, error, dan diagnostik; secara eksplisit **mempertahankan** `tabPaused`,
  `sessionRequests`, `sessionCacheHits`, dan field turunan pengaturan yang sudah
  disinkronkan dari `settingsStore`. Bila `tabPaused == true`, `beginLoad`/scan/rescan
  tidak boleh memulai pekerjaan apa pun (kecuali aksi manual eksplisit bila nanti
  diinginkan; untuk sekarang tetap blokir).
- **Test:** `setTabPaused(true)` → `restartTranslation()`/`beginLoad()` → `tabPaused`
  masih true, `sessionRequests` tidak kembali 0, dan tidak ada panggilan gateway;
  chapter berikutnya setelah unpause berjalan normal.

### 9.5 "Muat Model" memakai endpoint/API key lama dan meninggalkan daftar model basi

- **Bukti:** `AiSettingsScreen.kt` baris 157 memanggil `controller.loadModels()`
  tanpa argumen; `TranslatorController.loadModels()` membaca `_state.value.ai`
  (nilai tersimpan terakhir), padahal "Tes Koneksi" di layar yang sama mengirim
  `AiSettings` dari isian draf (baris 162–170). Jadi user yang mengubah Base URL/API
  key lalu menekan "Muat Model" sebelum menyimpan memuat model dari endpoint lama.
  `availableModels` juga tidak pernah dikosongkan saat memuat ulang/mengganti
  endpoint, sehingga chip model lama tetap tampil dan bisa tersimpan untuk endpoint
  baru. Selain itu beberapa panggilan beruntun tidak punya penjaga hasil basi.
- **Perbaikan:** `TranslatorController.loadModels(baseUrl, apiKey)` (atau menerima
  `AiSettings` draf) memakai argumen dari layar; kosongkan `availableModels` di awal
  dan saat simpan dengan endpoint berbeda; tambah penjaga generasi agar respons
  permintaan lama diabaikan bila sudah ada permintaan baru. Operasi yang memakai
  setting tersimpan (`translateText`, `translateImage`) membaca `settingsStore.state.value.ai`
  (setelah §8), bukan salinan `_state.ai`. `AiSettingsScreen` mengirim draf `baseUrl`
  dan `apiKey` ke `loadModels`; bila endpoint berubah setelah daftar dimuat, chip
  daftar lama dibersihkan.
- **Test:** `TranslatorControllerTest`/`AiSettingsScreenTest`: fake gateway mencatat
  endpoint; `loadModels(baseUrl = draft)` memakai draf, bukan nilai tersimpan;
  daftar lama hilang saat mulai memuat; hasil permintaan lama yang datang belakangan
  tidak menimpa hasil permintaan baru; ganti Base URL lalu simpan mengosongkan
  `availableModels`.

### 9.6 Test dan file tambahan

- File produksi tambahan: `ui/AppViewModel.kt` (wiring `TranslationCache` + flush),
  `ui/translator/AiSettingsScreen.kt`, `translator/TranslatorController.kt`,
  `ui/BrowserScreen.kt` (`onRetryFailed`).
- Test: `TranslationCacheWiringTest` (baru), perluasan `SettingsLiveUpdateTest`,
  `PageTranslationControllerTest`, `TranslatorControllerTest`, `AiSettingsScreenTest`,
  `PageTranslatorPanelTest`.
- Verifikasi tetap: `:app:testDebugUnitTest --rerun` hijau dan `:app:assembleDebug` hijau.
