package com.rafiramadhan.komikbrowser.translator

import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PageTranslationController(
    private val scope: CoroutineScope,
    private val settingsStore: AppSettingsStore,
    private val gateway: AiGateway,
    private val imageLoader: PageImageLoader,
    private val cache: TranslationCache? = null,
) {
    private val _state = MutableStateFlow(PageTranslationState())
    val state: StateFlow<PageTranslationState> = _state.asStateFlow()

    private var requestVersion = 0
    private var activeJob: Job? = null

    private fun invalidatePending() {
        requestVersion++
        activeJob?.cancel()
        activeJob = null
    }

    fun openPanel() {
        invalidatePending()
        _state.value = PageTranslationState()
    }

    fun setMode(mode: PageTranslationMode) {
        invalidatePending()
        _state.update { it.copy(mode = mode, isLoading = false, error = null) }
    }

    fun onTextBlocks(blocks: List<String>, plainText: Boolean = false) {
        invalidatePending()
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
        invalidatePending()
        val blocks = _state.value.textBlocks
        if (blocks.isEmpty()) {
            _state.update { it.copy(error = "Tidak ada teks di halaman.", isLoading = false) }
            return
        }
        val version = requestVersion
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
        activeJob = scope.launch {
            val accumulated = linkedMapOf<Int, String>()
            accumulated.putAll(cached)
            try {
                chunks.forEachIndexed { chunkIndex, chunk ->
                    val result = gateway.translatePageText(ai, chunk.blocks)
                    if (version != requestVersion) return@launch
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
                if (version != requestVersion) return@launch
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
                if (version == requestVersion) {
                    _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
                }
            } catch (e: Exception) {
                if (version == requestVersion) {
                    _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
                }
            } finally {
                if (version == requestVersion) {
                    activeJob = null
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
        _state.update {
            it.copy(
                applied = false,
                translations = null,
                isLoading = false,
                error = null,
                progressChunk = 0,
                progressTotal = 0,
            )
        }
    }

    fun onImages(images: List<PageImage>) {
        invalidatePending()
        _state.update {
            it.copy(
                images = images,
                selectedImage = null,
                selectedImageBytes = null,
                imageResult = null,
                error = null,
                isLoading = false,
            )
        }
    }

    fun selectImage(
        image: PageImage,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
    ) {
        invalidatePending()
        val version = requestVersion
        _state.update {
            it.copy(
                selectedImage = image,
                selectedImageBytes = null,
                imageResult = null,
                isLoading = true,
                error = null,
            )
        }
        activeJob = scope.launch {
            try {
                val ai = settingsStore.load().ai
                val loaded = imageLoader.load(image.src, referer, userAgent, cookie)
                if (version != requestVersion) return@launch
                val blocks = gateway.translateImage(ai, loaded.bytes, loaded.mimeType, image.width, image.height)
                if (version != requestVersion) return@launch
                _state.update { it.copy(imageResult = blocks, selectedImageBytes = loaded) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                if (version == requestVersion) {
                    _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
                }
            } catch (e: Exception) {
                if (version == requestVersion) {
                    _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
                }
            } finally {
                if (version == requestVersion) {
                    activeJob = null
                    _state.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    private companion object {
        const val GENERIC_ERROR = "Terjadi kesalahan."
        const val MIN_ZOOM = 80
        const val MAX_ZOOM = 200
    }
}
