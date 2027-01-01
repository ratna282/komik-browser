package com.rafiramadhan.komikbrowser.ui.translator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.settings.AiSettings
import com.rafiramadhan.komikbrowser.translator.TranslatorController
import com.rafiramadhan.komikbrowser.ui.components.SettingsSection
import com.rafiramadhan.komikbrowser.ui.theme.semantic

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiSettingsScreen(controller: TranslatorController, onBack: () -> Unit) {
    val state by controller.state.collectAsState()
    var baseUrl by rememberSaveable { mutableStateOf(state.ai.baseUrl) }
    var apiKey by rememberSaveable { mutableStateOf(state.ai.apiKey) }
    var model by rememberSaveable { mutableStateOf(state.ai.model) }
    var targetLanguage by rememberSaveable { mutableStateOf(state.ai.targetLanguage) }
    var styleInstruction by rememberSaveable { mutableStateOf(state.ai.styleInstruction) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var apiKeyVisible by rememberSaveable { mutableStateOf(false) }

    fun validate(requireTarget: Boolean): String? {
        val base = baseUrl.trim()
        val key = apiKey.trim()
        val modelName = model.trim()
        val target = targetLanguage.trim()
        return when {
            !(base.startsWith("http://") || base.startsWith("https://")) ->
                "Base URL harus diawali http:// atau https://."
            key.isEmpty() -> "API key wajib diisi."
            modelName.isEmpty() -> "Model wajib diisi."
            requireTarget && target.isEmpty() -> "Bahasa target wajib diisi."
            else -> null
        }
    }

    fun save() {
        val base = baseUrl.trim()
        val key = apiKey.trim()
        val modelName = model.trim()
        val target = targetLanguage.trim()
        val style = styleInstruction.trim()
        val error = validate(requireTarget = true)
        validationError = error
        if (error == null) {
            controller.updateAiSettings(
                AiSettings(
                    baseUrl = base,
                    apiKey = key,
                    model = modelName,
                    targetLanguage = target,
                    styleInstruction = style,
                ),
            )
            onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pengaturan Penerjemah AI") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingsSection(title = "Endpoint API") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = {
                            baseUrl = it
                            validationError = null
                            controller.clearAvailableModels()
                        },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ai-base-url"),
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it; validationError = null },
                        label = { Text("API key") },
                        singleLine = true,
                        visualTransformation = if (apiKeyVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { apiKeyVisible = !apiKeyVisible }) {
                                Icon(
                                    if (apiKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (apiKeyVisible) {
                                        "Sembunyikan API key"
                                    } else {
                                        "Tampilkan API key"
                                    },
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("ai-api-key"),
                    )
                    RowButtons(
                        loading = state.isLoading,
                        testing = state.isTestingConnection,
                        onLoadModels = { controller.loadModels(baseUrl.trim(), apiKey.trim()) },
                        onTest = {
                            val error = validate(requireTarget = false)
                            validationError = error
                            if (error == null) {
                                controller.testConnection(
                                    AiSettings(
                                        baseUrl = baseUrl.trim(),
                                        apiKey = apiKey.trim(),
                                        model = model.trim(),
                                        targetLanguage = targetLanguage.trim(),
                                        styleInstruction = styleInstruction.trim(),
                                    ),
                                )
                            } else {
                                controller.clearConnectionMessage()
                            }
                        },
                    )
                    if (state.isTestingConnection) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    state.connectionMessage?.let { message ->
                        Text(
                            message,
                            color = if (state.connectionOk) {
                                MaterialTheme.semantic.success
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    state.error?.let { error ->
                        Text(error, color = MaterialTheme.colorScheme.error)
                    }
                    validationError?.let { error ->
                        Text(error, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            SettingsSection(title = "Model & Bahasa") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it; validationError = null },
                        label = { Text("Model") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ai-model"),
                    )
                    if (state.availableModels.isNotEmpty() && state.modelsBaseUrl == baseUrl.trim()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            state.availableModels.forEach { name ->
                                val selected = model.trim() == name
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        model = name
                                        validationError = null
                                    },
                                    label = { Text(name) },
                                    leadingIcon = if (selected) {
                                        {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = targetLanguage,
                        onValueChange = { targetLanguage = it; validationError = null },
                        label = { Text("Bahasa target") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ai-target-language"),
                    )
                }
            }

            SettingsSection(title = "Gaya Terjemahan") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = styleInstruction,
                        onValueChange = { styleInstruction = it; validationError = null },
                        label = { Text("Instruksi gaya (opsional)") },
                        placeholder = { Text("Contoh: terjemahkan dengan bahasa gaul") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("ai-style"),
                    )
                }
            }

            Button(
                onClick = { save() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai-save"),
            ) {
                Text("Simpan")
            }
            Spacer(Modifier.size(8.dp))
        }
    }
}

@Composable
private fun RowButtons(
    loading: Boolean,
    testing: Boolean,
    onLoadModels: () -> Unit,
    onTest: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = onLoadModels,
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai-load-models"),
        ) {
            Text("Muat daftar model")
        }
        Button(
            onClick = onTest,
            enabled = !testing,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai-test-connection"),
        ) {
            Text("Tes koneksi")
        }
    }
}
