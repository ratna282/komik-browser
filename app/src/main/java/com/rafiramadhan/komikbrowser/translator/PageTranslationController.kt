package com.rafiramadhan.komikbrowser.translator

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger

class PageTranslationController(
    private val scope: CoroutineScope,
    private val settingsStore: AppSettingsStore,
    private val gateway: AiGateway,
    private val imageLoader: PageImageLoader,
    private val cache: TranslationCache? = null,
    private val detector: ImageTextDetector = VisionImageTextDetector(gateway),
    private val imageTimeoutMs: Long = IMAGE_TIMEOUT_MS,
) {
    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<PageTranslationState> = _state.asStateFlow()

    private enum class TextChunkStatus { PENDING, IN_FLIGHT, DONE, FAILED }

    private data class QueuedTextChunk(
        val chunk: TextChunk,
        var status: TextChunkStatus = TextChunkStatus.PENDING,
        var error: String? = null,
        val bypassCache: Boolean = false,
    )

    private val textQueue = mutableListOf<QueuedTextChunk>()
    private val translationsById = linkedMapOf<Int, String>()
    private var loadGenerationCounter = 0
    val loadGeneration: Int get() = _state.value.loadGeneration

    private var textVersion = 0
    private var imageVersion = 0
    private var textJob: Job? = null
    private var imageJob: Job? = null
    @Volatile private var backgroundPaused = false
    @Volatile private var isBackgroundTab = false
    private var resumeImageOnUnpause = false
    private var lastImageOnlyVisible = false
    private var lastImageReferer: String? = null
    private var lastImageUserAgent: String? = null
    private var lastImageCookie: String? = null
    private var lastImageBypassCache = false
    @Volatile private var rateLimitedToSingle = false
    private val sessionRequests = AtomicInteger(0)
    private val sessionCacheHits = AtomicInteger(0)

    private val settingsScope: CoroutineScope = CoroutineScope(scope.coroutineContext + SupervisorJob()).also { child ->
        scope.coroutineContext[Job]?.invokeOnCompletion { child.cancel() }
    }

    init {
        _state.update { it.copy(cacheEntryCount = cache?.entryCount() ?: 0) }
        applySettings(settingsStore.state.value)
        settingsScope.launch {
            settingsStore.state.collect { settings -> applySettings(settings) }
        }
    }

    /** Sinkronkan field turunan dari store tanpa menyentuh hasil/progress yang sedang berjalan. */
    private fun applySettings(settings: com.rafiramadhan.komikbrowser.settings.BrowserSettings) {
        val mode = runCatching { PageTranslationMode.valueOf(settings.translationMode) }
            .getOrDefault(PageTranslationMode.TEXT)
        val ai = settings.ai
        _state.update { s ->
            s.copy(
                mode = mode,
                visibleOnly = settings.translationVisibleOnly,
                autoTranslate = settings.autoTranslatePages,
                readerTheme = settings.readerTheme,
                readerZoom = settings.readerZoom.coerceIn(MIN_ZOOM, MAX_ZOOM),
                imageConcurrency = settings.imageConcurrency.coerceIn(1, 2),
                includeUiAttributes = settings.includeUiAttributes,
                translateTitle = settings.translateTitle,
                skipLikelyNonComic = settings.skipLikelyNonComic,
                aiConfigured = ai.apiKey.isNotBlank() && ai.model.isNotBlank() && ai.baseUrl.isNotBlank(),
                nonVisionModel = isNonVisionModel(ai.model),
            )
        }
    }

    private fun syncSessionCounters() {
        _state.update {
            it.copy(
                sessionRequests = sessionRequests.get(),
                sessionCacheHits = sessionCacheHits.get(),
                cacheEntryCount = cache?.entryCount() ?: 0,
            )
        }
    }

    /** Hapus seluruh cache terjemahan (teks + gambar). */
    fun clearCache() {
        cache?.clearCache()
        _state.update { it.copy(cacheEntryCount = cache?.entryCount() ?: 0) }
    }

    /** Intip gambar asli tanpa menghapus hasil terjemahan. */
    fun togglePeekOriginal() {
        _state.update { it.copy(peekOriginal = !it.peekOriginal) }
    }

    fun setPeekOriginal(on: Boolean) {
        _state.update { it.copy(peekOriginal = on) }
    }

    /** Jeda dengan sengaja di tab ini: batalkan proses berjalan dan blokir auto-translate. */
    fun setTabPaused(paused: Boolean) {
        if (paused) {
            if (_state.value.imageBatchRunning) resumeImageOnUnpause = true
            invalidatePending()
            _state.update { state ->
                state.copy(
                    tabPaused = true,
                    isLoading = false,
                    imageBatchRunning = false,
                    imageItems = state.imageItems.map { item ->
                        if (item.status == ImageItemStatus.TRANSLATING) {
                            item.copy(status = ImageItemStatus.PENDING)
                        } else {
                            item
                        }
                    },
                )
            }
        } else {
            _state.update { it.copy(tabPaused = false) }
            val st = _state.value
            if (!st.restoredForCurrentLoad && textQueue.any { it.status == TextChunkStatus.PENDING }) {
                _state.update { it.copy(isLoading = true) }
                startTextWorker(textVersion)
            }
            if (resumeImageOnUnpause && !st.restoredForCurrentLoad && st.images.isNotEmpty()) {
                resumeImageOnUnpause = false
                startImageBatch(
                    onlyVisible = lastImageOnlyVisible,
                    referer = lastImageReferer,
                    userAgent = lastImageUserAgent,
                    cookie = lastImageCookie,
                    bypassCache = lastImageBypassCache,
                    onlyPending = true,
                )
            } else {
                resumeImageOnUnpause = false
            }
        }
    }

    fun setTabActive(active: Boolean) {
        isBackgroundTab = !active
    }

    /** Lepas seluruh job saat tab ditutup. */
    fun close() {
        invalidatePending()
        backgroundPaused = true
        settingsScope.cancel()
        _state.update { it.copy(isLoading = false, imageBatchRunning = false) }
    }

    private fun initialState(): PageTranslationState {
        val settings = settingsStore.load()
        val mode = runCatching { PageTranslationMode.valueOf(settings.translationMode) }
            .getOrDefault(PageTranslationMode.TEXT)
        return PageTranslationState(
            mode = mode,
            visibleOnly = settings.translationVisibleOnly,
            autoTranslate = settings.autoTranslatePages,
            readerTheme = settings.readerTheme,
            readerZoom = settings.readerZoom.coerceIn(MIN_ZOOM, MAX_ZOOM),
            imageConcurrency = settings.imageConcurrency.coerceIn(1, 2),
            includeUiAttributes = settings.includeUiAttributes,
            translateTitle = settings.translateTitle,
            skipLikelyNonComic = settings.skipLikelyNonComic,
            aiConfigured = settings.ai.apiKey.isNotBlank() && settings.ai.model.isNotBlank() && settings.ai.baseUrl.isNotBlank(),
            nonVisionModel = isNonVisionModel(settings.ai.model),
        )
    }

    private fun isNonVisionModel(model: String): Boolean {
        val m = model.trim().lowercase()
        return m.contains("non-vision") || m.contains("nonvision") || m.contains("text-only") || m.contains("text only")
    }

    fun setIncludeUiAttributes(enabled: Boolean) {
        updateSettings { it.copy(includeUiAttributes = enabled) }
        _state.update { it.copy(includeUiAttributes = enabled) }
    }

    fun setTranslateTitle(enabled: Boolean) {
        updateSettings { it.copy(translateTitle = enabled) }
        _state.update { it.copy(translateTitle = enabled) }
    }

    private fun updateSettings(transform: (com.rafiramadhan.komikbrowser.settings.BrowserSettings) -> com.rafiramadhan.komikbrowser.settings.BrowserSettings) {
        settingsStore.update(transform)
    }

    /** Hook lifecycle: jeda pemrosesan gambar di tab latar belakang. */
    fun pauseBackground() {
        backgroundPaused = true
    }

    /** Hook lifecycle: lanjutkan pemrosesan saat tab kembali aktif. */
    fun resumeBackground() {
        backgroundPaused = false
    }

    fun setImageConcurrency(value: Int) {
        val normalized = value.coerceIn(1, 2)
        updateSettings { it.copy(imageConcurrency = normalized) }
        _state.update { it.copy(imageConcurrency = normalized) }
    }

    /** Membuka panel tanpa membatalkan/menghapus proses yang sedang berjalan. */
    fun attachOrOpenPanel() {
        applySettings(settingsStore.state.value)
        syncSessionCounters()
    }

    /**
     * Reset aman untuk load/chapter baru: batalkan job dan kosongkan hasil teks/gambar,
     * tetapi pertahankan `tabPaused`, penghitung sesi, dan field turunan pengaturan.
     */
    fun beginLoad(trigger: ScanTrigger = ScanTrigger.PAGE_FINISHED, url: String? = null): Int {
        invalidatePending()
        loadGenerationCounter++
        val gen = loadGenerationCounter
        textQueue.clear()
        translationsById.clear()
        _state.update { s ->
            s.copy(
                loadGeneration = gen,
                textBlocks = emptyList(),
                translations = null,
                applied = false,
                error = null,
                isLoading = false,
                isPlainText = false,
                progressChunk = 0,
                progressTotal = 0,
                failedChunks = 0,
                textWarnings = 0,
                restoredForCurrentLoad = false,
                isScanningText = false,
                scanDiagnostics = ScanDiagnostics(
                    url = url.orEmpty(),
                    loadGeneration = gen,
                    lastTrigger = trigger,
                ),
                images = emptyList(),
                imageItems = emptyList(),
                selectedImage = null,
                selectedImageBytes = null,
                imageResult = null,
                imageBatchRunning = false,
                imageProgressTotal = 0,
                imageProgressDone = 0,
                imageProgressFailed = 0,
                peekOriginal = false,
                isThrottledToSingle = false,
                sessionRequests = sessionRequests.get(),
                sessionCacheHits = sessionCacheHits.get(),
                cacheEntryCount = cache?.entryCount() ?: 0,
            )
        }
        return gen
    }

    /** Mengulang terjemahan dari awal: batalkan job lalu reset status. */
    fun restartTranslation() {
        beginLoad(ScanTrigger.RELOAD)
    }

    fun setScanningText(generation: Int, scanning: Boolean) {
        if (generation != _state.value.loadGeneration) return
        _state.update { it.copy(isScanningText = scanning) }
    }

    fun markScanStopped(generation: Int, reason: ScanStopReason) {
        if (generation != _state.value.loadGeneration) return
        _state.update { s ->
            s.copy(
                isScanningText = false,
                scanDiagnostics = (s.scanDiagnostics ?: ScanDiagnostics(loadGeneration = generation))
                    .copy(stopReason = reason),
            )
        }
    }

    /** Tambahkan blok hasil scan incremental; hanya blok baru yang diterjemahkan. */
    fun appendScannedBlocks(
        generation: Int,
        blocks: List<ScannedTextBlock>,
        trigger: ScanTrigger = ScanTrigger.DOM_SETTLE,
        url: String? = null,
        stats: ScanStats? = null,
    ): Int {
        if (generation != _state.value.loadGeneration) return 0
        val current = _state.value
        if (current.tabPaused || current.restoredForCurrentLoad || current.isPlainText) return 0
        val expectedStart = current.textBlocks.size
        blocks.forEachIndexed { index, block ->
            if (block.id != expectedStart + index) return -1
        }
        if (blocks.isEmpty()) {
            _state.update { s ->
                s.copy(
                    scanDiagnostics = mergeDiagnostics(
                        s.scanDiagnostics, generation, trigger, url, stats,
                        totalChunks = textQueue.size,
                        done = textQueue.count { it.status == TextChunkStatus.DONE },
                        failed = textQueue.count { it.status == TextChunkStatus.FAILED },
                    ),
                )
            }
            return 0
        }
        val texts = blocks.map { it.text }
        val previousTail = current.textBlocks
            .takeLast(PageTextChunker.MAX_CONTEXT_LINES)
            .flatMap { it.split('\n') }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .takeLast(PageTextChunker.MAX_CONTEXT_LINES)
        val rawChunks = PageTextChunker.chunk(texts).mapIndexed { index, chunk ->
            if (index == 0 && previousTail.isNotEmpty()) chunk.copy(context = previousTail) else chunk
        }
        rawChunks.forEach { chunk ->
            val absolute = chunk.copy(
                indices = chunk.indices.map { expectedStart + it },
                blocks = chunk.blocks,
            )
            enqueueChunk(absolute, bypassCache = false)
        }
        val done = textQueue.count { it.status == TextChunkStatus.DONE }
        val failed = textQueue.count { it.status == TextChunkStatus.FAILED }
        val hasPending = textQueue.any { it.status == TextChunkStatus.PENDING }
        val workerActive = textJob?.isActive == true
        val version = textVersion
        _state.update { s ->
            val newBlocks = s.textBlocks + texts
            s.copy(
                textBlocks = newBlocks,
                translations = if (translationsById.isEmpty()) null else pairsOf(newBlocks, translationsById),
                applied = false,
                error = if (translationsById.isNotEmpty()) null else s.error,
                isLoading = hasPending || workerActive,
                progressTotal = textQueue.size,
                progressChunk = done,
                failedChunks = failed,
                textWarnings = failed,
                scanDiagnostics = mergeDiagnostics(
                    s.scanDiagnostics, generation, trigger, url, stats,
                    totalChunks = textQueue.size,
                    done = done,
                    failed = failed,
                ),
            )
        }
        syncSessionCounters()
        if (hasPending) startTextWorker(version)
        return blocks.size
    }

    private fun mergeDiagnostics(
        base: ScanDiagnostics?,
        generation: Int,
        trigger: ScanTrigger,
        url: String?,
        stats: ScanStats?,
        totalChunks: Int,
        done: Int,
        failed: Int,
    ): ScanDiagnostics {
        val d = base ?: ScanDiagnostics(loadGeneration = generation)
        val mergedSkipped = LinkedHashMap(d.skipped)
        stats?.skipped?.forEach { (k, v) -> mergedSkipped[k] = (mergedSkipped[k] ?: 0) + v }
        val firstScan = d.totalChunks == 0 && d.initialChunks == 0
        return d.copy(
            url = url?.takeIf { it.isNotEmpty() } ?: d.url,
            loadGeneration = generation,
            lastTrigger = trigger,
            scannedNodes = d.scannedNodes + (stats?.scanned ?: 0),
            skipped = mergedSkipped,
            initialChunks = if (firstScan) totalChunks else d.initialChunks,
            totalChunks = totalChunks,
            completedChunks = done,
            failedChunks = failed,
        )
    }

    private fun invalidateText() {
        textVersion++
        textJob?.cancel()
        textJob = null
        textQueue.forEach { if (it.status == TextChunkStatus.IN_FLIGHT) it.status = TextChunkStatus.PENDING }
    }

    private fun invalidateImage() {
        imageVersion++
        imageJob?.cancel()
        imageJob = null
    }

    private fun invalidatePending() {
        invalidateText()
        invalidateImage()
    }

    fun openPanel() {
        restartTranslation()
    }

    fun setAutoTranslate(on: Boolean) {
        settingsStore.update { it.copy(autoTranslatePages = on) }
        _state.update { it.copy(autoTranslate = on) }
    }

    fun setMode(mode: PageTranslationMode) {
        val previous = _state.value.mode
        updateSettings { it.copy(translationMode = mode.name) }
        val wasText = previous == PageTranslationMode.TEXT || previous == PageTranslationMode.ALL
        val willText = mode == PageTranslationMode.TEXT || mode == PageTranslationMode.ALL
        val wasImage = previous == PageTranslationMode.IMAGE || previous == PageTranslationMode.ALL
        val willImage = mode == PageTranslationMode.IMAGE || mode == PageTranslationMode.ALL
        val sameMode = previous == mode
        val dropText = (wasText && !willText) || (sameMode && mode == PageTranslationMode.IMAGE)
        val dropImage = (wasImage && !willImage) || (sameMode && mode == PageTranslationMode.TEXT)
        if (dropText) invalidateText()
        if (dropImage) invalidateImage()
        _state.update { state ->
            state.copy(
                mode = mode,
                isLoading = if (dropText) false else state.isLoading,
                error = null,
                translations = if (dropText) null else state.translations,
                applied = if (dropText) false else state.applied,
                progressChunk = if (dropText) 0 else state.progressChunk,
                progressTotal = if (dropText) 0 else state.progressTotal,
                imageBatchRunning = if (dropImage) false else state.imageBatchRunning,
                imageItems = if (dropImage) {
                    state.imageItems.map { item ->
                        if (item.status == ImageItemStatus.TRANSLATING) {
                            item.copy(status = ImageItemStatus.PENDING)
                        } else {
                            item
                        }
                    }
                } else {
                    state.imageItems
                },
            )
        }
    }

    fun onTextBlocks(blocks: List<String>, plainText: Boolean = false) {
        invalidateText()
        textQueue.clear()
        translationsById.clear()
        _state.update {
            it.copy(
                textBlocks = blocks,
                translations = null,
                applied = false,
                error = null,
                isLoading = false,
                isPlainText = plainText,
                readerTheme = if (plainText) it.readerTheme else "default",
                readerZoom = if (plainText) it.readerZoom else 100,
                progressChunk = 0,
                progressTotal = 0,
                failedChunks = 0,
                textWarnings = 0,
                isScanningText = false,
                scanDiagnostics = null,
            )
        }
    }

    fun setReaderTheme(theme: String) {
        val normalized = when (theme.trim().lowercase()) {
            "sepia" -> "sepia"
            "dark" -> "dark"
            else -> "default"
        }
        updateSettings { it.copy(readerTheme = normalized) }
        _state.update { it.copy(readerTheme = normalized) }
    }

    fun setReaderZoom(zoomPercent: Int) {
        val clamped = zoomPercent.coerceIn(MIN_ZOOM, MAX_ZOOM)
        updateSettings { it.copy(readerZoom = clamped) }
        _state.update { it.copy(readerZoom = clamped) }
    }

    fun translateText(bypassCache: Boolean = false) {
        if (_state.value.tabPaused) return
        invalidateText()
        val blocks = _state.value.textBlocks
        if (blocks.isEmpty()) {
            _state.update { it.copy(error = "Tidak ada teks di halaman.", isLoading = false) }
            return
        }
        val version = textVersion
        textQueue.clear()
        translationsById.clear()
        PageTextChunker.chunk(blocks).forEach { chunk -> enqueueChunk(chunk, bypassCache) }
        syncSessionCounters()
        _state.update { s ->
            s.copy(
                isLoading = textQueue.isNotEmpty(),
                error = null,
                failedChunks = 0,
                textWarnings = 0,
                translations = null,
                applied = false,
                progressChunk = 0,
                progressTotal = textQueue.size,
                scanDiagnostics = s.scanDiagnostics?.copy(
                    totalChunks = textQueue.size,
                    completedChunks = 0,
                    failedChunks = 0,
                ),
            )
        }
        startTextWorker(version)
    }

    /** "Ulangi Gagal" teks: hanya chunk berstatus FAILED yang diulang. */
    fun retryFailedTextChunks() {
        if (_state.value.tabPaused) return
        if (textQueue.none { it.status == TextChunkStatus.FAILED }) return
        textQueue.forEach {
            if (it.status == TextChunkStatus.FAILED) {
                it.status = TextChunkStatus.PENDING
                it.error = null
            }
        }
        val version = textVersion
        _state.update {
            it.copy(
                isLoading = true,
                error = null,
                failedChunks = 0,
                textWarnings = 0,
            )
        }
        startTextWorker(version)
    }

    private fun enqueueChunk(chunk: TextChunk, bypassCache: Boolean) {
        textQueue += QueuedTextChunk(chunk, TextChunkStatus.PENDING, bypassCache = bypassCache)
    }

    private fun startTextWorker(version: Int) {
        if (textJob?.isActive == true) return
        textJob = scope.launch {
            try {
                while (true) {
                    if (version != textVersion) return@launch
                    val queued = textQueue.firstOrNull { it.status == TextChunkStatus.PENDING } ?: break
                    queued.status = TextChunkStatus.IN_FLIGHT
                    // Model/bahasa/gaya dibaca per chunk agar perubahan setting langsung berlaku.
                    val ai = settingsStore.state.value.ai
                    val missingIndices = mutableListOf<Int>()
                    val missingBlocks = mutableListOf<String>()
                    queued.chunk.indices.forEachIndexed { local, index ->
                        val block = queued.chunk.blocks.getOrNull(local) ?: return@forEachIndexed
                        val hit = if (queued.bypassCache) null else cache?.let { it.getText(textKeyFor(it, block, ai)) }
                        if (!hit.isNullOrBlank()) {
                            translationsById[index] = hit
                            sessionCacheHits.incrementAndGet()
                        } else {
                            missingIndices += index
                            missingBlocks += block
                        }
                    }
                    var result: List<String?>? = null
                    val allCached = missingIndices.isEmpty()
                    if (!allCached) {
                        sessionRequests.incrementAndGet()
                        result = try {
                            translateChunkAdaptive(
                                ai,
                                queued.chunk.copy(indices = missingIndices, blocks = missingBlocks),
                                allowSplit = true,
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (version == textVersion) {
                                queued.status = TextChunkStatus.FAILED
                                queued.error = e.message ?: GENERIC_ERROR
                                val failed = textQueue.count { it.status == TextChunkStatus.FAILED }
                                _state.update { s ->
                                    if (version != textVersion) {
                                        s
                                    } else {
                                        s.copy(
                                            failedChunks = failed,
                                            textWarnings = failed,
                                            error = queued.error,
                                            scanDiagnostics = s.scanDiagnostics?.copy(failedChunks = failed),
                                        )
                                    }
                                }
                            }
                            null
                        }
                    }
                    syncSessionCounters()
                    if (version != textVersion) return@launch
                    if (result != null) {
                        result.forEachIndexed { localIndex, translated ->
                            val text = translated?.trim()
                            val originalIndex = missingIndices.getOrNull(localIndex)
                            val originalBlock = missingBlocks.getOrNull(localIndex)
                            if (originalIndex == null || originalBlock == null || text.isNullOrEmpty()) {
                                return@forEachIndexed
                            }
                            translationsById[originalIndex] = text
                            cache?.putText(textKeyFor(cache, originalBlock, ai), text)
                        }
                    }
                    if (allCached || result != null) {
                        queued.status = TextChunkStatus.DONE
                        queued.error = null
                        syncSessionCounters()
                        val done = textQueue.count { it.status == TextChunkStatus.DONE }
                        val failed = textQueue.count { it.status == TextChunkStatus.FAILED }
                        _state.update { s ->
                            if (version != textVersion) {
                                s
                            } else {
                                s.copy(
                                    translations = pairsOf(s.textBlocks, translationsById),
                                    applied = false,
                                    progressChunk = done,
                                    progressTotal = textQueue.size,
                                    failedChunks = failed,
                                    textWarnings = failed,
                                    scanDiagnostics = s.scanDiagnostics?.copy(
                                        completedChunks = done,
                                        failedChunks = failed,
                                    ),
                                )
                            }
                        }
                    }
                }
                if (version == textVersion) finishTextWorker()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (version == textVersion) {
                    textJob = null
                    _state.update { it.copy(isLoading = false, error = e.message ?: GENERIC_ERROR) }
                }
            }
        }
    }

    private fun finishTextWorker() {
        textJob = null
        val done = textQueue.count { it.status == TextChunkStatus.DONE }
        val failed = textQueue.count { it.status == TextChunkStatus.FAILED }
        val lastError = textQueue.lastOrNull { it.status == TextChunkStatus.FAILED && it.error != null }?.error
        _state.update { s ->
            s.copy(
                isLoading = false,
                failedChunks = failed,
                textWarnings = failed,
                progressChunk = done,
                progressTotal = textQueue.size,
                translations = if (translationsById.isEmpty()) null else pairsOf(s.textBlocks, translationsById),
                error = when {
                    failed > 0 -> lastError ?: s.error
                    translationsById.isEmpty() && textQueue.isNotEmpty() -> "Tidak ada teks yang diterjemahkan."
                    else -> null
                },
                scanDiagnostics = s.scanDiagnostics?.copy(completedChunks = done, failedChunks = failed),
            )
        }
    }

    private fun textKeyFor(cache: TranslationCache, block: String, ai: com.rafiramadhan.komikbrowser.settings.AiSettings): String =
        cache.textKey(block, ai.targetLanguage, ai.styleInstruction, ai.model, TranslationCache.PROMPT_VERSION)

    private fun imageKeyFor(cache: TranslationCache, bytes: ByteArray, ai: com.rafiramadhan.komikbrowser.settings.AiSettings): String =
        cache.imageKey(bytes, ai.targetLanguage, ai.styleInstruction, ai.model, TranslationCache.PROMPT_VERSION)

    private suspend fun callTextGateway(
        ai: com.rafiramadhan.komikbrowser.settings.AiSettings,
        blocks: List<String>,
        context: List<String>,
    ): List<String?> {
        val gw = gateway
        return if (gw is ContextAwareTextGateway) {
            gw.translatePageTextWithContext(ai, blocks, context)
        } else {
            gw.translatePageText(ai, blocks)
        }
    }

    /** Adaptive chunk split: bila JSON chunk terpotong/invalid, bagi 2 dan coba ulang 1x. */
    private suspend fun translateChunkAdaptive(
        ai: com.rafiramadhan.komikbrowser.settings.AiSettings,
        chunk: TextChunk,
        allowSplit: Boolean,
    ): List<String?> {
        return try {
            callTextGateway(ai, chunk.blocks, chunk.context)
        } catch (e: AiException) {
            val invalidJson = e.message == INVALID_RESPONSE_MESSAGE || e.message?.contains("JSON") == true
            if (allowSplit && chunk.blocks.size > 1 && invalidJson) {
                val mid = chunk.blocks.size / 2
                val first = translateChunkAdaptive(
                    ai,
                    TextChunk(chunk.indices.take(mid), chunk.blocks.take(mid), chunk.context),
                    allowSplit = false,
                )
                val second = translateChunkAdaptive(
                    ai,
                    TextChunk(chunk.indices.drop(mid), chunk.blocks.drop(mid), chunk.context),
                    allowSplit = false,
                )
                first + second
            } else {
                throw e
            }
        }
    }

    private fun pairsOf(blocks: List<String>, values: Map<Int, String>): List<PageTextTranslation> =
        values.entries
            .filter { it.key in blocks.indices && it.value.isNotBlank() }
            .sortedBy { it.key }
            .map { PageTextTranslation(it.key, blocks[it.key], it.value) }

    fun markApplied() {
        _state.update { it.copy(applied = true) }
    }

    fun restore() {
        resumeImageOnUnpause = false
        invalidatePending()
        textQueue.clear()
        translationsById.clear()
        _state.update { state ->
            state.copy(
                applied = false,
                translations = null,
                isLoading = false,
                error = null,
                failedChunks = 0,
                textWarnings = 0,
                isScanningText = false,
                scanDiagnostics = null,
                progressChunk = 0,
                progressTotal = 0,
                imageBatchRunning = false,
                imageProgressTotal = 0,
                imageProgressDone = 0,
                imageProgressFailed = 0,
                peekOriginal = false,
                restoredForCurrentLoad = state.autoTranslate,
                imageItems = state.imageItems.map { item ->
                    item.copy(status = ImageItemStatus.PENDING, blocks = emptyList(), error = null)
                },
            )
        }
    }

    /** Navigasi/reload berikutnya: izinkan auto-translate berjalan lagi. */
    fun clearRestoredForCurrentLoad() {
        _state.update { it.copy(restoredForCurrentLoad = false) }
    }

    fun onImages(images: List<PageImage>) {
        invalidateImage()
        _state.update {
            it.copy(
                images = images,
                imageItems = images.mapIndexed { index, image -> PageImageItem(index, image) },
                selectedImage = null,
                selectedImageBytes = null,
                imageResult = null,
                error = null,
                isLoading = false,
                imageBatchRunning = false,
                imageProgressTotal = 0,
                imageProgressDone = 0,
                imageProgressFailed = 0,
            )
        }
    }

    /**
     * Gabungkan gambar baru hasil observer dinamis (lazy-load/viewport) tanpa menghapus
     * status gambar yang sudah selesai. Mengembalikan jumlah gambar baru yang ditambahkan.
     */
    fun mergeImages(images: List<PageImage>): Int {
        val current = _state.value
        if (current.imageBatchRunning) return 0
        val known = current.images.map { it.key.ifEmpty { it.src } }.toSet()
        val added = images.filter { it.key.ifEmpty { it.src } !in known }
        if (added.isEmpty()) return 0
        val startIndex = current.images.size
        val merged = current.images + added
        val items = current.imageItems + added.mapIndexed { i, image ->
            PageImageItem(startIndex + i, image, ImageItemStatus.PENDING)
        }
        _state.update {
            it.copy(
                images = merged,
                imageItems = items,
                imageProgressTotal = maxOf(it.imageProgressTotal, merged.size),
            )
        }
        return added.size
    }

    fun setSkipLikelyNonComic(enabled: Boolean) {
        updateSettings { it.copy(skipLikelyNonComic = enabled) }
        _state.update { it.copy(skipLikelyNonComic = enabled) }
    }

    fun setVisibleOnly(visibleOnly: Boolean) {
        updateSettings { it.copy(translationVisibleOnly = visibleOnly) }
        _state.update { it.copy(visibleOnly = visibleOnly) }
    }

    fun translateVisibleImages(
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
        bypassCache: Boolean = false,
    ) = startImageBatch(onlyVisible = true, referer = referer, userAgent = userAgent, cookie = cookie, bypassCache = bypassCache)

    fun translateAllImages(
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
        bypassCache: Boolean = false,
    ) = startImageBatch(onlyVisible = false, referer = referer, userAgent = userAgent, cookie = cookie, bypassCache = bypassCache)

    /** "Ulangi Gagal": hanya gambar berstatus ERROR yang diproses ulang. */
    fun retryFailedImages(
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
        bypassCache: Boolean = false,
    ) = startImageBatch(
        onlyVisible = false,
        referer = referer,
        userAgent = userAgent,
        cookie = cookie,
        onlyFailed = true,
        bypassCache = bypassCache,
    )

    fun cancelImageBatch() {
        resumeImageOnUnpause = false
        invalidateImage()
        _state.update { state ->
            state.copy(
                imageBatchRunning = false,
                imageItems = state.imageItems.map { item ->
                    if (item.status == ImageItemStatus.TRANSLATING) {
                        item.copy(status = ImageItemStatus.PENDING)
                    } else {
                        item
                    }
                },
            )
        }
    }

    private fun startImageBatch(
        onlyVisible: Boolean,
        referer: String?,
        userAgent: String?,
        cookie: String?,
        onlyFailed: Boolean = false,
        bypassCache: Boolean = false,
        onlyPending: Boolean = false,
    ) {
        if (_state.value.tabPaused) return
        invalidateImage()
        val current = _state.value
        rateLimitedToSingle = false
        lastImageOnlyVisible = onlyVisible
        lastImageReferer = referer
        lastImageUserAgent = userAgent
        lastImageCookie = cookie
        lastImageBypassCache = bypassCache
        val targets = current.images.indices
            .filter { index ->
                val image = current.images[index]
                val status = current.imageItems.firstOrNull { it.index == index }?.status
                val statusOk = when {
                    onlyFailed -> status == ImageItemStatus.ERROR
                    onlyPending -> status == ImageItemStatus.PENDING
                    else -> true
                }
                statusOk && (!onlyVisible || image.visible) && !(current.skipLikelyNonComic && image.likelyNonComic)
            }
            .sortedWith(compareByDescending<Int> { current.images[it].visible })
        if (targets.isEmpty() && onlyPending) return
        if (targets.isEmpty()) {
            _state.update {
                it.copy(
                    error = "Tidak ada gambar untuk diterjemahkan.",
                    imageBatchRunning = false,
                    imageProgressTotal = 0,
                    imageProgressDone = 0,
                    imageProgressFailed = 0,
                )
            }
            return
        }
        val targetSet = targets.toSet()
        val items = current.images.mapIndexed { index, image ->
            if (index in targetSet) {
                PageImageItem(index, image, ImageItemStatus.PENDING)
            } else {
                current.imageItems.firstOrNull { it.index == index } ?: PageImageItem(index, image)
            }
        }
        val version = imageVersion
        val allowedSlots = if (isBackgroundTab) 1 else current.imageConcurrency.coerceIn(1, 2)
        val localLimit = Semaphore(allowedSlots)
        val singleGate = Mutex()
        val lock = Any()
        val inFlight = mutableMapOf<String, CompletableDeferred<PageImageItem>>()
        _state.update {
            it.copy(
                imageItems = items,
                imageBatchRunning = true,
                imageProgressTotal = targets.size,
                imageProgressDone = 0,
                imageProgressFailed = 0,
                isThrottledToSingle = false,
                error = null,
            )
        }
        imageJob = scope.launch {
            var done = 0
            var failed = 0
            var visionUnsupported = false
            try {
                supervisorScope {
                    targets.forEach { index ->
                        launch {
                            globalImageSemaphore.withPermit {
                                localLimit.withPermit {
                                    if (version != imageVersion) return@launch
                                    while (backgroundPaused && version == imageVersion) delay(100)
                                    if (version != imageVersion) return@launch
                                    if (visionUnsupported) return@launch
                                    val image = current.images.getOrNull(index) ?: return@launch
                                    suspend fun handle(): PageImageItem? {
                                        if (visionUnsupported) return null
                                        // In-flight coalescing: URL identik berbagi satu hasil pemrosesan.
                                        val existing = synchronized(lock) { inFlight[image.src] }
                                        if (existing != null) {
                                            val shared = existing.await()
                                            if (version != imageVersion) return null
                                            return shared.copy(index = index, image = image)
                                        }
                                        val gate = CompletableDeferred<PageImageItem>()
                                        synchronized(lock) { inFlight[image.src] = gate }
                                        updateImageItem(version, index) {
                                            it.copy(
                                                status = ImageItemStatus.TRANSLATING,
                                                blocks = emptyList(),
                                                error = null,
                                                errorCode = null,
                                            )
                                        }
                                        val processed = processImage(version, index, image, referer, userAgent, cookie, bypassCache)
                                        if (version != imageVersion) {
                                            gate.cancel()
                                            return null
                                        }
                                        gate.complete(processed)
                                        return processed
                                    }
                                    // Setelah HTTP 429, sisa batch berjalan serial (efektif 1 worker).
                                    val outcome = if (rateLimitedToSingle) {
                                        singleGate.withLock { handle() }
                                    } else {
                                        handle()
                                    } ?: return@launch
                                    if (version != imageVersion) return@launch
                                    val failedNow = outcome.status == ImageItemStatus.ERROR
                                    val nonVision = outcome.errorCode == "HTTP_400" || outcome.errorCode == "HTTP_422" ||
                                        outcome.error?.startsWith("HTTP 400") == true || outcome.error?.startsWith("HTTP 422") == true
                                    if (nonVision) {
                                        visionUnsupported = true
                                        _state.update { if (version == imageVersion) it.copy(error = NON_VISION_MESSAGE) else it }
                                    } else if (outcome.errorCode == RATE_LIMIT_CODE || outcome.error?.startsWith("HTTP 429") == true) {
                                        rateLimitedToSingle = true
                                        _state.update { if (version == imageVersion) it.copy(isThrottledToSingle = true) else it }
                                    }
                                    updateImageItem(version, index) {
                                        it.copy(
                                            status = outcome.status,
                                            blocks = outcome.blocks,
                                            error = if (nonVision) NON_VISION_MESSAGE else outcome.error,
                                            errorCode = outcome.errorCode,
                                        )
                                    }
                                    syncSessionCounters()
                                    val doneSnapshot: Int
                                    val failedSnapshot: Int
                                    synchronized(lock) {
                                        done++
                                        if (failedNow) failed++
                                        doneSnapshot = done
                                        failedSnapshot = failed
                                    }
                                    _state.update {
                                        if (version != imageVersion) {
                                            it
                                        } else {
                                            it.copy(
                                                imageProgressDone = doneSnapshot,
                                                imageProgressFailed = failedSnapshot,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (visionUnsupported && version == imageVersion) {
                    // Model non-vision: hentikan batch dengan satu pesan dan tandai sisa gambar gagal.
                    _state.update { st ->
                        val updated = st.imageItems.map { item ->
                            if (item.index in targetSet && item.status != ImageItemStatus.ERROR) {
                                item.copy(
                                    status = ImageItemStatus.ERROR,
                                    error = NON_VISION_MESSAGE,
                                    errorCode = "HTTP_400",
                                )
                            } else {
                                item
                            }
                        }
                        st.copy(
                            imageItems = updated,
                            error = NON_VISION_MESSAGE,
                            imageProgressDone = st.imageProgressTotal,
                            imageProgressFailed = updated.count { it.index in targetSet && it.status == ImageItemStatus.ERROR },
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (version == imageVersion) {
                    imageJob = null
                    _state.update { it.copy(imageBatchRunning = false) }
                }
            }
        }
    }

    private fun updateImageItem(version: Int, index: Int, transform: (PageImageItem) -> PageImageItem) {
        if (version != imageVersion) return
        _state.update { state ->
            state.copy(imageItems = state.imageItems.map { if (it.index == index) transform(it) else it })
        }
    }

    private suspend fun processImage(
        version: Int,
        index: Int,
        image: PageImage,
        referer: String?,
        userAgent: String?,
        cookie: String?,
        bypassCache: Boolean = false,
    ): PageImageItem {
        return try {
            val ai = settingsStore.state.value.ai
            val loaded = imageLoader.load(image.src, referer, userAgent, cookie)
            val fullKey = cache?.let { imageKeyFor(it, loaded.bytes, ai) }
            val cachedFull = if (!bypassCache && cache != null && fullKey != null) cache.getImage(fullKey) else null
            if (cachedFull != null) {
                sessionCacheHits.incrementAndGet()
                return if (cachedFull.isEmpty()) {
                    PageImageItem(index, image, ImageItemStatus.NO_TEXT)
                } else {
                    PageImageItem(index, image, ImageItemStatus.DONE, cachedFull)
                }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(loaded.bytes, 0, loaded.bytes.size, bounds)
            val fullWidth = bounds.outWidth
            val fullHeight = bounds.outHeight
            if (fullWidth <= 0 || fullHeight <= 0) throw AiException(IMAGE_DECODE_ERROR)
            val slices = ImageSlicer.plan(fullWidth, fullHeight)
            if (slices.isEmpty()) {
                if (cache != null && fullKey != null) cache.putImage(fullKey, emptyList())
                return PageImageItem(index, image, ImageItemStatus.NO_TEXT)
            }
            var fullBitmap: Bitmap? = null
            fun fallbackSlice(slice: ImageSlice): Bitmap? {
                if (fullBitmap == null) {
                    fullBitmap = BitmapFactory.decodeByteArray(loaded.bytes, 0, loaded.bytes.size)
                }
                val base = fullBitmap ?: return null
                val cropped = ImageSlicer.crop(base, slice)
                if (cropped.width > ImageSlicer.MAX_WIDTH) {
                    val ratio = ImageSlicer.MAX_WIDTH.toFloat() / cropped.width.toFloat()
                    val scaled = Bitmap.createScaledBitmap(
                        cropped,
                        ImageSlicer.MAX_WIDTH,
                        (cropped.height * ratio).toInt().coerceAtLeast(1),
                        true,
                    )
                    if (scaled !== cropped) cropped.recycle()
                    return scaled
                }
                return cropped
            }
            val merged = mutableListOf<TranslationBlock>()
            try {
                slices.forEach { slice ->
                    if (version != imageVersion) return PageImageItem(index, image)
                    var cropped = ImageSlicer.decodeRegion(loaded.bytes, slice)
                    if (cropped != null && ImageSlicer.isBlank(cropped)) {
                        // Verifikasi ulang lewat decode penuh (some decoders return blank region).
                        cropped.recycle()
                        cropped = null
                    }
                    if (cropped == null) {
                        cropped = fallbackSlice(slice) ?: throw AiException(IMAGE_DECODE_ERROR)
                    }
                    try {
                        if (ImageSlicer.isBlank(cropped)) {
                            return@forEach
                        }
                        val darkArea = ImageSlicer.isDark(cropped)
                        val sliceBytes = compressJpeg(cropped)
                        val sliceAi = settingsStore.state.value.ai
                        val sliceKey = cache?.let { imageKeyFor(it, sliceBytes, sliceAi) }
                        val cachedSlice = if (!bypassCache && cache != null && sliceKey != null) cache.getImage(sliceKey) else null
                        val blocks = if (cachedSlice != null) {
                            sessionCacheHits.incrementAndGet()
                            cachedSlice
                        } else {
                            sessionRequests.incrementAndGet()
                            // Timeout independen per slice (bukan satu batas untuk seluruh gambar).
                            val result = withTimeoutOrNull(imageTimeoutMs) {
                                detector.detect(sliceAi, sliceBytes, "image/jpeg", cropped.width, cropped.height)
                            } ?: throw AiException(IMAGE_TIMEOUT_MESSAGE, "TIMEOUT")
                            val detected = if (result.hasText) result.blocks else emptyList()
                            if (cache != null && sliceKey != null) cache.putImage(sliceKey, detected)
                            detected
                        }
                        if (blocks.isNotEmpty()) {
                            val fx = slice.width.toFloat() / cropped.width.coerceAtLeast(1).toFloat()
                            val fy = slice.height.toFloat() / cropped.height.coerceAtLeast(1).toFloat()
                            val scaledBlocks = blocks.map { block ->
                                block.copy(
                                    rect = BlockRect(
                                        block.rect.left * fx,
                                        block.rect.top * fy,
                                        block.rect.right * fx,
                                        block.rect.bottom * fy,
                                    ),
                                    darkBubble = darkArea,
                                )
                            }
                            ImageSlicer.mergeInto(merged, scaledBlocks, slice, fullWidth, fullHeight)
                        }
                    } finally {
                        cropped.recycle()
                    }
                }
            } finally {
                fullBitmap?.recycle()
            }
            val finalBlocks = merged.toList()
            if (cache != null && fullKey != null) cache.putImage(fullKey, finalBlocks)
            if (finalBlocks.isEmpty()) {
                PageImageItem(index, image, ImageItemStatus.NO_TEXT)
            } else {
                PageImageItem(index, image, ImageItemStatus.DONE, finalBlocks)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = (e as? AiException)?.code ?: if (e.message?.startsWith("HTTP 429") == true) RATE_LIMIT_CODE else null
            PageImageItem(
                index = index,
                image = image,
                status = ImageItemStatus.ERROR,
                error = e.message ?: "Gagal menerjemahkan gambar.",
                errorCode = code,
            )
        }
    }

    private fun compressJpeg(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return out.toByteArray()
    }

    fun selectImage(
        image: PageImage,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
    ) {
        invalidateImage()
        val version = imageVersion
        _state.update {
            it.copy(
                selectedImage = image,
                selectedImageBytes = null,
                imageResult = null,
                isLoading = true,
                error = null,
            )
        }
        imageJob = scope.launch {
            try {
                val ai = settingsStore.load().ai
                val loaded = imageLoader.load(image.src, referer, userAgent, cookie)
                if (version != imageVersion) return@launch
                val blocks = gateway.translateImage(ai, loaded.bytes, loaded.mimeType, image.width, image.height)
                if (version != imageVersion) return@launch
                _state.update { it.copy(imageResult = blocks, selectedImageBytes = loaded) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                if (version == imageVersion) {
                    _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
                }
            } catch (e: Exception) {
                if (version == imageVersion) {
                    _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
                }
            } finally {
                if (version == imageVersion) {
                    imageJob = null
                    _state.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    companion object {
        /** Semaphore(2) global lintas seluruh tab: maksimal 2 worker gambar aktif. */
        private val globalImageSemaphore = Semaphore(2)

        fun shouldAutoTranslate(url: String?): Boolean {
            val trimmed = url?.trim()?.lowercase().orEmpty()
            if (trimmed.isEmpty() || trimmed == "about:blank") return false
            if (trimmed.startsWith("content://")) return true
            if (trimmed.startsWith("file://")) return true
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                return !trimmed.contains("about:blank")
            }
            if (trimmed.startsWith("txt://")) return true
            return false
        }

        /** Hint ringan saat mode tidak cocok dengan konten (bukan error). */
        fun mismatchHint(mode: PageTranslationMode, isPlainText: Boolean, hasImages: Boolean, hasText: Boolean): String? {
            return when {
                mode == PageTranslationMode.IMAGE && isPlainText -> "Halaman teks: beralih ke mode Teks untuk menerjemahkan."
                mode == PageTranslationMode.TEXT && hasImages && !hasText -> "Halaman komik bergambar: beralih ke mode Gambar untuk menerjemahkan."
                else -> null
            }
        }

        const val GENERIC_ERROR = "Terjadi kesalahan."
        const val MIN_ZOOM = 80
        const val MAX_ZOOM = 200
        const val IMAGE_TIMEOUT_MS = 18000L
        const val IMAGE_TIMEOUT_MESSAGE = "Gambar dilewati: waktu habis."
        const val IMAGE_DECODE_ERROR = "Gambar tidak dapat dibaca."
        const val RATE_LIMIT_CODE = "HTTP_429"
        const val INVALID_RESPONSE_MESSAGE = "Respons model bukan JSON yang valid."
        const val NON_VISION_MESSAGE = "Model tidak mendukung gambar (vision). Pilih model vision atau beralih ke mode Teks."
        const val CHUNK_WARNING_MESSAGE = "Sebagian teks gagal diterjemahkan."
    }
}
