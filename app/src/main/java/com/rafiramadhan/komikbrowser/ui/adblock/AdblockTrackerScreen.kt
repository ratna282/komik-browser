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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.adblock.ActivityFilter
import com.rafiramadhan.komikbrowser.adblock.AdblockDnsController
import com.rafiramadhan.komikbrowser.adblock.TrackerBlockingMode
import com.rafiramadhan.komikbrowser.ui.components.DomainMonogram
import com.rafiramadhan.komikbrowser.ui.components.SectionDivider
import com.rafiramadhan.komikbrowser.ui.components.StatusBadge
import com.rafiramadhan.komikbrowser.ui.components.StatusTone
import kotlinx.coroutines.launch

/** Layar Blokir Iklan & Pelacak, terpisah dari pengaturan DNS Aman (DoH). */
@Composable
fun AdblockTrackerScreen(
    controller: AdblockDnsController,
    modifier: Modifier = Modifier,
    onUpdateFilters: (() -> Unit)? = null,
    filterMessage: String? = null,
) {
    val state by controller.state.collectAsState()
    val logVersion by controller.logVersion.collectAsState()
    var filterUrlsText by remember { mutableStateOf("") }
    var customBlockText by remember { mutableStateOf("") }
    var customAllowText by remember { mutableStateOf("") }
    var logFilter by remember { mutableStateOf(ActivityFilter.ALL) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val config = controller.state.value.config
        filterUrlsText = config.filterUrls.joinToString("\n")
        customBlockText = config.customBlockRules
        customAllowText = config.customAllowRules
    }

    Box(modifier.fillMaxSize().testTag("adblock-tracker-screen")) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrackerCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Iklan diblokir: ${state.blockedCount}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f).testTag("adblock-counter"),
                        )
                        StatusBadge(
                            label = if (state.config.adblockEnabled) "Aktif" else "Nonaktif",
                            tone = if (state.config.adblockEnabled) StatusTone.Active else StatusTone.Neutral,
                        )
                    }
                    Text(
                        "Blokir Iklan & Pelacak",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("adblock-status"),
                    )
                    TrackerToggleRow(
                        title = "Aktifkan Blokir Iklan & Pelacak",
                        description = "Mengaktifkan filter, daftar bawaan, CSS kosmetik, dan perlindungan popup. Tidak bergantung pada DNS Aman.",
                        checked = state.config.adblockEnabled,
                        onCheckedChange = { controller.setAdblockEnabled(it) },
                        tag = "adblock-enabled-toggle",
                    )
                }
            }

            TrackerCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Mode Pemblokiran", style = MaterialTheme.typography.titleMedium)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = state.config.trackerBlockingMode == TrackerBlockingMode.NORMAL,
                            onClick = { controller.setTrackerBlockingMode(TrackerBlockingMode.NORMAL) },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                            modifier = Modifier.testTag("adblock-tracker-mode-normal"),
                        ) { Text("Normal") }
                        SegmentedButton(
                            selected = state.config.trackerBlockingMode == TrackerBlockingMode.AGGRESSIVE,
                            onClick = { controller.setTrackerBlockingMode(TrackerBlockingMode.AGGRESSIVE) },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                            modifier = Modifier.testTag("adblock-tracker-mode-aggressive"),
                        ) { Text("Agresif") }
                        SegmentedButton(
                            selected = state.config.trackerBlockingMode == TrackerBlockingMode.INACTIVE,
                            onClick = { controller.setTrackerBlockingMode(TrackerBlockingMode.INACTIVE) },
                            shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                            modifier = Modifier.testTag("adblock-tracker-mode-inactive"),
                        ) { Text("Nonaktif") }
                    }
                    Text(
                        "Normal (disarankan & aman) memblokir host iklan inti. Agresif juga memblokir pelacak dikenal dan host berlabel ads/tracking pada pihak ketiga; dapat mengganggu sebagian situs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SectionDivider()
                    TrackerToggleRow(
                        title = "Sembunyikan iklan kosmetik (CSS)",
                        description = "Menyembunyikan overlay/elemen iklan tanpa menyentuh tombol chapter, modal login, atau captcha.",
                        checked = state.config.cosmeticHidingEnabled,
                        onCheckedChange = { controller.setCosmeticHidingEnabled(it) },
                        tag = "adblock-cosmetic-toggle",
                    )
                    TrackerToggleRow(
                        title = "Blokir Popup & Redirect",
                        description = "Tolak popup tanpa sentuhan pengguna dan tahan redirect lintas domain mencurigakan. Popup dari gesture dan login/captcha tetap diizinkan.",
                        checked = state.config.popupGuardEnabled,
                        onCheckedChange = { controller.setPopupGuardEnabled(it) },
                        tag = "adblock-popup-toggle",
                    )
                }
            }

            TrackerCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Situs diizinkan (Whitelist)", style = MaterialTheme.typography.titleMedium)
                    if (state.whitelist.isEmpty()) {
                        Text(
                            "Belum ada situs diizinkan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.whitelist.forEach { host ->
                        Row(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DomainMonogram(urlOrTitle = host)
                            Spacer(Modifier.size(10.dp))
                            Text(host, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            IconButton(
                                onClick = {
                                    controller.toggleSiteWhitelist(host)
                                    scope.launch {
                                        val result = snackbarHostState.showSnackbar(
                                            message = "$host dihapus dari whitelist",
                                            actionLabel = "Urungkan",
                                            duration = SnackbarDuration.Short,
                                        )
                                        if (result == SnackbarResult.ActionPerformed && !state.whitelist.contains(host)) {
                                            controller.toggleSiteWhitelist(host)
                                        }
                                    }
                                },
                                modifier = Modifier.size(48.dp).testTag("adblock-whitelist-remove-$host"),
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus $host dari whitelist")
                            }
                        }
                    }
                }
            }

            TrackerCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Filter List & Aturan Kustom",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("adblock-filters"),
                    )
                    OutlinedTextField(
                        value = filterUrlsText,
                        onValueChange = { filterUrlsText = it },
                        label = { Text("URL langganan filter (satu per baris, HTTPS)") },
                        placeholder = { Text("https://contoh.test/filters.txt") },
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
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        ) { Text("Simpan Filter") }
                        OutlinedButton(
                            onClick = { onUpdateFilters?.invoke() },
                            enabled = state.config.filterUrls.isNotEmpty(),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("adblock-update-filters"),
                        ) { Text("Perbarui Filter") }
                    }
                    Text(
                        "Langganan: ${state.config.filterUrls.size} | Aturan aktif: dimuat saat dipakai",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("adblock-filter-summary"),
                    )
                    filterMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            TrackerCard {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            Text("${entry.requestHost} | ${entry.decision} (${entry.source})", style = MaterialTheme.typography.bodyMedium)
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
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp),
        )
    }
}

@Composable
private fun TrackerCard(content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth(),
    ) { content() }
}

@Composable
private fun TrackerToggleRow(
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
