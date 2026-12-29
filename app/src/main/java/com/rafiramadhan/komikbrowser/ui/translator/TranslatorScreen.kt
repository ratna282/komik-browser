package com.rafiramadhan.komikbrowser.ui.translator

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.translator.PickedImage
import com.rafiramadhan.komikbrowser.translator.TranslationMode
import com.rafiramadhan.komikbrowser.translator.TranslatorController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslatorScreen(
    controller: TranslatorController,
    onOpenAiSettings: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val state by controller.state.collectAsState()
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                    val width = options.outWidth.coerceAtLeast(1)
                    val height = options.outHeight.coerceAtLeast(1)
                    val mimeType = context.contentResolver.getType(uri) ?: "image/png"
                    controller.onImagePicked(PickedImage(bytes, mimeType, width, height))
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Penerjemah") },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenAiSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Pengaturan AI")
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = state.mode == TranslationMode.TEXT,
                    onClick = { controller.setMode(TranslationMode.TEXT) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text("Teks")
                }
                SegmentedButton(
                    selected = state.mode == TranslationMode.IMAGE,
                    onClick = { controller.setMode(TranslationMode.IMAGE) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text("Gambar")
                }
            }

            if (state.isLoading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }

            state.error?.let { error ->
                Text(error, color = MaterialTheme.colorScheme.error)
            }

            when (state.mode) {
                TranslationMode.TEXT -> {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Teks komik") },
                        placeholder = { Text("Tempel teks komik di sini") },
                        minLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("translator-text-input"),
                        shape = MaterialTheme.shapes.medium,
                    )
                    Button(
                        onClick = { controller.translateText(text) },
                        enabled = !state.isLoading,
                        modifier = Modifier.fillMaxWidth().testTag("translator-text-button"),
                    ) {
                        Text("Terjemahkan")
                    }
                    state.textResult?.let { result ->
                        Text("Hasil terjemahan", style = MaterialTheme.typography.titleMedium)
                        Text(
                            result,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.testTag("translator-text-result"),
                        )
                    }
                }

                TranslationMode.IMAGE -> {
                    Button(
                        onClick = { pickImage.launch("image/*") },
                        modifier = Modifier.fillMaxWidth().testTag("translator-pick-image"),
                    ) {
                        Text("Pilih gambar")
                    }
                    val selected = state.selectedImage
                    if (selected != null) {
                        Text(
                            "Gambar dipilih: ${selected.width}×${selected.height}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val bitmap = remember(selected) {
                            runCatching {
                                BitmapFactory.decodeByteArray(selected.bytes, 0, selected.bytes.size)?.asImageBitmap()
                            }.getOrNull()
                        }
                        if (bitmap != null) {
                            ComicOverlay(
                                image = bitmap,
                                imageWidth = selected.width,
                                imageHeight = selected.height,
                                blocks = state.blocks.orEmpty(),
                            )
                        }
                    }
                    Button(
                        onClick = { controller.translateImage() },
                        enabled = !state.isLoading,
                        modifier = Modifier.fillMaxWidth().testTag("translator-image-button"),
                    ) {
                        Text("Terjemahkan gambar")
                    }
                    val blocks = state.blocks
                    if (blocks != null) {
                        if (blocks.isEmpty()) {
                            Text("Tidak ada teks terdeteksi.")
                        } else {
                            Text("Hasil terjemahan", style = MaterialTheme.typography.titleMedium)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                blocks.forEach { block ->
                                    Text("${block.original} → ${block.translated}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
