package com.rafiramadhan.komikbrowser.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag

enum class AppSection(val label: String) {
    BROWSER("Beranda"),
    DOWNLOADS("Unduhan"),
    HISTORY("Riwayat"),
    SETTINGS("Pengaturan"),
}

private fun iconFor(section: AppSection): ImageVector = when (section) {
    AppSection.BROWSER -> Icons.Default.Home
    AppSection.DOWNLOADS -> Icons.Default.Download
    AppSection.HISTORY -> Icons.Default.History
    AppSection.SETTINGS -> Icons.Default.Settings
}

@Composable
fun KomikBrowserApp() {
    var section by rememberSaveable { mutableStateOf(AppSection.BROWSER) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                AppSection.entries.forEach { s ->
                    NavigationBarItem(
                        selected = section == s,
                        onClick = { section = s },
                        icon = { Icon(iconFor(s), contentDescription = s.label) },
                        label = { Text(s.label) },
                        modifier = Modifier.testTag("nav-${s.name.lowercase()}"),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            Text(section.label, modifier = Modifier.testTag("section-content"))
        }
    }
}
