package com.rafiramadhan.komikbrowser.translator

import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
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

    fun openPanel() {
        _state.value = PageTranslationState()
    }

    fun setMode(mode: PageTranslationMode) {
        _state.update { it.copy(mode = mode, error = null) }
    }

    fun onTextBlocks(blocks: List<String>) {
        _state.update {
            it.copy(
                textBlocks = blocks,
                translations = null,
                applied = false,
                error = null,
            )
        }
    }

    fun translateText() {
        val blocks = _state.value.textBlocks
        if (blocks.isEmpty()) {
            _state.update { it.copy(error = "Tidak ada teks di halaman.", isLoading = false) }
            return
        }
        _state.update { it.copy(isLoading = true, error = null) }
        scope.launch {
            try {
                val ai = settingsStore.load().ai
                val result = gateway.translatePageText(ai, blocks)
                val pairs = result.mapIndexedNotNull { index, translated ->
                    val text = translated?.trim()
                    if (index !in blocks.indices || text.isNullOrEmpty()) {
                        null
                    } else {
                        PageTextTranslation(index = index, original = blocks[index], translated = text)
                    }
                }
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
                _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
            } finally {
                _state.update { it.copy(isLoading = false) }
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
        _state.update {
            it.copy(
                images = images,
                selectedImage = null,
                selectedImageBytes = null,
                imageResult = null,
                error = null,
            )
        }
    }

    fun selectImage(
        image: PageImage,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
    ) {
        _state.update {
            it.copy(
                selectedImage = image,
                selectedImageBytes = null,
                imageResult = null,
                isLoading = true,
                error = null,
            )
        }
        scope.launch {
            try {
                val ai = settingsStore.load().ai
                val loaded = imageLoader.load(image.src, referer, userAgent, cookie)
                val blocks = gateway.translateImage(ai, loaded.bytes, loaded.mimeType, image.width, image.height)
                _state.update { it.copy(imageResult = blocks, selectedImageBytes = loaded) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
            } finally {
                _state.update { it.copy(isLoading = false) }
            }
        }
    }

    private companion object {
        const val GENERIC_ERROR = "Terjadi kesalahan."
    }
}
