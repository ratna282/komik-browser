package com.rafiramadhan.komikbrowser.translator

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    private var textVersion = 0
    private var imageVersion = 0
    private var textJob: Job? = null
    private var imageJob: Job? = null
    @Volatile private var backgroundPaused = false
    @Volatile private var isBackgroundTab = false
    @Volatile private var rateLimitedToSingle = false
    private val sessionRequests = AtomicInteger(0)
    private val sessionCacheHits = AtomicInteger(0)

    init {
        _state.update { it.copy(cacheEntryCount = cache?.entryCount() ?: 0) }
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
        }
    }

    fun setTabActive(active: Boolean) {
        isBackgroundTab = !active
    }

    /** Lepas seluruh job saat tab ditutup. */
    fun close() {
        invalidatePending()
        backgroundPaused = true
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
        settingsStore.save(transform(settingsStore.load()))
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
        _state.update { it.copy(autoTranslate = settingsStore.load().autoTranslatePages) }
    }

    /** Mengulang terjemahan dari awal: batalkan job lalu reset status. */
    fun restartTranslation() {
        invalidatePending()
        _state.value = initialState()
    }

    private fun invalidateText() {
        textVersion++
        textJob?.cancel()
        textJob = null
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
        settingsStore.save(settingsStore.load().copy(autoTranslatePages = on))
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
        invalidateText()
        val blocks = _state.value.textBlocks
        if (blocks.isEmpty()) {
            _state.update { it.copy(error = "Tidak ada teks di halaman.", isLoading = false) }
            return
        }
        val version = textVersion
        val ai = settingsStore.load().ai
        val cached = linkedMapOf<Int, String>()
        val missing = mutableListOf<Int>()
        blocks.forEachIndexed { index, block ->
            val hit = if (bypassCache) null else cache?.let { it.getText(textKeyFor(it, block, ai)) }
            if (!hit.isNullOrBlank()) {
                cached[index] = hit
                sessionCacheHits.incrementAndGet()
            } else {
                missing += index
            }
        }
        syncSessionCounters()
        if (missing.isEmpty()) {
            _state.update {
                it.copy(
                    isLoading = false,
                    error = null,
                    translations = pairsOf(blocks, cached),
                    applied = false,
                    progressChunk = 1,
                    progressTotal = 1,
                )
            }
            return
        }
        val chunks = PageTextChunker.chunk(missing.map { blocks[it] }).map { chunk ->
            TextChunk(chunk.indices.map { missing[it] }, chunk.blocks)
        }
        _state.update {
            it.copy(
                isLoading = true,
                error = null,
                translations = if (cached.isEmpty()) null else pairsOf(blocks, cached),
                applied = false,
                progressChunk = 0,
                progressTotal = chunks.size,
            )
        }
        textJob = scope.launch {
            val accumulated = linkedMapOf<Int, String>()
            accumulated.putAll(cached)
            var warnings = 0
            var lastChunkError: String? = null
            try {
                chunks.forEachIndexed { chunkIndex, chunk ->
                    sessionRequests.incrementAndGet()
                    val result = try {
                        translateChunkAdaptive(ai, chunk, allowSplit = true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Satu chunk gagal: catat peringatan, lanjut ke chunk berikutnya.
                        warnings++
                        lastChunkError = e.message ?: GENERIC_ERROR
                        _state.update {
                            if (version == textVersion) it.copy(textWarnings = warnings) else it
                        }
                        null
                    }
                    syncSessionCounters()
                    if (version != textVersion) return@launch
                    if (result != null) {
                        result.forEachIndexed { localIndex, translated ->
                            val text = translated?.trim()
                            val originalIndex = chunk.indices.getOrNull(localIndex)
                            if (originalIndex == null || originalIndex !in blocks.indices || text.isNullOrEmpty()) {
                                return@forEachIndexed
                            }
                            accumulated[originalIndex] = text
                            cache?.putText(textKeyFor(cache, blocks[originalIndex], ai), text)
                        }
                        val pairs = pairsOf(blocks, accumulated)
                        _state.update {
                            it.copy(
                                translations = pairs,
                                applied = false,
                                progressChunk = chunkIndex + 1,
                            )
                        }
                        syncSessionCounters()
                    }
                }
                if (version != textVersion) return@launch
                if (accumulated.isEmpty()) {
                    _state.update {
                        it.copy(
                            error = lastChunkError ?: "Tidak ada teks yang diterjemahkan.",
                            translations = null,
                            textWarnings = warnings,
                        )
                    }
                } else if (warnings > 0) {
                    _state.update { it.copy(error = lastChunkError, textWarnings = warnings) }
                } else if (_state.value.error != null) {
                    _state.update { it.copy(error = null) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (version == textVersion) {
                    _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
                }
            } finally {
                if (version == textVersion) {
                    textJob = null
                    _state.update { it.copy(isLoading = false) }
                }
            }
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
        invalidatePending()
        _state.update { state ->
            state.copy(
                applied = false,
                translations = null,
                isLoading = false,
                error = null,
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
    ) {
        invalidateImage()
        val current = _state.value
        rateLimitedToSingle = false
        val targets = current.images.indices
            .filter { index ->
                val image = current.images[index]
                val statusOk = if (onlyFailed) {
                    current.imageItems.firstOrNull { it.index == index }?.status == ImageItemStatus.ERROR
                } else {
                    true
                }
                statusOk && (!onlyVisible || image.visible) && !(current.skipLikelyNonComic && image.likelyNonComic)
            }
            .sortedWith(compareByDescending<Int> { current.images[it].visible })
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
            val ai = settingsStore.load().ai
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
                        val sliceKey = cache?.let { imageKeyFor(it, sliceBytes, ai) }
                        val cachedSlice = if (!bypassCache && cache != null && sliceKey != null) cache.getImage(sliceKey) else null
                        val blocks = if (cachedSlice != null) {
                            sessionCacheHits.incrementAndGet()
                            cachedSlice
                        } else {
                            sessionRequests.incrementAndGet()
                            // Timeout independen per slice (bukan satu batas untuk seluruh gambar).
                            val result = withTimeoutOrNull(imageTimeoutMs) {
                                detector.detect(ai, sliceBytes, "image/jpeg", cropped.width, cropped.height)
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
