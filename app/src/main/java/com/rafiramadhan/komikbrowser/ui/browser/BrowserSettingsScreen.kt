package com.rafiramadhan.komikbrowser.ui.browser

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.search.SearchEngines
import com.rafiramadhan.komikbrowser.settings.BrowserSettings

@Composable
fun BrowserSettingsScreen(
    settings: BrowserSettings,
    onDesktopModeChange: (Boolean) -> Unit,
    onAutoHideChange: (Boolean) -> Unit,
    onSearchEngineChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onThemeModeChange: (com.rafiramadhan.komikbrowser.ui.theme.ThemeMode) -> Unit = {},
    onDynamicColorChange: (Boolean) -> Unit = {},
    onShowTabStripChange: (Boolean) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        SettingSwitchRow(
            title = "Situs desktop",
            description = "Muat halaman dengan tampilan desktop.",
            checked = settings.desktopMode,
            onCheckedChange = onDesktopModeChange,
            tag = "browser-setting-desktop",
        )
        SettingSwitchRow(
            title = "Sembunyikan toolbar saat gulir",
            description = "Toolbar otomatis mengecil saat halaman digulir ke bawah.",
            checked = settings.autoHideToolbar,
            onCheckedChange = onAutoHideChange,
            tag = "browser-setting-autohide",
        )
        Text(
            "Mesin pencari",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )
        SearchEngines.all.forEach { engine ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("browser-setting-engine-${engine.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    engine.label,
                    modifier = Modifier.weight(1f),
                    color = if (engine.id == settings.searchEngineId) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                if (engine.id == settings.searchEngineId) {
                    Text("Aktif", style = MaterialTheme.typography.labelMedium)
                } else {
                    androidx.compose.material3.TextButton(onClick = { onSearchEngineChange(engine.id) }) {
                        Text("Pilih")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}
