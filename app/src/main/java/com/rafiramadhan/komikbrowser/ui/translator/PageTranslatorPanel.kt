package com.rafiramadhan.komikbrowser.ui.translator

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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.translator.ImageItemStatus
import com.rafiramadhan.komikbrowser.translator.PageTranslationController
import com.rafiramadhan.komikbrowser.translator.PageTranslationMode
import com.rafiramadhan.komikbrowser.translator.PageTranslationState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageTranslatorPanel(
    controller: PageTranslationController,
    onClose: () -> Unit,
    onTranslatePrimary: () -> Unit = {},
    onRestore: () -> Unit,
    onModeChange: (PageTranslationMode) -> Unit,
    modifier: Modifier = Modifier,
    onThemeChange: (String) -> Unit = {},
    onZoomChange: (Int) -> Unit = {},
    onAutoToggleChange: (Boolean) -> Unit = {},
    onCancelImageBatch: () -> Unit = {},
    onToggleVisibleOnly: (Boolean) -> Unit = {},
    collapsed: Boolean = false,
    onToggleCollapsed: (Boolean) -> Unit = {},
    onRetryFailed: () -> Unit = {},
    onTranslateAgain: () -> Unit = {},
    onClearCache: () -> Unit = { controller.clearCache() },
    onTogglePeekOriginal: () -> Unit = { controller.togglePeekOriginal() },
    onSkipNonComicChange: (Boolean) -> Unit = { controller.setSkipLikelyNonComic(it) },
    onIncludeUiAttributesChange: (Boolean) -> Unit = { controller.setIncludeUiAttributes(it) },
    onPausedChange: (Boolean) -> Unit = { controller.setTabPaused(it) },
    onImageConcurrencyChange: (Int) -> Unit = { controller.setImageConcurrency(it) },
) {
    val state by controller.state.collectAsState()

    if (collapsed) {
        TranslatorMiniBar(
            state = state,
            onClose = onClose,
            onRestore = onRestore,
            onCancelImageBatch = onCancelImageBatch,
            onExpand = { onToggleCollapsed(false) },
            onRetryFailed = onRetryFailed,
            onTogglePeekOriginal = onTogglePeekOriginal,
            modifier = modifier,
        )
        return
    }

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

            if (!state.aiConfigured) {
                Text(
                    "Pengaturan AI belum lengkap. Isi model, URL, dan API key di Pengaturan > AI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().testTag("page-translator-ai-banner"),
                )
            } else if (state.error != PageTranslationController.NON_VISION_MESSAGE && state.nonVisionModel) {
                Text(
                    "Model ini sepertinya tidak mendukung gambar (non-vision). Pilih model vision atau mode Teks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().testTag("page-translator-ai-banner"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Otomatis", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = state.autoTranslate,
                    onCheckedChange = onAutoToggleChange,
                    modifier = Modifier.testTag("page-translator-auto-toggle"),
                )
            }

            if (state.autoTranslate) {
                Text(
                    "Otomatis aktif: semua halaman (Mode: ${modeLabel(state.mode)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("page-translator-auto-label"),
                )
            }

            // Mode dan Hanya Terlihat tetap aktif/interaktif walau Otomatis ON.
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

            if (state.autoTranslate && state.mode != PageTranslationMode.ALL) {
                Text(
                    "Mode ${modeLabel(state.mode)} aktif; beralih ke Semua agar teks dan gambar otomatis diterjemahkan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("page-translator-mode-hint"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onModeChange(PageTranslationMode.ALL) },
                        modifier = Modifier.heightIn(min = 40.dp).testTag("page-translator-switch-all"),
                    ) {
                        Text("Beralih ke Semua")
                    }
                    OutlinedButton(
                        onClick = { onModeChange(PageTranslationMode.IMAGE) },
                        enabled = state.mode != PageTranslationMode.IMAGE,
                        modifier = Modifier.heightIn(min = 40.dp).testTag("page-translator-switch-image"),
                    ) {
                        Text("Gambar")
                    }
                    OutlinedButton(
                        onClick = { onModeChange(PageTranslationMode.TEXT) },
                        enabled = state.mode != PageTranslationMode.TEXT,
                        modifier = Modifier.heightIn(min = 40.dp).testTag("page-translator-switch-text"),
                    ) {
                        Text("Teks")
                    }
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

            if (state.unifiedProgressText() != null) {
                Text(
                    state.unifiedProgressText()!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("page-translator-progress-summary"),
                )
            }

            if (state.progressTotal > 0) {
                Text(
                    "Batch ${state.progressChunk}/${state.progressTotal}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("page-translator-text-progress"),
                )
            }

            if (state.isThrottledToSingle) {
                Text(
                    "Limit API, melambat 1x",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.testTag("page-translator-throttle"),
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
                    OutlinedButton(
                        onClick = { onToggleVisibleOnly(!state.visibleOnly) },
                        modifier = Modifier.heightIn(min = 40.dp).testTag("page-translator-image-visible-toggle"),
                    ) {
                        Text(if (state.visibleOnly) "Hanya Terlihat: Ya" else "Hanya Terlihat: Tidak")
                    }
                    if (state.imageProgressTotal > 0) {
                        Text(
                            "Progres gambar: ${state.imageProgressDone}/${state.imageProgressTotal}" +
                                if (state.imageProgressFailed > 0) " (gagal ${state.imageProgressFailed})" else "",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("page-translator-image-progress"),
                        )
                    }
                    if (state.imageBatchRunning) {
                        OutlinedButton(
                            onClick = onCancelImageBatch,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("page-translator-image-cancel"),
                        ) {
                            Text("Batal")
                        }
                    }
                }
            }

            val hasTextWork = state.mode != PageTranslationMode.IMAGE && state.textBlocks.isNotEmpty()
            val hasImageWork = state.mode != PageTranslationMode.TEXT && state.images.isNotEmpty()
            Button(
                onClick = onTranslatePrimary,
                enabled = (hasTextWork || hasImageWork) && !state.isLoading && !state.imageBatchRunning,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("page-translator-translate"),
            ) {
                Text(
                    when (state.mode) {
                        PageTranslationMode.TEXT -> "Terjemahkan Teks"
                        PageTranslationMode.IMAGE -> "Terjemahkan Gambar"
                        PageTranslationMode.ALL -> "Terjemahkan Semua"
                    },
                )
            }

            if (state.translations != null || state.imageItems.any { it.status == ImageItemStatus.DONE }) {
                OutlinedButton(
                    onClick = onRestore,
                    modifier = Modifier.fillMaxWidth().testTag("page-translator-restore"),
                ) {
                    Text("Kembalikan teks asli")
                }
            }

            if (state.imageProgressFailed > 0 || state.textWarnings > 0) {
                OutlinedButton(
                    onClick = onRetryFailed,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("page-translator-retry-failed"),
                ) {
                    Text("Ulangi Gagal")
                }
            }

            if (state.imageItems.any { it.status == ImageItemStatus.DONE }) {
                OutlinedButton(
                    onClick = onTogglePeekOriginal,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("page-translator-peek"),
                ) {
                    Text(if (state.peekOriginal) "Tampilkan Terjemahan" else "Intip Asli")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Paralel gambar", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                listOf(2 to "2", 1 to "1").forEach { (value, label) ->
                    val selected = state.imageConcurrency == value
                    val m = Modifier.heightIn(min = 40.dp).testTag("page-translator-parallel-$value")
                    if (selected) {
                        Button(onClick = { onImageConcurrencyChange(value) }, modifier = m) { Text(label) }
                    } else {
                        OutlinedButton(onClick = { onImageConcurrencyChange(value) }, modifier = m) { Text(label) }
                    }
                }
            }

            OutlinedButton(
                onClick = onTranslateAgain,
                enabled = !state.isLoading && !state.imageBatchRunning,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("page-translator-retranslate"),
            ) {
                Text("Terjemahkan Ulang")
            }

            OutlinedButton(
                onClick = onClearCache,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).testTag("page-translator-clear-cache"),
            ) {
                Text("Hapus Cache (${state.cacheEntryCount})")
            }

            ToggleRow(
                label = "Lewati ikon/banner",
                checked = state.skipLikelyNonComic,
                onCheckedChange = onSkipNonComicChange,
                tag = "page-translator-skip-noncomic",
            )
            ToggleRow(
                label = "Sertakan atribut UI",
                checked = state.includeUiAttributes,
                onCheckedChange = onIncludeUiAttributesChange,
                tag = "page-translator-include-attrs",
            )
            ToggleRow(
                label = "Jeda di tab ini",
                checked = state.tabPaused,
                onCheckedChange = onPausedChange,
                tag = "page-translator-pause-tab",
            )

            Text(
                "Permintaan AI: ${state.sessionRequests}  Cache: ${state.sessionCacheHits}  (${state.cacheEntryCount} entri)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("page-translator-session-stats"),
            )

        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
private fun TranslatorMiniBar(
    state: PageTranslationState,
    onClose: () -> Unit,
    onRestore: () -> Unit,
    onCancelImageBatch: () -> Unit,
    onExpand: () -> Unit,
    onRetryFailed: () -> Unit,
    onTogglePeekOriginal: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag("page-translator-mini-bar"),
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    miniStatusText(state),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                if (state.imageBatchRunning) {
                    OutlinedButton(
                        onClick = onCancelImageBatch,
                        modifier = Modifier.heightIn(min = 40.dp).testTag("page-translator-image-cancel"),
                    ) {
                        Text("Batal")
                    }
                }
                if (state.translations != null || state.imageItems.any { it.status == ImageItemStatus.DONE }) {
                    OutlinedButton(
                        onClick = onRestore,
                        modifier = Modifier.heightIn(min = 40.dp).testTag("page-translator-restore"),
                    ) {
                        Text("Kembalikan Asli")
                    }
                }
                OutlinedButton(
                    onClick = onExpand,
                    modifier = Modifier.heightIn(min = 40.dp).testTag("page-translator-expand"),
                ) {
                    Text("Perluas")
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(40.dp).testTag("page-translator-close"),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Tutup panel terjemahan")
                }
            }
            if (state.autoTranslate) {
                Text(
                    "Otomatis aktif: semua halaman (Mode: ${modeLabel(state.mode)})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("page-translator-auto-label"),
                )
            }
            if (state.imageBatchRunning || state.isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().testTag("page-translator-loading"),
                )
            }
            state.unifiedProgressText()?.let { summary ->
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("page-translator-progress-summary"),
                )
            }
            if (state.isThrottledToSingle) {
                Text(
                    "Limit API, melambat 1x",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.testTag("page-translator-throttle"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.imageProgressFailed > 0 || state.textWarnings > 0) {
                    OutlinedButton(
                        onClick = onRetryFailed,
                        modifier = Modifier.heightIn(min = 40.dp).testTag("page-translator-retry-failed"),
                    ) {
                        Text("Ulangi Gagal")
                    }
                }
                if (state.imageItems.any { it.status == ImageItemStatus.DONE }) {
                    OutlinedButton(
                        onClick = onTogglePeekOriginal,
                        modifier = Modifier.heightIn(min = 40.dp).testTag("page-translator-peek"),
                    ) {
                        Text(if (state.peekOriginal) "Tampilkan Terjemahan" else "Intip Asli")
                    }
                }
            }
            if (state.unifiedProgressText() == null) {
                // Ringkasan teks/gambar tidak tersedia saat belum ada pekerjaan.
            }
            state.error?.let { error ->
                Text(
                    error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("page-translator-error"),
                )
            }
        }
    }
}

private fun modeLabel(mode: PageTranslationMode): String = when (mode) {
    PageTranslationMode.TEXT -> "Teks"
    PageTranslationMode.IMAGE -> "Gambar"
    PageTranslationMode.ALL -> "Semua"
}

private fun PageTranslationState.unifiedProgressText(): String? {
    val parts = mutableListOf<String>()
    if (progressTotal > 0) parts += "Teks ${progressChunk}/${progressTotal}"
    if (imageProgressTotal > 0) parts += "Gambar ${imageProgressDone}/${imageProgressTotal}"
    val failed = imageProgressFailed + textWarnings
    if (failed > 0) parts += "$failed gagal"
    return if (parts.isEmpty()) null else parts.joinToString("  ")
}

private fun miniStatusText(state: PageTranslationState): String = when {
    state.imageBatchRunning -> "Menerjemahkan gambar..."
    state.isLoading -> "Menerjemahkan teks..."
    state.error != null -> "Terjemahan berhenti karena kesalahan."
    state.translations != null && state.imageItems.any { it.status == ImageItemStatus.DONE } ->
        "Teks dan gambar selesai diterjemahkan."
    state.translations != null -> "Teks selesai diterjemahkan."
    state.imageItems.any { it.status == ImageItemStatus.DONE } -> "Gambar selesai diterjemahkan."
    else -> "Siap menerjemahkan."
}
