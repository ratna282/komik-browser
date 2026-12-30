package com.rafiramadhan.komikbrowser.ui

import android.content.Intent
import android.net.Uri
import android.net.VpnService
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rafiramadhan.komikbrowser.ui.adblock.AdblockDnsSettingsScreen
import com.rafiramadhan.komikbrowser.ui.browser.BookmarksScreen
import com.rafiramadhan.komikbrowser.ui.browser.BrowserSettingsScreen
import com.rafiramadhan.komikbrowser.ui.onboarding.UblockDnsOnboardingScreen
import com.rafiramadhan.komikbrowser.ui.proxy.ProxyScreen
import com.rafiramadhan.komikbrowser.ui.translator.AiSettingsScreen
import com.rafiramadhan.komikbrowser.ui.translator.TranslatorScreen
import com.rafiramadhan.komikbrowser.vpn.VpnResolution
import com.rafiramadhan.komikbrowser.vpn.rememberVpnConsentLauncher
import kotlinx.coroutines.launch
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vpnConsentLauncher = rememberVpnConsentLauncher(viewModel.vpnManager) { granted ->
        if (!granted) {
            scope.launch { snackbarHostState.showSnackbar("Izin VPN diperlukan.") }
        }
    }

    fun requestVpnConsentIfNeeded(resolution: VpnResolution?) {
        if (resolution is VpnResolution.Start && viewModel.vpnManager?.hasPendingConsent() == true) {
            val intent = VpnService.prepare(context)
            if (intent != null) {
                vpnConsentLauncher.launch(intent)
            } else {
                viewModel.onVpnConsentResult(true)
            }
        }
    }

    fun handleVpnResolution(resolution: VpnResolution?) {
        when (resolution) {
            is VpnResolution.Error -> scope.launch {
                snackbarHostState.showSnackbar(resolution.message)
            }
            else -> requestVpnConsentIfNeeded(resolution)
        }
    }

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
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                AppSection.entries.forEach { s ->
                    NavigationBarItem(
                        selected = section == s,
                        onClick = {
                            routePath = ""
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
            when (activeRoute) {
                "translator" -> TranslatorScreen(
                    controller = viewModel.translatorController,
                    onOpenAiSettings = { navigateTo("ai-settings") },
                    onBack = { navigateBack() },
                )
                "ai-settings" -> AiSettingsScreen(
                    controller = viewModel.translatorController,
                    onBack = { navigateBack() },
                )
                "ublockdns", "ublock" -> UblockDnsOnboardingScreen(
                    settings = viewModel.settings,
                    onSave = { url, enabled ->
                        viewModel.updateSettings(
                            viewModel.settings.copy(dohUrl = url, adblockEnabled = enabled),
                        )
                        handleVpnResolution(viewModel.syncVpn())
                    },
                    onOpenUrl = { url ->
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                    onBack = { navigateBack() },
                )
                "proxy" -> ProxyScreen(
                    proxies = viewModel.proxies,
                    activeProxyId = viewModel.settings.activeProxyId,
                    proxyEnabled = viewModel.settings.proxyEnabled,
                    onSetActive = { id -> viewModel.setActiveProxy(id) },
                    onToggleEnabled = { enabled -> viewModel.setProxyEnabled(enabled) },
                    onSave = { proxy -> viewModel.saveProxy(proxy) },
                    onDelete = { id -> viewModel.deleteProxy(id) },
                    onBack = { navigateBack() },
                    onSyncVpn = { handleVpnResolution(viewModel.syncVpn()) },
                    tester = viewModel.proxyTester,
                )
                "adblock-dns" -> Column(Modifier.fillMaxSize()) {
                    TopAppBar(
                        title = { Text("Adblock & DNS") },
                        navigationIcon = {
                            IconButton(onClick = { navigateBack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                            }
                        },
                    )
                    AdblockDnsSettingsScreen(
                        controller = viewModel.dnsAdblockController,
                        onApplyDns = { url, enabled ->
                            viewModel.updateSettings(
                                viewModel.settings.copy(dohUrl = url, adblockEnabled = enabled),
                            )
                            handleVpnResolution(viewModel.syncVpn())
                        },
                        internalDnsEnabled = viewModel.settings.internalDnsEnabled,
                        onInternalDnsChange = { on ->
                            viewModel.updateSettings(
                                viewModel.settings.copy(internalDnsEnabled = on),
                            )
                        },
                    )
                }
                "bookmarks" -> Column(Modifier.fillMaxSize()) {
                    TopAppBar(
                        title = { Text("Bookmark") },
                        navigationIcon = {
                            IconButton(onClick = { navigateBack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                            }
                        },
                    )
                    BookmarksScreen(
                        bookmarks = viewModel.bookmarks,
                        onOpen = { bookmark ->
                            viewModel.browserController.openTab(bookmark.url)
                            routePath = ""
                            section = AppSection.BROWSER
                        },
                        onDelete = { bookmark -> viewModel.removeBookmark(bookmark.url) },
                    )
                }
                "browser-settings" -> Column(Modifier.fillMaxSize()) {
                    TopAppBar(
                        title = { Text("Pengaturan Browser") },
                        navigationIcon = {
                            IconButton(onClick = { navigateBack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                            }
                        },
                    )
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
                    )
                }
                "pengaturan" -> Column(Modifier.fillMaxSize()) {
                    TopAppBar(
                        title = { Text("Pengaturan Browser") },
                        navigationIcon = {
                            IconButton(onClick = { navigateBack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                            }
                        },
                    )
                    SettingsRouteContent(
                        viewModel = viewModel,
                        showTitle = false,
                        onOpenRoute = { navigateTo(it) },
                    )
                }
                null -> when (section) {
                    AppSection.BROWSER -> BrowserScreen(
                        controller = viewModel.browserController,
                        settings = viewModel.settings,
                        pageTranslator = viewModel.pageTranslatorController,
                        snackbarHostState = snackbarHostState,
                        onOpenTabPribadi = { viewModel.browserController.openTab(isPrivate = true) },
                        onOpenSettings = { navigateTo("pengaturan") },
                        onOpenHistory = {
                            viewModel.refreshHistory()
                            section = AppSection.HISTORY
                        },
                        onOpenDownloads = {
                            viewModel.refreshDownloads()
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
                        onOpenRoute = { navigateTo(it) },
                    )
                }
                else -> Column(Modifier.fillMaxSize()) {
                    TopAppBar(
                        title = { Text("Komik Browser") },
                        navigationIcon = {
                            IconButton(onClick = { navigateBack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                            }
                        },
                    )
                    RoutePlaceholder(activeRoute)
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
        onOpenUblockDns = { onOpenRoute("ublockdns") },
        onOpenProxy = { onOpenRoute("proxy") },
        onOpenAiSettings = { onOpenRoute("ai-settings") },
        onOpenTranslator = { onOpenRoute("translator") },
        onOpenBrowserSettings = { onOpenRoute("browser-settings") },
        onOpenBookmarks = { onOpenRoute("bookmarks") },
        onOpenAdblockDns = { onOpenRoute("adblock-dns") },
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
