package com.rafiramadhan.komikbrowser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rafiramadhan.komikbrowser.ui.adblock.AdblockTrackerScreen
import com.rafiramadhan.komikbrowser.ui.adblock.DnsSettingsScreen
import com.rafiramadhan.komikbrowser.ui.browser.BookmarksScreen
import com.rafiramadhan.komikbrowser.ui.browser.BrowserSettingsScreen
import com.rafiramadhan.komikbrowser.ui.proxy.ProxySettingsScreen
import com.rafiramadhan.komikbrowser.ui.translator.AiSettingsScreen
import com.rafiramadhan.komikbrowser.ui.translator.TranslatorScreen
import com.rafiramadhan.komikbrowser.update.updateSettingsSubtitle

private fun normalizeRoute(route: String?): String? = when (route) {
    null, "" -> null
    "adblock-dns", "ublockdns", "ublock" -> "dns-settings"
    "adblock" -> "adblock-tracker"
    else -> route
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KomikBrowserApp(viewModel: AppViewModel = viewModel()) {
    var routePath by rememberSaveable { mutableStateOf("") }
    val routes = routePath.split("|").filter { it.isNotEmpty() }
    val activeRoute = normalizeRoute(routes.lastOrNull())
    val snackbarHostState = remember { SnackbarHostState() }
    val updateState by viewModel.updateController.state.collectAsState()

    LaunchedEffect(Unit) {
        if (viewModel.browserController.tabs.value.tabs.isEmpty()) {
            viewModel.start()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.updateController.checkAutomatically()
    }

    LaunchedEffect(updateState.message) {
        val message = updateState.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.updateController.consumeMessage()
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Lapisan dasar: BrowserScreen & WebView TIDAK pernah di-unmount saat pindah menu.
        // Saat route sekunder terbuka, semantik browser disembunyikan dari aksesibilitas.
        Box(
            Modifier
                .fillMaxSize()
                .then(if (activeRoute != null) Modifier.clearAndSetSemantics {} else Modifier),
        ) {
            BrowserScreen(
                controller = viewModel.browserController,
                settings = viewModel.settings,
                pageTranslator = viewModel.pageTranslatorController,
                translationSessions = viewModel.translationSessions,
                webViewPool = viewModel.webViewPool,
                webViewFactory = viewModel::createWebView,
                snackbarHostState = null,
                onOpenTabPribadi = { viewModel.browserController.openTab(isPrivate = true) },
                onOpenSettings = { navigateTo("pengaturan") },
                onOpenHistory = {
                    viewModel.refreshHistory()
                    navigateTo("history")
                },
                onOpenDownloads = {
                    viewModel.refreshDownloads()
                    navigateTo("downloads")
                },
                bookmarks = viewModel.bookmarks,
                recentHistory = viewModel.history,
                onOpenBookmarks = { navigateTo("bookmarks") },
                onOpenBrowserSettings = { navigateTo("browser-settings") },
                onSettingsChange = { next -> viewModel.updateSettings(next) },
                onToggleBookmark = { url, title -> viewModel.toggleBookmark(url, title) },
                adblock = viewModel.dnsAdblockController,
                internalDnsFetcher = viewModel.internalDnsFetchClient,
                onOpenAdblockDns = { navigateTo("adblock-tracker") },
                onOpenProxy = { navigateTo("proxy") },
            )
        }

        // Lapisan atas: route sekunder ditumpuk di atas browser dengan latar opak penuh.
        AnimatedVisibility(
            visible = activeRoute != null,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(140)),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                val route = activeRoute
                if (route != null) {
                    SecondaryRouteHost(
                        route = route,
                        viewModel = viewModel,
                        snackbarHostState = snackbarHostState,
                        onNavigate = { navigateTo(it) },
                        onBack = { navigateBack() },
                        onOpenUrl = { url ->
                            viewModel.browserController.openTab(url)
                            routePath = ""
                        },
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        if (updateState.dialogVisible) {
            UpdateDialog(
                state = updateState,
                onConfirm = { viewModel.updateController.confirmAction() },
                onDismiss = { viewModel.updateController.dismissDialog() },
                onCancelDownload = { viewModel.updateController.cancelDownload() },
            )
        }
    }
}

@Composable
private fun SecondaryRouteHost(
    route: String,
    viewModel: AppViewModel,
    snackbarHostState: SnackbarHostState,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    when (route) {
        "translator" -> TranslatorScreen(
            controller = viewModel.translatorController,
            onOpenAiSettings = { onNavigate("ai-settings") },
            onBack = onBack,
        )
        "ai-settings" -> AiSettingsScreen(
            controller = viewModel.translatorController,
            onBack = onBack,
        )
        "proxy" -> ProxySettingsScreen(
            settings = viewModel.proxySettings,
            webViewSupported = viewModel.proxyWebViewSupported,
            onSave = { next -> viewModel.updateProxySettings(next) },
            onTest = { current -> viewModel.proxyController.testProxy(current) },
            onBack = onBack,
        )
        "adblock-tracker" -> Column(Modifier.fillMaxSize()) {
            SecondaryTopBar(title = "Blokir Iklan & Pelacak", onBack = onBack)
            AdblockTrackerScreen(
                controller = viewModel.dnsAdblockController,
                onUpdateFilters = { viewModel.refreshFilters() },
                filterMessage = viewModel.filterUpdateMessage,
            )
        }
        "dns-settings" -> Column(Modifier.fillMaxSize()) {
            SecondaryTopBar(title = "DNS Aman (DoH)", onBack = onBack)
            DnsSettingsScreen(
                controller = viewModel.dnsAdblockController,
                internalDnsEnabled = viewModel.dnsAdblockController.state.value.config.internalDnsEnabled,
                onInternalDnsChange = { on ->
                    viewModel.updateSettings(viewModel.settings.copy(internalDnsEnabled = on))
                },
                proxyActive = viewModel.proxySettings.enabled,
            )
        }
        "bookmarks" -> Column(Modifier.fillMaxSize()) {
            SecondaryTopBar(title = "Bookmark", onBack = onBack)
            BookmarksScreen(
                bookmarks = viewModel.bookmarks,
                onOpen = { bookmark -> onOpenUrl(bookmark.url) },
                onDelete = { bookmark -> viewModel.removeBookmark(bookmark.url) },
                onEdit = { bookmark, title -> viewModel.updateBookmark(bookmark.url, title) },
            )
        }
        "browser-settings" -> Column(Modifier.fillMaxSize()) {
            SecondaryTopBar(title = "Pengaturan Browser", onBack = onBack)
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
            SecondaryTopBar(title = "Pengaturan", onBack = onBack)
            SettingsRouteContent(
                viewModel = viewModel,
                showTitle = false,
                onOpenRoute = onNavigate,
            )
        }
        "history" -> Column(Modifier.fillMaxSize()) {
            SecondaryTopBar(title = "Riwayat", onBack = onBack)
            HistoryScreen(
                entries = viewModel.history,
                onOpen = { entry -> onOpenUrl(entry.url) },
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
        }
        "downloads" -> Column(Modifier.fillMaxSize()) {
            SecondaryTopBar(title = "Unduhan", onBack = onBack)
            DownloadsScreen(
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
        }
        else -> Column(Modifier.fillMaxSize()) {
            SecondaryTopBar(title = "Komik Browser", onBack = onBack)
            RoutePlaceholder(route)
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
    val adblockState by viewModel.dnsAdblockController.state.collectAsState()
    val updateState by viewModel.updateController.state.collectAsState()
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
        onOpenAdblockTracker = { onOpenRoute("adblock-tracker") },
        onOpenDnsSettings = { onOpenRoute("dns-settings") },
        adblockEnabled = adblockState.config.adblockEnabled,
        adblockBlockedCount = adblockState.blockedCount,
        dnsEnabled = adblockState.config.enabled,
        onThemeModeChange = { mode ->
            viewModel.updateSettings(viewModel.settings.copy(themeMode = mode.id))
        },
        onDynamicColorChange = { enabled ->
            viewModel.updateSettings(viewModel.settings.copy(dynamicColor = enabled))
        },
        showTitle = showTitle,
        proxyEnabled = viewModel.proxySettings.enabled,
        proxyHost = viewModel.proxySettings.host,
        updateSubtitle = updateSettingsSubtitle(updateState),
        onCheckUpdate = { viewModel.updateController.checkManually() },
    )
}

@Composable
private fun RoutePlaceholder(route: String) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Text(
            text = when (route) {
                "ublock" -> "Pengaturan uBlockDNS segera hadir."
                "proxy" -> "Pengaturan Proxy segera hadir."
                else -> "Segera hadir."
            },
            modifier = Modifier.align(Alignment.Center),
        )
    }
}
