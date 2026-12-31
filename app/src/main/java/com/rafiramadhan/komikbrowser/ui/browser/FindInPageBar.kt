package com.rafiramadhan.komikbrowser.ui.browser

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.browser.FindInPageState
import com.rafiramadhan.komikbrowser.ui.theme.semantic

@Composable
fun FindInPageBar(
    state: FindInPageState,
    onQueryChange: (String) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 2.dp,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("find-input"),
                    placeholder = { Text("Cari di halaman") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.size(48.dp).testTag("find-clear"),
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Hapus pencarian",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNext() }),
                    shape = MaterialTheme.shapes.large,
                )
                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.size(48.dp).testTag("find-prev"),
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Hasil sebelumnya")
                }
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(48.dp).testTag("find-next"),
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Hasil berikutnya")
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp).testTag("find-close"),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Tutup pencarian halaman")
                }
            }
            if (state.status.isNotEmpty()) {
                val notFound = state.searched && state.total <= 0
                val container = when {
                    notFound -> MaterialTheme.colorScheme.errorContainer
                    state.total > 0 -> MaterialTheme.semantic.successContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val content = when {
                    notFound -> MaterialTheme.colorScheme.onErrorContainer
                    state.total > 0 -> MaterialTheme.semantic.onSuccessContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Box(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Surface(
                        color = container,
                        contentColor = content,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            state.status,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                                .testTag("find-status"),
                        )
                    }
                }
            }
        }
    }
}
