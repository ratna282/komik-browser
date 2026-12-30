# Terjemahan Otomatis In-Place (Panel Ringkas) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Switch “Otomatis” di panel terjemahan + satu tombol Terjemahkan yang hasilnya langsung terlihat di teks/gambar halaman web; panel menciut jadi bar status, dan semua blok teks halaman ikut diterjemahkan (paging), bukan berhenti di 80 blok.

**Architecture:** `PageTranslationController` mendapat state `autoTranslate` yang dipersistenkan di `BrowserSettings`, serta job teks/gambar dipisah (`textJob`/`imageJob`) agar mode Semua bisa berjalan bersamaan. `PageScripts.collectTextScript(reset)` menjadi paging (80 blok per panggilan, id global stabil). `BrowserScreen` menghubungkan: looping paging saat collect, penerapan hasil tanpa syarat panel terbuka, trigger otomatis saat panel dibuka/mode diganti/switch dinyalakan, dan state panel menciut. `PageTranslatorPanel` menjadi dua bentuk (terurai + mini-bar) tanpa daftar hasil/preview gambar.

**Tech Stack:** Kotlin + Jetpack Compose/Material 3, WebView `evaluateJavascript`, OkHttp, org.json, Robolectric + Compose test, kotlinx-coroutines-test. Tanpa dependensi baru.

**Spec:** `docs/superpowers/specs/2026-12-31-auto-inline-translation-design.md`

## Global Constraints

- Semua label, teks status, dan error UI dalam Bahasa Indonesia; rahasia (API key, cookie) tidak pernah di-log.
- Tanpa dependensi baru, tanpa NDK/native lib, tanpa emulator/perangkat untuk verifikasi (Robolectric + unit test saja).
- Tag test yang harus tetap ada: `page-translator-panel`, `page-translator-close`, `page-translator-title`, `page-translator-mode-text`, `page-translator-mode-image`, `page-translator-mode-all`, `page-translator-translate`, `page-translator-restore`, `page-translator-loading`, `page-translator-error`, `page-translator-text-progress`, `page-translator-image-progress`, `page-translator-image-cancel`, `page-translator-image-visible-toggle`, `page-translator-image-count`, `page-translator-chip-txt`, `page-translator-chip-plain`, `txt-theme-default`, `txt-theme-sepia`, `txt-theme-dark`, `txt-zoom-in`, `txt-zoom-out`, `txt-zoom-label`.
- Tag yang **dihapus** secara disengaja: `page-translator-result`, `page-translator-image-result`, `page-translator-image-translate-visible`, `page-translator-image-translate-all`, `page-translator-image-$index`. Tag **baru**: `page-translator-auto-toggle`, `page-translator-mini-bar`, `page-translator-expand`.
- Batching teks tetap lewat `PageTextChunker` (maks 40 blok / 3.500 karakter), cache tetap `TranslationCache`, slicing/timeout 8 detik/fallback hotlink gambar tidak berubah.
- Test lama selain yang perilakunya memang berubah (daftar hasil di panel, tombol gambar terpisah) harus tetap hijau; test yang berubah ditulis ulang, bukan dihapus diam-diam.
- Perintah test: `Set-Location "$env:USERPROFILE\ApkProjects\komik-browser"; .\gradlew.bat :app:testDebugUnitTest --tests "*Name*" --console=plain` (PowerShell). Suite penuh: `.\gradlew.bat :app:testDebugUnitTest --rerun --console=plain` (jalankan di background, redirect ke `build-test.log`).

## Review Focus

1. **Halaman dengan >80 blok teks** — blok ke-81+ sebelumnya tidak pernah dikumpulkan. Dipin di Task 3 (paging script) dan Task 4 (looping collect).
2. **Mode Semua otomatis** — sebelumnya satu `activeJob` membuat gambar membatalkan teks (atau sebaliknya). Dipin di Task 2 (job teks/gambar terpisah, test konkurensi).
3. **Switch Otomatis dinyalakan saat batch sedang berjalan** — tidak boleh menumpuk pekerjaan atau me-reset hasil yang sedang diterapkan. Dipin di Task 1 (guard state) dan Task 5 (callback panel).
4. **Panel ditutup saat terjemahan teks berjalan** — hasil tetap harus diterapkan ke halaman, bukan dibatalkan/digantung syarat panel terbuka. Dipin di Task 4 (syarat `showPageTranslator` dihapus).
5. **Navigasi/ganti tab di tengah batch** — tetap membatalkan pekerjaan tab lama dan tidak boleh menerapkan hasil ke halaman yang salah. Dipin test lama Task 2 (`openPanelDiscards*`, `modeChangeCancels*`).

---

### Task 1: State `autoTranslate` di settings + controller

**Files:**
- Modify: `app/src/main/java/com/rafiramadhan/komikbrowser/settings/AppSettingsStore.kt`
- Modify: `app/src/main/java/com/rafiramadhan/komikbrowser/translator/TranslationModels.kt`
- Modify: `app/src/main/java/com/rafiramadhan/komikbrowser/translator/PageTranslationController.kt`
- Test: `app/src/test/java/com/rafiramadhan/komikbrowser/settings/AppSettingsStoreTest.kt`, `app/src/test/java/com/rafiramadhan/komikbrowser/translator/PageTranslationControllerTest.kt`

**Interfaces:**
- Consumes: `BrowserSettings`/`AppSettingsStore` dan `PageTranslationState` yang sudah ada.
- Produces:
  - `BrowserSettings.autoTranslatePages: Boolean = false` (encode/decode JSON key `autoTranslatePages`, default `false` untuk JSON lama).
  - `PageTranslationState.autoTranslate: Boolean = false`.
  - `PageTranslationController.setAutoTranslate(on: Boolean)` — update state + persist via `settingsStore.save(settingsStore.load().copy(autoTranslatePages = on))`; tidak membatalkan pekerjaan yang sedang berjalan.
  - `openPanel()` mempertahankan flag: state baru = `PageTranslationState(autoTranslate = settingsStore.load().autoTranslatePages)`.

- [ ] **Step 1: Write the failing tests**

Di `AppSettingsStoreTest`: tambah(field ke `roundTripsAllFields` atau test baru) settings dengan `autoTranslatePages = true` round-trip sama persis; dan JSON tanpa key tersebut → `autoTranslatePages == false`.

Di `PageTranslationControllerTest`:
```kotlin
@Test fun autoTranslateDefaultsFromSettingsAndPersistsOnToggle() = runTest {
    val controller = newController()
    assertFalse(controller.state.value.autoTranslate)
    controller.setAutoTranslate(true)
    assertTrue(controller.state.value.autoTranslate)
    assertTrue(settingsStore.load().autoTranslatePages)
    controller.setAutoTranslate(false)
    assertFalse(settingsStore.load().autoTranslatePages)
}

@Test fun openPanelPreservesPersistedAutoTranslate() = runTest {
    settingsStore.save(BrowserSettings(autoTranslatePages = true))
    val controller = newController()
    controller.openPanel()
    assertTrue(controller.state.value.autoTranslate)
    assertEquals(PageTranslationMode.TEXT, controller.state.value.mode)
}
```
Catatan: `settingsStore` di test class adalah instance bersama — reset ke default di awal test bila perlu agar tidak bocor antar-test.

- [ ] **Step 2: Run tests to verify they fail**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*AppSettingsStoreTest" --tests "*PageTranslationControllerTest" --console=plain`
Expected: FAIL — `autoTranslatePages`/`autoTranslate`/`setAutoTranslate` belum ada.

- [ ] **Step 3: Implement**

- `BrowserSettings`: tambah `val autoTranslatePages: Boolean = false`; encode `.put("autoTranslatePages", autoTranslatePages)`; decode `autoTranslatePages = json.optBoolean("autoTranslatePages", defaults.autoTranslatePages)`.
- `PageTranslationState`: tambah `val autoTranslate: Boolean = false`.
- Controller: tambah `setAutoTranslate(on)` seperti Interfaces; ubah `openPanel()` memakai flag dari settings.

- [ ] **Step 4: Run tests to verify they pass**

Run sama seperti Step 2. Expected: PASS (termasuk test lama `openPanel*`).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/rafiramadhan/komikbrowser/settings/AppSettingsStore.kt app/src/main/java/com/rafiramadhan/komikbrowser/translator/TranslationModels.kt app/src/main/java/com/rafiramadhan/komikbrowser/translator/PageTranslationController.kt app/src/test/java/com/rafiramadhan/komikbrowser/settings/AppSettingsStoreTest.kt app/src/test/java/com/rafiramadhan/komikbrowser/translator/PageTranslationControllerTest.kt
git commit -m "add persistent auto-translate flag to page translator"
```

### Task 2: Pisahkan job teks dan job gambar di controller

**Files:**
- Modify: `app/src/main/java/com/rafiramadhan/komikbrowser/translator/PageTranslationController.kt`
- Test: `app/src/test/java/com/rafiramadhan/komikbrowser/translator/PageTranslationControllerTest.kt`, `app/src/test/java/com/rafiramadhan/komikbrowser/translator/PageImageBatchTest.kt`

**Interfaces:**
- Consumes: hasil Task 1.
- Produces: `textJob`/`imageJob` terpisah dengan `textVersion`/`imageVersion`; helper privat `invalidateText()`, `invalidateImage()`, dan `invalidatePending()` (= keduanya). Pemetaan invalidasi:
  - `openPanel()`, `setMode(...)`, `restore()` → keduanya (perilaku test lama dipertahankan).
  - `onTextBlocks(...)`, `translateText()` → hanya teks.
  - `onImages(...)`, `startImageBatch(...)`, `selectImage(...)`, `cancelImageBatch()` → hanya gambar.
  - `startImageBatch` dan `translateText` tidak lagi membatalkan satu sama lain; mode Semua boleh berjalan bersamaan.

- [ ] **Step 1: Write the failing test**

Di `PageImageBatchTest` (atau `PageTranslationControllerTest`):
```kotlin
@Test fun textAndImageBatchRunConcurrentlyInAllMode() = runTest {
    gateway.pageResult = listOf("Hello")
    val controller = newController(imageBytes(), detector = ImageTextDetector { _, _, _, _, _ ->
        ImageTextResult(true, blocksFor("all"))
    })
    controller.setMode(PageTranslationMode.ALL)
    controller.onTextBlocks(listOf("Halo"))
    controller.onImages(listOf(image(0)))

    controller.translateText()
    controller.translateAllImages()
    advanceUntilIdle()

    val state = controller.state.value
    assertEquals("Hello", state.translations!!.single().translated)
    assertEquals(ImageItemStatus.DONE, state.imageItems.single().status)
    assertEquals(1, state.imageProgressDone)
    assertFalse(state.isLoading)
    assertFalse(state.imageBatchRunning)
}
```
(Gunakan helper/fake yang sudah ada di file masing-masing; sesuaikan nama helper mengikuti file.)

- [ ] **Step 2: Run test to verify it fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*PageTranslationControllerTest" --tests "*PageImageBatchTest" --console=plain`
Expected: FAIL — salah satu hasil hilang karena job saling membatalkan (`advanceUntilIdle` menyelesaikan yang terakhir saja).

- [ ] **Step 3: Implement**

Refactor `PageTranslationController`: ganti `activeJob`/`requestVersion` tunggal dengan pasangan teks/gambar; semua penjaga `version != requestVersion` di jalur teks memakai versi teks, di jalur gambar memakai versi gambar. `finally` tiap job hanya membersihkan jobnya sendiri. Perilaku cancel/reset pada `restore()`, `setMode()`, `cancelImageBatch()` tetap sama persis dari luar.

- [ ] **Step 4: Run tests to verify they pass**

Run sama seperti Step 2. Expected: PASS semua, termasuk test lama `restoreCancelsInFlightTranslation`, `modeChangeCancelsInFlightTranslation`, `cancelImageBatchStopsProcessingAndResetsTranslatingItem`, `openPanelCancelsRunningBatch`.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/rafiramadhan/komikbrowser/translator/PageTranslationController.kt app/src/test/java/com/rafiramadhan/komikbrowser/translator/PageTranslationControllerTest.kt app/src/test/java/com/rafiramadhan/komikbrowser/translator/PageImageBatchTest.kt
git commit -m "run page text and image translation jobs independently"
```

### Task 3: `collectTextScript` menjadi paging + selector diperluas

**Files:**
- Modify: `app/src/main/java/com/rafiramadhan/komikbrowser/translator/PageScripts.kt`
- Test: `app/src/test/java/com/rafiramadhan/komikbrowser/translator/PageScriptsTest.kt`

**Interfaces:**
- Consumes: `parseTextBlocks(raw)` yang sudah ada (tidak berubah).
- Produces: `PageScripts.collectTextScript(reset: Boolean = true): String`.
  - JS: bila `reset=true`, jalankan blok restore lama (kembalikan `__kbTrOriginal`, hapus `data-kb-tr`, kosongkan `__kbTrOriginal`); bila `false`, lewati blok itu.
  - Kandidat: selector lama **ditambah** `a,button,label,summary,legend`.
  - Lewati elemen yang sudah punya `data-kb-tr`; tambahkan skip bila elemen berada di dalam `#kb-tr-overlay-root` atau `#kb-reader`.
  - `id` = indeks global (jumlah kandidat terpilih termasuk yang sudah bertanda, sesuai urutan dokumen).
  - Batas per panggilan tetap 80 blok dan total 8.000 karakter **per panggilan**; panggilan berikut melanjutkan sisanya.
  - Return tetap `JSON.stringify(texts)` (array 0–80 string; kosong = selesai).

- [ ] **Step 1: Write the failing tests**

Tambah di `PageScriptsTest`:
```kotlin
@Test fun collectTextScriptPagingSkipsMarkedAndExpandsSelector() {
    val first = PageScripts.collectTextScript()
    assertTrue(first.contains("a,button,label,summary,legend"))
    assertTrue(first.contains("data-kb-tr"))
    assertTrue(first.contains("kb-tr-overlay-root"))
    assertTrue(first.contains("kb-reader"))

    val next = PageScripts.collectTextScript(reset = false)
    assertTrue(next.contains("hasAttribute('data-kb-tr')") || next.contains("getAttribute('data-kb-tr')"))
    assertTrue(next.contains("80"))
}
```
Sesuaikan token persis dengan implementasi JS yang ditulis di Step 3 bila detail kutip berbeda, tetapi assertion wajib menutupi: selector baru, skip bertanda, skip overlay/reader, cabang reset.

- [ ] **Step 2: Run test to verify it fails**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*PageScriptsTest" --console=plain`
Expected: FAIL — `collectTextScript(reset)` belum ada / token paging belum ada.

- [ ] **Step 3: Implement**

Ubah `collectTextScript` sesuai Interfaces. Jaga token lama yang diuji test existing (`data-kb-tr`, `__kbTrOriginal`, `JSON.stringify`, `innerHTML` pada jalur reset) agar test lama tetap hijau. Pastikan panggilan `reset=false` **tidak** menyentuh `__kbTrOriginal` dan tidak membuka segel elemen bertanda.

- [ ] **Step 4: Run tests to verify they pass**

Run sama seperti Step 2. Expected: PASS semua `PageScriptsTest`.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/rafiramadhan/komikbrowser/translator/PageScripts.kt app/src/test/java/com/rafiramadhan/komikbrowser/translator/PageScriptsTest.kt
git commit -m "page through all text blocks instead of stopping at eighty"
```

### Task 4: Wiring `BrowserScreen` — paging collect, auto-trigger, in-place, panel menciut

**Files:**
- Modify: `app/src/main/java/com/rafiramadhan/komikbrowser/ui/BrowserScreen.kt`
- Test: `app/src/test/java/com/rafiramadhan/komikbrowser/ui/BrowserUiTest.kt`, `app/src/test/java/com/rafiramadhan/komikbrowser/ui/AppRoutesTest.kt` (test existing harus tetap hijau; tambah assertion hanya bila ada pola test yang cocok)

**Interfaces:**
- Consumes: Task 1 (`autoTranslate`, `setAutoTranslate`), Task 2 (job terpisah), Task 3 (`collectTextScript(reset)`), `PageScripts.applyImageOverlayScript`, `translationCache` yang sudah dipasang di `AppViewModel`.
- Produces (semua privat di `BrowserScreen`):
  - `collectPageText(onCollected: () -> Unit = {})` — halaman polos sama seperti sekarang; selain itu loop: panggil `collectTextScript(reset = true)` sekali, lalu `collectTextScript(reset = false)` berurutan sampai batch kosong atau total mencapai **2.000 blok**; akhiri dengan satu `onTextBlocks(all)` lalu `onCollected()`. `view == null` → `onTextBlocks(emptyList())` + `onCollected()`.
  - `collectPageImages(onCollected: () -> Unit = {})` — seperti sekarang + `onCollected()` di callback.
  - `collectForMode(mode, onCollected)` — TEXT→teks, IMAGE→gambar, ALL→teks lalu (di callback-nya) gambar, baru `onCollected()`.
  - `translateImagesFromPanel(onlyVisible: Boolean)` — isi persis logika referer/UA/cookie dari callback panel lama, memanggil `translateVisibleImages`/`translateAllImages`.
  - `startTranslationForCurrentMode()` — baca `pageTranslator.state.value`: TEXT→`translateText()` bila `textBlocks` tidak kosong; IMAGE→`translateImagesFromPanel(state.visibleOnly)`; ALL→keduanya. Guard: lewati bagian yang sedang berjalan (`isLoading` untuk teks, `imageBatchRunning` untuk gambar).
  - State baru: `var translatorCollapsed by rememberSaveable { mutableStateOf(false) }`.
  - `openPageTranslator()`: `openPanel()`, `showPageTranslator = true`, `translatorCollapsed = false`, lalu `collectForMode(state.mode) { if (state.autoTranslate) { translatorCollapsed = true; startTranslationForCurrentMode() } }`.
  - `changePageMode(mode)`: `setMode(mode)` + `collectForMode` dengan callback otomatis yang sama.
  - Callback panel `onAutoToggleChange = { on -> pageTranslator.setAutoTranslate(on); if (on) { translatorCollapsed = true; collectForMode(current.mode) { startTranslationForCurrentMode() } } }`.
  - Callback panel `onTranslatePrimary = { translatorCollapsed = true; startTranslationForCurrentMode() }`.
  - Callback panel baru `onToggleCollapsed = { translatorCollapsed = it }` dan parameter `collapsed = translatorCollapsed` diteruskan ke panel.
  - `closePageTranslator()`: **hanya** `showPageTranslator = false; translatorCollapsed = false` — tidak lagi `cancelImageBatch()` dan tidak lagi menghapus overlay (overlay/teks hasil tetap terlihat; tombol Kembalikan asli yang membersihkannya). Jalur back (`CLOSE_TRANSLATOR`) memakai fungsi yang sama.
  - `LaunchedEffect` teks: hapus syarat `showPageTranslator`; syarat tersisa `translations != null && !applied`.
  - Callback lama `onTranslateImageVisible`/`onTranslateAllImages`/`onSelectImage` dihapus dari pemanggilan panel (digantikan `onTranslatePrimary`); `onCancelImageBatch` dan `onToggleVisibleOnly` tetap.

- [ ] **Step 1: Write/adjust tests**

Jalankan dulu test existing untuk melihat ekspektasi yang sudah ada:
Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*BrowserUiTest" --tests "*AppRoutesTest" --console=plain`
Expected (sebelum perubahan): PASS — ini baseline. Tidak ada test baru yang wajib di level ini (WebView tidak bisa diunit-test); pastikan tidak ada assertion existing yang bergantung pada pembatalan saat panel ditutup — bila ada, catat dan sesuaikan di Step 3 dengan mengubah ekspektasinya secara eksplisit.

- [ ] **Step 2: Implement wiring**

Terapkan semua poin Interfaces. Perhatikan: `collectForMode` ALL harus berurutan (callback bersarang), bukan paralel, agar `onCollected` hanya terpanggil sekali setelah keduanya selesai. Cookie dibaca dari URL tab aktif, sama seperti callback lama.

- [ ] **Step 3: Run tests + compile**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*BrowserUiTest" --tests "*AppRoutesTest" --console=plain` dan `.\gradlew.bat :app:compileDebugKotlin --console=plain`
Expected: PASS / BUILD SUCCESSFUL (panel belum diubah di task ini, jadi langkah ini hanya menyentuh pemanggilan callback — bila signature panel di Task 5 belum dikerjakan, task ini **harus** dikerjakan bersamaan dengan Task 5 atau panel diberi parameter default agar compile tetap hijau. Urutan eksekusi: kerjakan Task 5 sebelum Task 4, atau gabungkan.)

Disarankan urutan: **Task 5 lebih dulu**, lalu Task 4.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/rafiramadhan/komikbrowser/ui/BrowserScreen.kt
git commit -m "wire auto inline translation in browser screen"
```

### Task 5: Panel ringkas — switch Otomatis, satu tombol, mini-bar, tanpa daftar hasil

**Files:**
- Modify: `app/src/main/java/com/rafiramadhan/komikbrowser/ui/translator/PageTranslatorPanel.kt`
- Test: `app/src/test/java/com/rafiramadhan/komikbrowser/ui/PageTranslatorPanelTest.kt`

**Interfaces:**
- Consumes: state Task 1/2 (`state.autoTranslate`, mode, `visibleOnly`, progres, `imageItems`).
- Produces:
  - Parameter baru (default agar call-site lama tetap compile):
    `onAutoToggleChange: (Boolean) -> Unit = {}`, `collapsed: Boolean = false`, `onToggleCollapsed: (Boolean) -> Unit = {}`.
  - Parameter dihapus: `onTranslateImageVisible`, `onTranslateAllImages`, `onSelectImage`. Parameter baru wajib: `onTranslatePrimary: () -> Unit`.
    (Call-site di luar `BrowserScreen` dan test harus diperbarui di task yang sama.)
  - Bila `collapsed == true`: tampilkan **mini-bar** saja (tag `page-translator-mini-bar`): label mode + status/progres ringkas, `LinearProgressIndicator` bila loading/batch berjalan, tombol `page-translator-image-cancel` bila `imageBatchRunning`, tombol `page-translator-restore` bila `translations != null` atau ada item gambar `DONE`, error bila ada (`page-translator-error`), dan tombol `page-translator-expand` ("Perluas") yang memanggil `onToggleCollapsed(false)`.
  - Bila `collapsed == false` (terurai):
    - Baris switch: `Switch(checked = state.autoTranslate, onCheckedChange = onAutoToggleChange)` dengan tag `page-translator-auto-toggle` dan label "Otomatis".
    - Segmented Teks/Gambar/Semua, chip `.txt`, tema, zoom: tidak berubah.
    - Loading/progres/error: tidak berubah (tag sama).
    - Bagian teks: hitungan blok + tombol utama `page-translator-translate` dengan label per mode ("Terjemahkan Teks" / "Terjemahkan Gambar" / "Terjemahkan Semua") yang memanggil `onTranslatePrimary`. `enabled` bila (mode TEXT/ALL dan `textBlocks` tidak kosong) atau (mode IMAGE/ALL dan `images` tidak kosong), dan tidak sedang loading/batch gambar.
    - Bagian gambar: hitungan (`page-translator-image-count`), toggle Hanya Terlihat (`page-translator-image-visible-toggle`, label sama), progres gambar. **Tanpa** tombol batch terpisah, tanpa daftar per gambar, tanpa preview, tanpa daftar hasil.
    - Tombol `page-translator-restore` tampil bila `translations != null` **atau** ada item gambar `DONE` (perubahan dari syarat `applied` sebelumnya).
  - Dihapus dari panel: `ComicOverlay` preview, `produceState` decode preview, `imageItemSuffix`, daftar `page-translator-result`/`page-translator-image-result`.

- [ ] **Step 1: Write the failing tests (tulis ulang test yang berubah)**

Di `PageTranslatorPanelTest`:
- Tulis ulang `textModeTranslatesShowsPairsAndRestoreButtonAfterApplied` menjadi: setelah klik `page-translator-translate`, `page-translator-result` **tidak** ada (`assertDoesNotExist()`), `page-translator-translate` tetap ada di mode terurai, dan `page-translator-restore` muncul setelah `controller.markApplied()`; klik restore memanggil callback.
- Tulis ulang `imageModeListsImagesAndSelectingShowsOverlayAndPairs`: mode Gambar menampilkan `page-translator-image-count` dan `page-translator-image-visible-toggle`, tidak ada node `page-translator-image-0`, tidak ada `page-translator-image-result`.
- Tulis ulang `imageBatchShowsCancelAndProgressAndDoneStatus`: klik tombol utama (`page-translator-translate`) memulai batch (status item `TRANSLATING` dengan gate), `page-translator-image-cancel` ada; klik batal → batch berhenti, status kembali `PENDING`. Toggle terlihat tetap menguji daftar? — daftar sudah dihapus, jadi uji hanya label toggle berubah ("Hanya Terlihat: Ya" ↔ "Tidak") dan callback dipanggil.
- Test baru `autoSwitchInvokesCallbackAndReflectsState`:
```kotlin
@Test fun autoSwitchInvokesCallbackAndReflectsState() {
    val controller = newController()
    var toggled: Boolean? = null
    showPanel(controller, onAutoToggleChange = { toggled = it; controller.setAutoTranslate(it) })
    compose.onNodeWithTag("page-translator-auto-toggle").performClick()
    compose.waitForIdle()
    assertEquals(true, toggled)
    assertTrue(controller.state.value.autoTranslate)
}
```
- Test baru `collapsedShowsMiniBarWithRestoreAndExpand`:
```kotlin
@Test fun collapsedShowsMiniBarWithRestoreAndExpand() {
    val controller = newController()
    controller.onTextBlocks(listOf("Halo"))
    var expanded = false
    showPanel(controller, collapsed = true, onToggleCollapsed = { expanded = !it })
    compose.onNodeWithTag("page-translator-mini-bar").assertExists()
    compose.onNodeWithTag("page-translator-expand").performClick()
    assertTrue(expanded)
}
```
- `allModeShowsTextAndImageSections`: perbarui assertion — tombol utama ada, toggle gambar ada, **tidak** ada `page-translator-image-translate-all`. `plainTextShowsReaderChipsThemesAndZoomControls` tidak berubah kecuali helper `showPanel` mengikuti signature baru.
- Perbarui helper `showPanel` dan semua call-site test dengan parameter baru (`onTranslatePrimary`, `onAutoToggleChange`, `collapsed`, `onToggleCollapsed`); hapus pemakaian `onSelectImage`/`onTranslateImageVisible`/`onTranslateAllImages` di test.

- [ ] **Step 2: Run tests to verify they fail**

Run: `.\gradlew.bat :app:testDebugUnitTest --tests "*PageTranslatorPanelTest" --console=plain`
Expected: FAIL — parameter/tag baru belum ada, tag lama masih ada.

- [ ] **Step 3: Implement panel**

Terapkan Interfaces. Pertahankan semua tag yang tidak disebut berubah. Panel terurai tetap `heightIn(max = 460.dp)` + scroll; mini-bar satu baris ringkas (boleh wrap untuk error). Pastikan tidak ada sisa import `ComicOverlay`/`produceState` yang tak terpakai.

- [ ] **Step 4: Run tests to verify they pass**

Run sama seperti Step 2. Expected: PASS semua `PageTranslatorPanelTest`.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/rafiramadhan/komikbrowser/ui/translator/PageTranslatorPanel.kt app/src/test/java/com/rafiramadhan/komikbrowser/ui/PageTranslatorPanelTest.kt
git commit -m "make translator panel compact with auto switch and mini bar"
```

### Task 6: Verifikasi penuh, README, ledger, commit & push

**Files:**
- Modify: `README.md`
- Modify: `.superpowers/sdd/2026-12-31-komik-browser-v23/progress.md`
- Modify (di luar repo): `C:\Users\RafiRamadhan\docs\superpowers\plans\2026-12-31-komik-browser-v23.txt` — tambah satu butir penutup tentang fitur ini, atau biarkan plan v23 apa adanya dan cukup sebutkan di ledger.

**Interfaces:**
- Consumes: Task 1–5 selesai.

- [ ] **Step 1: Jalankan suite penuh**

```powershell
Set-Location "$env:USERPROFILE\ApkProjects\komik-browser"
.\gradlew.bat :app:testDebugUnitTest --rerun --console=plain *> build-test.log
```
(background bila >2 menit). Expected: `BUILD SUCCESSFUL`, semua test hijau. `cargo test` hanya bila cargo tersedia; bila tidak, catat sebagai belum terverifikasi (jangan klaim hijau).

- [ ] **Step 2: Update README + ledger**

README bagian terjemahan halaman: jelaskan switch Otomatis, satu tombol Terjemahkan, hasil langsung di halaman, panel menciut jadi bar status, semua blok teks diterjemahkan (paging). Ledger: satu baris Task 10-lanjutan/auto-inline dengan daftar test yang PASS dan nomor commit terakhir.

- [ ] **Step 3: Commit penutup**

```bash
git add README.md .superpowers/sdd/2026-12-31-komik-browser-v23/progress.md
git commit -m "docs: document automatic inline page translation"
Remove-Item build-test.log -ErrorAction SilentlyContinue
```

- [ ] **Step 4: Push**

```bash
git push -u origin feature/android-browser-komik
```
Expected: branch `feature/android-browser-komik` ter-push (commit baru di atas `cb6420f`).

---

## Self-review

- **Spec coverage:** switch Otomatis persisten → Task 1 + 4 + 5; satu tombol Terjemahkan → Task 5 (+ wiring Task 4); hasil in-place & syarat panel terbuka dihapus → Task 4; panel menciut/mini-bar → Task 5 + state di Task 4; daftar hasil & preview dihapus → Task 5; paging semua blok + selector baru → Task 3 + 4; job ALL bersamaan → Task 2 (keputusan builder pelengkap desain). Tidak ada syarat spec yang tanpa task.
- **Step scan:** tiap step satu tindakan dengan hasil tercek (test gagal → implementasi → test hijau → commit). Nama fungsi/tag dikunci di Interfaces; builder tidak perlu menebak signature lintas-task. Satu-satunya ketergantungan urutan: Task 4 dan 5 saling terkait lewat signature panel — dinyatakan eksplisit (kerjakan Task 5 dulu atau gabungkan).
- **Type consistency:** `autoTranslatePages` (settings) vs `autoTranslate` (state) konsisten Task 1→4→5; `collectTextScript(reset)` Task 3→4; callback `onTranslatePrimary`/`onAutoToggleChange`/`onToggleCollapsed` Task 5→4; tag baru/lama sama dengan Global Constraints dan spec.
- **Review Focus:** kelima risiko spec terpetakan ke test di task pemiliknya (paging, konkurensi ALL, guard switch, tutup panel, navigasi).
- **Proportion:** plan ini sebanding dengan spec (satu halaman desain); tidak menyalin badan fungsi, hanya signature + assertion kunci.
