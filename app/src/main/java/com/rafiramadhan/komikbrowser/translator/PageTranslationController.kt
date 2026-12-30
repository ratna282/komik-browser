package com.rafiramadhan.komikbrowser.translator

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream

class PageTranslationController(
    private val scope: CoroutineScope,
    private val settingsStore: AppSettingsStore,
    private val gateway: AiGateway,
    private val imageLoader: PageImageLoader,
    private val cache: TranslationCache? = null,
    private val detector: ImageTextDetector = VisionImageTextDetector(gateway),
    private val imageTimeoutMs: Long = IMAGE_TIMEOUT_MS,
) {
    private val _state = MutableStateFlow(
        PageTranslationState(autoTranslate = settingsStore.load().autoTranslatePages),
    )
    val state: StateFlow<PageTranslationState> = _state.asStateFlow()

    private var textVersion = 0
    private var imageVersion = 0
    private var textJob: Job? = null
    private var imageJob: Job? = null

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
        invalidatePending()
        _state.value = PageTranslationState(autoTranslate = settingsStore.load().autoTranslatePages)
    }

    fun setAutoTranslate(on: Boolean) {
        settingsStore.save(settingsStore.load().copy(autoTranslatePages = on))
        _state.update { it.copy(autoTranslate = on) }
    }

    fun setMode(mode: PageTranslationMode) {
        invalidatePending()
        _state.update { state ->
            state.copy(
                mode = mode,
                isLoading = false,
                error = null,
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
        _state.update { it.copy(readerTheme = normalized) }
    }

    fun setReaderZoom(zoomPercent: Int) {
        _state.update { it.copy(readerZoom = zoomPercent.coerceIn(MIN_ZOOM, MAX_ZOOM)) }
    }

    fun translateText() {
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
            val hit = cache?.let { it.getText(it.textKey(block, ai.targetLanguage, ai.styleInstruction)) }
            if (!hit.isNullOrBlank()) cached[index] = hit else missing += index
        }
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
            try {
                chunks.forEachIndexed { chunkIndex, chunk ->
                    val result = gateway.translatePageText(ai, chunk.blocks)
                    if (version != textVersion) return@launch
                    result.forEachIndexed { localIndex, translated ->
                        val text = translated?.trim()
                        val originalIndex = chunk.indices.getOrNull(localIndex)
                        if (originalIndex == null || originalIndex !in blocks.indices || text.isNullOrEmpty()) {
                            return@forEachIndexed
                        }
                        accumulated[originalIndex] = text
                        cache?.putText(
                            cache.textKey(blocks[originalIndex], ai.targetLanguage, ai.styleInstruction),
                            text,
                        )
                    }
                    val pairs = pairsOf(blocks, accumulated)
                    _state.update {
                        it.copy(
                            translations = pairs,
                            applied = false,
                            progressChunk = chunkIndex + 1,
                        )
                    }
                }
                if (version != textVersion) return@launch
                if (accumulated.isEmpty()) {
                    _state.update {
                        it.copy(error = "Tidak ada teks yang diterjemahkan.", translations = null)
                    }
                } else if (_state.value.error != null) {
                    _state.update { it.copy(error = null) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                if (version == textVersion) {
                    _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
                }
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
                imageItems = state.imageItems.map { item ->
                    item.copy(status = ImageItemStatus.PENDING, blocks = emptyList(), error = null)
                },
            )
        }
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

    fun setVisibleOnly(visibleOnly: Boolean) {
        _state.update { it.copy(visibleOnly = visibleOnly) }
    }

    fun translateVisibleImages(
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
    ) = startImageBatch(onlyVisible = true, referer = referer, userAgent = userAgent, cookie = cookie)

    fun translateAllImages(
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
    ) = startImageBatch(onlyVisible = false, referer = referer, userAgent = userAgent, cookie = cookie)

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
    ) {
        invalidateImage()
        val current = _state.value
        val targets = current.images.indices.filter { !onlyVisible || current.images[it].visible }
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
        _state.update {
            it.copy(
                imageItems = items,
                imageBatchRunning = true,
                imageProgressTotal = targets.size,
                imageProgressDone = 0,
                imageProgressFailed = 0,
                error = null,
            )
        }
        imageJob = scope.launch {
            var done = 0
            var failed = 0
            try {
                for (index in targets) {
                    if (version != imageVersion) return@launch
                    val image = current.images.getOrNull(index) ?: continue
                    updateImageItem(version, index) {
                        it.copy(status = ImageItemStatus.TRANSLATING, blocks = emptyList(), error = null)
                    }
                    val outcome = withTimeoutOrNull(imageTimeoutMs) {
                        processImage(version, index, image, referer, userAgent, cookie)
                    }
                    if (version != imageVersion) return@launch
                    done++
                    if (outcome == null) {
                        failed++
                        updateImageItem(version, index) {
                            it.copy(status = ImageItemStatus.ERROR, error = IMAGE_TIMEOUT_MESSAGE)
                        }
                    } else {
                        if (outcome.status == ImageItemStatus.ERROR) failed++
                        updateImageItem(version, index) {
                            it.copy(status = outcome.status, blocks = outcome.blocks, error = outcome.error)
                        }
                    }
                    val doneSnapshot = done
                    val failedSnapshot = failed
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
    ): PageImageItem {
        return try {
            val ai = settingsStore.load().ai
            val loaded = imageLoader.load(image.src, referer, userAgent, cookie)
            val fullKey = cache?.imageKey(loaded.bytes)
            val cachedFull = if (cache != null && fullKey != null) cache.getImage(fullKey) else null
            if (cachedFull != null) {
                return if (cachedFull.isEmpty()) {
                    PageImageItem(index, image, ImageItemStatus.NO_TEXT)
                } else {
                    PageImageItem(index, image, ImageItemStatus.DONE, cachedFull)
                }
            }
            val bitmap = BitmapFactory.decodeByteArray(loaded.bytes, 0, loaded.bytes.size)
                ?: throw AiException(IMAGE_DECODE_ERROR)
            val slices = ImageSlicer.plan(bitmap.width, bitmap.height)
            if (slices.isEmpty()) {
                if (cache != null && fullKey != null) cache.putImage(fullKey, emptyList())
                return PageImageItem(index, image, ImageItemStatus.NO_TEXT)
            }
            val merged = mutableListOf<TranslationBlock>()
            slices.forEach { slice ->
                if (version != imageVersion) return PageImageItem(index, image)
                val cropped = ImageSlicer.crop(bitmap, slice)
                val sliceBytes = compressJpeg(cropped)
                val sliceKey = cache?.imageKey(sliceBytes)
                val cachedSlice = if (cache != null && sliceKey != null) cache.getImage(sliceKey) else null
                val blocks = if (cachedSlice != null) {
                    cachedSlice
                } else {
                    val result = detector.detect(ai, sliceBytes, "image/jpeg", cropped.width, cropped.height)
                    val detected = if (result.hasText) result.blocks else emptyList()
                    if (cache != null && sliceKey != null) cache.putImage(sliceKey, detected)
                    detected
                }
                if (blocks.isNotEmpty()) {
                    ImageSlicer.mergeInto(merged, blocks, slice, bitmap.width, bitmap.height)
                }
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
            PageImageItem(
                index = index,
                image = image,
                status = ImageItemStatus.ERROR,
                error = e.message ?: "Gagal menerjemahkan gambar.",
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
        const val GENERIC_ERROR = "Terjadi kesalahan."
        const val MIN_ZOOM = 80
        const val MAX_ZOOM = 200
        const val IMAGE_TIMEOUT_MS = 8000L
        const val IMAGE_TIMEOUT_MESSAGE = "Gambar dilewati: waktu habis."
        const val IMAGE_DECODE_ERROR = "Gambar tidak dapat dibaca."
    }
}
