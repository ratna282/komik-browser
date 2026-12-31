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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.browser.HistoryEntry
import com.rafiramadhan.komikbrowser.ui.components.AppEmptyState
import com.rafiramadhan.komikbrowser.ui.components.ConfirmActionDialog
import com.rafiramadhan.komikbrowser.ui.components.DomainMonogram
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun HistoryScreen(
    entries: List<HistoryEntry>,
    onOpen: (HistoryEntry) -> Unit,
    onRemove: (HistoryEntry) -> Unit,
    onClear: () -> Unit,
    onRestore: ((HistoryEntry) -> Unit)? = null,
    now: Long = System.currentTimeMillis(),
) {
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val filtered = remember(entries, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) entries else entries.filter {
            it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Riwayat", style = MaterialTheme.typography.headlineSmall)
                if (entries.isNotEmpty()) {
                    TextButton(
                        onClick = { confirmClear = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Bersihkan")
                    }
                }
            }
            if (entries.isEmpty()) {
                AppEmptyState(
                    icon = Icons.Default.History,
                    title = "Belum ada riwayat.",
                    subtitle = "Situs yang kamu kunjungi akan muncul di sini.",
                )
            } else {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari riwayat") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("history-search"),
                )
                if (filtered.isEmpty()) {
                    AppEmptyState(
                        icon = Icons.Default.History,
                        title = "Tidak ada riwayat yang cocok.",
                    )
                } else {
                    val grouped = groupByDate(filtered, now)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("history-list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                    ) {
                        grouped.forEach { (label, groupEntries) ->
                            item(key = "header-$label") {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(top = 8.dp, bottom = 2.dp)
                                        .testTag("history-group-$label"),
                                )
                            }
                            items(groupEntries, key = { it.url }) { entry ->
                                HistoryRow(
                                    entry = entry,
                                    onOpen = onOpen,
                                    onRemove = {
                                        onRemove(entry)
                                        if (onRestore != null) {
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = "Riwayat dihapus",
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
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
        )
    }

    if (confirmClear) {
        ConfirmActionDialog(
            title = "Bersihkan riwayat?",
            message = "Semua riwayat penelusuran akan dihapus.",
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

internal fun groupByDate(
    entries: List<HistoryEntry>,
    now: Long,
): List<Pair<String, List<HistoryEntry>>> {
    val startOfToday = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val startOfYesterday = startOfToday - 24L * 60 * 60 * 1000
    val today = mutableListOf<HistoryEntry>()
    val yesterday = mutableListOf<HistoryEntry>()
    val earlier = mutableListOf<HistoryEntry>()
    entries.forEach { entry ->
        when {
            entry.visitedAt >= startOfToday -> today += entry
            entry.visitedAt >= startOfYesterday -> yesterday += entry
            else -> earlier += entry
        }
    }
    return buildList {
        if (today.isNotEmpty()) add("Hari ini" to today)
        if (yesterday.isNotEmpty()) add("Kemarin" to yesterday)
        if (earlier.isNotEmpty()) add("Sebelumnya" to earlier)
    }
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    onOpen: (HistoryEntry) -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        onClick = { onOpen(entry) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("history-row-${entry.url}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DomainMonogram(entry.url)
            Column(Modifier.weight(1f).padding(start = 10.dp, top = 8.dp, bottom = 8.dp)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    entry.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Hapus ${entry.title}")
            }
        }
    }
}
