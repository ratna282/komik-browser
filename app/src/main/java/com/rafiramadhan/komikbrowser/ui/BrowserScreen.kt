package com.rafiramadhan.komikbrowser.ui

import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.rafiramadhan.komikbrowser.browser.BackAction
import com.rafiramadhan.komikbrowser.browser.BackActionResolver
import com.rafiramadhan.komikbrowser.browser.BackInputs
import com.rafiramadhan.komikbrowser.browser.BrowserController
import com.rafiramadhan.komikbrowser.browser.BrowserTab
import com.rafiramadhan.komikbrowser.browser.PopupPolicy
import com.rafiramadhan.komikbrowser.browser.UrlResolver
import com.rafiramadhan.komikbrowser.browser.WebViewPolicy
import com.rafiramadhan.komikbrowser.search.SearchEngines
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.translator.PageScripts
import com.rafiramadhan.komikbrowser.translator.PageTranslationController
import com.rafiramadhan.komikbrowser.translator.PageTranslationMode
import com.rafiramadhan.komikbrowser.ui.browser.BrowserToolbar
import com.rafiramadhan.komikbrowser.ui.browser.TabSwitcherSheet
import com.rafiramadhan.komikbrowser.ui.translator.PageTranslatorPanel
import kotlinx.coroutines.launch

internal const val CONTENT_MARKER_PREFIX = "content:"
internal const val MAX_LIVE_WEBVIEWS = 3

@Composable
fun BrowserScreen(
    controller: BrowserController,
    settings: BrowserSettings,
    pageTranslator: PageTranslationController,
    snackbarHostState: SnackbarHostState? = null,
    onOpenTabPribadi: () -> Unit = { controller.openTab(isPrivate = true) },
    onOpenSettings: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
) {
    val state by controller.tabs.collectAsState()
    val pageState by pageTranslator.state.collectAsState()
    val activeTab = state.activeTab
    val engine = SearchEngines.byId(settings.searchEngineId)
    val context = androidx.compose.ui.platform.LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val webViews = remember { mutableStateMapOf<String, WebView>() }
    val requestedUrls = remember { mutableStateMapOf<String, String>() }
    val progressMap = remember { mutableStateMapOf<String, Int>() }
    val savedStates = remember { mutableMapOf<String, Bundle>() }
    val scrollPositions = remember { mutableMapOf<String, Int>() }
    val scrollApplied = remember { mutableSetOf<String>() }
    val recentOrder = remember { mutableStateListOf<String>() }
    val fullscreenCallback = remember { arrayOfNulls<WebChromeClient.CustomViewCallback>(1) }

    var address by rememberSaveable { mutableStateOf("") }
    var showTabs by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var showPageTranslator by rememberSaveable { mutableStateOf(false) }
    var omniboxFocused by remember { mutableStateOf(false) }
    var customView by remember { mutableStateOf<View?>(null) }

    fun activeWebView(): WebView? = activeTab?.id?.let { webViews[it] }

    LaunchedEffect(activeTab?.id, activeTab?.url, activeTab?.content) {
        val tab = activeTab
        address = if (tab?.content != null) tab.title else tab?.url.orEmpty()
        if (showPageTranslator) {
            showPageTranslator = false
            pageTranslator.openPanel()
        }
    }

    LaunchedEffect(state.tabs.map { it.id }) {
        val ids = state.tabs.map { it.id }.toSet()
        (webViews.keys - ids).toList().forEach { id ->
            webViews.remove(id)?.let { view ->
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
            }
            requestedUrls.remove(id)
            scrollPositions.remove(id)
            savedStates.remove(id)
            scrollApplied.remove(id)
            recentOrder.remove(id)
            progressMap.remove(id)
        }
    }

    fun touchWebView(id: String) {
        recentOrder.remove(id)
        recentOrder.add(id)
    }

    fun destroyWebView(id: String) {
        webViews.remove(id)?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        requestedUrls.remove(id)
        scrollPositions.remove(id)
        savedStates.remove(id)
        scrollApplied.remove(id)
        recentOrder.remove(id)
        progressMap.remove(id)
    }

    fun evictWebViews(activeId: String?) {
        while (webViews.size > MAX_LIVE_WEBVIEWS) {
            val victim = recentOrder.firstOrNull { it != activeId && webViews.containsKey(it) } ?: break
            val view = webViews[victim] ?: break
            scrollPositions[victim]?.let { controller.setScrollY(victim, it) }
            runCatching {
                val bundle = Bundle()
                view.saveState(bundle)
                if (bundle.size() > 0) savedStates[victim] = bundle
            }
            requestedUrls.remove(victim)
            recentOrder.remove(victim)
            webViews.remove(victim)
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
    }

    fun exitFullscreen() {
        fullscreenCallback[0]?.onCustomViewHidden()
        fullscreenCallback[0] = null
        customView = null
    }

    fun closeTabWithUndo(id: String) {
        controller.closeTab(id)
        scope.launch {
            val host = snackbarHostState ?: return@launch
            host.currentSnackbarData?.dismiss()
            val result = host.showSnackbar(
                message = "Tab ditutup",
                actionLabel = "Urungkan",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                controller.undoCloseTab()
            }
        }
    }

    fun navigateActive(input: String) {
        val tab = activeTab ?: return
        val resolved = UrlResolver.resolve(input, engine) ?: return
        address = resolved
        focusManager.clearFocus()
        omniboxFocused = false
        controller.navigate(tab.id, resolved)
    }

    fun collectPageText() {
        val view = activeWebView()
        if (view == null) {
            pageTranslator.onTextBlocks(emptyList())
            return
        }
        view.evaluateJavascript(PageScripts.collectTextScript()) { raw ->
            pageTranslator.onTextBlocks(PageScripts.parseTextBlocks(raw))
        }
    }

    fun collectPageImages() {
        val view = activeWebView()
        if (view == null) {
            pageTranslator.onImages(emptyList())
            return
        }
        view.evaluateJavascript(PageScripts.collectImagesScript()) { raw ->
            pageTranslator.onImages(PageScripts.parseImages(raw))
        }
    }

    fun openPageTranslator() {
        menuOpen = false
        pageTranslator.openPanel()
        showPageTranslator = true
        collectPageText()
    }

    fun changePageMode(mode: PageTranslationMode) {
        pageTranslator.setMode(mode)
        when (mode) {
            PageTranslationMode.TEXT -> collectPageText()
            PageTranslationMode.IMAGE -> collectPageImages()
        }
    }

    val backInputs = BackInputs(
        fullscreen = customView != null,
        overlayOpen = menuOpen,
        omniboxEditing = omniboxFocused,
        tabSwitcherOpen = showTabs,
        translatorPanelOpen = showPageTranslator,
        webViewCanGoBack = activeTab?.canGoBack == true,
        hasOpenerTab = activeTab?.openerTabId?.let { opener -> state.tabs.any { it.id == opener } } == true,
    )
    BackHandler(enabled = BackActionResolver.isHandled(backInputs)) {
        when (BackActionResolver.resolve(backInputs)) {
            BackAction.EXIT_FULLSCREEN -> exitFullscreen()
            BackAction.CLOSE_OVERLAY -> menuOpen = false
            BackAction.CLEAR_OMNIBOX -> {
                focusManager.clearFocus()
                address = if (activeTab?.content != null) activeTab?.title.orEmpty() else activeTab?.url.orEmpty()
            }
            BackAction.CLOSE_TAB_SWITCHER -> showTabs = false
            BackAction.CLOSE_TRANSLATOR -> showPageTranslator = false
            BackAction.WEBVIEW_BACK -> activeWebView()?.goBack()
            BackAction.CLOSE_CHILD_TAB -> activeTab?.let { closeTabWithUndo(it.id) }
            BackAction.CLOSE_FIND_BAR, BackAction.SYSTEM -> Unit
        }
    }

    LaunchedEffect(pageState.translations, pageState.applied, activeTab?.id) {
        val translations = pageState.translations
        if (showPageTranslator && translations != null && !pageState.applied) {
            val filled = MutableList<String?>(pageState.textBlocks.size) { null }
            translations.forEach { item ->
                if (item.index in filled.indices) filled[item.index] = item.translated
            }
            activeWebView()?.evaluateJavascript(PageScripts.applyTranslationsScript(filled)) { }
            pageTranslator.markApplied()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exitFullscreen()
            webViews.values.forEach { view ->
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
            }
            webViews.clear()
        }
    }

    fun createWebView(tabId: String, tab: BrowserTab): WebView {
        val saved = savedStates.remove(tabId)
        val view = WebView(context)
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        @Suppress("DEPRECATION")
        view.settings.databaseEnabled = true
        view.settings.setSupportMultipleWindows(true)
        view.settings.javaScriptCanOpenWindowsAutomatically = false
        view.settings.useWideViewPort = settings.desktopMode
        view.settings.loadWithOverviewMode = settings.desktopMode
        if (settings.desktopMode) {
            view.settings.userAgentString = DESKTOP_USER_AGENT
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, newProgress: Int) {
                progressMap[tabId] = newProgress
            }

            override fun onShowCustomView(custom: View, callback: CustomViewCallback) {
                fullscreenCallback[0] = callback
                customView = custom
            }

            override fun onHideCustomView() {
                fullscreenCallback[0] = null
                customView = null
            }

            override fun onCreateWindow(
                v: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message,
            ): Boolean {
                if (!PopupPolicy.shouldOpenWindow(isUserGesture)) return false
                val opener = controller.tabs.value.tabs.firstOrNull { it.id == tabId } ?: return false
                val childId = controller.openTab(isPrivate = opener.isPrivate, openerTabId = opener.id)
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
                val probe = WebView(context)
                var captured = false
                fun capture(url: String?) {
                    if (captured || url.isNullOrBlank()) return
                    if (!url.startsWith("http://") && !url.startsWith("https://")) return
                    captured = true
                    controller.navigate(childId, url)
                    probe.destroy()
                }
                probe.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                        capture(request.url?.toString())
                        return true
                    }

                    @Deprecated("Deprecated in Java")
                    override fun shouldOverrideUrlLoading(v: WebView, url: String): Boolean {
                        capture(url)
                        return true
                    }

                    override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
                        capture(url)
                    }
                }
                transport.webView = probe
                resultMsg.sendToTarget()
                return true
            }
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, url: String): Boolean =
                !WebViewPolicy.isAllowedNavigation(url)

            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean =
                !WebViewPolicy.isAllowedNavigation(request.url.toString())

            override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
                requestedUrls[tabId] = url
                controller.onPageStarted(tabId, url)
            }

            override fun onPageFinished(v: WebView, url: String) {
                requestedUrls[tabId] = url
                controller.onPageFinished(tabId, url, v.title)
                controller.updateNavigationState(tabId, v.canGoBack(), v.canGoForward())
                val savedScroll = controller.tabs.value.tabs.firstOrNull { it.id == tabId }?.scrollY ?: 0
                if (savedScroll > 0 && scrollApplied.add(tabId)) {
                    v.scrollTo(0, savedScroll)
                }
            }

            override fun doUpdateVisitedHistory(v: WebView, url: String?, isReload: Boolean) {
                controller.updateNavigationState(tabId, v.canGoBack(), v.canGoForward())
            }

            override fun onReceivedSslError(v: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                handler.cancel()
                scope.launch {
                    snackbarHostState?.showSnackbar("Koneksi tidak aman: sertifikat SSL tidak valid.")
                }
            }

            override fun onReceivedError(v: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    controller.setLoading(tabId, false)
                }
            }
        }
        view.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            scrollPositions[tabId] = scrollY
            if (snackbarHostState == null) controller.setScrollY(tabId, scrollY)
        }
        view.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
            val tab = controller.tabs.value.tabs.firstOrNull { it.id == tabId }
            val entry = controller.onDownloadRequested(tabId, url, contentDisposition, mimetype)
            if (entry != null && tab?.isPrivate != true) {
                runCatching {
                    val request = DownloadManager.Request(Uri.parse(url))
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, entry.fileName)
                        .setMimeType(mimetype)
                        .addRequestHeader("User-Agent", userAgent)
                    val cookie = CookieManager.getInstance().getCookie(url)
                    if (!cookie.isNullOrBlank()) request.addRequestHeader("Cookie", cookie)
                    val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    manager.enqueue(request)
                }
            }
            scope.launch {
                snackbarHostState?.showSnackbar(
                    if (entry != null) "Mengunduh ${entry.fileName}" else "Unduhan tab pribadi tidak dicatat",
                )
            }
        })
        if (saved != null) {
            val restored = runCatching { view.restoreState(saved) }.getOrNull()
            if (restored != null) {
                val marker = if (tab.content != null) CONTENT_MARKER_PREFIX + tabId else tab.url
                if (marker != null) requestedUrls[tabId] = marker
            }
        }
        return view
    }

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.tabs, key = { it.id }) { tab ->
                TabChip(
                    tab = tab,
                    selected = tab.id == state.activeTabId,
                    onSelect = { controller.selectTab(tab.id) },
                    onClose = { closeTabWithUndo(tab.id) },
                )
            }
        }

        BrowserToolbar(
            address = address,
            onAddressChange = { address = it },
            onSubmit = { navigateActive(address) },
            onFocusChanged = { omniboxFocused = it },
            loading = activeTab?.isLoading == true,
            progress = progressMap[activeTab?.id] ?: 0,
            canGoBack = activeTab?.canGoBack == true,
            canGoForward = activeTab?.canGoForward == true,
            tabCount = state.tabs.size,
            bookmarked = false,
            menuOpen = menuOpen,
            onMenuOpen = { menuOpen = true },
            onMenuDismiss = { menuOpen = false },
            onBackClick = { activeWebView()?.goBack() },
            onForwardClick = { activeWebView()?.goForward() },
            onReloadOrStop = {
                val tab = activeTab ?: return@BrowserToolbar
                val view = webViews[tab.id]
                if (tab.isLoading) {
                    view?.stopLoading()
                    controller.setLoading(tab.id, false)
                } else {
                    val target = tab.url
                    if (target != null) {
                        showPageTranslator = false
                        view?.reload()
                    }
                }
            },
            onBookmarkClick = {},
            onTabsClick = { showTabs = true },
        ) {
            DropdownMenuItem(
                text = { Text("Terjemahkan") },
                onClick = { openPageTranslator() },
                modifier = Modifier.testTag("menu-translator"),
            )
            DropdownMenuItem(
                text = { Text("Tab pribadi baru") },
                onClick = { menuOpen = false; onOpenTabPribadi() },
                modifier = Modifier.testTag("menu-private-tab"),
            )
            DropdownMenuItem(
                text = { Text("Riwayat") },
                onClick = { menuOpen = false; onOpenHistory() },
                modifier = Modifier.testTag("menu-history"),
            )
            DropdownMenuItem(
                text = { Text("Unduhan") },
                onClick = { menuOpen = false; onOpenDownloads() },
                modifier = Modifier.testTag("menu-downloads"),
            )
            DropdownMenuItem(
                text = { Text("Pengaturan") },
                onClick = { menuOpen = false; onOpenSettings() },
                modifier = Modifier.testTag("menu-settings"),
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val tab = activeTab
            when {
                tab == null -> HomeScreen(engine, onSearch = { navigateActive(it) })
                tab.url == null && tab.content == null -> HomeScreen(engine, onSearch = { navigateActive(it) })
                else -> key(tab.id) {
                    AndroidView(
                        factory = {
                            val existing = webViews[tab.id]
                            (existing?.parent as? ViewGroup)?.removeView(existing)
                            val view = existing ?: createWebView(tab.id, tab).also { webViews[tab.id] = it }
                            touchWebView(tab.id)
                            evictWebViews(tab.id)
                            view
                        },
                        update = { webView ->
                            touchWebView(tab.id)
                            val content = tab.content
                            if (content != null) {
                                val marker = CONTENT_MARKER_PREFIX + tab.id
                                if (requestedUrls[tab.id] != marker) {
                                    requestedUrls[tab.id] = marker
                                    webView.loadDataWithBaseURL(null, content, "text/html", "utf-8", null)
                                }
                            } else {
                                val target = tab.url
                                if (target != null &&
                                    WebViewPolicy.isAllowedNavigation(target) &&
                                    requestedUrls[tab.id] != target &&
                                    webView.url != target
                                ) {
                                    requestedUrls[tab.id] = target
                                    webView.loadUrl(target)
                                }
                            }
                        },
                        onRelease = { webView ->
                            (webView.parent as? ViewGroup)?.removeView(webView)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            if (showPageTranslator) {
                PageTranslatorPanel(
                    controller = pageTranslator,
                    onClose = { showPageTranslator = false },
                    onTranslateText = { pageTranslator.translateText() },
                    onRestore = {
                        activeWebView()?.evaluateJavascript(PageScripts.restoreTextScript()) { }
                        pageTranslator.restore()
                    },
                    onSelectImage = { image ->
                        val view = activeWebView()
                        val cookie = runCatching {
                            CookieManager.getInstance().getCookie(image.src)
                        }.getOrNull()
                        pageTranslator.selectImage(
                            image = image,
                            referer = activeTab?.url,
                            userAgent = view?.settings?.userAgentString,
                            cookie = cookie,
                        )
                    },
                    onModeChange = { changePageMode(it) },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }

    if (showTabs) {
        TabSwitcherSheet(
            tabs = state.tabs,
            activeTabId = state.activeTabId,
            canUndo = controller.lastClosedTab != null,
            onSelect = { tab -> controller.selectTab(tab.id); showTabs = false },
            onClose = { tab ->
                val onlyOne = controller.tabs.value.tabs.size <= 1
                closeTabWithUndo(tab.id)
                if (onlyOne) showTabs = false
            },
            onDuplicate = { tab ->
                controller.duplicateTab(tab.id)?.let { destroyWebView(tab.id) }
                showTabs = false
            },
            onNewTab = {
                controller.openTab()
                showTabs = false
            },
            onNewPrivateTab = {
                onOpenTabPribadi()
                showTabs = false
            },
            onCloseAllPrivate = {
                val privateIds = controller.tabs.value.tabs.filter { it.isPrivate }.map { it.id }
                controller.closeAllPrivateTabs()
                privateIds.forEach { destroyWebView(it) }
                showTabs = false
                runCatching { CookieManager.getInstance().removeAllCookies(null) }
                runCatching { WebStorage.getInstance().deleteAllData() }
                runCatching {
                    WebView(context).apply {
                        clearCache(true)
                        destroy()
                    }
                }
                scope.launch {
                    snackbarHostState?.showSnackbar(
                        "Sesi tab pribadi dibersihkan. Sesi login tab normal ikut terhapus.",
                    )
                }
            },
            onUndo = {
                controller.undoCloseTab()
                showTabs = false
            },
            onDismiss = { showTabs = false },
        )
    }

    customView?.let { view ->
        AndroidView(
            factory = {
                (view.parent as? ViewGroup)?.removeView(view)
                view
            },
            modifier = Modifier.fillMaxSize().background(Color.Black).testTag("fullscreen-view"),
        )
    }
}

@Composable
private fun TabChip(
    tab: BrowserTab,
    selected: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    val container = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onSelect,
        color = container,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.medium,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 40.dp).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tab.isPrivate) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = "Tab pribadi",
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            Text(
                tab.title,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Tutup tab ${tab.title}")
            }
        }
    }
}

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
