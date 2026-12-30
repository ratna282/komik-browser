package com.rafiramadhan.komikbrowser.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.vpn.DohResult
import com.rafiramadhan.komikbrowser.vpn.DohResultParser
import com.rafiramadhan.komikbrowser.vpn.NativeCore
import com.rafiramadhan.komikbrowser.vpn.UblockDnsPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val INVALID_URL_MESSAGE = "DoH URL harus https dari ublockdns.com, Google, Cloudflare, atau Quad9."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UblockDnsOnboardingScreen(
    settings: BrowserSettings,
    onSave: (dohUrl: String, enabled: Boolean) -> Unit,
    onOpenUrl: (String) -> Unit,
    onBack: () -> Unit,
    testDoh: suspend (String) -> DohResult = { url ->
        withContext(Dispatchers.IO) {
            DohResultParser.parse(NativeCore.validateDoh(url))
        }
    },
) {
    var url by rememberSaveable { mutableStateOf(settings.dohUrl) }
    var enabled by rememberSaveable { mutableStateOf(settings.adblockEnabled) }
    var testing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val validUrl = UblockDnsPolicy.isValidDohUrl(url)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Adblock uBlockDNS") },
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
            StepCard(
                number = 1,
                title = "Buat akun",
                description = "Buat akun / key di uBlockDNS",
            ) {
                OutlinedButton(onClick = { onOpenUrl(UblockDnsPolicy.HOME_URL) }) {
                    Text("Buka uBlockDNS")
                }
            }

            StepCard(
                number = 2,
                title = "Dashboard",
                description = "Buka dashboard, buat profil perangkat, ikuti panduan setup, lalu salin DoH URL",
            ) {
                OutlinedButton(onClick = { onOpenUrl(UblockDnsPolicy.DASHBOARD_URL) }) {
                    Text("Buka Dashboard")
                }
            }

            StepCard(
                number = 3,
                title = "DoH URL",
                description = "Tempel DoH URL dari dashboard, lalu tes koneksi.",
            ) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { value ->
                        url = value
                        validationError = null
                        statusMessage = null
                    },
                    label = { Text("Tempel DoH URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("doh-url-input"),
                )
                Button(
                    onClick = {
                        val trimmed = url.trim()
                        if (!UblockDnsPolicy.isValidDohUrl(trimmed)) {
                            validationError = INVALID_URL_MESSAGE
                            statusMessage = null
                        } else {
                            validationError = null
                            statusMessage = null
                            testing = true
                            scope.launch {
                                val result = runCatching { testDoh(trimmed) }
                                    .getOrElse { error ->
                                        DohResult.Error(
                                            error.message?.takeIf { it.isNotBlank() }
                                                ?: "Gagal menguji koneksi.",
                                        )
                                    }
                                when (result) {
                                    is DohResult.Ok -> {
                                        statusIsError = false
                                        statusMessage = "Terhubung (${result.rttMs} ms)"
                                    }
                                    is DohResult.Error -> {
                                        statusIsError = true
                                        statusMessage = result.message.ifBlank { "Gagal menguji koneksi." }
                                    }
                                }
                                testing = false
                            }
                        }
                    },
                    enabled = url.isNotBlank() && !testing,
                    modifier = Modifier.testTag("doh-test-button"),
                ) {
                    Text(if (testing) "Menguji..." else "Tes koneksi")
                }
                validationError?.let { message ->
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                statusMessage?.let { message ->
                    Text(
                        message,
                        color = if (statusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            StepCard(
                number = 4,
                title = "Aktifkan adblock (VPN)",
                description = "VPN DNS hanya aktif bila DoH URL uBlockDNS valid.",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Hanya bisa aktif bila DoH URL valid.",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = enabled && validUrl,
                        onCheckedChange = { checked ->
                            val trimmed = url.trim()
                            if (checked) {
                                if (!UblockDnsPolicy.isValidDohUrl(trimmed)) {
                                    validationError = INVALID_URL_MESSAGE
                                    statusMessage = null
                                } else {
                                    validationError = null
                                    enabled = true
                                    onSave(trimmed, true)
                                }
                            } else {
                                validationError = null
                                enabled = false
                                onSave(trimmed, false)
                            }
                        },
                        modifier = Modifier.testTag("doh-enable-toggle"),
                    )
                }
            }

            Text(
                "uBlockDNS memblokir iklan di level DNS. Semua koneksi DNS perangkat diarahkan ke profil uBlockDNS saat VPN aktif.",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Tab browser normal tidak terpengaruh oleh pengaturan DNS ini. Saat VPN dimatikan, DNS kembali normal.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StepCard(
    number: Int,
    title: String,
    description: String,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$number.",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(description, style = MaterialTheme.typography.bodyMedium)
            content()
        }
    }
}
