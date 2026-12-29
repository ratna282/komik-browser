package com.rafiramadhan.komikbrowser.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rafiramadhan.komikbrowser.ui.translator.AiSettingsScreen
import com.rafiramadhan.komikbrowser.ui.translator.TranslatorScreen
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KomikBrowserApp(viewModel: AppViewModel = viewModel()) {
    var section by rememberSaveable { mutableStateOf(AppSection.BROWSER) }
    var route by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        if (viewModel.browserController.tabs.value.tabs.isEmpty()) {
            viewModel.start()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.onAppBackground()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun openSettingsRoute() {
        route = "pengaturan"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                AppSection.entries.forEach { s ->
                    NavigationBarItem(
                        selected = section == s,
                        onClick = {
                            route = null
                            if (s == AppSection.HISTORY) viewModel.refreshHistory()
                            if (s == AppSection.DOWNLOADS) viewModel.refreshDownloads()
                            section = s
                        },
                        icon = { Icon(iconFor(s), contentDescription = s.label) },
                        label = { Text(s.label) },
                        modifier = Modifier.testTag("nav-${s.name.lowercase()}"),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val activeRoute = route
            if (activeRoute == "translator") {
                TranslatorScreen(
                    controller = viewModel.translatorController,
                    onOpenAiSettings = { route = "ai-settings" },
                    onBack = { route = null },
                )
            } else if (activeRoute == "ai-settings") {
                AiSettingsScreen(
                    controller = viewModel.translatorController,
                    onBack = { route = null },
                )
            } else if (activeRoute != null) {
                Column(Modifier.fillMaxSize()) {
                    TopAppBar(
                        title = {
                            Text(
                                when (activeRoute) {
                                    "pengaturan" -> "Pengaturan Browser"
                                    "ublock" -> "Adblock (uBlockDNS)"
                                    "proxy" -> "Proxy"
                                    else -> "Komik Browser"
                                },
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = { route = null }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                            }
                        },
                    )
                    when (activeRoute) {
                        "pengaturan" -> SettingsRouteContent(
                            viewModel = viewModel,
                            showTitle = false,
                            onOpenRoute = { route = it },
                        )
                        else -> RoutePlaceholder(activeRoute)
                    }
                }
            } else {
                when (section) {
                    AppSection.BROWSER -> BrowserScreen(
                        controller = viewModel.browserController,
                        settings = viewModel.settings,
                        snackbarHostState = snackbarHostState,
                        onOpenTabPribadi = { viewModel.browserController.openTab(isPrivate = true) },
                        onOpenSettings = { openSettingsRoute() },
                        onOpenHistory = {
                            viewModel.refreshHistory()
                            section = AppSection.HISTORY
                        },
                        onOpenDownloads = {
                            viewModel.refreshDownloads()
                            section = AppSection.DOWNLOADS
                        },
                        onOpenTranslator = { route = "translator" },
                    )

                    AppSection.DOWNLOADS -> DownloadsScreen(
                        downloads = viewModel.downloads,
                        onRemove = { id ->
                            viewModel.downloadStore.remove(id)
                            viewModel.refreshDownloads()
                        },
                        onClear = {
                            viewModel.downloadStore.clear()
                            viewModel.refreshDownloads()
                        },
                    )

                    AppSection.HISTORY -> HistoryScreen(
                        entries = viewModel.history,
                        onOpen = { entry ->
                            viewModel.browserController.openTab(entry.url)
                            section = AppSection.BROWSER
                        },
                        onRemove = { entry ->
                            viewModel.historyStore.remove(entry)
                            viewModel.refreshHistory()
                        },
                        onClear = {
                            viewModel.historyStore.clear()
                            viewModel.refreshHistory()
                        },
                    )

                    AppSection.SETTINGS -> SettingsRouteContent(
                        viewModel = viewModel,
                        showTitle = true,
                        onOpenRoute = { route = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsRouteContent(
    viewModel: AppViewModel,
    showTitle: Boolean,
    onOpenRoute: (String) -> Unit,
) {
    SettingsScreen(
        settings = viewModel.settings,
        onSearchEngineChange = { id ->
            viewModel.updateSettings(viewModel.settings.copy(searchEngineId = id))
        },
        onOpenUblockDns = { onOpenRoute("ublock") },
        onOpenProxy = { onOpenRoute("proxy") },
        onOpenAiSettings = { onOpenRoute("ai-settings") },
        onOpenTranslator = { onOpenRoute("translator") },
        showTitle = showTitle,
    )
}

@Composable
private fun RoutePlaceholder(route: String) {
    Box(Modifier.fillMaxSize().padding(24.dp)) {
        Text(
            when (route) {
                "ublock" -> "Pengaturan uBlockDNS segera hadir."
                "proxy" -> "Pengaturan Proxy segera hadir."
                else -> "Segera hadir."
            },
        )
    }
}
