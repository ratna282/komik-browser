package com.rafiramadhan.komikbrowser.ui.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
    translatingTabIds: Set<String> = emptySet(),
    onCloseAll: (() -> Unit)? = null,
) {
    val normal = tabs.filter { !it.isPrivate }
    val private = tabs.filter { it.isPrivate }
    val activeIsPrivate = tabs.firstOrNull { it.id == activeTabId }?.isPrivate == true
    var segment by remember { mutableStateOf(if (activeIsPrivate) TabSegment.PRIVATE else TabSegment.NORMAL) }
    var confirmCloseAllPrivate by remember { mutableStateOf(false) }
    var confirmCloseAll by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 12.dp)
                .padding(bottom = 12.dp)
                .testTag("tab-switcher"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tab", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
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
                    ) { Text("Urungkan") }
                }
                IconButton(
                    onClick = onNewTab,
                    modifier = Modifier.size(48.dp).testTag("tab-new"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tab baru")
                }
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.size(48.dp).testTag("tab-menu"),
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Opsi tab")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                            text = { Text("Tab baru") },
                            onClick = { menuOpen = false; onNewTab() },
                            modifier = Modifier.testTag("tab-new-menu"),
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                            text = { Text("Tab samaran baru") },
                            onClick = { menuOpen = false; onNewPrivateTab() },
                            modifier = Modifier.testTag("new-private-tab"),
                        )
                        if (private.isNotEmpty()) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                                text = { Text("Tutup semua tab pribadi") },
                                onClick = { menuOpen = false; confirmCloseAllPrivate = true },
                                modifier = Modifier.testTag("tab-close-all-private"),
                            )
                        }
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                            text = { Text("Tutup semua tab") },
                            onClick = { menuOpen = false; confirmCloseAll = true },
                            modifier = Modifier.testTag("tab-close-all"),
                        )
                    }
                }
            }

            Spacer(Modifier.size(6.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = segment == TabSegment.NORMAL,
                    onClick = { segment = TabSegment.NORMAL },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    modifier = Modifier.weight(1f).testTag("tab-segment-normal"),
                ) { Text("Tab Normal (${normal.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                SegmentedButton(
                    selected = segment == TabSegment.PRIVATE,
                    onClick = { segment = TabSegment.PRIVATE },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.weight(1f).testTag("tab-segment-private"),
                ) { Text("Tab Samaran (${private.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }

            Spacer(Modifier.size(10.dp))
            val shownTabs = if (segment == TabSegment.NORMAL) normal else private
            if (shownTabs.isEmpty()) {
                Text(
                    if (segment == TabSegment.NORMAL) "Belum ada tab." else "Belum ada tab samaran.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp).testTag("tab-grid"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(shownTabs, key = { it.id }) { tab ->
                        key(tab.id) {
                            TabGridCard(
                                tab = tab,
                                selected = tab.id == activeTabId,
                                translating = tab.id in translatingTabIds,
                                onSelect = { onSelect(tab) },
                                onClose = { onClose(tab) },
                                onDuplicate = { onDuplicate(tab) },
                            )
                        }
                    }
                }
            }

            if (segment == TabSegment.PRIVATE && private.isNotEmpty()) {
                OutlinedButtonRow(onClick = { confirmCloseAllPrivate = true }, tag = "tab-private-close-all-footer")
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
    if (confirmCloseAll) {
        ConfirmActionDialog(
            title = "Tutup semua tab?",
            message = "Semua tab akan ditutup dan sesi pribadi dibersihkan.",
            confirmLabel = "Tutup semua",
            destructive = true,
            onConfirm = {
                confirmCloseAll = false
                onCloseAll?.invoke()
            },
            onDismiss = { confirmCloseAll = false },
        )
    }
}

@Composable
private fun OutlinedButtonRow(onClick: () -> Unit, tag: String) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag),
    ) { Text("Tutup semua tab pribadi") }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabGridCard(
    tab: BrowserTab,
    selected: Boolean,
    translating: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onDuplicate: () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart || value == SwipeToDismissBoxValue.StartToEnd) {
                onClose()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier.fillMaxWidth(),
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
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
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("tab-row-${tab.id}"),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (tab.isPrivate) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(28.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Lock, contentDescription = "Tab pribadi", modifier = Modifier.size(16.dp))
                            }
                        }
                    } else {
                        DomainMonogram(urlOrTitle = tab.url ?: tab.title, size = 28.dp)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        tab.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp).testTag("tab-close-${tab.id}"),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Tutup tab ${tab.title}",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.05f)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (tab.isPrivate) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp),
                            )
                        } else {
                            DomainMonogram(urlOrTitle = tab.url ?: tab.title, size = 44.dp)
                        }
                        Spacer(Modifier.size(6.dp))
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
                    if (selected) {
                        StatusBadge(
                            label = "Aktif",
                            tone = StatusTone.Active,
                            modifier = Modifier.align(Alignment.TopStart).testTag("tab-active-badge-${tab.id}"),
                        )
                    }
                    if (translating) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .testTag("tab-translating-badge-${tab.id}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Menerjemahkan...", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                    if (!tab.isPrivate) {
                        IconButton(
                            onClick = onDuplicate,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(48.dp)
                                .testTag("tab-duplicate-${tab.id}"),
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = "Duplikat tab ${tab.title}",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
