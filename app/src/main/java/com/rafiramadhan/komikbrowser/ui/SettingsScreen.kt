package com.rafiramadhan.komikbrowser.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.search.SearchEngines
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.ui.components.SectionDivider
import com.rafiramadhan.komikbrowser.ui.components.SettingsSection
import com.rafiramadhan.komikbrowser.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    settings: BrowserSettings,
    onSearchEngineChange: (String) -> Unit,
    onOpenProxy: () -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    onOpenTranslator: () -> Unit = {},
    onOpenBrowserSettings: () -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
    onOpenAdblockDns: () -> Unit = {},
    onOpenAdblockTracker: () -> Unit = { onOpenAdblockDns() },
    onOpenDnsSettings: () -> Unit = { onOpenAdblockDns() },
    adblockEnabled: Boolean = false,
    adblockBlockedCount: Int = 0,
    dnsEnabled: Boolean = false,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onDynamicColorChange: (Boolean) -> Unit = {},
    showTitle: Boolean = true,
    proxyEnabled: Boolean = false,
    proxyHost: String = "",
    updateSubtitle: String = "",
    onCheckUpdate: () -> Unit = {},
) {
    var engineMenu by remember { mutableStateOf(false) }
    var themeMenu by remember { mutableStateOf(false) }
    val engine = SearchEngines.byId(settings.searchEngineId)
    val themeMode = ThemeMode.fromId(settings.themeMode)
    val dohHost = remember(settings.dohUrl) {
        runCatching { java.net.URI(settings.dohUrl).host }.getOrNull().orEmpty()
    }
    val adblockSubtitle = if (adblockEnabled) {
        "Aktif • $adblockBlockedCount diblokir"
    } else {
        "Nonaktif"
    }
    val dnsSubtitle = if (dnsEnabled) {
        "Aktif • ${dohHost.ifBlank { "DoH" }}"
    } else {
        "Nonaktif"
    }
    val proxySubtitle = if (proxyEnabled && proxyHost.isNotBlank()) "Aktif • $proxyHost" else "Normal"
    val aiSubtitle = if (settings.ai.apiKey.isNotBlank() && settings.ai.model.isNotBlank()) {
        "Aktif • ${settings.ai.model}"
    } else {
        "Belum dikonfigurasi"
    }
    val themeSubtitle = buildString {
        append(themeMode.label)
        if (settings.dynamicColor) append(" • Warna dinamis")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        if (showTitle) {
            Text(
                "Pengaturan",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        SettingsSection(title = "Penerjemahan") {
            SettingsRow(
                icon = Icons.Default.Translate,
                title = "Penerjemah AI",
                subtitle = aiSubtitle,
                onClick = onOpenAiSettings,
                tag = "settings-ai",
            )
            SectionDivider()
            SettingsRow(
                icon = Icons.Default.MenuBook,
                title = "Buka Penerjemah",
                subtitle = "Terjemahkan teks atau gambar",
                onClick = onOpenTranslator,
                tag = "settings-translator",
            )
        }
        Spacer(Modifier.size(16.dp))
        SettingsSection(title = "Privasi & Koneksi") {
            SettingsRow(
                icon = Icons.Default.Security,
                title = "Blokir Iklan & Pelacak",
                subtitle = adblockSubtitle,
                onClick = onOpenAdblockTracker,
                tag = "settings-adblock",
            )
            SectionDivider()
            SettingsRow(
                icon = Icons.Default.Public,
                title = "DNS Aman (DoH)",
                subtitle = dnsSubtitle,
                onClick = onOpenDnsSettings,
                tag = "settings-dns",
            )
            SectionDivider()
            SettingsRow(
                icon = Icons.Default.Public,
                title = "Proxy",
                subtitle = proxySubtitle,
                onClick = onOpenProxy,
                tag = "settings-proxy",
            )
        }
        Spacer(Modifier.size(16.dp))
        SettingsSection(title = "Browser & Tampilan") {
            SettingsRow(
                icon = Icons.Default.Tune,
                title = "Pengaturan Browser",
                subtitle = "Tampilan, tema, dan mesin pencari",
                onClick = onOpenBrowserSettings,
                tag = "settings-browser",
            )
            SectionDivider()
            Box {
                SettingsRow(
                    icon = Icons.Default.Palette,
                    title = "Tema Aplikasi",
                    subtitle = themeSubtitle,
                    onClick = { themeMenu = true },
                    trailing = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                    tag = "settings-theme",
                )
                DropdownMenu(expanded = themeMenu, onDismissRequest = { themeMenu = false }) {
                    ThemeMode.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label) },
                            onClick = {
                                themeMenu = false
                                onThemeModeChange(mode)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
            SectionDivider()
            SettingsRow(
                icon = Icons.Default.BookmarkBorder,
                title = "Bookmark",
                subtitle = "Daftar tautan tersimpan",
                onClick = onOpenBookmarks,
                tag = "settings-bookmarks",
            )
            SectionDivider()
            Box {
                SettingsRow(
                    icon = Icons.Default.Search,
                    title = "Mesin pencari",
                    subtitle = engine.label,
                    onClick = { engineMenu = true },
                    trailing = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                    tag = "settings-engine",
                )
                DropdownMenu(expanded = engineMenu, onDismissRequest = { engineMenu = false }) {
                    SearchEngines.all.forEach { candidate ->
                        DropdownMenuItem(
                            text = { Text(candidate.label) },
                            onClick = {
                                engineMenu = false
                                onSearchEngineChange(candidate.id)
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.size(16.dp))
        SettingsSection(title = "Tentang & Pembaruan") {
            SettingsRow(
                icon = Icons.Default.SystemUpdate,
                title = "Periksa Pembaruan",
                subtitle = updateSubtitle.ifBlank { "Versi aplikasi" },
                onClick = onCheckUpdate,
                tag = "settings-update",
            )
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
