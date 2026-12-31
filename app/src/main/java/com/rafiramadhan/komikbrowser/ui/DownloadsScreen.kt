package com.rafiramadhan.komikbrowser.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.browser.DownloadEntry
import com.rafiramadhan.komikbrowser.ui.components.AppEmptyState
import com.rafiramadhan.komikbrowser.ui.components.ConfirmActionDialog
import com.rafiramadhan.komikbrowser.ui.components.StatusBadge
import com.rafiramadhan.komikbrowser.ui.components.StatusTone
import kotlinx.coroutines.launch

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntry>,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onRestore: ((DownloadEntry) -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val filtered = remember(downloads, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) downloads else downloads.filter {
            it.fileName.lowercase().contains(q) || it.url.lowercase().contains(q)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Unduhan", style = MaterialTheme.typography.headlineSmall)
                if (downloads.isNotEmpty()) {
                    TextButton(
                        onClick = { confirmClear = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Bersihkan")
                    }
                }
            }
            if (downloads.isEmpty()) {
                AppEmptyState(
                    icon = Icons.Default.Download,
                    title = "Belum ada unduhan.",
                    subtitle = "Berkas yang diunduh dari browser akan muncul di sini.",
                )
            } else {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari unduhan") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("downloads-search"),
                )
                if (filtered.isEmpty()) {
                    AppEmptyState(
                        icon = Icons.Default.Download,
                        title = "Tidak ada unduhan yang cocok.",
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("downloads-list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                    ) {
                        items(filtered, key = { it.id }) { entry ->
                            DownloadRow(
                                entry = entry,
                                onRemove = {
                                    onRemove(entry.id)
                                    if (onRestore != null) {
                                        scope.launch {
                                            val result = snackbarHostState.showSnackbar(
                                                message = "${entry.fileName} dihapus",
                                                actionLabel = "Urungkan",
                                                duration = SnackbarDuration.Short,
                                            )
                                            if (result == SnackbarResult.ActionPerformed) {
                                                onRestore(entry)
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
        )
    }

    if (confirmClear) {
        ConfirmActionDialog(
            title = "Bersihkan unduhan?",
            message = "Semua daftar unduhan akan dihapus.",
            confirmLabel = "Bersihkan",
            destructive = true,
            onConfirm = {
                confirmClear = false
                onClear()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

private fun fileIcon(fileName: String): ImageVector {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "jpg", "jpeg", "png", "webp", "gif", "bmp" -> Icons.Default.Image
        "pdf" -> Icons.Default.PictureAsPdf
        "txt", "md", "json", "html", "htm" -> Icons.Default.TextSnippet
        else -> Icons.Default.InsertDriveFile
    }
}

private fun downloadBadge(status: String): Pair<String, StatusTone> {
    val s = status.lowercase()
    return when {
        s.contains("gagal") || s.contains("fail") || s.contains("error") -> "Gagal" to StatusTone.Error
        s.contains("jalan") || s.contains("progress") || s.contains("mengunduh") -> "Berjalan" to StatusTone.Info
        else -> "Selesai" to StatusTone.Success
    }
}

@Composable
private fun DownloadRow(entry: DownloadEntry, onRemove: () -> Unit) {
    val (badgeLabel, tone) = downloadBadge(entry.status)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                fileIcon(entry.fileName),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 8.dp, bottom = 8.dp)) {
                Text(
                    entry.fileName,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${entry.status} · ${entry.url}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusBadge(label = badgeLabel, tone = tone, modifier = Modifier.padding(horizontal = 4.dp))
            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Hapus ${entry.fileName}")
            }
        }
    }
}
