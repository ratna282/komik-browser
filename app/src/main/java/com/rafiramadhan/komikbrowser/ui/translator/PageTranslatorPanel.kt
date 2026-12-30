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
import com.rafiramadhan.komikbrowser.translator.ImageItemStatus
import com.rafiramadhan.komikbrowser.translator.PageImage
import com.rafiramadhan.komikbrowser.translator.PageImageItem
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
    onThemeChange: (String) -> Unit = {},
    onZoomChange: (Int) -> Unit = {},
    onTranslateImageVisible: () -> Unit = {},
    onTranslateAllImages: () -> Unit = {},
    onCancelImageBatch: () -> Unit = {},
    onToggleVisibleOnly: (Boolean) -> Unit = {},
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
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                    modifier = Modifier.testTag("page-translator-mode-text"),
                ) {
                    Text("Teks")
                }
                SegmentedButton(
                    selected = state.mode == PageTranslationMode.IMAGE,
                    onClick = { onModeChange(PageTranslationMode.IMAGE) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                    modifier = Modifier.testTag("page-translator-mode-image"),
                ) {
                    Text("Gambar")
                }
                SegmentedButton(
                    selected = state.mode == PageTranslationMode.ALL,
                    onClick = { onModeChange(PageTranslationMode.ALL) },
                    shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                    modifier = Modifier.testTag("page-translator-mode-all"),
                ) {
                    Text("Semua")
                }
            }

            if (state.isPlainText) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.testTag("page-translator-chip-txt"),
                    ) {
                        Text(".txt", modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.testTag("page-translator-chip-plain"),
                    ) {
                        Text("Halaman teks", modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf("default" to "Default", "sepia" to "Sepia", "dark" to "Gelap").forEach { (id, label) ->
                        val selected = state.readerTheme == id
                        val buttonModifier = Modifier.weight(1f).heightIn(min = 40.dp).testTag("txt-theme-$id")
                        if (selected) {
                            Button(onClick = { onThemeChange(id) }, modifier = buttonModifier) { Text(label) }
                        } else {
                            OutlinedButton(onClick = { onThemeChange(id) }, modifier = buttonModifier) { Text(label) }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = { onZoomChange(state.readerZoom - 10) },
                        modifier = Modifier.heightIn(min = 40.dp).testTag("txt-zoom-out"),
                    ) {
                        Text("-")
                    }
                    Text(
                        "${state.readerZoom}%",
                        modifier = Modifier.weight(1f).testTag("txt-zoom-label"),
                    )
                    OutlinedButton(
                        onClick = { onZoomChange(state.readerZoom + 10) },
                        modifier = Modifier.heightIn(min = 40.dp).testTag("txt-zoom-in"),
                    ) {
                        Text("+")
                    }
                }
            }

            if (state.isLoading) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("page-translator-loading"))
            }

            if (state.progressTotal > 0) {
                Text(
                    "Batch ${state.progressChunk}/${state.progressTotal}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("page-translator-text-progress"),
                )
            }

            state.error?.let { error ->
                Text(
                    error,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("page-translator-error"),
                )
            }

            if (state.mode == PageTranslationMode.TEXT || state.mode == PageTranslationMode.ALL) {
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

            if (state.mode == PageTranslationMode.IMAGE || state.mode == PageTranslationMode.ALL) {
                if (state.images.isEmpty()) {
                    Text("Tidak ada gambar di halaman.")
                } else {
                    Text(
                        "${state.images.size} gambar terdeteksi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("page-translator-image-count"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { onToggleVisibleOnly(!state.visibleOnly) },
                            modifier = Modifier.heightIn(min = 40.dp).testTag("page-translator-image-visible-toggle"),
                        ) {
                            Text(if (state.visibleOnly) "Hanya Terlihat: Ya" else "Hanya Terlihat: Tidak")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onTranslateImageVisible,
                            enabled = !state.imageBatchRunning && !state.isLoading,
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("page-translator-image-translate-visible"),
                        ) {
                            Text("Hanya Terlihat")
                        }
                        OutlinedButton(
                            onClick = onTranslateAllImages,
                            enabled = !state.imageBatchRunning && !state.isLoading,
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("page-translator-image-translate-all"),
                        ) {
                            Text("Terjemahkan Semua")
                        }
                    }
                    if (state.imageBatchRunning) {
                        OutlinedButton(
                            onClick = onCancelImageBatch,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("page-translator-image-cancel"),
                        ) {
                            Text("Batalkan")
                        }
                    }
                    if (state.imageProgressTotal > 0) {
                        Text(
                            "Progres gambar: ${state.imageProgressDone}/${state.imageProgressTotal}" +
                                if (state.imageProgressFailed > 0) " (gagal ${state.imageProgressFailed})" else "",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("page-translator-image-progress"),
                        )
                    }
                    state.images.forEachIndexed { index, image ->
                        val item = state.imageItems.firstOrNull { it.index == index }
                        if (!state.visibleOnly || image.visible || item?.status == ImageItemStatus.DONE) {
                            OutlinedButton(
                                onClick = { onSelectImage(image) },
                                enabled = !state.isLoading,
                                modifier = Modifier.fillMaxWidth().testTag("page-translator-image-$index"),
                            ) {
                                Text(
                                    "#${index + 1} - ${image.width}x${image.height} - ${shortUrl(image.src)}" +
                                        imageItemSuffix(item),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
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

private fun imageItemSuffix(item: PageImageItem?): String {
    val status = item?.status ?: return ""
    return when (status) {
        ImageItemStatus.PENDING -> " - Menunggu"
        ImageItemStatus.TRANSLATING -> " - Menerjemahkan..."
        ImageItemStatus.DONE -> " - Selesai (${item.blocks.size})"
        ImageItemStatus.NO_TEXT -> " - Tidak ada teks"
        ImageItemStatus.ERROR -> " - Gagal"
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
