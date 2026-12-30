package com.rafiramadhan.komikbrowser.ui.adblock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.adblock.AdblockDnsController

@Composable
fun AdblockDnsSettingsScreen(
    controller: AdblockDnsController,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsState()
    var dohUrl by remember { mutableStateOf(state.config.dohUrl) }
    var filters by remember { mutableStateOf(state.config.filterText) }
    var listUrl by remember { mutableStateOf(state.config.filterUrls.firstOrNull().orEmpty()) }
    var initialized by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!initialized) {
            dohUrl = controller.state.value.config.dohUrl
            filters = controller.state.value.config.filterText
            listUrl = controller.state.value.config.filterUrls.firstOrNull().orEmpty()
            initialized = true
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Adblock & DNS (Browser)", style = MaterialTheme.typography.titleLarge)
        Text(
            "Blokir iklan langsung di browser memakai daftar filter dan DNS-over-HTTPS. Tidak perlu VPN.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = dohUrl,
            onValueChange = { dohUrl = it },
            label = { Text("URL DoH HTTPS") },
            placeholder = { Text("https://dns.google/dns-query") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("adblock-doh-url"),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = { controller.testDns(dohUrl) },
                enabled = !state.isTesting,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("adblock-test"),
            ) {
                Text("Tes DNS")
            }
            Button(
                onClick = {
                    controller.save(dohUrl, filters, state.config.enabled, state.config.strictMode)
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("adblock-save"),
            ) {
                Text("Simpan")
            }
        }
        Button(
            onClick = { controller.saveAndUse(dohUrl, filters, state.config.strictMode) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("adblock-save-use"),
        ) {
            Text("Simpan & Gunakan sebagai DNS")
        }

        if (state.isTesting) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        state.testMessage?.let { message ->
            Text(
                message,
                color = if (state.testOk) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("adblock-message"),
            )
        }

        ToggleRow(
            title = "Gunakan sebagai DNS Adblock",
            checked = state.config.enabled,
            onCheckedChange = { controller.setEnabled(it) },
            tag = "adblock-enable-toggle",
        )
        ToggleRow(
            title = "Strict mode",
            description = "Blokir situs bila DNS Adblock gagal dihubungi (fail-closed).",
            checked = state.config.strictMode,
            onCheckedChange = { controller.setStrictMode(it) },
            tag = "adblock-strict-toggle",
        )

        Text(
            "Iklan diblokir: ${state.blockedCount}",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("adblock-counter"),
        )

        Text("Daftar filter", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = filters,
            onValueChange = { filters = it },
            label = { Text("Filter (format hosts / ||domain^ / @@||domain^)") },
            minLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("adblock-filters"),
        )
        OutlinedTextField(
            value = listUrl,
            onValueChange = { listUrl = it },
            label = { Text("URL daftar filter") },
            placeholder = { Text("https://contoh.test/hosts.txt") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("adblock-filter-url"),
        )
        OutlinedButton(
            onClick = { controller.updateFilters(listUrl) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("adblock-update-filters"),
        ) {
            Text("Perbarui daftar filter")
        }

        if (state.whitelist.isNotEmpty()) {
            Text("Situs diizinkan", style = MaterialTheme.typography.titleMedium)
            state.whitelist.forEach { host ->
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(host, modifier = Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { controller.toggleSiteWhitelist(host) },
                        modifier = Modifier.testTag("adblock-whitelist-remove-$host"),
                    ) {
                        Text("Hapus")
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
    description: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(tag))
    }
}
