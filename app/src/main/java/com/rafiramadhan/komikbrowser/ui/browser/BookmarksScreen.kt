package com.rafiramadhan.komikbrowser.ui.browser

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.browser.Bookmark

@Composable
fun BookmarksScreen(
    bookmarks: List<Bookmark>,
    onOpen: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (bookmarks.isEmpty()) {
        Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Belum ada bookmark.", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }
    LazyColumn(modifier.fillMaxSize().testTag("bookmarks-list")) {
        items(bookmarks, key = { it.url }) { bookmark ->
            ListItem(
                headlineContent = { Text(bookmark.title, maxLines = 1) },
                supportingContent = { Text(bookmark.url, maxLines = 1) },
                trailingContent = {
                    IconButton(
                        onClick = { onDelete(bookmark) },
                        modifier = Modifier.testTag("bookmark-delete-${bookmark.url}"),
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus bookmark ${bookmark.title}")
                    }
                },
                modifier = Modifier
                    .clickable { onOpen(bookmark) }
                    .heightIn(min = 48.dp)
                    .testTag("bookmark-row-${bookmark.url}"),
            )
        }
    }
}
