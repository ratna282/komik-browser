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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.rafiramadhan.komikbrowser.adblock.DohPresets
import com.rafiramadhan.komikbrowser.adblock.TrackerBlockingMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdblockDnsSettingsScreen(
    controller: AdblockDnsController,
    modifier: Modifier = Modifier,
    onApplyDns: (String, Boolean) -> Unit = { _, _ -> },
    internalDnsEnabled: Boolean = false,
    onInternalDnsChange: (Boolean) -> Unit = {},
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Adblock & DNS (Browser)", style = MaterialTheme.typography.titleLarge)
        Text(
            "Blokir iklan langsung di browser memakai DNS-over-HTTPS. Pemblokiran mengikuti daftar filter dan aturan pada profil DNS Anda di dashboard uBlockDNS. Tidak perlu VPN.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text("DNS langsung", style = MaterialTheme.typography.titleMedium)
        val selectedPresetId = DohPresets.optionForUrl(dohUrl)?.id

        @Composable
        fun presetButton(option: DohPresets.Option, modifier: Modifier) {
            DnsPresetButton(
                label = option.label,
                selected = selectedPresetId == option.id,
                tag = "adblock-dns-${option.id}",
                onClick = { dohUrl = option.url },
                modifier = modifier,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presetButton(DohPresets.options[0], Modifier.weight(1f))
            presetButton(DohPresets.options[1], Modifier.weight(1f))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presetButton(DohPresets.options[2], Modifier.weight(1f))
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
                    if (controller.save(dohUrl, state.config.enabled, state.config.strictMode)) {
                        onApplyDns(dohUrl.trim(), state.config.enabled)
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("adblock-save"),
            ) {
                Text("Simpan")
            }
        }
        Button(
            onClick = {
                if (controller.saveAndUse(dohUrl, state.config.strictMode)) {
                    onApplyDns(dohUrl.trim(), true)
                }
            },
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
            onCheckedChange = { on ->
                if (controller.setEnabled(on)) {
                    onApplyDns(state.config.dohUrl, on)
                }
            },
            tag = "adblock-enable-toggle",
        )
        Text("Blokir pelacak & iklan", style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = state.config.trackerBlockingMode == TrackerBlockingMode.NORMAL,
                onClick = { controller.setTrackerBlockingMode(TrackerBlockingMode.NORMAL) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                modifier = Modifier.testTag("adblock-tracker-mode-normal"),
            ) {
                Text("Normal")
            }
            SegmentedButton(
                selected = state.config.trackerBlockingMode == TrackerBlockingMode.AGGRESSIVE,
                onClick = { controller.setTrackerBlockingMode(TrackerBlockingMode.AGGRESSIVE) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                modifier = Modifier.testTag("adblock-tracker-mode-aggressive"),
            ) {
                Text("Agresif")
            }
            SegmentedButton(
                selected = state.config.trackerBlockingMode == TrackerBlockingMode.INACTIVE,
                onClick = { controller.setTrackerBlockingMode(TrackerBlockingMode.INACTIVE) },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                modifier = Modifier.testTag("adblock-tracker-mode-inactive"),
            ) {
                Text("Nonaktif")
            }
        }
        Text(
            "Normal memblokir host iklan inti. Agresif juga memblokir analytics/pelacak yang dikenal dan host berlabel ads/tracking.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ToggleRow(
            title = "DNS Internal Browser",
            description = "Eksperimental: request GET browser di-resolve lewat DoH pilihan Anda, lalu diambil aplikasi sendiri.",
            checked = internalDnsEnabled,
            onCheckedChange = onInternalDnsChange,
            tag = "adblock-internal-dns-toggle",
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
private fun DnsPresetButton(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val buttonModifier = modifier.heightIn(min = 48.dp).testTag(tag)
    if (selected) {
        Button(onClick = onClick, modifier = buttonModifier) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, modifier = buttonModifier) { Text(label) }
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
