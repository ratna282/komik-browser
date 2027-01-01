package com.rafiramadhan.komikbrowser.ui.translator

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.translator.ImageItemStatus
import com.rafiramadhan.komikbrowser.translator.PageTranslationController
import com.rafiramadhan.komikbrowser.translator.PageTranslationMode
import com.rafiramadhan.komikbrowser.translator.PageTranslationState
import com.rafiramadhan.komikbrowser.ui.components.StatusBadge
import com.rafiramadhan.komikbrowser.ui.components.StatusTone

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
    onRescanRemaining: () -> Unit = {},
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

    val hasTranslation = state.translations != null ||
        state.imageItems.any { it.status == ImageItemStatus.DONE }
    val hasTextWork = state.mode != PageTranslationMode.IMAGE && state.textBlocks.isNotEmpty()
    val hasImageWork = state.mode != PageTranslationMode.TEXT && state.images.isNotEmpty()
    val panelShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

    Surface(
        modifier = modifier.fillMaxWidth().testTag("page-translator-panel"),
        shape = panelShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 500.dp)
                .navigationBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .pointerInput(Unit) {
                        var dragged = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dragged = 0f },
                            onVerticalDrag = { _, dragAmount -> dragged += dragAmount },
                            onDragEnd = {
                                if (dragged > 24.dp.toPx()) onToggleCollapsed(true)
                                dragged = 0f
                            },
                            onDragCancel = { dragged = 0f },
                        )
                    }
                    .clickable { onToggleCollapsed(true) }
                    .testTag("page-translator-drag-handle"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "Terjemahkan halaman",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).testTag("page-translator-title"),
                )
                StatusBadge(
                    label = panelStatusLabel(state),
                    tone = panelStatusTone(state),
                    modifier = Modifier.testTag("page-translator-status-badge"),
                )
                IconButton(
                    onClick = { onToggleCollapsed(true) },
                    modifier = Modifier.size(48.dp).testTag("page-translator-collapse"),
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Ciutkan panel terjemahan")
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp).testTag("page-translator-close"),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Tutup panel terjemahan")
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Teks", maxLines = 1)
                        }
                    }
                    SegmentedButton(
                        selected = state.mode == PageTranslationMode.IMAGE,
                        onClick = { onModeChange(PageTranslationMode.IMAGE) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                        modifier = Modifier.testTag("page-translator-mode-image"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Gambar", maxLines = 1)
                        }
                    }
                    SegmentedButton(
                        selected = state.mode == PageTranslationMode.ALL,
                        onClick = { onModeChange(PageTranslationMode.ALL) },
                        shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                        modifier = Modifier.testTag("page-translator-mode-all"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Semua", maxLines = 1)
                        }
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
                            modifier = Modifier.heightIn(min = 48.dp).testTag("page-translator-switch-all"),
                        ) {
                            Text("Beralih ke Semua", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onModeChange(PageTranslationMode.IMAGE) },
                            enabled = state.mode != PageTranslationMode.IMAGE,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("page-translator-switch-image"),
                        ) {
                            Text("Gambar", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onModeChange(PageTranslationMode.TEXT) },
                            enabled = state.mode != PageTranslationMode.TEXT,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("page-translator-switch-text"),
                        ) {
                            Text("Teks", maxLines = 1)
                        }
                    }
                }

                if (state.isPlainText) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().testTag("page-translator-txt-card"),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("page-translator-chip-txt"),
                                ) {
                                    Text(".txt", modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                    contentColor = MaterialTheme.colorScheme.onSurface,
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
                                listOf(
                                    Triple("default", "Default", Color(0xFFFFFFFF)),
                                    Triple("sepia", "Sepia", Color(0xFFF4ECD8)),
                                    Triple("dark", "Gelap", Color(0xFF121212)),
                                ).forEach { (id, label, swatch) ->
                                    val selected = state.readerTheme == id
                                    Surface(
                                        onClick = { onThemeChange(id) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.surface
                                        } else {
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                                        },
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        border = BorderStroke(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 52.dp)
                                            .testTag("txt-theme-$id"),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(swatch)
                                                    .border(
                                                        1.dp,
                                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                                        CircleShape,
                                                    ),
                                            )
                                            Text(
                                                label,
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedIconButton(
                                    onClick = { onZoomChange(state.readerZoom - 10) },
                                    modifier = Modifier.size(48.dp).testTag("txt-zoom-out"),
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Perkecil teks")
                                }
                                Text(
                                    "${state.readerZoom}%",
                                    modifier = Modifier.weight(1f).testTag("txt-zoom-label"),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                OutlinedIconButton(
                                    onClick = { onZoomChange(state.readerZoom + 10) },
                                    modifier = Modifier.size(48.dp).testTag("txt-zoom-in"),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Perbesar teks")
                                }
                            }
                        }
                    }
                }

                val showProgressBox = state.isLoading || state.imageBatchRunning ||
                    (state.isScanningText && state.progressTotal == 0) ||
                    state.unifiedProgressText() != null ||
                    state.progressTotal > 0 || state.imageProgressTotal > 0
                if (showProgressBox) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().testTag("page-translator-progress-box"),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (state.isLoading || state.imageBatchRunning || state.isScanningText) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .testTag("page-translator-loading"),
                                )
                            }
                            if (state.isScanningText && state.progressTotal == 0) {
                                Text(
                                    "Memindai teks baru…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("page-translator-scanning"),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                state.unifiedProgressText()?.let { summary ->
                                    Text(
                                        summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f).testTag("page-translator-progress-summary"),
                                    )
                                }
                                if (state.progressTotal > 0) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        shape = RoundedCornerShape(50),
                                    ) {
                                        Text(
                                            "Batch ${state.progressChunk}/${state.progressTotal}",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                                .testTag("page-translator-text-progress"),
                                        )
                                    }
                                }
                            }
                            if ((state.mode == PageTranslationMode.IMAGE || state.mode == PageTranslationMode.ALL) &&
                                state.imageProgressTotal > 0
                            ) {
                                Text(
                                    "Progres gambar: ${state.imageProgressDone}/${state.imageProgressTotal}" +
                                        if (state.imageProgressFailed > 0) " (gagal ${state.imageProgressFailed})" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("page-translator-image-progress"),
                                )
                            }
                        }
                    }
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
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().testTag("page-translator-error-box"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Default.WarningAmber,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f).testTag("page-translator-error"),
                            )
                        }
                    }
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
                    if (!state.isPlainText && (state.scanDiagnostics != null || state.textBlocks.isNotEmpty())) {
                        Text(
                            "${state.textBlocks.size} blok • ${state.progressTotal} batch • ${state.failedChunks} gagal",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("page-translator-scan-summary"),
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
                            modifier = Modifier.heightIn(min = 48.dp).testTag("page-translator-image-visible-toggle"),
                        ) {
                            Text(if (state.visibleOnly) "Hanya Terlihat: Ya" else "Hanya Terlihat: Tidak")
                        }
                        if (state.imageBatchRunning) {
                            OutlinedButton(
                                onClick = onCancelImageBatch,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("page-translator-image-cancel"),
                            ) {
                                Text("Batal")
                            }
                        }
                    }
                }

                if (state.failedChunks > 0 || state.imageProgressFailed > 0 || state.textWarnings > 0) {
                    OutlinedButton(
                        onClick = onRetryFailed,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("page-translator-retry-failed"),
                    ) {
                        Text("Ulangi Gagal")
                    }
                }

                if (state.imageItems.any { it.status == ImageItemStatus.DONE }) {
                    OutlinedButton(
                        onClick = onTogglePeekOriginal,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("page-translator-peek"),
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
                        val m = Modifier.heightIn(min = 48.dp).testTag("page-translator-parallel-$value")
                        if (selected) {
                            Button(onClick = { onImageConcurrencyChange(value) }, modifier = m) { Text(label) }
                        } else {
                            OutlinedButton(onClick = { onImageConcurrencyChange(value) }, modifier = m) { Text(label) }
                        }
                    }
                }

                if (!state.isPlainText && (state.textBlocks.isNotEmpty() || state.autoTranslate)) {
                    OutlinedButton(
                        onClick = onRescanRemaining,
                        enabled = !state.isScanningText,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("page-translator-rescan-remaining"),
                    ) {
                        Text("Pindai Ulang Sisa")
                    }
                }

                OutlinedButton(
                    onClick = onTranslateAgain,
                    enabled = !state.isLoading && !state.imageBatchRunning,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("page-translator-retranslate"),
                ) {
                    Text("Terjemahkan Ulang Semua")
                }

                OutlinedButton(
                    onClick = onClearCache,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("page-translator-clear-cache"),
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

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onTranslatePrimary,
                        enabled = (hasTextWork || hasImageWork) && !state.isLoading && !state.imageBatchRunning,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("page-translator-translate"),
                    ) {
                        Text(
                            when (state.mode) {
                                PageTranslationMode.TEXT -> "Terjemahkan Teks"
                                PageTranslationMode.IMAGE -> "Terjemahkan Gambar"
                                PageTranslationMode.ALL -> "Terjemahkan Semua"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (hasTranslation) {
                        OutlinedIconButton(
                            onClick = onRestore,
                            modifier = Modifier.size(48.dp).testTag("page-translator-restore"),
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = "Kembalikan teks asli")
                        }
                    }
                }
            }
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
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            if (state.imageBatchRunning || state.isLoading || state.isScanningText) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .testTag("page-translator-loading"),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onExpand)
                        .padding(vertical = 6.dp)
                        .testTag("page-translator-status-area"),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        miniStatusText(state),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("page-translator-status-text"),
                    )
                    if (state.autoTranslate) {
                        Text(
                            "Otomatis aktif: semua halaman (Mode: ${modeLabel(state.mode)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("page-translator-auto-label"),
                        )
                    }
                }
                if (state.imageBatchRunning) {
                    MiniBarAction(
                        icon = Icons.Default.Close,
                        label = "Batalkan",
                        tag = "page-translator-image-cancel",
                        onClick = onCancelImageBatch,
                    )
                }
                if (state.failedChunks > 0 || state.imageProgressFailed > 0 || state.textWarnings > 0) {
                    MiniBarAction(
                        icon = Icons.Default.Refresh,
                        label = "Ulangi Gagal",
                        tag = "page-translator-retry-failed",
                        onClick = onRetryFailed,
                    )
                }
                if (state.imageItems.any { it.status == ImageItemStatus.DONE }) {
                    MiniBarAction(
                        icon = Icons.Default.Visibility,
                        label = if (state.peekOriginal) "Tampilkan Terjemahan" else "Intip Asli",
                        tag = "page-translator-peek",
                        onClick = onTogglePeekOriginal,
                    )
                }
                if (state.translations != null || state.imageItems.any { it.status == ImageItemStatus.DONE }) {
                    MiniBarAction(
                        icon = Icons.Default.Restore,
                        label = "Kembalikan Asli",
                        tag = "page-translator-restore",
                        onClick = onRestore,
                    )
                }
                MiniBarAction(
                    icon = Icons.Default.KeyboardArrowUp,
                    label = "Perluas",
                    tag = "page-translator-expand",
                    onClick = onExpand,
                )
                MiniBarAction(
                    icon = Icons.Default.Close,
                    label = "Tutup panel terjemahan",
                    tag = "page-translator-close",
                    onClick = onClose,
                )
            }
            val hasFooter = state.unifiedProgressText() != null || state.isThrottledToSingle || state.error != null
            if (hasFooter) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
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
                    state.error?.let { error ->
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(8.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    error,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f).testTag("page-translator-error"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MiniBarAction(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(48.dp).testTag(tag),
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp))
        }
    }
}

private fun panelStatusLabel(state: PageTranslationState): String = when {
    state.autoTranslate -> "Otomatis"
    state.isLoading || state.imageBatchRunning ||
        state.translations != null || state.imageItems.any { it.status == ImageItemStatus.DONE } -> "Aktif"
    else -> "Siap"
}

private fun panelStatusTone(state: PageTranslationState): StatusTone = when {
    state.error != null -> StatusTone.Error
    state.autoTranslate -> StatusTone.Info
    state.isLoading || state.imageBatchRunning ||
        state.translations != null || state.imageItems.any { it.status == ImageItemStatus.DONE } -> StatusTone.Active
    else -> StatusTone.Neutral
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
    state.isScanningText && state.progressTotal == 0 -> "Memindai teks baru…"
    state.imageBatchRunning -> "Menerjemahkan gambar..."
    state.isLoading -> "Menerjemahkan teks..."
    state.error != null -> "Terjemahan berhenti karena kesalahan."
    state.translations != null && state.imageItems.any { it.status == ImageItemStatus.DONE } ->
        "Teks dan gambar selesai diterjemahkan."
    state.translations != null -> "Teks selesai diterjemahkan."
    state.imageItems.any { it.status == ImageItemStatus.DONE } -> "Gambar selesai diterjemahkan."
    else -> "Siap menerjemahkan."
}
