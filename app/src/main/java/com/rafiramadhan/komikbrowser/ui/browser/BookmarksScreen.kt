package com.rafiramadhan.komikbrowser.ui.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.browser.Bookmark
import com.rafiramadhan.komikbrowser.ui.components.AppEmptyState
import com.rafiramadhan.komikbrowser.ui.components.DomainMonogram
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

@Composable
fun BookmarksScreen(
    bookmarks: List<Bookmark>,
    onOpen: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
    modifier: Modifier = Modifier,
    onEdit: ((Bookmark, String) -> Unit)? = null,
) {
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val filtered = remember(bookmarks, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) bookmarks else bookmarks.filter {
            it.title.lowercase().contains(q) || it.url.lowercase().contains(q)
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            if (bookmarks.isEmpty()) {
                AppEmptyState(
                    icon = Icons.Default.BookmarkBorder,
                    title = "Belum ada bookmark.",
                    subtitle = "Simpan halaman favorit agar mudah dibuka kembali.",
                )
            } else {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari bookmark") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("bookmarks-search"),
                )
                if (filtered.isEmpty()) {
                    AppEmptyState(
                        icon = Icons.Default.BookmarkBorder,
                        title = "Tidak ada bookmark yang cocok.",
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("bookmarks-list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
                    ) {
                        items(filtered, key = { it.url }) { bookmark ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                ),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                ),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpen(bookmark) }
                                    .heightIn(min = 56.dp)
                                    .testTag("bookmark-row-${bookmark.url}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    DomainMonogram(bookmark.url)
                                    Column(
                                        Modifier.weight(1f).padding(start = 10.dp, top = 8.dp, bottom = 8.dp),
                                    ) {
                                        Text(
                                            bookmark.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            bookmark.url,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(bookmark.url))
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Tautan disalin")
                                            }
                                        },
                                        modifier = Modifier.size(48.dp).testTag("bookmark-copy-${bookmark.url}"),
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Salin tautan ${bookmark.title}")
                                    }
                                    if (onEdit != null) {
                                        IconButton(
                                            onClick = { editing = bookmark },
                                            modifier = Modifier.size(48.dp).testTag("bookmark-edit-${bookmark.url}"),
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "Ubah judul ${bookmark.title}")
                                        }
                                    }
                                    IconButton(
                                        onClick = { onDelete(bookmark) },
                                        modifier = Modifier.size(48.dp).testTag("bookmark-delete-${bookmark.url}"),
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Hapus bookmark ${bookmark.title}")
                                    }
                                }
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

    editing?.let { bookmark ->
        var title by remember(bookmark) { mutableStateOf(bookmark.title) }
        Dialog(
            onDismissRequest = { editing = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 24.dp)
                    .fillMaxWidth()
                    .imePadding()
                    .testTag("bookmark-edit-dialog"),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Ubah judul bookmark", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Judul") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("bookmark-edit-title"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = { editing = null },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Batal")
                        }
                        Button(
                            onClick = {
                                onEdit?.invoke(bookmark, title)
                                editing = null
                            },
                            enabled = title.isNotBlank(),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("bookmark-edit-save"),
                        ) {
                            Text("Simpan")
                        }
                    }
                }
            }
        }
    }
}
