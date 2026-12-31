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
import androidx.compose.material3.HorizontalDivider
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
import com.rafiramadhan.komikbrowser.adblock.ActivityFilter
import com.rafiramadhan.komikbrowser.adblock.AdblockDnsController
import com.rafiramadhan.komikbrowser.adblock.DohPresets
import com.rafiramadhan.komikbrowser.adblock.TrackerBlockingMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdblockDnsSettingsScreen(
    controller: AdblockDnsController,
    modifier: Modifier = Modifier,
    internalDnsEnabled: Boolean? = null,
    onInternalDnsChange: ((Boolean) -> Unit)? = null,
    proxyActive: Boolean = false,
    onUpdateFilters: (() -> Unit)? = null,
    filterMessage: String? = null,
) {
    val state by controller.state.collectAsState()
    val logVersion by controller.logVersion.collectAsState()
    var dohUrl by remember { mutableStateOf(state.config.dohUrl) }
    var initialized by remember { mutableStateOf(false) }
    var filterUrlsText by remember { mutableStateOf("") }
    var customBlockText by remember { mutableStateOf("") }
    var customAllowText by remember { mutableStateOf("") }
    var logFilter by remember { mutableStateOf(ActivityFilter.ALL) }

    LaunchedEffect(Unit) {
        if (!initialized) {
            val config = controller.state.value.config
            dohUrl = config.dohUrl
            filterUrlsText = config.filterUrls.joinToString("\n")
            customBlockText = config.customBlockRules
            customAllowText = config.customAllowRules
            initialized = true
        }
    }

    val dohHost = runCatching { java.net.URI(state.config.dohUrl).host }.getOrNull().orEmpty()
    val dnsInternal = internalDnsEnabled ?: state.config.internalDnsEnabled

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Adblock & DNS (Browser)", style = MaterialTheme.typography.titleLarge)
        Text(
            "Proteksi browser aktif (tanpa VPN)",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("adblock-status"),
        )
        val statusDetail = buildString {
            if (dohHost.isNotBlank()) append("DoH aktif: $dohHost")
            if (proxyActive) {
                if (isNotEmpty()) append(" • ")
                append("Berdampingan dengan Proxy")
            }
        }
        if (statusDetail.isNotBlank()) {
            Text(
                statusDetail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("adblock-status-detail"),
            )
        }
        Text(
            "Blokir iklan langsung di browser memakai DNS-over-HTTPS. Pemblokiran mengikuti daftar filter dan aturan pada profil DNS Anda di dashboard uBlockDNS.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text("DNS langsung", style = MaterialTheme.typography.titleMedium)
        val selectedPresetId = DohPresets.optionForUrl(dohUrl)?.id
        val presetRows = DohPresets.options.chunked(2)
        presetRows.forEach { rowOptions ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    controller.save(dohUrl, state.config.enabled, state.config.strictMode)
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("adblock-save"),
            ) {
                Text("Simpan")
            }
        }
        OutlinedButton(
            onClick = { controller.testAdBlocking(dohUrl) },
            enabled = !state.isTesting,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("adblock-test-ads"),
        ) {
            Text("Tes Blokir Iklan")
        }
        Button(
            onClick = {
                controller.saveAndUse(dohUrl, state.config.strictMode)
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
            onCheckedChange = { on -> controller.setEnabled(on) },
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
            description = "Request GET/HEAD browser di-resolve lewat DoH pilihan Anda, lalu diambil aplikasi sendiri.",
            checked = dnsInternal,
            onCheckedChange = { on ->
                controller.setInternalDnsEnabled(on)
                onInternalDnsChange?.invoke(on)
            },
            tag = "adblock-internal-dns-toggle",
        )
        ToggleRow(
            title = "Anti-Lolos Pertama (3rd-party)",
            description = "Tunggu resolusi DNS 3rd-party maks. 600 ms sebelum request pertama lolos.",
            checked = state.config.blockFirstLoad3p,
            onCheckedChange = { controller.setBlockFirstLoad3p(it) },
            tag = "adblock-first-load-toggle",
        )
        ToggleRow(
            title = "Strict mode",
            description = "Blokir situs bila DNS Adblock gagal dihubungi (fail-closed).",
            checked = state.config.strictMode,
            onCheckedChange = { controller.setStrictMode(it) },
            tag = "adblock-strict-toggle",
        )
        ToggleRow(
            title = "Sembunyikan iklan kosmetik (CSS)",
            description = "Injeksi CSS untuk menyembunyikan overlay/elemen iklan tanpa menyentuh tombol chapter.",
            checked = state.config.cosmeticHidingEnabled,
            onCheckedChange = { controller.setCosmeticHidingEnabled(it) },
            tag = "adblock-cosmetic-toggle",
        )
        ToggleRow(
            title = "Blokir Popup / Redirect",
            description = "Tolak popup tanpa sentuhan pengguna dan tahan redirect lintas domain mencurigakan.",
            checked = state.config.popupGuardEnabled,
            onCheckedChange = { controller.setPopupGuardEnabled(it) },
            tag = "adblock-popup-toggle",
        )

        Text(
            "Iklan diblokir: ${state.blockedCount}",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("adblock-counter"),
        )

        HorizontalDivider()
        Text("Filter List", style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("adblock-filters"))
        OutlinedTextField(
            value = filterUrlsText,
            onValueChange = { filterUrlsText = it },
            label = { Text("URL langganan filter (satu per baris)") },
            placeholder = { Text("https://…/filters.txt") },
            modifier = Modifier.fillMaxWidth().testTag("adblock-filter-url"),
        )
        OutlinedTextField(
            value = customBlockText,
            onValueChange = { customBlockText = it },
            label = { Text("Aturan blokir kustom") },
            placeholder = { Text("||iklan.example^") },
            modifier = Modifier.fillMaxWidth().testTag("adblock-custom-block"),
        )
        OutlinedTextField(
            value = customAllowText,
            onValueChange = { customAllowText = it },
            label = { Text("Aturan izin kustom") },
            placeholder = { Text("@@||cdn.example^") },
            modifier = Modifier.fillMaxWidth().testTag("adblock-custom-allow"),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    val urls = filterUrlsText.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }
                    controller.updateFilterSettings(
                        filterUrls = urls,
                        customBlockRules = customBlockText,
                        customAllowRules = customAllowText,
                        autoUpdateFilters = state.config.autoUpdateFilters,
                    )
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("adblock-save-filters"),
            ) {
                Text("Simpan Filter")
            }
            OutlinedButton(
                onClick = { onUpdateFilters?.invoke() },
                enabled = state.config.filterUrls.isNotEmpty(),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("adblock-update-filters"),
            ) {
                Text("Perbarui Filter")
            }
        }
        Text(
            "Langganan: ${state.config.filterUrls.size} • Aturan aktif: dimuat saat dipakai",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("adblock-filter-summary"),
        )
        filterMessage?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        OutlinedButton(
            onClick = { controller.clearDnsCache() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("adblock-clear-dns-cache"),
        ) {
            Text("Hapus Cache DNS")
        }

        HorizontalDivider()
        Text("Log Aktivitas Blokir", style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = logFilter == ActivityFilter.ALL,
                onClick = { logFilter = ActivityFilter.ALL },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                modifier = Modifier.testTag("adblock-log-filter-all"),
            ) { Text("Semua") }
            SegmentedButton(
                selected = logFilter == ActivityFilter.BLOCKED,
                onClick = { logFilter = ActivityFilter.BLOCKED },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                modifier = Modifier.testTag("adblock-log-filter-blocked"),
            ) { Text("Diblokir") }
            SegmentedButton(
                selected = logFilter == ActivityFilter.ALLOWED,
                onClick = { logFilter = ActivityFilter.ALLOWED },
                shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                modifier = Modifier.testTag("adblock-log-filter-allowed"),
            ) { Text("Diizinkan") }
        }
        val entries = remember(logVersion, logFilter) { controller.activityLog.filtered(logFilter).take(30) }
        if (entries.isEmpty()) {
            Text(
                "Belum ada aktivitas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        entries.forEach { entry ->
            Column(Modifier.fillMaxWidth().testTag("adblock-log-entry")) {
                Text("${entry.requestHost} • ${entry.decision} (${entry.source})", style = MaterialTheme.typography.bodyMedium)
                if (entry.pageHost.isNotBlank()) {
                    Text(
                        "Halaman: ${entry.pageHost}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { controller.setSiteWhitelisted(entry.requestHost, false) },
                        modifier = Modifier.testTag("adblock-log-block-${entry.requestHost}"),
                    ) { Text("Blokir") }
                    OutlinedButton(
                        onClick = { controller.setSiteWhitelisted(entry.requestHost, true) },
                        modifier = Modifier.testTag("adblock-log-whitelist-${entry.requestHost}"),
                    ) { Text("Whitelist") }
                }
            }
        }
        if (entries.isNotEmpty()) {
            OutlinedButton(
                onClick = { controller.clearActivityLog() },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("adblock-log-clear"),
            ) { Text("Bersihkan Log") }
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
