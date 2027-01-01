package com.rafiramadhan.komikbrowser.translator

import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.settings.AppSettingsStore
import com.rafiramadhan.komikbrowser.util.LatencyFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class TranslatorController(
    private val scope: CoroutineScope,
    private val settingsStore: AppSettingsStore,
    private val gateway: AiGateway,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private val _state = MutableStateFlow(TranslatorUiState(ai = settingsStore.load().ai))
    val state: StateFlow<TranslatorUiState> = _state.asStateFlow()

    private val settingsScope: CoroutineScope = CoroutineScope(scope.coroutineContext + SupervisorJob()).also { child ->
        scope.coroutineContext[Job]?.invokeOnCompletion { child.cancel() }
    }

    init {
        settingsScope.launch {
            settingsStore.state.collect { settings ->
                _state.update { s ->
                    if (s.ai.baseUrl != settings.ai.baseUrl) {
                        modelLoadGeneration++
                        s.copy(
                            ai = settings.ai,
                            availableModels = emptyList(),
                            modelsBaseUrl = null,
                            isLoading = false,
                        )
                    } else {
                        s.copy(ai = settings.ai)
                    }
                }
            }
        }
    }

    fun setMode(mode: TranslationMode) {
        _state.update { it.copy(mode = mode) }
    }

    fun updateAiSettings(next: AiSettings) {
        val baseChanged = _state.value.ai.baseUrl != next.baseUrl
        if (baseChanged) modelLoadGeneration++
        settingsStore.update { it.copy(ai = next) }
        _state.update { s ->
            if (baseChanged) {
                s.copy(
                    ai = next,
                    availableModels = emptyList(),
                    modelsBaseUrl = null,
                    isLoading = false,
                )
            } else {
                s.copy(ai = next)
            }
        }
    }

    private var modelLoadGeneration = 0

    fun loadModels(
        baseUrl: String = settingsStore.state.value.ai.baseUrl,
        apiKey: String = settingsStore.state.value.ai.apiKey,
    ) {
        val generation = ++modelLoadGeneration
        _state.update {
            it.copy(
                isLoading = true,
                error = null,
                availableModels = emptyList(),
                modelsBaseUrl = null,
            )
        }
        scope.launch {
            try {
                val models = gateway.listModels(baseUrl, apiKey)
                if (generation == modelLoadGeneration) {
                    _state.update {
                        it.copy(availableModels = models, modelsBaseUrl = baseUrl, error = null)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation == modelLoadGeneration) {
                    _state.update { it.copy(error = e.message ?: GENERIC_ERROR) }
                }
            } finally {
                if (generation == modelLoadGeneration) {
                    _state.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    fun clearAvailableModels() {
        _state.update { it.copy(availableModels = emptyList(), modelsBaseUrl = null) }
    }

    fun translateText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            _state.update { it.copy(error = "Teks kosong.", isLoading = false) }
            return
        }
        _state.update { it.copy(isLoading = true, error = null) }
        scope.launch {
            try {
                val ai = settingsStore.state.value.ai
                val result = gateway.translateText(ai, trimmed)
                _state.update { it.copy(textResult = result) }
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

    fun clearTextResult() {
        _state.update { it.copy(textResult = null, error = null) }
    }

    fun onImagePicked(image: PickedImage) {
        _state.update { it.copy(selectedImage = image, blocks = null, error = null) }
    }

    fun translateImage() {
        val image = _state.value.selectedImage
        if (image == null) {
            _state.update { it.copy(error = "Pilih gambar dulu.", isLoading = false) }
            return
        }
        _state.update { it.copy(isLoading = true, error = null) }
        scope.launch {
            try {
                val ai = settingsStore.state.value.ai
                val blocks = gateway.translateImage(ai, image.bytes, image.mimeType, image.width, image.height)
                _state.update { it.copy(blocks = blocks) }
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

    fun testConnection(settings: AiSettings) {
        _state.update {
            it.copy(
                isTestingConnection = true,
                connectionMessage = null,
                connectionOk = false,
                connectionLatencyMs = null,
                error = null,
            )
        }
        scope.launch {
            val start = clockMs()
            try {
                gateway.testConnection(settings)
                val elapsed = (clockMs() - start).coerceAtLeast(0L)
                _state.update {
                    it.copy(
                        connectionMessage = "Model terhubung (${LatencyFormatter.formatLatencyMs(elapsed)}).",
                        connectionOk = true,
                        connectionLatencyMs = elapsed,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                val elapsed = (clockMs() - start).coerceAtLeast(0L)
                _state.update {
                    it.copy(
                        connectionMessage = "${e.message ?: GENERIC_ERROR} (${LatencyFormatter.formatLatencyMs(elapsed)})",
                        connectionOk = false,
                        connectionLatencyMs = elapsed,
                    )
                }
            } catch (e: Exception) {
                val elapsed = (clockMs() - start).coerceAtLeast(0L)
                _state.update {
                    it.copy(
                        connectionMessage = "${e.message ?: GENERIC_ERROR} (${LatencyFormatter.formatLatencyMs(elapsed)})",
                        connectionOk = false,
                        connectionLatencyMs = elapsed,
                    )
                }
            } finally {
                _state.update { it.copy(isTestingConnection = false) }
            }
        }
    }

    fun clearConnectionMessage() {
        _state.update {
            it.copy(connectionMessage = null, connectionOk = false, connectionLatencyMs = null)
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    private companion object {
        const val GENERIC_ERROR = "Terjadi kesalahan."
    }
}
