# Auto-Translate Next Chapter + Live Settings Fix — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Chapter berikutnya selalu di-scan tuntas, teks yang muncul belakangan menambah batch tanpa mengulang batch selesai, dan perubahan setting (termasuk model AI) langsung berlaku tanpa restart.

**Architecture:** Policy murni di `TextRescanPolicy.kt`; `PageScripts` mengembalikan blok ber-id + statistik dan menyediakan observer/probe; `PageTranslationController` memakai antrean chunk appendable dengan `loadGeneration`; `BrowserScreen` menjalankan pipeline scan tunggal (settle → scan → append → pasca-pass/observer/scroll); `PageTranslatorPanel` menambah aksi manual & diagnostik; `AppSettingsStore` menjadi sumber kebenaran reaktif untuk semua setting.

**Tech Stack:** Kotlin, Jetpack Compose/Material 3, Android WebView JS bridge via `evaluateJavascript`, kotlinx.coroutines, JUnit/Robolectric.

**Spec:** `docs/superpowers/specs/2027-01-01-auto-translate-next-chapter-design.md` §5–§9.

## Global Constraints

- Android Kotlin + Compose Material 3; Rust core tidak disentuh; minSdk 26; tanpa dependensi baru.
- UI & error berbahasa Indonesia. Pertahankan semua `Modifier.testTag(...)` lama; tag baru hanya ditambah.
- Jangan commit file log root (`*.log`, `compile*`, `test-output.txt`, dll). `.superpowers` git-ignored.
- Semua test lokal: `cd C:\Users\RafiRamadhan\ApkProjects\komik-browser`; PowerShell: `.\gradlew.bat :app:testDebugUnitTest --tests "<pattern>" --console=plain`.
- Nilai ambang final: settle quiet 700 ms / timeout 3000 ms / poll 150 ms; probe & observer 800 ms; scroll 1000 ms; pasca-pass 1500 & 3500 ms; maks 2 auto-retranslate per teks asli per load; swap ≥50% dengan minimal 4 id; chunk 40 blok / 3500 karakter; scan budget 80 node / 8000 karakter per panggilan, maks 200 panggilan per pass.
- Commit: `git add -- <file>` lalu `git commit -m "<msg>" -- <file>`; jangan `git add -A` (ada log untracked).

## Review Focus

- WebView nyata: SPA/AJAX mengganti konten tanpa `onPageFinished`; DOM-settle tetap memindai saat halaman tidak pernah "diam" (timeout).
- Dokumen baru di URL sama (reload/restore tab) vs SPA dalam dokumen yang sama (token dokumen JS).
- Node yang berubah isinya sendiri (ticker/iklan) tidak boleh memicu loop AI; guard 2x per teks asli harus bertahan melewati rewrap id.
- "Jeda di tab ini" tidak boleh hilang karena pindah chapter/SPA/reset; restore ("Kembalikan Asli") menghentikan rescan sampai aksi manual/navigasi berikutnya.
- Dua tab menulis setting/cache bersamaan: tidak boleh ada lost update, dan cache harus benar-benar dipakai di semua sesi.

---

### Task 1: Policy murni rescan & DOM-settle

**Files:**
- Create: `app/src/main/java/com/rafiramadhan/komikbrowser/translator/TextRescanPolicy.kt`
- Test: `app/src/test/java/com/rafiramadhan/komikbrowser/translator/TextRescanPolicyTest.kt`

**Interfaces:**
- Produces:
  - `data class DomSignature(val candidates: Int, val textLen: Int, val ready: Boolean, val href: String = "", val token: String? = null)`
  - `enum class SettleDecision { WAIT, SCAN }`
  - `class DomSettleTracker(val quietMs: Long = TextRescanPolicy.SETTLE_QUIET_MS, val timeoutMs: Long = TextRescanPolicy.SETTLE_TIMEOUT_MS) { fun offer(signature: DomSignature, nowMs: Long): SettleDecision; fun reset() }`
  - `object TextRescanPolicy { const val SETTLE_QUIET_MS = 700L; const val SETTLE_TIMEOUT_MS = 3000L; const val SETTLE_POLL_MS = 150L; const val PROBE_INTERVAL_MS = 800L; const val OBSERVER_THROTTLE_MS = 800L; const val SCROLL_THROTTLE_MS = 1000L; val POST_LOAD_DELAYS_MS = longArrayOf(1500L, 3500L); const val AUTO_RETRY_LIMIT = 2; const val CHROME_SELECTOR: String; fun isTickerText(text: String): Boolean; fun shouldTreatAsContentSwap(appliedMissing: Int, appliedTotal: Int): Boolean; fun normalizeRouteUrl(url: String?): String; fun shouldRunAutoRescan(autoTranslate: Boolean, mode: PageTranslationMode, restoredForCurrentLoad: Boolean, tabPaused: Boolean, isPlainText: Boolean): Boolean; fun normalizeText(text: String): String }`
- Constants used by JS injection: `CHROME_SELECTOR = "footer,nav,[role=\"navigation\"],[role=\"contentinfo\"],[class*=\"comment\"],[id*=\"comment\"],[class*=\"komentar\"],[class*=\"recommend\"],[id*=\"recommend\"],[class*=\"related\"],[class*=\"sidebar\"],[class*=\"widget\"],[class*=\"ads\"],[class*=\"advert\"]"`.

- [ ] **Step 1: Write failing tests** in `TextRescanPolicyTest`:
  - `settle waits until signature stable for quiet period` — offer(5,100,ready=true) at 0 → WAIT; same at 500 → WAIT; same at 800 → SCAN.
  - `settle scans on changed signature restarting quiet clock` — change textLen at 600 → WAIT at 900 → SCAN only at 1300.
  - `settle scans at timeout even when page never stable` — different textLen every 100 ms until 3000 → SCAN.
  - `ticker text detected but normal chapter sentence not` — `"12:30"`, `"5 menit lalu"`, `"1,2 rb"`, `"3K"`, `"12/01/2027"` true; `"Bab 12: pertarungan dimulai"` false.
  - `content swap requires at least 4 applied and half missing` — (2,4)=false; (4,8)=true; (5,8)=false; (5,10)=true.
  - `route url ignores fragment but keeps query` — `"https://x/a#c1"` == `"https://x/a#c2"`; query tetap.
  - `auto rescan only for text modes when auto on and not restored/paused/plain`.
- [ ] **Step 2: Run** `.\gradlew.bat :app:testDebugUnitTest --tests "com.rafiramadhan.komikbrowser.translator.TextRescanPolicyTest" --console=plain` → FAIL (class missing).
- [ ] **Step 3:** Implement `TextRescanPolicy.kt` per signatures. Ticker regex: exact clock/date/relative time/counter-with-unit; must not match ordinary sentences containing digits.
- [ ] **Step 4:** Re-run test → PASS.
- [ ] **Step 5: Commit** `add pure rescan policy and dom-settle tracker`.

---

### Task 2: `PageScripts` — marker state, incremental scan payload, observer & probe

**Files:**
- Modify: `app/src/main/java/com/rafiramadhan/komikbrowser/translator/PageScripts.kt`
- Modify: `app/src/test/java/com/rafiramadhan/komikbrowser/translator/PageScriptsTest.kt`

**Interfaces:**
- `data class ScannedTextBlock(val id: Int, val text: String)`
- `data class ScanStats(val scanned: Int = 0, val alreadyDone: Int = 0, val hidden: Int = 0, val nonText: Int = 0, val tooShort: Int = 0, val excludedTag: Int = 0, val excludedChrome: Int = 0, val dirty: Int = 0, val replaced: Int = 0, val appliedTotal: Int = 0, val limitReached: Int = 0)`
- `data class TextScanResult(val newBlocks: List<ScannedTextBlock>, val stats: ScanStats, val more: Boolean, val href: String = "", val token: String? = null)`
- `PageScripts.scanTextScript(reset: Boolean, includeAttrs: Boolean, includeTitle: Boolean, autoScope: Boolean = false, manual: Boolean = false, chromeSelector: String = TextRescanPolicy.CHROME_SELECTOR): String`
- `PageScripts.parseTextScan(raw: String?): TextScanResult?`
- `PageScripts.applyTranslationsScript(translations: List<String?>): String` (unchanged signature; now also sets state done, `__kbTrApplied`, `__kbTrAutoRetryCount`, `__kbTrApplying` guard)
- `PageScripts.restoreTextScript()` (also clears new maps/observer)
- `PageScripts.domSignatureScript(): String`; `PageScripts.parseDomSignature(raw: String?): DomSignature?`
- `PageScripts.textRescanObserverScript(throttleMs: Int = 800, scrollThrottleMs: Int = 1000): String`
- `PageScripts.removeTextRescanObserverScript(): String`
- `PageScripts.textRescanProbeScript(consume: Boolean = true): String` returns JSON `{dirty, href, token}`; `parseTextRescanProbe(raw: String?): TextRescanProbe` with `data class TextRescanProbe(val dirty: Boolean, val href: String, val token: String?, val valid: Boolean)`
- Keep `collectTextScript`/`parseTextBlocks` temporarily? Ruling: replace all callers in Task 7; keep `parseTextBlocks` for tests if still referenced, but new path uses `scanTextScript`. Existing `collectTextScript` removed only after callers migrated; safest keep as deprecated thin alias to `scanTextScript`? Ruling: replace usage in `BrowserScreen` in Task 7; `collectTextScript` may be deleted in Task 7. For Task 2 keep it compiling.

**JS contract (implement inside `scanTextScript`):**
- State on `window`: `__kbTrNextId` (never reused), `__kbTrOriginal` (id→text), `__kbTrDedupe` (normalized text→id), `__kbTrApplied` (id→translated text), `__kbTrAutoRetryCount` (normalized original→count), `__kbTrApplying`, `__kbTrDirty`, `__kbTrDocToken` (random once per document).
- `reset=true`: unwrap all `[data-kb-tr]`, restore original text/attrs/title, clear maps & `__kbTrNextId=0`, retry counts cleared, token kept; then full walk.
- Incremental: walk text nodes; skip wrapped `[data-kb-tr]` unless `data-kb-tr-state="done"` and `textContent != __kbTrApplied[id]` (dirty). Dirty node: if `autoScope` (not manual) and `__kbTrAutoRetryCount[normalized old original] >= 2` skip leaving as-is; else unwrap old wrapper, rewrap new id, push `{id,text}`, count `dirty`/`replaced` where replaced = missing applied ids count for stats. `manual=true` resets retry count for that text.
- Dedupe: identical normalized text already in `__kbTrDedupe` (and original id still present in DOM or done) → do not add to `newBlocks`; new node still gets wrapper pointing to existing id (data-kb-tr=existingId) so apply script fills it. IDs returned in `newBlocks` strictly increasing and contiguous.
- Attr/title blocks use same id pool and MUST be returned in `newBlocks` too (includeAttrs/includeTitle as today).
- Visibility: skip if ancestor (to body) has display:none, visibility hidden/collapse, or `hidden` attribute, or inside `#kb-tr-overlay-root`/`#kb-reader`; allow opacity:0, content-visibility:auto, off-screen. Skip tags SCRIPT/STYLE/NOSCRIPT/TEMPLATE/TEXTAREA/SVG/PRE/CODE/CANVAS/VIDEO/AUDIO. Skip already wrapped.
- `autoScope`: for each candidate text node, if closest(chromeSelector) exists skip and count excludedChrome. Tick `isTickerText` filter applies always (manual included) — implement same regexes in JS as `TextRescanPolicy.isTickerText`.
- Budget per call: 80 nodes / 8000 chars; when reached set `more=true` (remaining candidates exist), return accumulated. Max calls enforced in Kotlin.
- Result JSON: `{"newBlocks":[{"id":0,"text":"..."}],"stats":{...},"more":false,"href":"location.href","token":"..."}`.
- `parseTextScan` must tolerate raw quoted/escaped JSON from `evaluateJavascript` using existing `decode`.
- Probe/observer: observer only sets `__kbTrDirty=true` (MutationObserver childList/subtree/characterData + scroll + load listeners, throttled); ignores mutations when `__kbTrApplying` or inside overlay/reader; cleanup stored in `window.__kbTextObserverCleanup`. Probe with `consume=true` resets dirty flag.
- Restore removes wrappers/attrs/title, clears maps, dirty, token (new token next script), and calls `__kbTextObserverCleanup`.

**Tests (extend `PageScriptsTest`; add to existing JS-runner style in that file, using Robolectric/JS engine already used):**
- `incremental scan returns id and text for new nodes without resetting old ids`
- `incremental scan picks up late paragraph with next contiguous id`
- `scan ignores ticker text and chrome selector only when autoScope` (chrome skipped with autoScope true, included with false; ticker skipped always)
- `scan includes opacity zero and content visibility auto nodes`
- `dirty node is rewrapped and guard caps auto retries at two while manual resets` (call scan/apply repeatedly)
- `apply sets done state and records applied text; restore clears everything`
- `scan result includes attribute and title blocks with contiguous ids when enabled`
- `dom signature parser and probe parser read href token dirty`

- [ ] Steps: write new tests first, run targeted test → FAIL; implement; run `PageScriptsTest` → PASS; also run existing `PageScriptsTest` cases must pass. Commit `rewrite text scan scripts with marker state and incremental rescan`.

---

### Task 3: Controller — diagnostics, appendable queue, failed chunks, safe reset

**Files:**
- Modify: `app/src/main/java/com/rafiramadhan/komikbrowser/translator/TranslationModels.kt`
- Modify: `app/src/main/java/com/rafiramadhan/komikbrowser/translator/PageTranslationController.kt`
- Modify: `app/src/test/java/com/rafiramadhan/komikbrowser/translator/PageTranslationControllerTest.kt`

**Interfaces:**
- In `TranslationModels.kt`:
  - `enum class ScanTrigger { PAGE_FINISHED, SPA_ROUTE, DOM_SETTLE, MUTATION, SCROLL, MANUAL, RELOAD, TOGGLE_ON, BACK_FORWARD, NEXT_CHAPTER }`
  - `enum class ScanStopReason { DONE, CANCELLED, STALE_GENERATION, ERROR, EMPTY_PASS }`
  - `data class ScanDiagnostics(val url: String = "", val loadGeneration: Int = 0, val lastTrigger: ScanTrigger? = null, val scannedNodes: Int = 0, val skipped: Map<String, Int> = emptyMap(), val initialChunks: Int = 0, val totalChunks: Int = 0, val completedChunks: Int = 0, val failedChunks: Int = 0, val stopReason: ScanStopReason? = null)`
  - `PageTranslationState` add: `failedChunks: Int = 0`, `isScanningText: Boolean = false`, `scanDiagnostics: ScanDiagnostics? = null`, `loadGeneration: Int = 0`.
- On `PageTranslationController`:
  - `val loadGeneration: Int` getter.
  - `fun beginLoad(trigger: ScanTrigger = ScanTrigger.PAGE_FINISHED, url: String? = null): Int` — increments generation, cancels text+image jobs, clears text/image results, translations, errors, progress, `failedChunks`, `textWarnings`, `restoredForCurrentLoad=false`; keeps `tabPaused`, session counters, and settings-derived fields; returns new generation.
  - `fun appendScannedBlocks(generation: Int, blocks: List<ScannedTextBlock>, trigger: ScanTrigger = ScanTrigger.DOM_SETTLE, url: String? = null, stats: ScanStats? = null): Int` — reject (return 0) when generation mismatch, `tabPaused`, `restoredForCurrentLoad`, `isPlainText`, or block ids are not contiguous starting at current `textBlocks.size` (return -1 to signal resync needed; ruling documented). Otherwise append texts, chunk only new blocks with `PageTextChunker` (context lines = last 2 blocks of previous textBlocks), cache-hits fill `translationsById`, all-cached chunk counts DONE immediately, enqueue remaining, start worker if idle. `progressTotal` = chunks.size, `progressChunk` = DONE count, `isLoading` true while PENDING/IN_FLIGHT.
  - `fun retryFailedTextChunks()` — marks FAILED chunks PENDING (same position), resets `failedChunks`, `textWarnings`, `error`, starts worker. No-op when none failed.
  - `fun resetTextQueue(bypassCache: Boolean = false)` (internal used by `translateText`): keeps `textBlocks`, requeues all blocks respecting cache unless bypass.
  - Keep `onTextBlocks(blocks, plainText)` for `.txt`: resets textWarnings, failedChunks, diagnostics; uses new clean state.
  - Keep `translateText(bypassCache)` behavior tests; implement via shared queue helper.
  - `fun updateScanDiagnostics(...)` or controller updates state itself on append/worker finish; expose `markScanStopped(generation, reason)`; `fun setScanningText(generation: Int, scanning: Boolean)`.
  - `restartTranslation()` becomes `beginLoad`-like explicit reset preserving `tabPaused`, session counters, and synced settings; must NOT reset `sessionRequests`/`sessionCacheHits` to 0 (state shows current atomic values) and must keep `tabPaused`.
  - Worker: while queue has PENDING, pick next in order; set IN_FLIGHT; call `translateChunkAdaptive(settingsStore.state.value.ai, chunk, allowSplit=true)`; read `ai` per chunk; on success write `translationsById`, cache, mark DONE, update state `translations = pairsOf(textBlocks, translationsById)`, `applied = false`, progress counts, diagnostics; on failure mark FAILED, increment failedChunks/textWarnings, set error message, continue next. Finish: `textJob=null`, `isLoading=false`; error null when failedChunks==0, else last failure message.
  - `translateText` all-cached path: `progressChunk = progressTotal` (chunk count), failedChunks 0, textWarnings 0, error null.
  - `TranslationModels` helper `unifiedProgressText` unaffected except uses failedChunks? Keep textWarnings synced.

**Tests to add in `PageTranslationControllerTest` (use existing fake gateway style + `advanceUntilIdle`/runTest):**
1. `append pass grows total chunks without retranslating earlier batches` — first append 100 blocks (40/chunk → 3 chunks), wait/complete chunk 1-2, append 65 blocks → total 5; gateway calls only for chunks not cached; all 165 indices translated; earlier calls count unchanged.
2. `append with no blocks makes zero gateway calls`.
3. `append rejects stale generation and non contiguous ids` — returns 0 / -1 and leaves state unchanged.
4. `failed chunk does not stop later chunks and retry only resends failed chunk` — chunk 2 fails, chunk 3 done; failedChunks=1; retryFailedTextChunks → only chunk 2 content sent; after success failedChunks=0/textWarnings=0/error=null.
5. `append does not invalidate in-flight chunk; restore blocks append until manual reset` — while chunk in flight, append pass; result from original still lands; restore() then appendScannedBlocks returns 0.
6. `cached chunks complete without gateway call and grow progress` — preload cache via cache param; append cached blocks; progressTotal/progressChunk reflect done, gateway 0 calls.
7. `beginLoad and restart preserve tabPaused and session counters` — setTabPaused(true), cause a request/session count first, beginLoad/restartTranslation → tabPaused true, sessionRequests unchanged not 0; append rejected while paused.
8. `textWarnings resets on new load and after successful retranslate` — fail chunk, then onTextBlocks/beginLoad+append success → 0.
9. `diagnostics track trigger, stats, stop reason and counts` — start with beginLoad(MANUAL,url), append stats, finish → scanDiagnostics fields set; stale generation rejected.

- [ ] Write tests first (targeted run → FAIL compile/assert), implement models/controller, run `PageTranslationControllerTest` → PASS, existing tests must pass. Commit `add scan diagnostics and incremental appendable text queue`.

---

### Task 4: Reactive settings & live propagation

**Files:**
- Modify: `settings/AppSettingsStore.kt`
- Modify: `translator/TranslatorController.kt`
- Modify: `translator/PageTranslationController.kt`
- Modify: `ui/AppViewModel.kt`
- Modify: `ui/KomikBrowserApp.kt`
- Modify: `ui/BrowserScreen.kt` (`onSettingsChange` signature to transform)
- Modify: `translator/TranslationModels.kt` if needed (`TranslatorUiState` unchanged)
- Test: create `app/src/test/java/com/rafiramadhan/komikbrowser/settings/SettingsLiveUpdateTest.kt`; extend `TranslatorControllerTest`, `AppSettingsStoreTest`, `AiSettingsScreenTest`.

**Interfaces:**
- `AppSettingsStore`: `val state: StateFlow<BrowserSettings>`; `load()` returns `state.value`; `save(settings)` writes store then updates state; `fun update(transform: (BrowserSettings) -> BrowserSettings): BrowserSettings`.
- `AppViewModel`: `private val _settings = mutableStateOf(...)` or keep `var settings` synced by collecting `settingsStore.state` in `viewModelScope.launch`; `fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) { settingsStore.update(transform) }`; overload `updateSettings(next: BrowserSettings)` may stay for tests but must delegate save via store update? Ruling: change signature to transform; keep `fun updateSettings(next: BrowserSettings)` deprecated for old tests to avoid mass test break, implemented as `settingsStore.update { next }`? Risk lost update if tests pass snapshot. Better keep only transform and update compile errors (grep showed 13 call sites + tests maybe). Check tests before deciding. `BrowserScreen.onSettingsChange: ((BrowserSettings) -> BrowserSettings) -> Unit` or `onSettingsChange: (BrowserSettings.() -> BrowserSettings) -> Unit`. Use `onSettingsChange { it.copy(desktopMode = !it.desktopMode) }`? Simpler: keep `onSettingsChange: (BrowserSettings) -> Unit` but pass a transform lambda? Plan: change to `onSettingsChange: ((BrowserSettings) -> BrowserSettings) -> Unit = {}` and call `onSettingsChange { it.copy(...) }`; KomikBrowserApp passes `{ transform -> viewModel.updateSettings(transform) }`.
- `KomikBrowserApp`: replace every `viewModel.updateSettings(viewModel.settings.copy(...))` with `viewModel.updateSettings { it.copy(...) }`; `onSettingsChange = { transform -> viewModel.updateSettings(transform) }`.
- `TranslatorController`: collect `settingsStore.state` to update `state.ai` (and clear `availableModels` when endpoint changed? Task 6). `updateAiSettings` uses `settingsStore.update { it.copy(ai = next) }`; no direct `_state.ai` update needed except collector. `translateText`/`translateImage` read `settingsStore.state.value.ai`.
- `PageTranslationController`: init collects `settingsStore.state` in `scope.launch` and updates derived fields without touching results: `aiConfigured`, `nonVisionModel`, `autoTranslate`, `includeUiAttributes`, `translateTitle`, `skipLikelyNonComic`, `visibleOnly`, `readerTheme` (only if !isPlainText? design says field; keep readerTheme from settings), `readerZoom`, `imageConcurrency`, `mode = PageTranslationMode.valueOf(...)`. `set*` functions call `settingsStore.update { ... }` and rely on collector OR also update local state (keep local update for immediacy). `attachOrOpenPanel` keeps sync but also refresh cacheEntryCount.
- `PageTranslationController.translateText` worker reads `settingsStore.state.value.ai` per chunk (replace captured `ai` for gateway and cache key); `processImage` reads `settingsStore.state.value.ai` at image start and per slice detection.
- `AppViewModel` settings collect: `viewModelScope.launch { settingsStore.state.collect { settings = it } }` (ensure initial value set before start). Also `proxyController.apply`? not required; aiHostProvider loads reactive value.

**Tests (`SettingsLiveUpdateTest`, Robolectric/Compose as AiSettingsScreenTest):**
1. `ai model change is visible immediately in settings screen and store` — construct AppViewModel with InMemoryKeyValueStore; translatorController.updateAiSettings(model="glm-5.3"); assert viewModel.settings.ai.model, settingsStore.state.value.ai.model, SettingsScreen subtitle; then update other setting via transform (e.g. theme) → model still glm-5.3.
2. `page translation controller sees new model per chunk` — fake gateway/controller, queue 2 chunks with gate; change model after chunk 1 before chunk 2; assert chunk 2 request used new model; assert `aiConfigured` flips false→true after apiKey update.
3. `setAutoTranslate and setMode reflect in viewModel settings immediately` — call controller set methods, assert viewModel.settings.
4. `translator controller state ai updates when store changes externally` — update store AI via settingsStore.update, assert translatorController.state.ai.model.
5. Existing `AppSettingsStoreTest`/`TranslatorControllerTest`/`AiSettingsScreenTest` still pass (adapt if API changed).

- [ ] RED tests → FAIL; implement; GREEN; commit `make settings reactive and propagate live updates to translation`.

---

### Task 5: Wire shared translation cache + flush

**Files:**
- Modify: `ui/AppViewModel.kt`
- Test: `app/src/test/java/com/rafiramadhan/komikbrowser/translator/TranslationCacheWiringTest.kt`

**Interfaces:**
- `AppViewModel` exposes `val translationCache = TranslationCache(store)`; session factory passes `cache = translationCache`; `onCleared()` calls `translationCache.flush()`; `onAppBackground`? TranslationSessionManager owns controllers; simplest also flush in `onCleared` and add `flushCache()` call from App lifecycle? Ruling: flush on `onCleared` and after each `putText`/`putImage` schedule already debounced Handler; add flush when `Lifecycle.Event.ON_STOP`? BrowserScreen disappears when route changes? It stays mounted. Keep `onCleared` flush; also `BrowserScreen` Lifecycle ON_STOP can call `viewModel`? not accessible. Add `TranslationSessionManager.flushCaches()`? Skip; onCleared is enough for design.
- `PageTranslationController.clearCache()` clears shared cache and updates own state; sync others on `attachOrOpenPanel`/`syncSessionCounters` (already).
- `attachOrOpenPanel` refresh `cacheEntryCount`.

**Tests (`TranslationCacheWiringTest`):**
- `app view model sessions share one translation cache` — create AppViewModel with fake gateway (AiGateway fake counting calls) + InMemoryKeyValueStore; get two session controllers; translate same block in both (via onTextBlocks + translateText); second controller makes 0 additional gateway calls and sessionCacheHits > 0. (Use runTest + controller factory? AppViewModel uses viewModelScope requiring Main dispatcher; existing tests may set Main. If difficult, use `PageTranslationController` created via `viewModel.translationSessions.sessionFor("a")` and runBlocking with Robolectric main looper; follow patterns in existing tests that construct AppViewModel if any; otherwise test `TranslationCache` sharing by direct AppViewModel with injectable gateway.)
- `clear cache in one session affects other sessions` — after clear, second controller calls gateway again; cacheEntryCount 0 after attachOrOpenPanel.

- [ ] RED → implement → GREEN → commit `wire shared translation cache across sessions`.

---

### Task 6: Fix "Muat Model", retry-failed, and stale warnings wiring

**Files:**
- Modify: `translator/TranslatorController.kt` (`loadModels(baseUrl, apiKey)` / `AiSettings` overload, generation guard, clear list)
- Modify: `ui/translator/AiSettingsScreen.kt` (`onLoadModels` passes draft baseUrl/apiKey; clear chips when endpoint edited)
- Modify: `ui/BrowserScreen.kt` (`onRetryFailed` uses `retryFailedTextChunks`; `onTranslateAgain` text path uses beginLoad/full scan — actual wiring in Task 7 but here just text retry)
- Test: extend `TranslatorControllerTest`, `AiSettingsScreenTest`.

**Interfaces:**
- `fun TranslatorController.loadModels(baseUrl: String = settingsStore.state.value.ai.baseUrl, apiKey: String = settingsStore.state.value.ai.apiKey)`; keep no-arg `loadModels()` delegating to stored values for old tests. Generation counter `modelLoadGeneration`; at start clear `availableModels = emptyList()`, `isLoading=true`, `error=null`; on result only apply if generation current; on error also only if current.
- `AiSettingsScreen`: `onLoadModels = { controller.loadModels(baseUrl.trim(), apiKey.trim()) }`; when baseUrl/apiKey field changes, optionally keep list but hide when `state.availableModels` came from different endpoint — simplest: call `controller.clearAvailableModels()` on endpoint edit (add method) or track `modelsEndpoint` in state and filter. Ruling: add `modelsBaseUrl: String? = null` to TranslatorUiState; `loadModels` sets it on success; UI shows chips only when `state.modelsBaseUrl == baseUrl.trim() && state.modelsApiKeyHash == apiKey.trim().hashCode()`? Simpler hide when `state.modelsBaseUrl != baseUrl.trim()`. Use baseUrl only (do not store api key). Add `modelsBaseUrl: String? = null` to TranslatorUiState.
- `BrowserScreen.onRetryFailed`: `if (s.mode != IMAGE) translator.retryFailedTextChunks()` (only if failedChunks>0; method no-op otherwise) and images retry as before.

**Tests:**
- `loadModels uses draft endpoint instead of saved settings` — fake gateway records baseUrl/apiKey; saved baseUrl A, call `loadModels("http://B/v1","keyB")` → gateway got B; `modelsBaseUrl == "http://B/v1"`.
- `loadModels clears stale models and ignores older response` — gate first request, start second; complete first after second; availableModels only second result; list cleared at start.
- `retry failed button only resends failed chunks` — controller-level already in Task 3; add a browser/panel-level test if feasible; at least assert BrowserScreen uses `retryFailedTextChunks` via existing UI test harness if available; otherwise `PageTranslatorPanelTest` with fake controller state failedChunks and callback verifies. Document.
- `AiSettingsScreen loads models from edited fields` — compose test edit ai-base-url then click load; fake gateway sees edited URL.

- [ ] RED → implement → GREEN → commit `fix model loading and retry failed semantics`.

---

### Task 7: Trigger pipeline & incremental rescan in `BrowserScreen`

**Files:**
- Modify: `translator/AutoTranslateTriggers.kt`
- Modify: `ui/BrowserScreen.kt`
- Test: extend `ui/TranslatorAutoGuardsTest.kt` or new `translator/AutoTranslatePipelineTest.kt` (pure policy parts).

**Interfaces:**
- `AutoTranslateTriggers.action` keep signature; adjust: RELOAD → RESET_AND_COLLECT; markersComplete → NONE (bfcache/restored marker); else COLLECT. Add pure helper `fun shouldRunFollowUpPass(kind: PageLoadKind?, autoTranslate: Boolean, restored: Boolean, tabPaused: Boolean, isPlainText: Boolean, mode: PageTranslationMode): Boolean`? Use `TextRescanPolicy.shouldRunAutoRescan`.
- `BrowserScreen` core:
  - Add `scanGenByTab = remember { mutableMapOf<String, Int>() }`, `scanInFlight = remember { mutableSetOf<String>() }`, `rescanJobs = remember { mutableMapOf<String, Job>() }`, `observerAttached = remember { mutableSetOf<String>() }`, `sessionDocToken = remember { mutableMapOf<String, String?>() }`.
  - `fun runTextScan(tabId: String, view: WebView, target: PageTranslationController, generation: Int, reset: Boolean, autoScope: Boolean, manual: Boolean, trigger: ScanTrigger, onDone: (Int) -> Unit = {})`: loop `scanTextScript(reset = reset && firstCall, includeAttrs = target.state.value.includeUiAttributes, includeTitle = target.state.value.translateTitle, autoScope = autoScope, manual = manual)` up to 200 calls; parse `TextScanResult`; if null stop; if reset first call then target.beginLoad(trigger) before script? Order: call `target.beginLoad(trigger, url)` first to get gen, then scan with reset=true. Accumulate blocks; append each batch via `target.appendScannedBlocks(generation, batch.blocks, trigger, url, batch.stats)` (only after full scan? design says loop then append; append per call is fine but contiguous ids across calls; if more=true call again and append next; if append returns -1 schedule resync). On finish call `target.markScanStopped(generation, DONE/EMPTY_PASS/STALE_GENERATION/ERROR)`, set `isScanningText=false`, attach observer/probe when auto conditions; schedule follow-up passes (+1500/+3500 ms) for initial automatic loads.
  - `waitForDomSettle(view, tabId, onSettled)`: poll `domSignatureScript()` every 150 ms with `DomSettleTracker`; max 3000 ms; call onSettled.
  - `autoCollectForTab`: after marker action:
    - if state.tabPaused return.
    - Determine kind/action; for RELOAD/NAVIGATION/SPA/TOGGLE_ON: if action RESET_AND_COLLECT/COLLECT → `beginLoad` via runTextScan(reset=true) after settle; for TEXT/ALL; IMAGE unchanged (collect images as before). For SPA route: call autoCollectForTab with kind SPA; if document token changed (`probe token`) treat as new load reset=true; else SPA reset=true for text. Content swap detection: if scan stats.replaced? use result.stats with `TextRescanPolicy.shouldTreatAsContentSwap(missing, appliedTotal)` — controller/JS compute? Plan: `TextScanResult.stats` has `replaced` (missing applied ids) but need appliedTotal: use JS payload add `appliedTotal`? Ruling: add `appliedTotal` field to `ScanStats`? Simpler: JS `stats.replaced` = missing applied ids and `stats.appliedTotal` = total keys in `__kbTrApplied` before scan; add `appliedTotal` to ScanStats? Task 2 signature has no appliedTotal; ruling: in Task 7 treat swap if `result.stats.replaced >= 4 && result.stats.replaced * 2 >= result.stats.appliedTotal` by adding `appliedTotal` to ScanStats in Task 2. Plan amend Task 2 `ScanStats` add `appliedTotal: Int = 0`. If swap detected after incremental scan → `beginLoad` + reset scan (avoid loop: only once per pass).
    - For TEXT/ALL when auto on: `runTextScan` reset=true, autoScope=false; on append/worker start translation via `startTranslationOn(target, tabId, url)` if autoTranslate and not paused. For `.txt` path unchanged.
  - Remove/stop using old `collectTextInto` for DOM path; keep for `.txt` preparePlainText.
  - Observer & probe loop: `LaunchedEffect(activeTab?.id, pageState.autoTranslate, pageState.mode, pageState.restoredForCurrentLoad, pageState.isPlainText)`; condition `TextRescanPolicy.shouldRunAutoRescan(...)`; for active tab attach observer once via `textRescanObserverScript`; loop delay 800; probe `textRescanProbeScript(consume=true)`; if href normalized differs from `session.lastUrl` or token differs from stored token → treat as new load/route: call `beginLoad` + settle + reset scan; else if dirty → run incremental scan (`reset=false`, autoScope=true, trigger MUTATION) unless scan in flight, then start append/worker; cleanup: `removeTextRescanObserverScript` on leaving/tab change/dispose/restore/auto off. Also scroll: observer script handles scroll flag.
  - PageFinished: existing autoCollectForTab handles; after initial scan schedule follow-up passes at 1500/3500 ms; track jobs per tab and cancel on new navigation/tab close/dispose.
  - Rescan remaining callback: `runTextScan(reset=false, autoScope=false, manual=true, trigger=MANUAL)`; if `restoredForCurrentLoad` → clear flag + beginLoad + reset scan first (per spec: manual clears restore and full reset from original DOM). If auto off still start worker for appended blocks (`target.state.value.autoTranslate` check off? design says manual works regardless of auto; call `startTranslationOn` only auto; for manual rescan, directly `target.translateText()`? Wait appendScannedBlocks auto-starts worker when it adds blocks; design says worker runs even if auto off for manual rescan; implement appendScannedBlocks starts worker regardless of autoTranslate (controller doesn't know auto condition except append invoked by scan). So manual scan appends and worker starts.)
  - "Terjemahkan Ulang Semua" (`onTranslateAgain` text): clear restored, `beginLoad(RESET_AND_COLLECT?)` + scan reset=true manual=true autoScope=false; then `target.translateText(bypassCache=true)` — but translateText requeues all blocks with bypassCache after scan; since appendScannedBlocks may already start worker with cache not bypassed, need `beginLoad` first then scan with a flag to not auto-start? Ruling: implement `runTextScan(..., translateAfter: Boolean = false)` or after scan calls `target.translateText(bypassCache = true)`; appendScannedBlocks starts worker on append, so instead pass `autoStart = manualTranslateAgain`? Simpler: `runTextScan` accumulates all blocks across calls then appends once at end; for translate-again call `target.beginLoad`, scan reset=true accumulating blocks (do not append until complete), then `target.setPlainText?`; add controller method `fun replaceTextBlocksForRetranslate(blocks, generation, bypassCache)`? To keep plan manageable: run scan loop collecting all blocks; then `target.onTextBlocks(blocks)` + `target.translateText(bypassCache=true)` for full retranslate (bypass cache; onTextBlocks clears state). For normal scan use appendScannedBlocks per call? Accumulate all blocks then append once at end; but very long chapter can exceed memory? 50k blocks cap removed; list fine up to memory. Ruling: runTextScan accumulates all new blocks across calls then calls `beginLoad` (already before scan) and appends once via `appendScannedBlocks(generation, allBlocks, ...)` (or `onTextBlocks` + manual bypass for retranslate). For incremental scan (reset=false), accumulate batches across calls then append once. This simplifies invariants and avoids intermediate partial queue; but progress doesn't start until DOM walk done (<1s typically). Good.
  - For `runTextScan(reset=true)`: call `target.beginLoad(trigger, url)` before scan; scan script reset=true only on first call; subsequent calls reset=false.
  - If scan returns `more=true`, call again with reset=false, accumulate; max 200 calls; if still more → stop with reason ERROR/limit.
  - Update `session.lastUrl` normalized after starting scan; store token.
  - Image path unchanged mostly; remove old `MAX_COLLECTED_TEXT_BLOCKS` usage in DOM path.

**Pure tests (`AutoTranslatePipelineTest`):** `route url fragment ignored`, `shouldRunAutoRescan matrix`, `chrome selector excludes only auto scope` (JS test already), `post load delays`, `content swap`, maybe `token change means new document`. Also adapt `TranslatorAutoGuardsTest` existing expectations; add tests if AutoTranslateTriggers signature unchanged.

- [ ] RED pure tests → implement helper first, then BrowserScreen; compile `:app:compileDebugKotlin`; run relevant tests → GREEN; commit `add reliable next-chapter trigger pipeline and incremental rescan`.

---

### Task 8: Panel UI — rescan, diagnostics, live batch counts

**Files:**
- Modify: `ui/translator/PageTranslatorPanel.kt`
- Modify: `ui/BrowserScreen.kt` (wire `onRescanRemaining`)
- Test: `app/src/test/java/com/rafiramadhan/komikbrowser/ui/PageTranslatorPanelTest.kt`

**Interfaces:**
- `PageTranslatorPanel` add param `onRescanRemaining: () -> Unit = {}` (default keeps old tests compiling).
- Expanded panel (non `.txt`):
  - Button "Pindai Ulang Sisa" tag `page-translator-rescan-remaining`, shown when `state.textBlocks.isNotEmpty() || state.autoTranslate`; onClick `onRescanRemaining`; enabled `!state.isScanningText`.
  - Diagnostic line tag `page-translator-scan-summary` when `state.scanDiagnostics != null` or blocks nonempty: `"${state.textBlocks.size} blok • ${state.progressTotal} batch • ${state.failedChunks} gagal"` (use failedChunks if >0 else textWarnings? spec says failedChunks; `failedChunks` authoritative).
  - Mini-bar: `miniStatusText` when `isScanningText && progressTotal == 0` → "Memindai teks baru…"; progress shows "Teks x/y" with progressChunk/progressTotal (already). Keep existing tags.
  - "Ulangi Gagal" shown when `failedChunks > 0 || imageProgressFailed > 0 || textWarnings > 0`.
  - "Terjemahkan Ulang Semua"/existing "Terjemahkan Ulang" tag `page-translator-retranslate` stays; label update if desired no tag change.
- `BrowserScreen` pass `onRescanRemaining = { ... }` invoking runTextScan manual per Task 7; also existing `onTranslateAgain` text route uses full reset+bypass; `onRetryFailed` updated Task 6.

**Tests (extend `PageTranslatorPanelTest`):**
- `rescan remaining button invokes callback and has tag` — set composer with controller state textBlocks non-empty; onNodeWithTag("page-translator-rescan-remaining").performClick(); assert callback.
- `scan summary shows block batch failed counts` — state textBlocks 142, progressTotal 5, failedChunks 0 → text "142 blok • 5 batch • 0 gagal".
- `mini bar shows scanning new text and live batch totals` — state isScanningText true progressTotal 0 → "Memindai teks baru…"; progressTotal 3 progressChunk 1 → contains "1/3".
- `retry failed appears when failedChunks > 0` and after 0 hidden (if textWarnings synced).

- [ ] RED tests → implement panel + wire callback → GREEN `PageTranslatorPanelTest`; commit `add rescan remaining action and scan diagnostics to translator panel`.

---

### Task 9: Full verification & device checklist

**Files:**
- Create: `docs/superpowers/device-checks/2027-01-01-auto-translate-next-chapter.md` (manual checklist, not log)
- No production code unless failures.

- [ ] Run full suite: `.\gradlew.bat :app:testDebugUnitTest --rerun --console=plain`; expect BUILD SUCCESSFUL, 0 failures; capture summary tail in ledger.
- [ ] Run `.\gradlew.bat :app:assembleDebug --console=plain`; expect BUILD SUCCESSFUL.
- [ ] Write device checklist covering: next chapter full reload; SPA/AJAX/pjax; same-URL content swap; back/forward bfcache & fresh; late paragraphs append (`3/3`→`5/5`) without old chunks resent; manual "Pindai Ulang Sisa"; "Terjemahkan Ulang Semua"; "Ulangi Gagal"; "Kembalikan Asli" stops rescan; ticker/clock page no AI loop; `opacity:0`/`content-visibility` text captured; `content://`/`.txt` unaffected; ganti model AI langsung berlaku tanpa restart dan bertahan setelah setting lain diubah.
- [ ] Commit docs `add device verification checklist for next-chapter translation`.

## Plan-level completion

All tasks complete, full suite + assembleDebug green, fresh whole-branch review dispatched, Critical/Important fixed with RED→GREEN tests, then finish branch per `finishing-a-development-branch`.
