package com.rafiramadhan.komikbrowser.ui.proxy

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.proxy.ProxyConfig
import com.rafiramadhan.komikbrowser.proxy.ProxyTester
import com.rafiramadhan.komikbrowser.proxy.ProxyType
import java.util.UUID
import kotlinx.coroutines.launch

private const val PORT_ERROR = "Port harus 1-65535."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxyFormDialog(
    initial: ProxyConfig?,
    onDismiss: () -> Unit,
    onSave: (ProxyConfig) -> Unit,
    tester: ProxyTester = ProxyTester(),
) {
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var type by remember(initial) { mutableStateOf(initial?.type ?: ProxyType.HTTP) }
    var host by remember(initial) { mutableStateOf(initial?.host ?: "") }
    var port by remember(initial) { mutableStateOf(initial?.port?.toString() ?: "") }
    var username by remember(initial) { mutableStateOf(initial?.username ?: "") }
    var password by remember(initial) { mutableStateOf(initial?.password ?: "") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var hostError by remember { mutableStateOf<String?>(null) }
    var portError by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }
    var testIsError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun validated(): ProxyConfig? {
        nameError = null
        hostError = null
        portError = null
        var valid = true
        if (name.isBlank()) {
            nameError = "Nama wajib diisi."
            valid = false
        }
        if (host.isBlank()) {
            hostError = "Host wajib diisi."
            valid = false
        }
        val parsedPort = port.trim().toIntOrNull()
        if (parsedPort == null || parsedPort !in 1..65535) {
            portError = PORT_ERROR
            valid = false
        }
        if (!valid) return null
        return ProxyConfig(
            id = initial?.id ?: UUID.randomUUID().toString(),
            name = name.trim(),
            type = type,
            host = host.trim(),
            port = parsedPort!!,
            username = username.trim().ifEmpty { null },
            password = password.ifEmpty { null },
        )
    }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .testTag("proxy-form-dialog")
                .pointerInput(Unit) { detectTapGestures { } },
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (initial == null) "Tambah proxy" else "Ubah proxy",
                    style = MaterialTheme.typography.headlineSmall,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = null
                    },
                    label = { Text("Nama") },
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { message -> { Text(message) } },
                    modifier = Modifier.fillMaxWidth().testTag("proxy-name"),
                )
                Text("Tipe proxy", style = MaterialTheme.typography.labelLarge)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ProxyType.entries.forEachIndexed { index, candidate ->
                        SegmentedButton(
                            selected = type == candidate,
                            onClick = {
                                type = candidate
                                testMessage = null
                            },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ProxyType.entries.size,
                            ),
                            modifier = Modifier.testTag(
                                when (candidate) {
                                    ProxyType.HTTP -> "proxy-type-http"
                                    ProxyType.HTTPS -> "proxy-type-https"
                                    ProxyType.SOCKS5 -> "proxy-type-socks5"
                                },
                            ),
                            label = {
                                Text(
                                    when (candidate) {
                                        ProxyType.HTTP -> "HTTP"
                                        ProxyType.HTTPS -> "HTTPS"
                                        ProxyType.SOCKS5 -> "SOCKS5"
                                    },
                                )
                            },
                        )
                    }
                }
                OutlinedTextField(
                    value = host,
                    onValueChange = {
                        host = it
                        hostError = null
                    },
                    label = { Text("Host") },
                    singleLine = true,
                    isError = hostError != null,
                    supportingText = hostError?.let { message -> { Text(message) } },
                    modifier = Modifier.fillMaxWidth().testTag("proxy-host"),
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = { value ->
                        port = value.filter(Char::isDigit)
                        portError = null
                    },
                    label = { Text("Port") },
                    singleLine = true,
                    isError = portError != null,
                    supportingText = portError?.let { message -> { Text(message) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("proxy-port"),
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("proxy-username"),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password (opsional)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("proxy-password"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = {
                            val candidate = validated() ?: return@OutlinedButton
                            testing = true
                            testMessage = null
                            scope.launch {
                                val result = tester.test(candidate)
                                result.onSuccess {
                                    testIsError = false
                                    testMessage = "Proxy terhubung."
                                }.onFailure { error ->
                                    testIsError = true
                                    testMessage = error.message
                                        ?.takeIf { it.isNotBlank() }
                                        ?: "Tes proxy gagal."
                                }
                                testing = false
                            }
                        },
                        enabled = !testing,
                        modifier = Modifier.testTag("proxy-test-button"),
                    ) {
                        Text(if (testing) "Menguji..." else "Tes")
                    }
                    Spacer(Modifier.width(8.dp))
                    if (testing) {
                        Text("Menguji koneksi...", style = MaterialTheme.typography.bodySmall)
                    }
                }
                testMessage?.let { message ->
                    Text(
                        message,
                        color = if (testIsError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Batal")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val candidate = validated() ?: return@Button
                            onSave(candidate)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("proxy-save-button"),
                    ) {
                        Text("Simpan")
                    }
                }
            }
        }
    }
}
