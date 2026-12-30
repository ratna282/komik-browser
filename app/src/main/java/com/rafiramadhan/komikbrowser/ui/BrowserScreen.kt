package com.rafiramadhan.komikbrowser.ui

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.rafiramadhan.komikbrowser.browser.BrowserController
import com.rafiramadhan.komikbrowser.browser.BrowserTab
import com.rafiramadhan.komikbrowser.browser.UrlResolver
import com.rafiramadhan.komikbrowser.browser.WebViewPolicy
import com.rafiramadhan.komikbrowser.search.SearchEngines
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.translator.PageScripts
import com.rafiramadhan.komikbrowser.translator.PageTranslationController
import com.rafiramadhan.komikbrowser.translator.PageTranslationMode
import com.rafiramadhan.komikbrowser.ui.translator.PageTranslatorPanel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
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
    val scope = rememberCoroutineScope()

    val webViews = remember { mutableStateMapOf<String, WebView>() }
    val requestedUrls = remember { mutableStateMapOf<String, String>() }

    var address by rememberSaveable { mutableStateOf("") }
    var showTabs by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var showPageTranslator by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(activeTab?.id, activeTab?.url) {
        address = activeTab?.url.orEmpty()
        showPageTranslator = false
    }

    fun navigateActive(input: String) {
        val tab = activeTab ?: return
        val resolved = UrlResolver.resolve(input, engine) ?: return
        address = resolved
        controller.navigate(tab.id, resolved)
    }

    fun activeWebView(): WebView? = activeTab?.id?.let { webViews[it] }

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

    BackHandler(enabled = showPageTranslator) {
        showPageTranslator = false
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
            webViews.values.forEach { view ->
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
            }
            webViews.clear()
        }
    }

    fun createWebView(tabId: String): WebView = WebView(context).apply {
        this.settings.javaScriptEnabled = true
        this.settings.domStorageEnabled = true
        @Suppress("DEPRECATION")
        this.settings.databaseEnabled = true
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
                !WebViewPolicy.isAllowedNavigation(url)

            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean =
                !WebViewPolicy.isAllowedNavigation(request.url.toString())

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                requestedUrls[tabId] = url
                controller.onPageStarted(tabId, url)
            }

            override fun onPageFinished(view: WebView, url: String) {
                requestedUrls[tabId] = url
                controller.onPageFinished(tabId, url, view.title)
                controller.updateNavigationState(tabId, view.canGoBack(), view.canGoForward())
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                controller.updateNavigationState(tabId, view.canGoBack(), view.canGoForward())
            }
        }
        setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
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
                    onClose = {
                        controller.closeTab(tab.id)
                        webViews.remove(tab.id)?.let { view ->
                            (view.parent as? ViewGroup)?.removeView(view)
                            view.destroy()
                        }
                        requestedUrls.remove(tab.id)
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.weight(1f).testTag("url-input"),
                singleLine = true,
                placeholder = { Text("Cari atau ketik alamat") },
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { navigateActive(address) }),
            )
            IconButton(
                onClick = {
                    val tab = activeTab ?: return@IconButton
                    val target = tab.url
                    if (target != null) {
                        showPageTranslator = false
                        webViews[tab.id]?.reload()
                    }
                },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Muat ulang")
            }
            IconButton(
                onClick = { showTabs = true },
                modifier = Modifier.size(48.dp).testTag("tab-count-button"),
            ) {
                Box {
                    Icon(Icons.Default.Tab, contentDescription = "Daftar tab")
                    Text(
                        state.tabs.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(48.dp).testTag("menu-button"),
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Menu lainnya")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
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
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val tab = activeTab
            when {
                tab == null -> HomeScreen(engine, onSearch = { navigateActive(it) })
                tab.url == null -> HomeScreen(engine, onSearch = { navigateActive(it) })
                else -> key(tab.id) {
                    AndroidView(
                        factory = {
                            val existing = webViews[tab.id]
                            (existing?.parent as? ViewGroup)?.removeView(existing)
                            existing ?: createWebView(tab.id).also { webViews[tab.id] = it }
                        },
                        update = { webView ->
                            val target = tab.url
                            if (target != null &&
                                WebViewPolicy.isAllowedNavigation(target) &&
                                requestedUrls[tab.id] != target &&
                                webView.url != target
                            ) {
                                requestedUrls[tab.id] = target
                                webView.loadUrl(target)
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
        ModalBottomSheet(onDismissRequest = { showTabs = false }) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Tab", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.padding(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            showTabs = false
                            controller.openTab()
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Tab baru")
                    }
                    TextButton(
                        onClick = {
                            showTabs = false
                            onOpenTabPribadi()
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("new-private-tab"),
                    ) {
                        Text("Tab pribadi baru")
                    }
                }
                state.tabs.filter { !it.isPrivate }.forEach { tab ->
                    TabSheetRow(tab, onSelect = { controller.selectTab(tab.id); showTabs = false })
                }
                if (state.tabs.any { it.isPrivate }) {
                    Text(
                        "Tab pribadi",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                    state.tabs.filter { it.isPrivate }.forEach { tab ->
                        TabSheetRow(
                            tab,
                            onSelect = { controller.selectTab(tab.id); showTabs = false },
                            onClosePrivate = {
                                controller.closeAllPrivateTabs()
                                showTabs = false
                                CookieManager.getInstance().removeAllCookies(null)
                                WebStorage.getInstance().deleteAllData()
                                WebView(context).apply {
                                    clearCache(true)
                                    destroy()
                                }
                                webViews.keys.filter { id -> state.tabs.any { it.id == id && it.isPrivate } }
                                    .forEach { id ->
                                        webViews.remove(id)?.let { view ->
                                            (view.parent as? ViewGroup)?.removeView(view)
                                            view.destroy()
                                        }
                                    }
                                scope.launch {
                                    snackbarHostState?.showSnackbar(
                                        "Sesi tab pribadi dibersihkan. Sesi login tab normal ikut terhapus.",
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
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

@Composable
private fun TabSheetRow(
    tab: BrowserTab,
    onSelect: () -> Unit,
    onClosePrivate: (() -> Unit)? = null,
) {
    Card(
        onClick = onSelect,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tab.isPrivate) {
                Icon(Icons.Default.Lock, contentDescription = "Tab pribadi", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                tab.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onClosePrivate != null) {
                TextButton(onClick = onClosePrivate, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Tutup semua")
                }
            }
        }
    }
}
