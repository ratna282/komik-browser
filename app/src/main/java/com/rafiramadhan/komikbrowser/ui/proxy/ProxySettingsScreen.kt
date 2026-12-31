package com.rafiramadhan.komikbrowser.ui.proxy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.proxy.ProxySettings
import com.rafiramadhan.komikbrowser.proxy.ProxyTestResult
import com.rafiramadhan.komikbrowser.proxy.ProxyType
import com.rafiramadhan.komikbrowser.ui.theme.semantic
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxySettingsScreen(
    settings: ProxySettings,
    webViewSupported: Boolean,
    onSave: (ProxySettings) -> Unit,
    onTest: suspend (ProxySettings) -> ProxyTestResult,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var enabled by remember { mutableStateOf(settings.enabled) }
    var type by remember { mutableStateOf(settings.type) }
    var host by remember { mutableStateOf(settings.host) }
    var port by remember { mutableStateOf(if (settings.port > 0) settings.port.toString() else "") }
    var username by remember { mutableStateOf(settings.username.orEmpty()) }
    var password by remember { mutableStateOf(settings.password.orEmpty()) }
    var bypass by remember { mutableStateOf(settings.bypassList.joinToString(", ")) }
    var proxyAi by remember { mutableStateOf(settings.proxyAiRequests) }
    var proxyDoh by remember { mutableStateOf(settings.proxyDohRequests) }
    var testResult by remember { mutableStateOf<ProxyTestResult?>(null) }
    var testing by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun current(overrideEnabled: Boolean = enabled): ProxySettings = ProxySettings(
        enabled = overrideEnabled,
        type = type,
        host = host.trim(),
        port = port.trim().toIntOrNull() ?: 0,
        username = username.takeIf { it.isNotBlank() },
        password = password.takeIf { it.isNotBlank() },
        bypassList = bypass.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        proxyAiRequests = proxyAi,
        proxyDohRequests = proxyDoh,
        activeProxyId = settings.activeProxyId,
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Proxy") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Gunakan proxy untuk browser",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    modifier = Modifier.testTag("proxy-enabled"),
                )
            }

            if (!webViewSupported) {
                Card(modifier = Modifier.fillMaxWidth().testTag("proxy-webview-warning")) {
                    Text(
                        "WebView perangkat ini belum mendukung PROXY_OVERRIDE. Proxy hanya berlaku untuk permintaan internal browser.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Text("Tipe proxy", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProxyType.entries.forEach { option ->
                    val label = when (option) {
                        ProxyType.HTTP -> "HTTP"
                        ProxyType.HTTPS -> "HTTPS"
                        ProxyType.SOCKS5 -> "SOCKS5"
                    }
                    FilterChip(
                        selected = type == option,
                        onClick = { type = option },
                        label = { Text(label) },
                        modifier = Modifier.testTag("proxy-type-${option.jsonValue}"),
                    )
                }
            }

            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text("Host") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("proxy-host"),
            )
            OutlinedTextField(
                value = port,
                onValueChange = { port = it.filter { ch -> ch.isDigit() } },
                label = { Text("Port") },
                singleLine = true,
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
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (passwordVisible) {
                                "Sembunyikan password"
                            } else {
                                "Tampilkan password"
                            },
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("proxy-password"),
            )
            OutlinedTextField(
                value = bypass,
                onValueChange = { bypass = it },
                label = { Text("Daftar bypass (pisahkan dengan koma)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("proxy-bypass"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Lewatkan API AI melalui Proxy",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(
                    checked = proxyAi,
                    onCheckedChange = { proxyAi = it },
                    modifier = Modifier.testTag("proxy-ai-toggle"),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Resolve DoH lewat Proxy",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Switch(
                    checked = proxyDoh,
                    onCheckedChange = { proxyDoh = it },
                    modifier = Modifier.testTag("proxy-doh-toggle"),
                )
            }

            OutlinedButton(
                onClick = {
                    testing = true
                    scope.launch {
                        testResult = onTest(current())
                        testing = false
                    }
                },
                enabled = !testing,
                modifier = Modifier.fillMaxWidth().testTag("proxy-test"),
            ) {
                Text("Tes Proxy")
            }
            testResult?.let { result ->
                Text(
                    result.message,
                    modifier = Modifier.fillMaxWidth().testTag("proxy-message"),
                    color = if (result.ok) MaterialTheme.semantic.success else MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onSave(current()) },
                    modifier = Modifier.weight(1f).testTag("proxy-save"),
                ) {
                    Text("Simpan")
                }
                Button(
                    onClick = { onSave(current(overrideEnabled = true)) },
                    modifier = Modifier.weight(1f).testTag("proxy-save-use"),
                ) {
                    Text("Simpan & Gunakan")
                }
            }
        }
    }
}
