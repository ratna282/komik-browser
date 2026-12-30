package com.rafiramadhan.komikbrowser.ui.browser

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.browser.BrowserTab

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
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("tab-switcher"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tab", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (canUndo) {
                    TextButton(
                        onClick = onUndo,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("tab-undo"),
                    ) {
                        Text("Urungkan")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onNewTab,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("tab-new"),
                ) {
                    Text("Tab baru")
                }
                TextButton(
                    onClick = onNewPrivateTab,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("new-private-tab"),
                ) {
                    Text("Tab pribadi baru")
                }
            }
            val normal = tabs.filter { !it.isPrivate }
            val private = tabs.filter { it.isPrivate }
            normal.forEach { tab ->
                TabRowCard(
                    tab = tab,
                    selected = tab.id == activeTabId,
                    onSelect = { onSelect(tab) },
                    onClose = { onClose(tab) },
                    onDuplicate = { onDuplicate(tab) },
                )
            }
            if (private.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Tab pribadi",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onCloseAllPrivate, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Tutup semua")
                    }
                }
                private.forEach { tab ->
                    TabRowCard(
                        tab = tab,
                        selected = tab.id == activeTabId,
                        onSelect = { onSelect(tab) },
                        onClose = { onClose(tab) },
                        onDuplicate = { onDuplicate(tab) },
                    )
                }
            }
            Spacer(Modifier.padding(4.dp))
        }
    }
}

@Composable
private fun TabRowCard(
    tab: BrowserTab,
    selected: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onDuplicate: () -> Unit,
) {
    Card(
        onClick = onSelect,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.fillMaxWidth().testTag("tab-row-${tab.id}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tab.isPrivate) {
                Icon(Icons.Default.Lock, contentDescription = "Tab pribadi", modifier = Modifier.size(16.dp))
            }
            Column(modifier = Modifier.weight(1f).padding(start = if (tab.isPrivate) 6.dp else 0.dp)) {
                Text(
                    tab.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                tab.url?.let { url ->
                    Text(
                        url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = onDuplicate,
                modifier = Modifier.size(44.dp).testTag("tab-duplicate-${tab.id}"),
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Duplikat tab ${tab.title}")
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(44.dp).testTag("tab-close-${tab.id}"),
            ) {
                Icon(Icons.Default.Close, contentDescription = "Tutup tab ${tab.title}")
            }
        }
    }
}
