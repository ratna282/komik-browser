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

    fun onTextBlocks(blocks: List<String>) {
        invalidatePending()
        _state.update {
            it.copy(
                textBlocks = blocks,
                translations = null,
                applied = false,
                error = null,
                isLoading = false,
            )
        }
    }

    fun translateText() {
        invalidatePending()
        val blocks = _state.value.textBlocks
        if (blocks.isEmpty()) {
            _state.update { it.copy(error = "Tidak ada teks di halaman.", isLoading = false) }
            return
        }
        val version = requestVersion
        _state.update { it.copy(isLoading = true, error = null) }
        activeJob = scope.launch {
            try {
                val ai = settingsStore.load().ai
                val result = gateway.translatePageText(ai, blocks)
                if (version != requestVersion) return@launch
                val pairs = result.mapIndexedNotNull { index, translated ->
                    val text = translated?.trim()
                    if (index !in blocks.indices || text.isNullOrEmpty()) {
                        null
                    } else {
                        PageTextTranslation(index = index, original = blocks[index], translated = text)
                    }
                }
                if (version != requestVersion) return@launch
                if (pairs.isEmpty()) {
                    _state.update {
                        it.copy(error = "Tidak ada teks yang diterjemahkan.", translations = null)
                    }
                } else {
                    _state.update { it.copy(translations = pairs, applied = false) }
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

    fun markApplied() {
        _state.update { it.copy(applied = true) }
    }

    fun restore() {
        _state.update { it.copy(applied = false, translations = null) }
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
    }
}
