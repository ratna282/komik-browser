package com.rafiramadhan.komikbrowser.ui.browser

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.browser.Bookmark
import com.rafiramadhan.komikbrowser.browser.HistoryEntry
import com.rafiramadhan.komikbrowser.search.SearchEngine
import com.rafiramadhan.komikbrowser.ui.components.DomainMonogram

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewTabContent(
    engine: SearchEngine,
    bookmarks: List<Bookmark>,
    recentHistory: List<HistoryEntry>,
    onSearch: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenTxtFile: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenBookmarks: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    adblockActive: Boolean = false,
    autoTranslateActive: Boolean = false,
) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .testTag("new-tab-content"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.size(8.dp))
        Text(
            "Komik Browser",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.size(16.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().testTag("home-search-input"),
            placeholder = { Text("Telusuri atau ketik alamat", maxLines = 1) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(22.dp))
            },
            trailingIcon = {
                IconButton(
                    onClick = { if (query.isNotBlank()) onSearch(query) },
                    modifier = Modifier.size(48.dp).testTag("home-search-go"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Cari dengan ${engine.label}",
                        tint = if (query.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) onSearch(query) }),
        )

        if (adblockActive || autoTranslateActive) {
            Spacer(Modifier.size(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (adblockActive) StatusDot(label = "Adblock aktif", icon = Icons.Default.Security)
                if (autoTranslateActive) StatusDot(label = "Terjemah otomatis", icon = Icons.Default.Translate)
            }
        }

        Spacer(Modifier.size(22.dp))
        // Grid 2x4: maksimal 7 bookmark teratas + pintasan "Buka .txt".
        val tiles = bookmarks.take(7).map { it.title to it.url } + ("Buka .txt" to "")
        tiles.chunked(4).forEachIndexed { rowIndex, rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                rowItems.forEachIndexed { columnIndex, (title, url) ->
                    val index = rowIndex * 4 + columnIndex
                    val isTxt = url.isEmpty()
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (isTxt) onOpenTxtFile() else onOpenUrl(url)
                            }
                            .padding(horizontal = 2.dp, vertical = 8.dp)
                            .heightIn(min = 92.dp)
                            .testTag(if (isTxt) "txt-open-button" else "home-bookmark-$index"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (isTxt) {
                            ShortcutCircle(icon = Icons.Default.Description, label = "Buka .txt", isTxt = true)
                        } else {
                            DomainMonogram(urlOrTitle = url, size = 52.dp)
                        }
                        Spacer(Modifier.size(6.dp))
                        Text(
                            title,
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(4 - rowItems.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        if (recentHistory.isNotEmpty()) {
            Spacer(Modifier.size(18.dp))
            Text(
                "Lanjutkan / Terbaru",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            )
            Spacer(Modifier.size(6.dp))
            recentHistory.take(5).forEachIndexed { index, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenUrl(entry.url) }
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .testTag("home-history-$index"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DomainMonogram(urlOrTitle = entry.url, size = 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            entry.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            compactAddress(entry.url),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                StatusDot(label = "Riwayat", icon = Icons.Default.Description, tag = "home-quick-history", onClick = onOpenHistory)
            }
        }
    }
}

@Composable
private fun ShortcutCircle(icon: ImageVector, label: String, isTxt: Boolean) {
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.size(52.dp),
    ) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun StatusDot(
    label: String,
    icon: ImageVector,
    tag: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val base = Modifier
        .clip(RoundedCornerShape(50))
        .background(MaterialTheme.colorScheme.secondaryContainer)
        .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
        .heightIn(min = if (onClick != null) 40.dp else 24.dp)
        .padding(horizontal = 10.dp, vertical = 4.dp)
        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
    Row(
        modifier = base,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
        )
    }
}
