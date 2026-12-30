package com.rafiramadhan.komikbrowser.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.search.SearchEngines
import com.rafiramadhan.komikbrowser.settings.BrowserSettings

@Composable
fun SettingsScreen(
    settings: BrowserSettings,
    onSearchEngineChange: (String) -> Unit,
    onOpenUblockDns: () -> Unit = {},
    onOpenProxy: () -> Unit = {},
    onOpenAiSettings: () -> Unit = {},
    onOpenTranslator: () -> Unit = {},
    onOpenBrowserSettings: () -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
    onOpenAdblockDns: () -> Unit = {},
    showTitle: Boolean = true,
) {
    var engineMenu by remember { mutableStateOf(false) }
    val engine = SearchEngines.byId(settings.searchEngineId)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (showTitle) {
            Text(
                "Pengaturan",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(16.dp),
            )
        }
        Box {
            ListItem(
                headlineContent = { Text("Mesin pencari") },
                supportingContent = { Text(engine.label) },
                trailingContent = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
                modifier = Modifier.clickable { engineMenu = true }.heightIn(min = 48.dp),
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
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        SettingsItem("Penerjemah AI", onOpenAiSettings)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        SettingsItem("Adblock (uBlockDNS)", onOpenUblockDns)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        SettingsItem("Proxy", onOpenProxy)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        SettingsItem("Buka Penerjemah", onOpenTranslator)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        SettingsItem("Pengaturan Browser", onOpenBrowserSettings)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        SettingsItem("Bookmark", onOpenBookmarks)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        SettingsItem("Adblock & DNS (browser)", onOpenAdblockDns)
    }
}

@Composable
private fun SettingsItem(title: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick).heightIn(min = 48.dp),
    )
}
