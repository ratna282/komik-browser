package com.rafiramadhan.komikbrowser.ui.adblock

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.adblock.AdblockDnsController
import com.rafiramadhan.komikbrowser.adblock.DohPresets
import com.rafiramadhan.komikbrowser.ui.theme.semantic

/** Layar pengaturan DNS Aman (DoH), terpisah dari Blokir Iklan & Pelacak. */
@Composable
fun DnsSettingsScreen(
    controller: AdblockDnsController,
    modifier: Modifier = Modifier,
    internalDnsEnabled: Boolean? = null,
    onInternalDnsChange: ((Boolean) -> Unit)? = null,
    proxyActive: Boolean = false,
) {
    val state by controller.state.collectAsState()
    var dohUrl by remember { mutableStateOf(state.config.dohUrl) }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!initialized) {
            dohUrl = controller.state.value.config.dohUrl
            initialized = true
        }
    }
    val dnsInternal = internalDnsEnabled ?: state.config.internalDnsEnabled
    val dohHost = runCatching { java.net.URI(state.config.dohUrl).host }.getOrNull().orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("dns-settings-screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DnsCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "DNS Aman (DoH)",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        color = if (state.config.enabled) MaterialTheme.semantic.successContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            if (state.config.enabled) "Aktif" else "Nonaktif",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                DnsToggleRow(
                    title = "Aktifkan DNS Aman (DoH)",
                    description = "Menyaring DNS lewat HTTPS tanpa VPN. Terpisah dari Blokir Iklan & Pelacak.",
                    checked = state.config.enabled,
                    onCheckedChange = { controller.setDohEnabled(it) },
                    tag = "adblock-enable-toggle",
                )
                if (dohHost.isNotBlank() || proxyActive) {
                    Text(
                        buildString {
                            if (dohHost.isNotBlank()) append("DoH: $dohHost")
                            if (proxyActive) {
                                if (isNotEmpty()) append("  ")
                                append("Berdampingan dengan Proxy")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "DNS Aman memakai DNS-over-HTTPS untuk menyaring domain iklan. Untuk profil uBlockDNS, gunakan URL profil HTTPS Anda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        DnsCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("DNS langsung", style = MaterialTheme.typography.titleMedium)
                val selectedPresetId = DohPresets.optionForUrl(dohUrl)?.id
                DohPresets.options.chunked(2).forEach { rowOptions ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowOptions.forEach { option ->
                            DnsPresetButton(
                                label = option.label,
                                selected = selectedPresetId == option.id,
                                tag = "adblock-dns-${option.id}",
                                onClick = { dohUrl = option.url },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DnsPresetButton(
                        label = "Kustom",
                        selected = selectedPresetId == null,
                        tag = "adblock-dns-custom",
                        onClick = { dohUrl = "" },
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = dohUrl,
                    onValueChange = { dohUrl = it },
                    label = { Text("URL DoH HTTPS") },
                    placeholder = { Text("https://dns.google/dns-query") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("adblock-doh-url"),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { controller.testDns(dohUrl) },
                        enabled = !state.isTesting,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("adblock-test"),
                    ) { Text("Tes DNS") }
                    Button(
                        onClick = { controller.save(dohUrl, state.config.enabled, state.config.strictMode) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("adblock-save"),
                    ) { Text("Simpan") }
                }
                OutlinedButton(
                    onClick = { controller.testAdBlocking(dohUrl) },
                    enabled = !state.isTesting,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("adblock-test-ads"),
                ) { Text("Tes Blokir Iklan") }
                Button(
                    onClick = { controller.saveAndUse(dohUrl, state.config.strictMode) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("adblock-save-use"),
                ) { Text("Simpan & Gunakan sebagai DNS") }
                if (state.isTesting) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }

        state.testMessage?.let { message ->
            val ok = state.testOk
            Surface(
                color = if (ok) MaterialTheme.semantic.successContainer else MaterialTheme.colorScheme.errorContainer,
                contentColor = if (ok) MaterialTheme.semantic.onSuccessContainer else MaterialTheme.colorScheme.onErrorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("adblock-message"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(if (ok) Icons.Default.CheckCircle else Icons.Default.Error, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        DnsCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Opsi Lanjutan", style = MaterialTheme.typography.titleMedium)
                DnsToggleRow(
                    title = "DNS Internal Browser (Eksperimental)",
                    description = "Ambil request GET/HEAD lewat DoH dari aplikasi. Dapat memicu cek robot/captcha dan loop di situs Cloudflare; biarkan nonaktif bila tidak yakin.",
                    checked = dnsInternal,
                    onCheckedChange = { on ->
                        controller.setInternalDnsEnabled(on)
                        onInternalDnsChange?.invoke(on)
                    },
                    tag = "adblock-internal-dns-toggle",
                )
                DnsToggleRow(
                    title = "Anti-Lolos Pertama (3rd-party)",
                    description = "Tunggu resolusi DNS pihak ketiga maks. 600 ms sebelum request pertama lolos.",
                    checked = state.config.blockFirstLoad3p,
                    onCheckedChange = { controller.setBlockFirstLoad3p(it) },
                    tag = "adblock-first-load-toggle",
                )
                DnsToggleRow(
                    title = "Strict mode (fail-closed)",
                    description = "Blokir situs bila server DNS gagal dihubungi. Berisiko membuat situs gagal dibuka saat jaringan bermasalah.",
                    checked = state.config.strictMode,
                    onCheckedChange = { controller.setStrictMode(it) },
                    tag = "adblock-strict-toggle",
                )
                OutlinedButton(
                    onClick = { controller.clearDnsCache() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("adblock-clear-dns-cache"),
                ) { Text("Hapus Cache DNS") }
            }
        }
    }
}

@Composable
private fun DnsCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) { content() }
}

@Composable
private fun DnsPresetButton(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val m = modifier.heightIn(min = 48.dp).testTag(tag)
    if (selected) {
        Button(onClick = onClick, modifier = m) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(4.dp))
            Text(label, maxLines = 1)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = m) { Text(label, maxLines = 1) }
    }
}

@Composable
private fun DnsToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(tag))
    }
}
