package com.rafiramadhan.komikbrowser.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.update.UpdatePhase
import com.rafiramadhan.komikbrowser.update.UpdateState
import java.util.Locale

@Composable
fun UpdateDialog(
    state: UpdateState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onCancelDownload: () -> Unit = {},
) {
    val release = state.release
    val versionLabel = when {
        release != null && state.currentVersionName.isNotBlank() ->
            "Versi ${state.currentVersionName} → ${release.versionName}"
        release != null -> "Versi ${release.versionName}"
        else -> "Pembaruan aplikasi"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("update-dialog"),
        title = {
            Text(
                text = updateDialogTitle(state.phase),
                modifier = Modifier.testTag("update-dialog-title"),
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = versionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                when (state.phase) {
                    UpdatePhase.DOWNLOADING -> {
                        Spacer(Modifier.height(12.dp))
                        val progress = state.progress
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update-dialog-progress"),
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update-dialog-progress"),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = downloadProgressText(state),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    UpdatePhase.READY_TO_INSTALL -> {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Unduhan selesai. Tekan Install untuk membuka layar pemasangan Android.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    UpdatePhase.FAILED -> {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = state.message ?: "Gagal memperbarui aplikasi.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("update-dialog-error"),
                        )
                    }
                    else -> Unit
                }
                if (state.phase == UpdatePhase.AVAILABLE && !release?.notes.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Catatan rilis",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = release?.notes.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("update-dialog-notes"),
                    )
                }
            }
        },
        confirmButton = {
            when (state.phase) {
                UpdatePhase.AVAILABLE -> TextButton(
                    onClick = onConfirm,
                    modifier = Modifier.testTag("update-confirm"),
                ) { Text("Perbarui") }
                UpdatePhase.READY_TO_INSTALL -> TextButton(
                    onClick = onConfirm,
                    modifier = Modifier.testTag("update-confirm"),
                ) { Text("Install") }
                UpdatePhase.FAILED -> TextButton(
                    onClick = onConfirm,
                    modifier = Modifier.testTag("update-confirm"),
                ) { Text("Coba lagi") }
                else -> Unit
            }
        },
        dismissButton = {
            when (state.phase) {
                UpdatePhase.DOWNLOADING -> TextButton(
                    onClick = onCancelDownload,
                    modifier = Modifier.testTag("update-dismiss"),
                ) { Text("Batalkan") }
                UpdatePhase.AVAILABLE, UpdatePhase.READY_TO_INSTALL -> TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("update-dismiss"),
                ) { Text("Nanti") }
                UpdatePhase.FAILED -> TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("update-dismiss"),
                ) { Text("Tutup") }
                else -> Unit
            }
        },
    )
}

internal fun updateDialogTitle(phase: UpdatePhase): String = when (phase) {
    UpdatePhase.AVAILABLE -> "Pembaruan tersedia"
    UpdatePhase.DOWNLOADING -> "Mengunduh pembaruan"
    UpdatePhase.READY_TO_INSTALL -> "Siap dipasang"
    UpdatePhase.FAILED -> "Pembaruan gagal"
    UpdatePhase.CHECKING -> "Memeriksa pembaruan"
    UpdatePhase.UP_TO_DATE, UpdatePhase.IDLE -> "Pembaruan aplikasi"
}

internal fun downloadProgressText(state: UpdateState): String {
    val progress = state.progress
    if (progress != null) {
        return "${(progress * 100).toInt()}% (${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)})"
    }
    return if (state.downloadedBytes > 0L) formatBytes(state.downloadedBytes) else "Mengunduh…"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
