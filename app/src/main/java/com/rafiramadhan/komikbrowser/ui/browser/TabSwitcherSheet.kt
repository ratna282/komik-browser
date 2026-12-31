package com.rafiramadhan.komikbrowser.ui.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.browser.BrowserTab
import com.rafiramadhan.komikbrowser.ui.components.ConfirmActionDialog
import com.rafiramadhan.komikbrowser.ui.components.DomainMonogram
import com.rafiramadhan.komikbrowser.ui.components.StatusBadge
import com.rafiramadhan.komikbrowser.ui.components.StatusTone

private enum class TabSegment { NORMAL, PRIVATE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabSwitcherSheet(
    tabs: List<BrowserTab>,
    activeTabId: String?,
    canUndo: Boolean,
    onSelect: (BrowserTab) -> Unit,
    onClose: (BrowserTab) -> Unit,
    onDuplicate: (BrowserTab) -> Unit,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onCloseAllPrivate: () -> Unit,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
) {
    val normal = tabs.filter { !it.isPrivate }
    val private = tabs.filter { it.isPrivate }
    val activeIsPrivate = tabs.firstOrNull { it.id == activeTabId }?.isPrivate == true
    var segment by remember { mutableStateOf(if (activeIsPrivate) TabSegment.PRIVATE else TabSegment.NORMAL) }
    var confirmCloseAllPrivate by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .testTag("tab-switcher"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tab", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        tabs.size.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .testTag("tab-total-count"),
                    )
                }
                Spacer(Modifier.weight(1f))
                if (canUndo) {
                    TextButton(
                        onClick = onUndo,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("tab-undo"),
                    ) {
                        Text("Urungkan")
                    }
                }
                if (private.isNotEmpty()) {
                    IconButton(
                        onClick = { confirmCloseAllPrivate = true },
                        modifier = Modifier.size(48.dp).testTag("tab-close-all-private"),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Tutup semua tab pribadi")
                    }
                }
            }

            Spacer(Modifier.size(8.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = segment == TabSegment.NORMAL,
                    onClick = { segment = TabSegment.NORMAL },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.weight(1f).testTag("tab-segment-normal"),
                ) {
                    Text("Tab Normal (${normal.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SegmentedButton(
                    selected = segment == TabSegment.PRIVATE,
                    onClick = { segment = TabSegment.PRIVATE },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.weight(1f).testTag("tab-segment-private"),
                ) {
                    Text("Tab Pribadi (${private.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Spacer(Modifier.size(10.dp))
            val shownTabs = if (segment == TabSegment.NORMAL) normal else private
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) {
                if (shownTabs.isEmpty()) {
                    Text(
                        if (segment == TabSegment.NORMAL) "Belum ada tab." else "Belum ada tab pribadi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        shownTabs.forEach { tab ->
                            key(tab.id) {
                                TabRowCard(
                                    tab = tab,
                                    selected = tab.id == activeTabId,
                                    onSelect = { onSelect(tab) },
                                    onClose = { onClose(tab) },
                                    onDuplicate = { onDuplicate(tab) },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.size(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onNewTab,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("tab-new"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tab baru", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onNewPrivateTab,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("new-private-tab"),
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tab pribadi baru", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    if (confirmCloseAllPrivate) {
        ConfirmActionDialog(
            title = "Tutup semua tab pribadi?",
            message = "Semua tab pribadi akan ditutup. Cache dan cookie sesi login tab normal juga ikut terhapus.",
            confirmLabel = "Tutup semua",
            destructive = true,
            onConfirm = {
                confirmCloseAllPrivate = false
                onCloseAllPrivate()
            },
            onDismiss = { confirmCloseAllPrivate = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabRowCard(
    tab: BrowserTab,
    selected: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onDuplicate: () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onClose()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        modifier = Modifier.fillMaxWidth(),
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Tutup tab",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
    ) {
        Card(
            onClick = onSelect,
            colors = CardDefaults.cardColors(
                containerColor = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
            ),
            border = BorderStroke(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            ),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().testTag("tab-row-${tab.id}"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (tab.isPrivate) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Lock, contentDescription = "Tab pribadi", modifier = Modifier.size(20.dp))
                        }
                    }
                } else {
                    DomainMonogram(urlOrTitle = tab.url ?: tab.title, size = 40.dp)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            tab.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (selected) {
                            Spacer(Modifier.width(6.dp))
                            StatusBadge(
                                label = "Aktif",
                                tone = StatusTone.Active,
                                modifier = Modifier.testTag("tab-active-badge-${tab.id}"),
                            )
                        }
                    }
                    Text(
                        when {
                            tab.url != null -> compactAddress(tab.url)
                            tab.content != null -> "Berkas lokal"
                            else -> "Tab baru"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onDuplicate,
                    modifier = Modifier.size(48.dp).testTag("tab-duplicate-${tab.id}"),
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "Duplikat tab ${tab.title}",
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp).testTag("tab-close-${tab.id}"),
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Tutup tab ${tab.title}",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
