package com.rafiramadhan.komikbrowser.ui.browser

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.rafiramadhan.komikbrowser.search.SearchEngines
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.ui.components.SectionDivider
import com.rafiramadhan.komikbrowser.ui.components.SettingsSection
import com.rafiramadhan.komikbrowser.ui.theme.ThemeMode

@Composable
fun BrowserSettingsScreen(
    settings: BrowserSettings,
    onDesktopModeChange: (Boolean) -> Unit,
    onAutoHideChange: (Boolean) -> Unit,
    onSearchEngineChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onDynamicColorChange: (Boolean) -> Unit = {},
    onShowTabStripChange: (Boolean) -> Unit = {},
) {
    val currentTheme = ThemeMode.fromId(settings.themeMode)
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        SettingsSection(title = "Tampilan & Tema") {
            ThemeMode.entries.forEachIndexed { index, mode ->
                if (index > 0) SectionDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { onThemeModeChange(mode) }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("browser-setting-theme-${mode.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        if (mode == ThemeMode.AMOLED) {
                            Text(
                                "Latar hitam pekat untuk layar OLED",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    RadioButton(
                        selected = currentTheme == mode,
                        onClick = { onThemeModeChange(mode) },
                    )
                }
            }
            SectionDivider()
            SettingSwitchRow(
                title = "Warna dinamis",
                description = "Ikuti warna wallpaper (Android 12+).",
                checked = settings.dynamicColor,
                onCheckedChange = onDynamicColorChange,
                tag = "browser-setting-dynamic-color",
            )
        }
        Spacer(Modifier.size(16.dp))
        SettingsSection(title = "Browsing") {
            SettingSwitchRow(
                title = "Situs desktop",
                description = "Muat halaman dengan tampilan desktop.",
                checked = settings.desktopMode,
                onCheckedChange = onDesktopModeChange,
                tag = "browser-setting-desktop",
            )
            SectionDivider()
            SettingSwitchRow(
                title = "Sembunyikan toolbar saat gulir",
                description = "Toolbar otomatis mengecil saat halaman digulir ke bawah.",
                checked = settings.autoHideToolbar,
                onCheckedChange = onAutoHideChange,
                tag = "browser-setting-autohide",
            )
            SectionDivider()
            SettingSwitchRow(
                title = "Tampilkan baris chip tab",
                description = "Tampilkan chip tab di bawah toolbar browser.",
                checked = settings.showTabStrip,
                onCheckedChange = onShowTabStripChange,
                tag = "browser-setting-show-tabstrip",
            )
        }
        Spacer(Modifier.size(16.dp))
        SettingsSection(title = "Mesin Pencari") {
            SearchEngines.all.forEachIndexed { index, engine ->
                if (index > 0) SectionDivider()
                val selected = engine.id == settings.searchEngineId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable { onSearchEngineChange(engine.id) }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("browser-setting-engine-${engine.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        engine.label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                    if (selected) {
                        Text(
                            "Aktif",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                    RadioButton(
                        selected = selected,
                        onClick = { onSearchEngineChange(engine.id) },
                    )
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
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
