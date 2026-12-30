package com.rafiramadhan.komikbrowser.ui.browser

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.browser.FindInPageState

@Composable
fun FindInPageBar(
    state: FindInPageState,
    onQueryChange: (String) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxWidth(), tonalElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("find-input"),
                placeholder = { Text("Cari di halaman") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                shape = MaterialTheme.shapes.medium,
            )
            if (state.status.isNotEmpty()) {
                Text(
                    state.status,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 4.dp).testTag("find-status"),
                )
            }
            IconButton(
                onClick = onPrevious,
                modifier = Modifier.size(40.dp).testTag("find-prev"),
            ) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Hasil sebelumnya")
            }
            IconButton(
                onClick = onNext,
                modifier = Modifier.size(40.dp).testTag("find-next"),
            ) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Hasil berikutnya")
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(40.dp).testTag("find-close"),
            ) {
                Icon(Icons.Default.Close, contentDescription = "Tutup pencarian halaman")
            }
        }
    }
}
