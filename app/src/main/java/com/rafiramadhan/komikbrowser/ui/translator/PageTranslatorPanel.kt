package com.rafiramadhan.komikbrowser.ui.translator

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.translator.PageImage
import com.rafiramadhan.komikbrowser.translator.PageTranslationController
import com.rafiramadhan.komikbrowser.translator.PageTranslationMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageTranslatorPanel(
    controller: PageTranslationController,
    onClose: () -> Unit,
    onTranslateText: () -> Unit,
    onRestore: () -> Unit,
    onSelectImage: (PageImage) -> Unit,
    onModeChange: (PageTranslationMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsState()

    Surface(
        modifier = modifier.fillMaxWidth().testTag("page-translator-panel"),
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Terjemahkan halaman",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).testTag("page-translator-title"),
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp).testTag("page-translator-close"),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Tutup panel terjemahan")
                }
            }

            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = state.mode == PageTranslationMode.TEXT,
                    onClick = { onModeChange(PageTranslationMode.TEXT) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.testTag("page-translator-mode-text"),
                ) {
                    Text("Teks")
                }
                SegmentedButton(
                    selected = state.mode == PageTranslationMode.IMAGE,
                    onClick = { onModeChange(PageTranslationMode.IMAGE) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("page-translator-mode-image"),
                ) {
                    Text("Gambar")
                }
            }

            if (state.isLoading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("page-translator-loading"))
            }

            state.error?.let { error ->
                Text(error, color = MaterialTheme.colorScheme.error)
            }

            when (state.mode) {
                PageTranslationMode.TEXT -> {
                    if (state.textBlocks.isEmpty()) {
                        Text("Tidak ada teks terdeteksi di halaman.")
                    } else {
                        Text(
                            "${state.textBlocks.size} blok teks terdeteksi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = onTranslateText,
                        enabled = state.textBlocks.isNotEmpty() && !state.isLoading,
                        modifier = Modifier.fillMaxWidth().testTag("page-translator-translate"),
                    ) {
                        Text("Terjemahkan halaman")
                    }
                    val translations = state.translations
                    if (translations != null) {
                        Column(
                            modifier = Modifier.fillMaxWidth().testTag("page-translator-result"),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            translations.forEach { item ->
                                Text("${item.original} → ${item.translated}")
                            }
                        }
                        if (state.applied) {
                            OutlinedButton(
                                onClick = onRestore,
                                modifier = Modifier.fillMaxWidth().testTag("page-translator-restore"),
                            ) {
                                Text("Kembalikan teks asli")
                            }
                        }
                    }
                }

                PageTranslationMode.IMAGE -> {
                    if (state.images.isEmpty()) {
                        Text("Tidak ada gambar di halaman.")
                    } else {
                        Text(
                            "${state.images.size} gambar terdeteksi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        state.images.forEachIndexed { index, image ->
                            OutlinedButton(
                                onClick = { onSelectImage(image) },
                                enabled = !state.isLoading,
                                modifier = Modifier.fillMaxWidth().testTag("page-translator-image-$index"),
                            ) {
                                Text(
                                    "#${index + 1} · ${image.width}×${image.height} · ${shortUrl(image.src)}",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    val selected = state.selectedImage
                    val bytes = state.selectedImageBytes
                    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = bytes) {
                        value = if (bytes == null) {
                            null
                        } else {
                            withContext(Dispatchers.Default) {
                                runCatching { decodePreview(bytes.bytes) }.getOrNull()
                            }
                        }
                    }
                    val preview = bitmap
                    if (selected != null && preview != null) {
                        ComicOverlay(
                            image = preview,
                            imageWidth = selected.width,
                            imageHeight = selected.height,
                            blocks = state.imageResult.orEmpty(),
                        )
                    }
                    val blocks = state.imageResult
                    if (blocks != null) {
                        if (blocks.isEmpty()) {
                            Text("Tidak ada teks terdeteksi.")
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth().testTag("page-translator-image-result"),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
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

private fun shortUrl(url: String): String =
    if (url.length <= 60) url else url.take(57) + "..."

private fun decodePreview(bytes: ByteArray, maxDimension: Int = 1280): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}
