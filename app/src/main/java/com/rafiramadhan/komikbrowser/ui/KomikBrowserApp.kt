package com.rafiramadhan.komikbrowser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.rafiramadhan.komikbrowser.ui.adblock.AdblockDnsSettingsScreen
import com.rafiramadhan.komikbrowser.ui.adblock.AdblockTrackerScreen
import com.rafiramadhan.komikbrowser.ui.adblock.DnsSettingsScreen
import com.rafiramadhan.komikbrowser.ui.browser.BookmarksScreen
import com.rafiramadhan.komikbrowser.ui.browser.BrowserSettingsScreen
import com.rafiramadhan.komikbrowser.ui.proxy.ProxySettingsScreen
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
    var routePath by rememberSaveable { mutableStateOf("") }
    val routes = remember(routePath) { routePath.split("|").filter { it.isNotEmpty() } }
    val activeRoute = routes.lastOrNull()
    val snackbarHostState = remember { SnackbarHostState() }
    var bottomBarVisible by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        if (viewModel.browserController.tabs.value.tabs.isEmpty()) {
            viewModel.start()
        }
    }

    LaunchedEffect(activeRoute, section) {
        bottomBarVisible = true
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

    fun navigateTo(next: String) {
        if (activeRoute != next) {
            routePath = (routes + next).joinToString("|")
        }
    }

    fun navigateBack() {
        if (routes.isNotEmpty()) {
            routePath = routes.dropLast(1).joinToString("|")
        }
    }

    BackHandler(enabled = activeRoute != null) {
        navigateBack()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            AnimatedVisibility(
                visible = bottomBarVisible,
                enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
            ) {
                NavigationBar {
                    AppSection.entries.forEach { s ->
                        NavigationBarItem(
                            selected = section == s,
                            onClick = {
                                routePath = ""
                                bottomBarVisible = true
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
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            val contentKey = activeRoute ?: section.name
            AnimatedContent(
                targetState = contentKey,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                label = "appShellContent",
            ) { key ->
                when (key) {
                    "translator" -> TranslatorScreen(
                        controller = viewModel.translatorController,
                        onOpenAiSettings = { navigateTo("ai-settings") },
                        onBack = { navigateBack() },
                    )
                    "ai-settings" -> AiSettingsScreen(
                        controller = viewModel.translatorController,
                        onBack = { navigateBack() },
                    )
                    "proxy" -> ProxySettingsScreen(
                        settings = viewModel.proxySettings,
                        webViewSupported = viewModel.proxyWebViewSupported,
                        onSave = { next -> viewModel.updateProxySettings(next) },
                        onTest = { current -> viewModel.proxyController.testProxy(current) },
                        onBack = { navigateBack() },
                    )
                    "adblock-tracker" -> Column(Modifier.fillMaxSize()) {
                        SecondaryTopBar(title = "Blokir Iklan & Pelacak", onBack = { navigateBack() })
                        AdblockTrackerScreen(
                            controller = viewModel.dnsAdblockController,
                            onUpdateFilters = { viewModel.refreshFilters() },
                            filterMessage = viewModel.filterUpdateMessage,
                        )
                    }
                    "dns-settings", "adblock-dns", "ublockdns", "ublock" -> Column(Modifier.fillMaxSize()) {
                        SecondaryTopBar(title = "DNS Aman (DoH)", onBack = { navigateBack() })
                        DnsSettingsScreen(
                            controller = viewModel.dnsAdblockController,
                            internalDnsEnabled = viewModel.dnsAdblockController.state.value.config.internalDnsEnabled,
                            onInternalDnsChange = { on ->
                                viewModel.updateSettings(
                                    viewModel.settings.copy(internalDnsEnabled = on),
                                )
                            },
                            proxyActive = viewModel.proxySettings.enabled,
                        )
                    }
                    "bookmarks" -> Column(Modifier.fillMaxSize()) {
                        SecondaryTopBar(title = "Bookmark", onBack = { navigateBack() })
                        BookmarksScreen(
                            bookmarks = viewModel.bookmarks,
                            onOpen = { bookmark ->
                                viewModel.browserController.openTab(bookmark.url)
                                routePath = ""
                                section = AppSection.BROWSER
                            },
                            onDelete = { bookmark -> viewModel.removeBookmark(bookmark.url) },
                            onEdit = { bookmark, title -> viewModel.updateBookmark(bookmark.url, title) },
                        )
                    }
                    "browser-settings" -> Column(Modifier.fillMaxSize()) {
                        SecondaryTopBar(title = "Pengaturan Browser", onBack = { navigateBack() })
                        BrowserSettingsScreen(
                            settings = viewModel.settings,
                            onDesktopModeChange = { enabled ->
                                viewModel.updateSettings(viewModel.settings.copy(desktopMode = enabled))
                            },
                            onAutoHideChange = { enabled ->
                                viewModel.updateSettings(viewModel.settings.copy(autoHideToolbar = enabled))
                            },
                            onSearchEngineChange = { id ->
                                viewModel.updateSettings(viewModel.settings.copy(searchEngineId = id))
                            },
                            onThemeModeChange = { mode ->
                                viewModel.updateSettings(viewModel.settings.copy(themeMode = mode.id))
                            },
                            onDynamicColorChange = { enabled ->
                                viewModel.updateSettings(viewModel.settings.copy(dynamicColor = enabled))
                            },
                            onShowTabStripChange = { enabled ->
                                viewModel.updateSettings(viewModel.settings.copy(showTabStrip = enabled))
                            },
                        )
                    }
                    "pengaturan" -> Column(Modifier.fillMaxSize()) {
                        SecondaryTopBar(title = "Pengaturan", onBack = { navigateBack() })
                        SettingsRouteContent(
                            viewModel = viewModel,
                            showTitle = false,
                            onOpenRoute = { navigateTo(it) },
                        )
                    }
                    AppSection.BROWSER.name -> BrowserScreen(
                        controller = viewModel.browserController,
                        settings = viewModel.settings,
                        pageTranslator = viewModel.pageTranslatorController,
                        translationSessions = viewModel.translationSessions,
                        snackbarHostState = snackbarHostState,
                        onOpenTabPribadi = { viewModel.browserController.openTab(isPrivate = true) },
                        onOpenSettings = { navigateTo("pengaturan") },
                        onOpenHistory = {
                            viewModel.refreshHistory()
                            bottomBarVisible = true
                            section = AppSection.HISTORY
                        },
                        onOpenDownloads = {
                            viewModel.refreshDownloads()
                            bottomBarVisible = true
                            section = AppSection.DOWNLOADS
                        },
                        bookmarks = viewModel.bookmarks,
                        recentHistory = viewModel.history,
                        onOpenBookmarks = { navigateTo("bookmarks") },
                        onOpenBrowserSettings = { navigateTo("browser-settings") },
                        onSettingsChange = { next -> viewModel.updateSettings(next) },
                        onToggleBookmark = { url, title -> viewModel.toggleBookmark(url, title) },
                        adblock = viewModel.dnsAdblockController,
                        internalDnsFetcher = viewModel.internalDnsFetchClient,
                        onOpenAdblockDns = { navigateTo("adblock-dns") },
                        onOpenProxy = { navigateTo("proxy") },
                        onBottomBarVisibilityChange = { visible -> bottomBarVisible = visible },
                    )

                    AppSection.DOWNLOADS.name -> DownloadsScreen(
                        downloads = viewModel.downloads,
                        onRemove = { id ->
                            viewModel.downloadStore.remove(id)
                            viewModel.refreshDownloads()
                        },
                        onClear = {
                            viewModel.downloadStore.clear()
                            viewModel.refreshDownloads()
                        },
                        onRestore = { entry ->
                            viewModel.downloadStore.restore(entry)
                            viewModel.refreshDownloads()
                        },
                    )

                    AppSection.HISTORY.name -> HistoryScreen(
                        entries = viewModel.history,
                        onOpen = { entry ->
                            viewModel.browserController.openTab(entry.url)
                            bottomBarVisible = true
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
                        onRestore = { entry ->
                            viewModel.historyStore.restore(entry)
                            viewModel.refreshHistory()
                        },
                    )

                    AppSection.SETTINGS.name -> SettingsRouteContent(
                        viewModel = viewModel,
                        showTitle = true,
                        onOpenRoute = { navigateTo(it) },
                    )
                    else -> Column(Modifier.fillMaxSize()) {
                        SecondaryTopBar(title = "Komik Browser", onBack = { navigateBack() })
                        RoutePlaceholder(key)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecondaryTopBar(title: String, onBack: () -> Unit) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("topbar-back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
            }
        },
    )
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
        onOpenProxy = { onOpenRoute("proxy") },
        onOpenAiSettings = { onOpenRoute("ai-settings") },
        onOpenTranslator = { onOpenRoute("translator") },
        onOpenBrowserSettings = { onOpenRoute("browser-settings") },
        onOpenBookmarks = { onOpenRoute("bookmarks") },
        onOpenAdblockDns = { onOpenRoute("adblock-tracker") },
        onOpenAdblockTracker = { onOpenRoute("adblock-tracker") },
        onOpenDnsSettings = { onOpenRoute("dns-settings") },
        adblockEnabled = viewModel.dnsAdblockController.state.value.config.adblockEnabled,
        adblockBlockedCount = viewModel.dnsAdblockController.state.value.blockedCount,
        dnsEnabled = viewModel.dnsAdblockController.state.value.config.enabled,
        onThemeModeChange = { mode ->
            viewModel.updateSettings(viewModel.settings.copy(themeMode = mode.id))
        },
        onDynamicColorChange = { enabled ->
            viewModel.updateSettings(viewModel.settings.copy(dynamicColor = enabled))
        },
        showTitle = showTitle,
        proxyEnabled = viewModel.proxySettings.enabled,
        proxyHost = viewModel.proxySettings.host,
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
