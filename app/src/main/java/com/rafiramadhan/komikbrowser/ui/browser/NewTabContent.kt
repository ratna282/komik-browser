package com.rafiramadhan.komikbrowser.ui.browser

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.browser.Bookmark
import com.rafiramadhan.komikbrowser.browser.HistoryEntry
import com.rafiramadhan.komikbrowser.search.SearchEngine

@Composable
fun NewTabContent(
    engine: SearchEngine,
    bookmarks: List<Bookmark>,
    recentHistory: List<HistoryEntry>,
    onSearch: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenTxtFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Komik Browser", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Cari komik atau ketik alamat web",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().testTag("home-search-input"),
            placeholder = { Text("Cari dengan ${engine.label}") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { onSearch(query) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text("Cari")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenTxtFile,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("txt-open-button"),
        ) {
            Text("Buka file .txt")
        }
        if (bookmarks.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text(
                "Bookmark",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                bookmarks.take(4).forEachIndexed { index, bookmark ->
                    OutlinedButton(
                        onClick = { onOpenUrl(bookmark.url) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("home-bookmark-$index"),
                    ) {
                        Text(bookmark.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (recentHistory.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text(
                "Terbaru",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.fillMaxWidth(),
            )
            recentHistory.take(5).forEachIndexed { index, entry ->
                TextButton(
                    onClick = { onOpenUrl(entry.url) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("home-history-$index"),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            entry.url,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
