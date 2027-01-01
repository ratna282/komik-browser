package com.rafiramadhan.komikbrowser.ui

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Message
import android.os.SystemClock
import android.view.MotionEvent
import android.webkit.RenderProcessGoneDetail
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.rafiramadhan.komikbrowser.adblock.AdblockDnsController
import com.rafiramadhan.komikbrowser.adblock.AdblockDnsState
import com.rafiramadhan.komikbrowser.adblock.FetchOutcome
import com.rafiramadhan.komikbrowser.adblock.InterceptedRequest
import com.rafiramadhan.komikbrowser.adblock.AdblockSurrogates
import com.rafiramadhan.komikbrowser.adblock.AdblockScripts
import com.rafiramadhan.komikbrowser.adblock.AntiBotBypassHosts
import com.rafiramadhan.komikbrowser.adblock.InternalDnsFetchClient
import com.rafiramadhan.komikbrowser.adblock.SurrogatePayload
import com.rafiramadhan.komikbrowser.adblock.parseContentTypeHeader
import okhttp3.MediaType
import com.rafiramadhan.komikbrowser.browser.BackAction
import com.rafiramadhan.komikbrowser.browser.BackActionResolver
import com.rafiramadhan.komikbrowser.browser.BackInputs
import com.rafiramadhan.komikbrowser.browser.Bookmark
import com.rafiramadhan.komikbrowser.browser.BrowserController
import com.rafiramadhan.komikbrowser.browser.BrowserLinks
import com.rafiramadhan.komikbrowser.browser.BrowserTab
import com.rafiramadhan.komikbrowser.browser.FindInPageModel
import com.rafiramadhan.komikbrowser.browser.FindInPageState
import com.rafiramadhan.komikbrowser.browser.HistoryEntry
import com.rafiramadhan.komikbrowser.browser.LocalTextHtml
import com.rafiramadhan.komikbrowser.browser.PopupPolicy
import com.rafiramadhan.komikbrowser.browser.TxtFileException
import com.rafiramadhan.komikbrowser.browser.TxtFileReader
import com.rafiramadhan.komikbrowser.browser.UrlResolver
import com.rafiramadhan.komikbrowser.browser.WebViewPolicy
import com.rafiramadhan.komikbrowser.browser.WebViewPool
import com.rafiramadhan.komikbrowser.search.SearchEngines
import com.rafiramadhan.komikbrowser.settings.BrowserSettings
import com.rafiramadhan.komikbrowser.translator.AutoTranslateAction
import com.rafiramadhan.komikbrowser.translator.AutoTranslateTriggers
import com.rafiramadhan.komikbrowser.translator.DomSignature
import com.rafiramadhan.komikbrowser.translator.DomSettleTracker
import com.rafiramadhan.komikbrowser.translator.ImageItemStatus
import com.rafiramadhan.komikbrowser.translator.PageLoadKind
import com.rafiramadhan.komikbrowser.translator.PageImageOverlay
import com.rafiramadhan.komikbrowser.translator.PageScripts
import com.rafiramadhan.komikbrowser.translator.PageTranslationController
import com.rafiramadhan.komikbrowser.translator.PageTranslationMode
import com.rafiramadhan.komikbrowser.translator.ScanStats
import com.rafiramadhan.komikbrowser.translator.ScanStopReason
import com.rafiramadhan.komikbrowser.translator.ScanTrigger
import com.rafiramadhan.komikbrowser.translator.ScannedTextBlock
import com.rafiramadhan.komikbrowser.translator.SettleDecision
import com.rafiramadhan.komikbrowser.translator.TextRescanPolicy
import com.rafiramadhan.komikbrowser.translator.TranslationSessionManager
import com.rafiramadhan.komikbrowser.ui.browser.BrowserChromePolicy
import com.rafiramadhan.komikbrowser.ui.browser.BrowserToolbar
import com.rafiramadhan.komikbrowser.ui.browser.FindInPageBar
import com.rafiramadhan.komikbrowser.ui.browser.NewTabContent
import com.rafiramadhan.komikbrowser.ui.browser.TabSwitcherSheet
import com.rafiramadhan.komikbrowser.ui.components.DomainMonogram
import com.rafiramadhan.komikbrowser.ui.translator.PageTranslatorPanel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.io.ByteArrayInputStream

internal const val CONTENT_MARKER_PREFIX = "content:"
internal const val MAX_LIVE_WEBVIEWS = 3

@Composable
fun BrowserScreen(
    controller: BrowserController,
    settings: BrowserSettings,
    pageTranslator: PageTranslationController,
    translationSessions: TranslationSessionManager? = null,
    webViewPool: WebViewPool<WebView>? = null,
    webViewFactory: (Context) -> WebView = { WebView(it) },
    snackbarHostState: SnackbarHostState? = null,
    bookmarks: List<Bookmark> = emptyList(),
    recentHistory: List<HistoryEntry> = emptyList(),
    onOpenTabPribadi: () -> Unit = { controller.openTab(isPrivate = true) },
    onOpenSettings: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
    onOpenBrowserSettings: () -> Unit = {},
    onSettingsChange: ((BrowserSettings) -> BrowserSettings) -> Unit = {},
    onToggleBookmark: (String, String) -> Unit = { _, _ -> },
    adblock: AdblockDnsController? = null,
    internalDnsFetcher: InternalDnsFetchClient? = null,
    onOpenAdblockDns: () -> Unit = {},
    onOpenProxy: () -> Unit = {},
    onBottomBarVisibilityChange: (Boolean) -> Unit = {},
) {
    val state by controller.tabs.collectAsState()
    val activeTab = state.activeTab
    val activeSession = translationSessions?.sessionFor(activeTab?.id)
    val translator = activeSession?.controller ?: pageTranslator
    val pageState by translator.state.collectAsState()
    val adblockState by (adblock?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(AdblockDnsState()) }).collectAsState()
    val engine = SearchEngines.byId(settings.searchEngineId)
    val context = androidx.compose.ui.platform.LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val currentSettings by rememberUpdatedState(settings)

    // Pool dimiliki AppViewModel agar WebView tidak ikut hancur saat route UI berubah.
    val pool = webViewPool ?: remember {
        WebViewPool<WebView>(maxSize = MAX_LIVE_WEBVIEWS)
    }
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
    var translatorCollapsed by rememberSaveable { mutableStateOf(false) }
    val forcedReloadTabs = remember { mutableSetOf<String>() }
    val redirectAllowedOnce = remember { mutableSetOf<String>() }
    val spaJobs = remember { mutableMapOf<String, kotlinx.coroutines.Job>() }
    val scanPassByTab = remember { mutableMapOf<String, Int>() }
    val scanInFlight = remember { mutableSetOf<String>() }
    val settleInFlight = remember { mutableSetOf<String>() }
    val observerAttached = remember { mutableSetOf<String>() }
    val scanJobsByTab = remember { mutableMapOf<String, MutableList<Job>>() }
    val followUpJobsByTab = remember { mutableMapOf<String, MutableList<Job>>() }
    val sessionDocToken = remember { mutableMapOf<String, String?>() }

    fun cancelFollowUps(tabId: String) {
        followUpJobsByTab.remove(tabId)?.toList()?.forEach { it.cancel() }
    }

    fun isScanBusy(tabId: String): Boolean = tabId in scanInFlight || tabId in settleInFlight

    fun cancelScanJobs(tabId: String) {
        scanJobsByTab.remove(tabId)?.forEach { it.cancel() }
        cancelFollowUps(tabId)
        scanInFlight -= tabId
        settleInFlight -= tabId
        scanPassByTab[tabId] = (scanPassByTab[tabId] ?: 0) + 1
    }

    fun trackScanJob(tabId: String, job: Job) {
        scanJobsByTab.getOrPut(tabId) { mutableListOf() } += job
    }

    fun trackFollowUpJob(tabId: String, job: Job) {
        val list = followUpJobsByTab.getOrPut(tabId) { mutableListOf() }
        list += job
        job.invokeOnCompletion { list.remove(job) }
    }

    var lastNavTabId by remember { mutableStateOf<String?>(null) }
    var lastNavUrl by remember { mutableStateOf<String?>(null) }
    var omniboxFocused by remember { mutableStateOf(false) }
    var customView by remember { mutableStateOf<View?>(null) }
    var findState by remember { mutableStateOf(FindInPageState()) }
    // State krom adalah murni in-memory per sesi UI: cold start selalu menampilkan bar penuh.
    var toolbarVisible by remember { mutableStateOf(true) }
    var readingMode by remember { mutableStateOf(false) }
    var warningDismissed by remember { mutableStateOf(false) }
    var lastScrollY by remember { mutableIntStateOf(0) }
    var blankBannerHost by remember { mutableStateOf<String?>(null) }
    var renderCrashGeneration by remember { mutableIntStateOf(0) }
    val pageScrollable = remember { mutableStateMapOf<String, Boolean>() }
    val pageProblems = remember { mutableStateMapOf<String, Boolean>() }
    var topEdgeTapArmed by remember { mutableStateOf(false) }

    val openTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val tab = activeTab ?: return@rememberLauncherForActivityResult
            try {
                val file = TxtFileReader.read(context, uri.toString())
                controller.loadLocalContent(
                    tabId = tab.id,
                    title = file.title,
                    url = LocalTextHtml.localTabUrl(tab.id),
                    html = LocalTextHtml.readerHtml(file.text),
                )
            } catch (e: TxtFileException) {
                scope.launch {
                    snackbarHostState?.showSnackbar(e.message ?: TxtFileReader.READ_FAILED)
                }
            }
        }
    }

    fun activeWebView(): WebView? = activeTab?.id?.let { pool.get(it) }

    fun hostOf(url: String?): String? =
        url?.let { runCatching { Uri.parse(it).host }.getOrNull() }?.lowercase()

    fun showMessage(message: String) {
        scope.launch { snackbarHostState?.showSnackbar(message) }
    }

    fun closeFindBar() {
        findState = FindInPageState()
        val view = activeWebView() ?: return
        view.clearMatches()
        view.evaluateJavascript(FindInPageModel.clearScript()) { }
    }

    fun applyDesktopSettings(view: WebView, desktop: Boolean) {
        view.settings.useWideViewPort = desktop
        view.settings.loadWithOverviewMode = desktop
        val current = view.settings.userAgentString.orEmpty()
        if (desktop) {
            view.settings.userAgentString = DESKTOP_USER_AGENT
        } else if (current == DESKTOP_USER_AGENT) {
            view.settings.userAgentString = null
        }
    }

    fun openExternal(url: String): Boolean {
        val intent = BrowserLinks.buildExternalIntent(url)
        if (intent == null) {
            showMessage("Tidak ada aplikasi untuk membuka tautan ini.")
            return true
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            showMessage("Tidak ada aplikasi untuk membuka tautan ini.")
            true
        }
    }

    fun setToolbarVisible(visible: Boolean) {
        if (toolbarVisible != visible) {
            toolbarVisible = visible
        }
    }

    fun currentScrollZoom() = activeTab?.id?.let { pageScrollable[it] == true } == true

    fun canHideChromeFor(tabId: String?): Boolean {
        val tab = state.tabs.firstOrNull { it.id == tabId } ?: return false
        if (tab.url == null && tab.content == null) return false
        val view = tabId?.let { pool.get(it) }
        val scrollHeight = view?.let { (it.contentHeight * it.scale).toInt() } ?: 0
        val clientHeight = view?.height ?: 0
        return BrowserChromePolicy.canAutoHideChrome(
            autoHideToolbar = currentSettings.autoHideToolbar,
            isNewTab = tab.url == null && tab.content == null,
            isLoading = tab.isLoading,
            progress = progressMap[tabId] ?: 100,
            scrollHeight = scrollHeight,
            clientHeight = clientHeight,
            isErrorPage = pageProblems[tabId] == true,
            isBlockedPage = pageProblems[tabId] == true,
        )
    }

    LaunchedEffect(toolbarVisible, readingMode) {
        onBottomBarVisibilityChange(toolbarVisible && !readingMode)
    }

    LaunchedEffect(adblockState.config.enabled, adblockState.dnsHealthy) {
        warningDismissed = false
    }

    LaunchedEffect(activeTab?.id) {
        findState = FindInPageState()
        setToolbarVisible(true)
        blankBannerHost = null
        if (customView != null) {
            fullscreenCallback[0]?.onCustomViewHidden()
            fullscreenCallback[0] = null
            customView = null
        }
        translationSessions?.onTabActivated(activeTab?.id)
    }

    LaunchedEffect(omniboxFocused) {
        if (omniboxFocused) setToolbarVisible(true)
    }

    LaunchedEffect(findState.open) {
        if (findState.open) setToolbarVisible(true)
    }

    LaunchedEffect(settings.desktopMode) {
        pool.values().forEach { applyDesktopSettings(it, settings.desktopMode) }
    }

    fun closePageTranslator() {
        if (!showPageTranslator) return
        showPageTranslator = false
        translatorCollapsed = false
    }

    LaunchedEffect(state.tabs.map { it.id }) {
        val ids = state.tabs.map { it.id }.toSet()
        (pool.ids() - ids).forEach { id ->
            pool.remove(id)?.let { view ->
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
            }
            requestedUrls.remove(id)
            scrollPositions.remove(id)
            savedStates.remove(id)
            scrollApplied.remove(id)
            recentOrder.remove(id)
            progressMap.remove(id)
            cancelScanJobs(id)
            observerAttached -= id
            sessionDocToken.remove(id)
            translationSessions?.onTabClosed(id)
        }
    }

    fun touchWebView(id: String) {
        recentOrder.remove(id)
        recentOrder.add(id)
        pool.touch(id)
    }

    fun destroyWebView(id: String) {
        pool.remove(id)?.let { view ->
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        requestedUrls.remove(id)
        scrollPositions.remove(id)
        savedStates.remove(id)
        scrollApplied.remove(id)
        recentOrder.remove(id)
        progressMap.remove(id)
        cancelScanJobs(id)
        observerAttached -= id
        sessionDocToken.remove(id)
    }

    fun evictWebViews(activeId: String?, maxAllowed: Int = MAX_LIVE_WEBVIEWS) {
        while (pool.size > maxAllowed) {
            // WebView tab yang sedang menerjemahkan tidak boleh ditutup di tengah jalan.
            val victim = recentOrder.firstOrNull {
                it != activeId && pool.contains(it) && translationSessions?.isTranslating(it) != true
            } ?: break
            val view = pool.get(victim) ?: break
            scrollPositions[victim]?.let { controller.setScrollY(victim, it) }
            runCatching {
                val bundle = Bundle()
                view.saveState(bundle)
                if (bundle.size() > 0) savedStates[victim] = bundle
            }
            requestedUrls.remove(victim)
            recentOrder.remove(victim)
            cancelScanJobs(victim)
            observerAttached -= victim
            sessionDocToken.remove(victim)
            pool.remove(victim)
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

    fun reloadOrStopActive() {
        val tab = activeTab ?: return
        val view = pool.get(tab.id)
        if (tab.isLoading) {
            view?.stopLoading()
            controller.setLoading(tab.id, false)
        } else {
            val target = tab.url
            if (target != null) {
                showPageTranslator = false
                forcedReloadTabs.add(tab.id)
                view?.reload()
            }
        }
    }

    fun toggleBookmarkActive() {
        val tab = activeTab
        if (tab?.url != null) onToggleBookmark(tab.url, tab.title)
    }

    fun shareActiveTab() {
        val tab = activeTab
        val url = tab?.url ?: return
        runCatching {
            context.startActivity(
                Intent.createChooser(
                    BrowserLinks.shareIntent(url, tab.title),
                    "Bagikan tautan",
                ),
            )
        }
    }

    fun copyActiveLink() {
        val url = activeTab?.url ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        runCatching { clipboard?.setPrimaryClip(ClipData.newPlainText("Tautan", url)) }
        showMessage("Tautan disalin.")
    }

    fun openFindBar() {
        menuOpen = false
        findState = FindInPageState(open = true)
    }

    fun applyReaderTheme(theme: String, zoom: Int) {
        activeWebView()?.evaluateJavascript(PageScripts.plainTextThemeScript(theme, zoom)) { }
    }

    fun tabStillValid(tabId: String?, capturedUrl: String?): Boolean {
        if (tabId == null) return false
        val tab = controller.tabs.value.tabs.firstOrNull { it.id == tabId } ?: return false
        if (capturedUrl != null && tab.content == null && tab.url != capturedUrl) return false
        return true
    }

    suspend fun evalJavascript(view: WebView, script: String): String? = suspendCancellableCoroutine { cont ->
        view.evaluateJavascript(script) { raw -> if (cont.isActive) cont.resume(raw) }
    }

    suspend fun waitForDomSettle(view: WebView, tabId: String) {
        val tracker = DomSettleTracker()
        val startedAt = SystemClock.elapsedRealtime()
        while (true) {
            if (!tabStillValid(tabId, null)) return
            val raw = evalJavascript(view, PageScripts.domSignatureScript())
            val signature = PageScripts.parseDomSignature(raw) ?: DomSignature(0, 0, false)
            val now = SystemClock.elapsedRealtime() - startedAt
            if (tracker.offer(signature, now) == SettleDecision.SCAN) return
            delay(TextRescanPolicy.SETTLE_POLL_MS)
        }
    }

    fun mergeScanStats(a: ScanStats, b: ScanStats): ScanStats {
        val skipped = LinkedHashMap(a.skipped)
        b.skipped.forEach { (key, value) -> skipped[key] = (skipped[key] ?: 0) + value }
        return ScanStats(
            scanned = a.scanned + b.scanned,
            alreadyDone = a.alreadyDone + b.alreadyDone,
            hidden = a.hidden + b.hidden,
            nonText = a.nonText + b.nonText,
            tooShort = a.tooShort + b.tooShort,
            excludedTag = a.excludedTag + b.excludedTag,
            excludedChrome = a.excludedChrome + b.excludedChrome,
            dirty = a.dirty + b.dirty,
            replaced = a.replaced + b.replaced,
            appliedTotal = maxOf(a.appliedTotal, b.appliedTotal),
            limitReached = a.limitReached + b.limitReached,
            skipped = skipped,
        )
    }

    fun translateImagesIfAuto(target: PageTranslationController, tabId: String, url: String, bypassCache: Boolean = false) {
        val s = target.state.value
        if (s.tabPaused || s.imageBatchRunning || s.images.isEmpty()) return
        if (!s.autoTranslate) return
        val view = pool.get(tabId)
        val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        if (s.visibleOnly) {
            target.translateVisibleImages(
                referer = url,
                userAgent = view?.settings?.userAgentString,
                cookie = cookie,
                bypassCache = bypassCache,
            )
        } else {
            target.translateAllImages(
                referer = url,
                userAgent = view?.settings?.userAgentString,
                cookie = cookie,
                bypassCache = bypassCache,
            )
        }
    }

    /**
     * Satu-satunya inti pass scan teks. Loop `scanTextScript` sampai `more=false`
     * (maks 200 panggilan), akumulasi blok lalu append sekali per pass.
     */
    fun runTextScan(
        tabId: String,
        view: WebView,
        target: PageTranslationController,
        generation: Int,
        reset: Boolean,
        autoScope: Boolean,
        manual: Boolean,
        trigger: ScanTrigger,
        translateAgain: Boolean = false,
        resyncGuard: Boolean = false,
        onDone: (Int) -> Unit = {},
    ) {
        val pass = (scanPassByTab[tabId] ?: 0) + 1
        scanPassByTab[tabId] = pass
        scanInFlight += tabId
        target.setScanningText(generation, true)
        val collected = mutableListOf<ScannedTextBlock>()
        var stats = ScanStats()
        var lastHref: String? = null
        var lastToken: String? = null
        var calls = 0
        var finished = false

        fun isCurrent(): Boolean = scanPassByTab[tabId] == pass && tabStillValid(tabId, null)

        fun finish(reason: ScanStopReason, added: Int = 0) {
            if (finished) return
            finished = true
            if (isCurrent()) {
                scanInFlight -= tabId
                target.setScanningText(generation, false)
                target.markScanStopped(generation, reason)
            }
            onDone(added)
        }

        fun attachObserverAndFollowUps() {
            val s = target.state.value
            if (!TextRescanPolicy.shouldRunAutoRescan(
                    s.autoTranslate, s.mode, s.restoredForCurrentLoad, s.tabPaused, s.isPlainText,
                )
            ) return
            if (reset && !manual) {
                cancelFollowUps(tabId)
                TextRescanPolicy.POST_LOAD_DELAYS_MS.forEach { delayMs ->
                    val job = scope.launch {
                        delay(delayMs)
                        if (!tabStillValid(tabId, null)) return@launch
                        val st = target.state.value
                        if (!TextRescanPolicy.shouldRunAutoRescan(
                                st.autoTranslate, st.mode, st.restoredForCurrentLoad, st.tabPaused, st.isPlainText,
                            )
                        ) return@launch
                        if (tabId in scanInFlight) return@launch
                        runTextScan(
                            tabId = tabId,
                            view = view,
                            target = target,
                            generation = target.loadGeneration,
                            reset = false,
                            autoScope = true,
                            manual = false,
                            trigger = ScanTrigger.DOM_SETTLE,
                        )
                    }
                    trackFollowUpJob(tabId, job)
                }
            }
            view.evaluateJavascript(
                PageScripts.textRescanObserverScript(
                    TextRescanPolicy.OBSERVER_THROTTLE_MS.toInt(),
                    TextRescanPolicy.SCROLL_THROTTLE_MS.toInt(),
                ),
            ) { }
        }

        fun completeScan(moreExhausted: Boolean) {
            if (!isCurrent()) {
                finish(ScanStopReason.CANCELLED)
                return
            }
            val url = controller.tabs.value.tabs.firstOrNull { it.id == tabId }?.url ?: lastHref.orEmpty()
            if (lastToken != null) sessionDocToken[tabId] = lastToken
            translationSessions?.sessionFor(tabId)?.lastUrl =
                TextRescanPolicy.normalizeRouteUrl(lastHref?.takeIf { it.isNotBlank() } ?: url)
            if (moreExhausted) {
                finish(ScanStopReason.ERROR)
                return
            }
            if (translateAgain) {
                if (collected.isNotEmpty()) {
                    target.onTextBlocks(collected.map { it.text })
                    target.translateText(bypassCache = true)
                }
                attachObserverAndFollowUps()
                finish(if (collected.isEmpty()) ScanStopReason.EMPTY_PASS else ScanStopReason.DONE, collected.size)
                return
            }
            if (!reset && !manual && !resyncGuard &&
                TextRescanPolicy.shouldTreatAsContentSwap(stats.replaced, stats.appliedTotal)
            ) {
                scanInFlight -= tabId
                target.setScanningText(generation, false)
                val s = target.state.value
                if (TextRescanPolicy.shouldRunAutoRescan(
                        s.autoTranslate, s.mode, s.restoredForCurrentLoad, s.tabPaused, s.isPlainText,
                    )
                ) {
                    val newGen = target.beginLoad(trigger, url)
                    runTextScan(
                        tabId, view, target, newGen,
                        reset = true, autoScope = false, manual = false, trigger = trigger,
                        resyncGuard = true, onDone = onDone,
                    )
                    return
                }
            }
            val ret = target.appendScannedBlocks(generation, collected.toList(), trigger, url, stats)
            if (ret == -1 && !resyncGuard) {
                scanInFlight -= tabId
                target.setScanningText(generation, false)
                val newGen = target.beginLoad(trigger, url)
                runTextScan(
                    tabId, view, target, newGen,
                    reset = true, autoScope = false, manual = manual, trigger = trigger,
                    translateAgain = translateAgain, resyncGuard = true, onDone = onDone,
                )
                return
            }
            attachObserverAndFollowUps()
            val reason = when {
                ret > 0 -> ScanStopReason.DONE
                collected.isEmpty() -> ScanStopReason.EMPTY_PASS
                generation != target.state.value.loadGeneration -> ScanStopReason.STALE_GENERATION
                else -> ScanStopReason.CANCELLED
            }
            finish(reason, ret.coerceAtLeast(0))
        }

        fun fetchNext(first: Boolean) {
            if (!isCurrent()) {
                finish(ScanStopReason.CANCELLED)
                return
            }
            if (calls >= MAX_TEXT_SCAN_CALLS) {
                completeScan(moreExhausted = true)
                return
            }
            val script = PageScripts.scanTextScript(
                reset = reset && first,
                includeAttrs = target.state.value.includeUiAttributes,
                includeTitle = target.state.value.translateTitle,
                autoScope = autoScope,
                manual = manual,
            )
            calls++
            view.evaluateJavascript(script) { raw ->
                if (!isCurrent()) {
                    finish(ScanStopReason.CANCELLED)
                    return@evaluateJavascript
                }
                val result = PageScripts.parseTextScan(raw)
                if (result == null) {
                    finish(ScanStopReason.ERROR)
                    return@evaluateJavascript
                }
                collected += result.newBlocks
                stats = mergeScanStats(stats, result.stats)
                lastHref = result.href
                lastToken = result.token
                if (result.more) fetchNext(false) else completeScan(moreExhausted = false)
            }
        }
        fetchNext(true)
    }

    /** Koleksi manual ke daftar blok (panel dibuka / ganti mode) tanpa auto-start worker. */
    fun collectTextInto(
        target: PageTranslationController,
        view: WebView?,
        capturedTabId: String?,
        capturedUrl: String?,
        onCollected: () -> Unit = {},
    ) {
        fun stillValid(): Boolean = tabStillValid(capturedTabId, capturedUrl)
        if (view == null) {
            target.onTextBlocks(emptyList())
            onCollected()
            return
        }
        view.evaluateJavascript(PageScripts.preparePlainTextScript()) { raw ->
            if (!stillValid()) return@evaluateJavascript
            val plain = PageScripts.parsePlainText(raw)
            if (plain != null) {
                target.onTextBlocks(plain, plainText = true)
                val current = target.state.value
                if (capturedTabId == activeTab?.id) {
                    applyReaderTheme(current.readerTheme, current.readerZoom)
                }
                onCollected()
            } else {
                val collected = mutableListOf<String>()
                var calls = 0
                fun fetchNext(reset: Boolean) {
                    val script = PageScripts.scanTextScript(
                        reset = reset,
                        includeAttrs = target.state.value.includeUiAttributes,
                        includeTitle = target.state.value.translateTitle,
                        autoScope = false,
                        manual = true,
                    )
                    calls++
                    view.evaluateJavascript(script) { batchRaw ->
                        if (!stillValid()) return@evaluateJavascript
                        val result = PageScripts.parseTextScan(batchRaw)
                        if (result == null) {
                            target.onTextBlocks(collected.toList())
                            onCollected()
                            return@evaluateJavascript
                        }
                        collected += result.newBlocks.map { it.text }
                        if (result.more && calls < MAX_TEXT_SCAN_CALLS) {
                            fetchNext(reset = false)
                        } else {
                            target.onTextBlocks(collected.toList())
                            onCollected()
                        }
                    }
                }
                fetchNext(reset = true)
            }
        }
    }

    fun collectImagesInto(
        target: PageTranslationController,
        view: WebView?,
        capturedTabId: String?,
        capturedUrl: String?,
        onCollected: () -> Unit = {},
    ) {
        if (view == null) {
            target.onImages(emptyList())
            onCollected()
            return
        }
        view.evaluateJavascript(PageScripts.collectImagesScript()) { raw ->
            if (!tabStillValid(capturedTabId, capturedUrl)) return@evaluateJavascript
            target.onImages(PageScripts.parseImages(raw))
            onCollected()
        }
    }

    fun collectPageText(onCollected: () -> Unit = {}) {
        collectTextInto(translator, activeWebView(), activeTab?.id, activeTab?.url, onCollected)
    }

    fun collectPageImages(onCollected: () -> Unit = {}) {
        collectImagesInto(translator, activeWebView(), activeTab?.id, activeTab?.url, onCollected)
    }

    fun startTranslationOn(target: PageTranslationController, tabId: String, url: String) {
        val s = target.state.value
        if (s.tabPaused) return
        if (!canStartAutoTranslation(s.autoTranslate, s.isLoading, s.imageBatchRunning)) return
        val view = pool.get(tabId)
        val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        fun runImages() {
            if (s.images.isEmpty() || s.imageBatchRunning) return
            if (s.visibleOnly) {
                target.translateVisibleImages(referer = url, userAgent = view?.settings?.userAgentString, cookie = cookie)
            } else {
                target.translateAllImages(referer = url, userAgent = view?.settings?.userAgentString, cookie = cookie)
            }
        }
        when (s.mode) {
            PageTranslationMode.TEXT -> if (s.textBlocks.isNotEmpty() && !s.isLoading) target.translateText()
            PageTranslationMode.IMAGE -> runImages()
            PageTranslationMode.ALL -> {
                if (s.textBlocks.isNotEmpty() && !s.isLoading) target.translateText()
                runImages()
            }
        }
    }

    fun autoCollectForTab(tabId: String, url: String, view: WebView, kind: PageLoadKind, forceAction: AutoTranslateAction? = null) {
        val session = translationSessions?.sessionFor(tabId) ?: return
        val target = session.controller
        view.evaluateJavascript(PageScripts.domMarkerScript()) { raw ->
            if (!tabStillValid(tabId, url)) return@evaluateJavascript
            val marker = PageScripts.parseDomMarker(raw)
            val state = target.state.value
            if (state.tabPaused) return@evaluateJavascript
            val action = forceAction ?: AutoTranslateTriggers.action(
                kind = kind,
                autoTranslate = state.autoTranslate,
                url = url,
                restoredForCurrentLoad = state.restoredForCurrentLoad,
                mode = state.mode,
                marker = marker,
            )
            if (action == AutoTranslateAction.NONE) return@evaluateJavascript
            val trigger = when (kind) {
                PageLoadKind.RELOAD -> ScanTrigger.RELOAD
                PageLoadKind.BACK_FORWARD -> ScanTrigger.BACK_FORWARD
                PageLoadKind.SPA -> ScanTrigger.SPA_ROUTE
                PageLoadKind.TOGGLE_ON -> ScanTrigger.TOGGLE_ON
                PageLoadKind.STARTUP, PageLoadKind.NEW_TAB, PageLoadKind.NAVIGATION -> ScanTrigger.PAGE_FINISHED
            }
            target.clearRestoredForCurrentLoad()
            val mode = target.state.value.mode
            if (mode == PageTranslationMode.IMAGE) {
                collectImagesInto(target, view, tabId, url) {
                    translateImagesIfAuto(target, tabId, url)
                }
                return@evaluateJavascript
            }
            view.evaluateJavascript(PageScripts.preparePlainTextScript()) { prepRaw ->
                if (!tabStillValid(tabId, url)) return@evaluateJavascript
                val plain = PageScripts.parsePlainText(prepRaw)
                if (plain != null) {
                    // Jalur .txt / teks polos: tidak ikut observer/rescan.
                    target.onTextBlocks(plain, plainText = true)
                    if (tabId == activeTab?.id) {
                        val current = target.state.value
                        applyReaderTheme(current.readerTheme, current.readerZoom)
                    }
                    when (target.state.value.mode) {
                        PageTranslationMode.TEXT -> {
                            if (target.state.value.autoTranslate) startTranslationOn(target, tabId, url)
                        }
                        PageTranslationMode.ALL -> {
                            collectImagesInto(target, view, tabId, url) {
                                val st = target.state.value
                                if (st.autoTranslate && !st.tabPaused) {
                                    if (st.textBlocks.isNotEmpty() && !st.isLoading) target.translateText()
                                    translateImagesIfAuto(target, tabId, url)
                                }
                            }
                        }
                        PageTranslationMode.IMAGE -> Unit
                    }
                    return@evaluateJavascript
                }
                cancelFollowUps(tabId)
                if (isScanBusy(tabId)) return@evaluateJavascript
                settleInFlight += tabId
                val settleJob = scope.launch {
                    try {
                        waitForDomSettle(view, tabId)
                        if (!tabStillValid(tabId, url)) return@launch
                        if (target.state.value.tabPaused) return@launch
                        val gen = target.beginLoad(trigger, url)
                        if (target.state.value.mode == PageTranslationMode.ALL) {
                            collectImagesInto(target, view, tabId, url) {
                                translateImagesIfAuto(target, tabId, url)
                            }
                        }
                        runTextScan(
                            tabId = tabId,
                            view = view,
                            target = target,
                            generation = gen,
                            reset = true,
                            autoScope = false,
                            manual = false,
                            trigger = trigger,
                        )
                    } finally {
                        settleInFlight -= tabId
                    }
                }
                trackScanJob(tabId, settleJob)
            }
        }
    }

    fun collectForMode(
        mode: PageTranslationMode,
        includeText: Boolean = true,
        includeImage: Boolean = true,
        onCollected: () -> Unit = {},
    ) {
        val wantText = includeText && (mode == PageTranslationMode.TEXT || mode == PageTranslationMode.ALL)
        val wantImage = includeImage && (mode == PageTranslationMode.IMAGE || mode == PageTranslationMode.ALL)
        when {
            wantText && wantImage -> collectPageText { collectPageImages(onCollected) }
            wantText -> collectPageText(onCollected)
            wantImage -> collectPageImages(onCollected)
            else -> onCollected()
        }
    }

    // Loop probe + observer MutationObserver untuk rescan inkremental chapter berikutnya.
    LaunchedEffect(
        activeTab?.id,
        pageState.autoTranslate,
        pageState.mode,
        pageState.restoredForCurrentLoad,
        pageState.isPlainText,
        pageState.tabPaused,
    ) {
        val tabId = activeTab?.id ?: return@LaunchedEffect
        val session = translationSessions?.sessionFor(tabId) ?: return@LaunchedEffect
        val target = session.controller
        val st = target.state.value
        if (!TextRescanPolicy.shouldRunAutoRescan(
                st.autoTranslate, st.mode, st.restoredForCurrentLoad, st.tabPaused, st.isPlainText,
            )
        ) return@LaunchedEffect
        val view = pool.get(tabId) ?: return@LaunchedEffect
        view.evaluateJavascript(PageScripts.textRescanObserverScript()) { }
        observerAttached += tabId
        try {
            // Tangkap perubahan yang terlewat saat tab berada di latar.
            if (!isScanBusy(tabId)) {
                runTextScan(
                    tabId = tabId,
                    view = view,
                    target = target,
                    generation = target.state.value.loadGeneration,
                    reset = false,
                    autoScope = true,
                    manual = false,
                    trigger = ScanTrigger.MUTATION,
                )
            }
            while (true) {
                delay(TextRescanPolicy.PROBE_INTERVAL_MS)
                if (!tabStillValid(tabId, null)) break
                val cur = target.state.value
                if (!TextRescanPolicy.shouldRunAutoRescan(
                        cur.autoTranslate, cur.mode, cur.restoredForCurrentLoad, cur.tabPaused, cur.isPlainText,
                    )
                ) break
                val raw = evalJavascript(view, PageScripts.textRescanProbeScript(consume = true))
                val probe = PageScripts.parseTextRescanProbe(raw)
                if (!probe.valid) continue
                val normHref = TextRescanPolicy.normalizeRouteUrl(probe.href)
                val storedHref = TextRescanPolicy.normalizeRouteUrl(session.lastUrl)
                val storedToken = sessionDocToken[tabId]
                val tokenChanged = probe.token != null && storedToken != null && probe.token != storedToken
                val routeChanged = normHref.isNotEmpty() && storedHref.isNotEmpty() && normHref != storedHref
                if (tokenChanged || routeChanged) {
                    if (isScanBusy(tabId)) continue
                    cancelFollowUps(tabId)
                    observerAttached -= tabId
                    val trigger = if (tokenChanged && !routeChanged) ScanTrigger.PAGE_FINISHED else ScanTrigger.SPA_ROUTE
                    val passBefore = scanPassByTab[tabId] ?: 0
                    settleInFlight += tabId
                    try {
                        val gen = target.beginLoad(trigger, normHref)
                        session.lastUrl = normHref
                        if (probe.token != null) sessionDocToken[tabId] = probe.token
                        waitForDomSettle(view, tabId)
                        val after = target.state.value
                        if (!tabStillValid(tabId, null) || after.tabPaused) continue
                        if ((scanPassByTab[tabId] ?: 0) != passBefore) continue
                        if (!TextRescanPolicy.shouldRunAutoRescan(
                                after.autoTranslate, after.mode, after.restoredForCurrentLoad, after.tabPaused, after.isPlainText,
                            )
                        ) continue
                        if (after.mode == PageTranslationMode.ALL) {
                            collectImagesInto(target, view, tabId, normHref) {
                                translateImagesIfAuto(target, tabId, normHref)
                            }
                        }
                        runTextScan(
                            tabId = tabId,
                            view = view,
                            target = target,
                            generation = gen,
                            reset = true,
                            autoScope = false,
                            manual = false,
                            trigger = trigger,
                        )
                    } finally {
                        settleInFlight -= tabId
                    }
                } else if (probe.dirty && !isScanBusy(tabId)) {
                    runTextScan(
                        tabId = tabId,
                        view = view,
                        target = target,
                        generation = target.state.value.loadGeneration,
                        reset = false,
                        autoScope = true,
                        manual = false,
                        trigger = ScanTrigger.MUTATION,
                    )
                }
            }
        } finally {
            observerAttached -= tabId
            runCatching {
                pool.get(tabId)?.evaluateJavascript(PageScripts.removeTextRescanObserverScript()) { }
            }
        }
    }

    fun translateImagesFromPanel(onlyVisible: Boolean) {
        val view = activeWebView()
        val cookie = runCatching {
            CookieManager.getInstance().getCookie(activeTab?.url.orEmpty())
        }.getOrNull()
        if (onlyVisible) {
            translator.translateVisibleImages(
                referer = activeTab?.url,
                userAgent = view?.settings?.userAgentString,
                cookie = cookie,
            )
        } else {
            translator.translateAllImages(
                referer = activeTab?.url,
                userAgent = view?.settings?.userAgentString,
                cookie = cookie,
            )
        }
    }

    fun startTranslationForCurrentMode() {
        val state = translator.state.value
        if (state.tabPaused) return
        when (state.mode) {
            PageTranslationMode.TEXT -> {
                if (state.textBlocks.isNotEmpty() && !state.isLoading) {
                    translator.translateText()
                }
            }
            PageTranslationMode.IMAGE -> {
                if (state.images.isNotEmpty() && !state.imageBatchRunning) {
                    translateImagesFromPanel(state.visibleOnly)
                }
            }
            PageTranslationMode.ALL -> {
                if (state.textBlocks.isNotEmpty() && !state.isLoading) {
                    translator.translateText()
                }
                if (state.images.isNotEmpty() && !state.imageBatchRunning) {
                    translateImagesFromPanel(state.visibleOnly)
                }
            }
        }
    }

    fun maybeStartAutoTranslation() {
        val state = translator.state.value
        if (state.tabPaused) return
        if (!canStartAutoTranslation(state.autoTranslate, state.isLoading, state.imageBatchRunning)) return
        translatorCollapsed = true
        startTranslationForCurrentMode()
    }

    LaunchedEffect(activeTab?.id, activeTab?.url, activeTab?.content) {
        val tab = activeTab
        address = if (tab?.content != null) tab.title else tab?.url.orEmpty()
        val shouldReset = shouldResetTranslationForNavigation(
            previousTabId = lastNavTabId,
            previousUrl = lastNavUrl,
            currentTabId = tab?.id,
            currentUrl = tab?.url,
            originTabId = activeSession?.tabId ?: tab?.id,
        )
        lastNavTabId = tab?.id
        lastNavUrl = tab?.url
        if (shouldReset) {
            val wasAuto = translator.state.value.autoTranslate
            translator.restartTranslation()
            if (!wasAuto) {
                if (showPageTranslator) {
                    showPageTranslator = false
                }
                translatorCollapsed = false
            }
        }
    }

    fun openPageTranslator() {
        menuOpen = false
        translator.attachOrOpenPanel()
        showPageTranslator = true
        translatorCollapsed = false
        val s = translator.state.value
        val hasTextRoute = s.mode == PageTranslationMode.TEXT || s.mode == PageTranslationMode.ALL
        val hasImageRoute = s.mode == PageTranslationMode.IMAGE || s.mode == PageTranslationMode.ALL
        val needText = hasTextRoute && s.textBlocks.isEmpty()
        val needImage = hasImageRoute && s.images.isEmpty()
        if (needText || needImage) {
            collectForMode(s.mode, includeText = needText, includeImage = needImage) {
                maybeStartAutoTranslation()
            }
        }
    }

    fun changePageMode(mode: PageTranslationMode) {
        val prev = translator.state.value.mode
        translator.setMode(mode)
        val prevText = prev == PageTranslationMode.TEXT || prev == PageTranslationMode.ALL
        val prevImage = prev == PageTranslationMode.IMAGE || prev == PageTranslationMode.ALL
        val nextText = mode == PageTranslationMode.TEXT || mode == PageTranslationMode.ALL
        val nextImage = mode == PageTranslationMode.IMAGE || mode == PageTranslationMode.ALL
        val s = translator.state.value
        val needText = nextText && (!prevText || s.textBlocks.isEmpty())
        val needImage = nextImage && (!prevImage || s.images.isEmpty())
        collectForMode(mode, includeText = needText, includeImage = needImage) {
            maybeStartAutoTranslation()
        }
    }

    val backInputs = BackInputs(
        fullscreen = customView != null,
        overlayOpen = menuOpen,
        omniboxEditing = omniboxFocused,
        findBarOpen = findState.open,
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
            BackAction.CLOSE_FIND_BAR -> closeFindBar()
            BackAction.CLOSE_TAB_SWITCHER -> showTabs = false
            BackAction.CLOSE_TRANSLATOR -> closePageTranslator()
            BackAction.WEBVIEW_BACK -> activeWebView()?.goBack()
            BackAction.CLOSE_CHILD_TAB -> activeTab?.let { closeTabWithUndo(it.id) }
            BackAction.SYSTEM -> Unit
        }
    }

    // Back saat krom tersembunyi adalah prioritas awal: pulihkan bar tanpa keluar halaman.
    BackHandler(enabled = !toolbarVisible && !readingMode) {
        setToolbarVisible(true)
    }

    BackHandler(enabled = readingMode) {
        readingMode = false
        setToolbarVisible(true)
    }

    LaunchedEffect(pageState.translations, pageState.applied, activeTab?.id) {
        val translations = pageState.translations
        if (translations != null && !pageState.applied &&
            canApplyTranslationsOnTab(activeTab?.id, activeSession?.tabId)
        ) {
            val filled = MutableList<String?>(pageState.textBlocks.size) { null }
            translations.forEach { item ->
                if (item.index in filled.indices) filled[item.index] = item.translated
            }
            activeWebView()?.evaluateJavascript(PageScripts.applyTranslationsScript(filled)) { }
            translator.markApplied()
        }
    }

    LaunchedEffect(pageState.imageItems, pageState.peekOriginal, activeTab?.id) {
        if (!canApplyTranslationsOnTab(activeTab?.id, activeSession?.tabId)) return@LaunchedEffect
        val view = activeWebView() ?: return@LaunchedEffect
        if (pageState.peekOriginal) {
            // Intip gambar asli: sembunyikan overlay tanpa menghapus hasil terjemahan.
            view.evaluateJavascript(PageScripts.removeImageOverlayScript()) { }
            return@LaunchedEffect
        }
        // Debounce singkat: dua worker yang selesai berdekatan cukup memicu satu render overlay.
        kotlinx.coroutines.delay(24)
        val overlays = translator.state.value.imageItems
            .filter { it.status == ImageItemStatus.DONE }
            .map { item -> PageImageOverlay(item.image.src, item.blocks, item.index, item.image.key) }
        view.evaluateJavascript(PageScripts.applyImageOverlayScript(overlays)) { }
    }

    // Observer dinamis: gambar lazy / masuk viewport saat visibleOnly diantrekan bertahap (throttle ~1,2 dtk).
    val shouldObserveImages = pageState.images.isNotEmpty() && pageState.visibleOnly &&
        (pageState.mode == PageTranslationMode.IMAGE || pageState.mode == PageTranslationMode.ALL)
    LaunchedEffect(activeTab?.id, shouldObserveImages) {
        if (!shouldObserveImages) return@LaunchedEffect
        val tabId = activeTab?.id ?: return@LaunchedEffect
        val view = activeWebView() ?: return@LaunchedEffect
        view.evaluateJavascript(PageScripts.dynamicImageObserverScript()) { }
        try {
            while (true) {
                kotlinx.coroutines.delay(1200)
                if (!tabStillValid(tabId, null)) break
                view.evaluateJavascript(PageScripts.collectImagesScript()) { raw ->
                    if (!tabStillValid(tabId, null)) return@evaluateJavascript
                    val st = translator.state.value
                    if (st.imageBatchRunning) return@evaluateJavascript
                    val added = translator.mergeImages(PageScripts.parseImages(raw))
                    if (added > 0 && st.autoTranslate) {
                        translateImagesFromPanel(true)
                    }
                }
            }
        } finally {
            view.evaluateJavascript(PageScripts.removeDynamicImageObserverScript()) { }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, translationSessions) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> translationSessions?.onAppBackground()
                Lifecycle.Event.ON_START -> translationSessions?.onAppForeground()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Jembatan DOM: hasil terjemahan latar diterapkan ke WebView tab-nya bila masih di pool.
    DisposableEffect(translationSessions, pool) {
        translationSessions?.setDomApplier { tabId, script ->
            val view = pool.get(tabId) ?: return@setDomApplier false
            view.evaluateJavascript(script) { }
            true
        }
        onDispose {
            translationSessions?.setDomApplier(null)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            spaJobs.values.forEach { it.cancel() }
            spaJobs.clear()
            scanJobsByTab.values.forEach { jobs -> jobs.forEach { it.cancel() } }
            scanJobsByTab.clear()
            followUpJobsByTab.values.forEach { jobs -> jobs.forEach { it.cancel() } }
            followUpJobsByTab.clear()
            scanInFlight.clear()
            settleInFlight.clear()
            observerAttached.clear()
            sessionDocToken.clear()
            exitFullscreen()
            if (webViewPool == null) {
                pool.values().forEach { view ->
                    (view.parent as? ViewGroup)?.removeView(view)
                    view.destroy()
                }
                pool.clear()
            } else {
                // Pool milik ViewModel: hanya lepaskan dari parent, JANGAN destroy/clear.
                pool.values().forEach { view ->
                    (view.parent as? ViewGroup)?.removeView(view)
                }
            }
        }
    }

    fun createWebView(tabId: String, tab: BrowserTab): WebView {
        val saved = savedStates.remove(tabId)
        val view = webViewFactory(context)
        view.settings.javaScriptEnabled = true
        view.settings.domStorageEnabled = true
        @Suppress("DEPRECATION")
        view.settings.databaseEnabled = true
        view.settings.setSupportMultipleWindows(true)
        view.settings.javaScriptCanOpenWindowsAutomatically = false
        applyDesktopSettings(view, settings.desktopMode)
        // Pull-to-refresh ala Chrome: hanya saat sudah di puncak halaman dan ditarik jauh ke bawah.
        var pullStartY = 0f
        var pullTriggered = false
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pullStartY = event.y
                    pullTriggered = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!pullTriggered && v.scrollY <= 0 && !v.canScrollVertically(-1) && event.y - pullStartY > 220f) {
                        pullTriggered = true
                        reloadOrStopActive()
                    }
                }
            }
            false
        }
        view.setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
            if (isDoneCounting) {
                findState = FindInPageModel.updateResult(findState, activeMatchOrdinal, numberOfMatches)
            }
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
                val adblockCfg = adblock?.state?.value?.config
                val popupGuard = adblockCfg?.let { it.adblockEnabled && it.popupGuardEnabled } ?: false
                if (popupGuard && !isUserGesture) return false
                if (popupGuard && !PopupPolicy.shouldOpenWindow(isUserGesture)) return false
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
            private fun hostOfUrl(url: String): String? = runCatching { Uri.parse(url).host }.getOrNull()

            private fun showBlockedPage(v: WebView, url: String) {
                val host = hostOfUrl(url).orEmpty()
                val source = adblock?.lastBlockSource(host)?.name ?: "CUSTOM"
                val html = AdblockSurrogates().blockPageHtml(host, url, source)
                v.stopLoading()
                v.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }

            private fun handle(v: WebView, url: String, hasGesture: Boolean = true): Boolean {
                // Aksi dari halaman blokir internal.
                if (url.startsWith("komik-allow://")) {
                    val uri = Uri.parse(url)
                    val host = uri.getQueryParameter("host").orEmpty()
                    val target = uri.getQueryParameter("url").orEmpty()
                    if (host.isNotBlank()) adblock?.setSiteWhitelisted(host, true)
                    val destination = target.ifBlank { "https://$host/" }
                    requestedUrls[tabId] = destination
                    controller.navigate(tabId, destination)
                    return true
                }
                if (url.startsWith("komik-back://")) {
                    if (v.canGoBack()) v.goBack() else v.loadUrl("about:blank")
                    return true
                }
                if (url.startsWith("komik-reload://")) {
                    val tab = controller.tabs.value.tabs.firstOrNull { it.id == tabId }
                    val target = tab?.url
                    if (target != null) {
                        requestedUrls.remove(tabId)
                        pageProblems[tabId] = false
                        controller.navigate(tabId, target)
                    }
                    return true
                }
                if (BrowserLinks.isExternalScheme(url)) return openExternal(url)
                if (WebViewPolicy.isAllowedNavigation(url)) {
                    val controllerForAdblock = adblock
                    if (controllerForAdblock != null) {
                        // Popup/redirect guard: redirect lintas domain tanpa gesture pengguna.
                        val guardCfg = controllerForAdblock.state.value.config
                        if (guardCfg.adblockEnabled && guardCfg.popupGuardEnabled && !hasGesture) {
                            val newHost = hostOfUrl(url)
                            val currentHost = hostOf(controller.tabs.value.tabs.firstOrNull { it.id == tabId }?.url)
                            val guard = AdblockScripts(true)
                            val suspicious = newHost != null && guard.isSuspiciousRedirect(
                                originalUrl = currentHost?.let { "https://$it/" } ?: "",
                                newUrl = url,
                                originalHost = currentHost,
                                newHost = newHost,
                                hasUserGesture = false,
                            )
                            if (suspicious &&
                                !AntiBotBypassHosts.isAuthOrCaptchaHost(newHost!!) &&
                                !controllerForAdblock.isWhitelisted(newHost) &&
                                !(currentHost != null && controllerForAdblock.isWhitelisted(currentHost))
                            ) {
                                val hostState = snackbarHostState
                                if (hostState != null) {
                                    scope.launch {
                                        val result = hostState.showSnackbar(
                                            message = "Redirect lintas domain dicegah.",
                                            actionLabel = "Izinkan sekali",
                                        )
                                        if (result == SnackbarResult.ActionPerformed) {
                                            redirectAllowedOnce += url
                                            controller.navigate(tabId, url)
                                        }
                                    }
                                } else {
                                    showMessage("Redirect lintas domain dicegah.")
                                }
                                return true
                            }
                        }
                        if (redirectAllowedOnce.remove(url)) return false
                        if (controllerForAdblock.isRequestBlocked(url)) {
                            controllerForAdblock.onRequestBlocked()
                            showBlockedPage(v, url)
                            return true
                        }
                    }
                    return false
                }
                showMessage("Tautan tidak didukung.")
                return true
            }

            override fun shouldInterceptRequest(v: WebView, request: WebResourceRequest): WebResourceResponse? {
                val adblockController = adblock ?: return null
                val host = request.url?.host ?: return null
                val pageHost = hostOf(controller.tabs.value.tabs.firstOrNull { it.id == tabId }?.url)
                val isMainFrame = request.isForMainFrame
                val surrogate = AdblockSurrogates()
                val requestUrl = request.url?.toString() ?: return null
                val cosmeticEnabled = adblockController.state.value.config.cosmeticHidingEnabled

                if (adblockController.isRequestBlocked(requestUrl, if (isMainFrame) null else pageHost)) {
                    adblockController.onRequestBlocked()
                    if (isMainFrame) {
                        val source = adblockController.lastBlockSource(host)?.name ?: "CUSTOM"
                        return surrogate.blockPagePayload(host, requestUrl, source).toWebResourceResponse()
                    }
                    return surrogate.surrogatePayload(null, requestUrl, cosmeticEnabled).toWebResourceResponse()
                }
                if (!isMainFrame && adblockController.awaitFirstLoadBlock(requestUrl, pageHost, request.method)) {
                    adblockController.onRequestBlocked()
                    return surrogate.surrogatePayload(null, requestUrl, cosmeticEnabled).toWebResourceResponse()
                }
                val fetcher = internalDnsFetcher ?: return null
                if (!adblockController.state.value.config.internalDnsEnabled) return null
                val dohUrl = adblockController.state.value.config.dohUrl
                if (adblockController.validateDohUrl(dohUrl) != null) return null
                val headers = (request.requestHeaders ?: emptyMap()).toMutableMap()
                if (headers.keys.none { it.equals("Cookie", ignoreCase = true) }) {
                    runCatching { CookieManager.getInstance().getCookie(requestUrl) }
                        .getOrNull()?.takeIf { it.isNotBlank() }?.let { headers["Cookie"] = it }
                }
                val outcome = runBlocking {
                    withTimeoutOrNull(INTERNAL_DNS_TIMEOUT_MS) {
                        fetcher.fetch(
                            InterceptedRequest(
                                url = requestUrl,
                                method = request.method ?: "GET",
                                headers = headers,
                                isForMainFrame = isMainFrame,
                            ),
                            dohUrl,
                        )
                    }
                } ?: return null
                return when (outcome) {
                    FetchOutcome.Blocked -> WebResourceResponse(
                        "text/plain",
                        "utf-8",
                        204,
                        "No Content",
                        emptyMap(),
                        ByteArrayInputStream(ByteArray(0)),
                    )
                    is FetchOutcome.Response -> {
                        val contentType = outcome.headers.entries
                            .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value
                        val (mime, encoding) = parseContentTypeHeader(contentType)
                        WebResourceResponse(
                            mime,
                            encoding,
                            outcome.statusCode,
                            httpReasonPhrase(outcome.statusCode),
                            outcome.headers.toMutableMap(),
                            ByteArrayInputStream(outcome.body),
                        )
                    }
                }
            }

            override fun shouldOverrideUrlLoading(v: WebView, url: String): Boolean = handle(v, url, hasGesture = true)

            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (!request.isForMainFrame) {
                    val ctrl = adblock ?: return handle(v, url, hasGesture = true)
                    val pageHost = hostOf(controller.tabs.value.tabs.firstOrNull { it.id == tabId }?.url)
                    if (ctrl.isRequestBlocked(url, pageHost)) {
                        ctrl.onRequestBlocked()
                        return true
                    }
                    return false
                }
                return handle(v, url, hasGesture = request.hasGesture())
            }

            private fun injectCosmeticForPage(v: WebView, url: String) {
                val ctrl = adblock ?: return
                val config = ctrl.state.value.config
                if (!config.cosmeticHidingEnabled) return
                if (url.startsWith("about:") || url.startsWith("komik-")) return
                val host = hostOfUrl(url)
                if (host.isNullOrBlank()) return
                val scripts = AdblockScripts(true)
                val parts = mutableListOf<String>()
                scripts.cosmeticCssString(host).takeIf { it.isNotBlank() }?.let { parts += it }
                val engineSelectors = AdblockScripts.sanitizeSelectors(ctrl.cosmeticSelectors(host))
                if (engineSelectors.isNotEmpty()) {
                    parts += engineSelectors.joinToString("\n") { "$it { display: none !important; }" }
                }
                if (parts.isEmpty()) return
                v.evaluateJavascript(scripts.cosmeticInjectionScript(parts.joinToString("\n")), null)
            }

            override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
                requestedUrls[tabId] = url
                cancelScanJobs(tabId)
                observerAttached -= tabId
                sessionDocToken.remove(tabId)
                pageProblems[tabId] = false
                pageScrollable[tabId] = false
                blankBannerHost = null
                if (tabId == controller.tabs.value.activeTabId) setToolbarVisible(true)
                controller.onPageStarted(tabId, url)
            }

            override fun onPageFinished(v: WebView, url: String) {
                requestedUrls[tabId] = url
                if (tabId == controller.tabs.value.activeTabId) setToolbarVisible(true)
                injectCosmeticForPage(v, url)
                val kind = if (forcedReloadTabs.remove(tabId)) PageLoadKind.RELOAD else PageLoadKind.NAVIGATION
                autoCollectForTab(tabId, url, v, kind)
                controller.onPageFinished(tabId, url, v.title)
                controller.updateNavigationState(tabId, v.canGoBack(), v.canGoForward())
                val savedScroll = controller.tabs.value.tabs.firstOrNull { it.id == tabId }?.scrollY ?: 0
                if (savedScroll > 0 && scrollApplied.add(tabId)) {
                    v.scrollTo(0, savedScroll)
                }
                v.evaluateJavascript(
                    "(function(){try{var b=document.body;var t=b?(b.innerText||b.textContent||'').trim().length:0;" +
                        "var m=document.querySelectorAll('img,video,canvas,iframe,svg').length;" +
                        "return JSON.stringify({text:t,media:m});}catch(e){return '{\"text\":1,\"media\":0}';}})()"
                ) { raw ->
                    if (controller.tabs.value.tabs.none { it.id == tabId }) return@evaluateJavascript
                    val text = Regex("\\\"text\\\":(\\d+)").find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                    val media = Regex("\\\"media\\\":(\\d+)").find(raw)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                    val adblockActive = currentSettings.adblockEnabled || (adblock?.state?.value?.config?.adblockEnabled == true)
                    val blank = BrowserChromePolicy.isBlankPage(url, text, media, adblockActive)
                    val scrollable = (v.contentHeight * v.scale) > v.height * BrowserChromePolicy.MIN_SCROLLABLE_RATIO
                    pageScrollable[tabId] = scrollable && !blank
                    if (blank) {
                        pageProblems[tabId] = true
                        if (tabId == controller.tabs.value.activeTabId) {
                            setToolbarVisible(true)
                            blankBannerHost = Uri.parse(url).host
                        }
                    } else if (tabId == controller.tabs.value.activeTabId && !scrollable) {
                        setToolbarVisible(true)
                    }
                }
            }

            override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail?): Boolean {
                pool.remove(tabId)
                (v.parent as? ViewGroup)?.removeView(v)
                runCatching { v.destroy() }
                requestedUrls.remove(tabId)
                pageProblems[tabId] = true
                pageScrollable[tabId] = false
                setToolbarVisible(true)
                renderCrashGeneration += 1
                val host = hostOf(controller.tabs.value.tabs.firstOrNull { it.id == tabId }?.url).orEmpty()
                val where = host.ifBlank { "halaman ini" }
                val html = "<!DOCTYPE html><html lang=\"id\"><head><meta charset=\"utf-8\"><title>Halaman berhenti</title></head>" +
                    "<body style=\"font-family:sans-serif;padding:24px\"><h2>Halaman berhenti merespons</h2>" +
                    "<p>Proses tampilan untuk $where berhenti. Muat ulang untuk melanjutkan.</p>" +
                    "<a href=\"komik-reload://current\">Muat Ulang</a></body></html>"
                val fresh = webViewFactory(context)
                pool.put(tabId, fresh)
                fresh.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
                showMessage("Halaman berhenti. Muat ulang untuk melanjutkan.")
                return true
            }

            override fun doUpdateVisitedHistory(v: WebView, url: String?, isReload: Boolean) {
                controller.updateNavigationState(tabId, v.canGoBack(), v.canGoForward())
                if (url == null || isReload || url.startsWith("about:")) return
                if (requestedUrls[tabId] != url) {
                    spaJobs.remove(tabId)?.cancel()
                    spaJobs[tabId] = scope.launch {
                        kotlinx.coroutines.delay(AutoTranslateTriggers.SPA_DEBOUNCE_MS)
                        if (!tabStillValid(tabId, null)) return@launch
                        if (requestedUrls[tabId] == url) return@launch
                        val normUrl = TextRescanPolicy.normalizeRouteUrl(url)
                        val handledUrl = TextRescanPolicy.normalizeRouteUrl(
                            translationSessions?.sessionFor(tabId)?.lastUrl.orEmpty(),
                        )
                        if (handledUrl.isNotEmpty() && handledUrl == normUrl) return@launch
                        if (isScanBusy(tabId)) return@launch
                        requestedUrls[tabId] = url
                        autoCollectForTab(tabId, url, v, PageLoadKind.SPA)
                    }
                }
            }

            override fun onReceivedSslError(v: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                handler.cancel()
                if (!isMainFrameSslError(error.url, requestedUrls[tabId])) return
                val host = runCatching { java.net.URI(error.url).host }.getOrNull()
                scope.launch {
                    snackbarHostState?.showSnackbar(sslErrorMessage(host, error.primaryError))
                }
            }

            override fun onReceivedError(v: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    controller.setLoading(tabId, false)
                    pageProblems[tabId] = true
                    pageScrollable[tabId] = false
                    setToolbarVisible(true)
                }
            }

            override fun onReceivedHttpError(v: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                if (request.isForMainFrame && (errorResponse.statusCode ?: 200) >= 400) {
                    pageProblems[tabId] = true
                    setToolbarVisible(true)
                }
            }
        }
        view.setOnScrollChangeListener { v, _, scrollY, _, _ ->
            scrollPositions[tabId] = scrollY
            if (snackbarHostState == null) controller.setScrollY(tabId, scrollY)
            if (tabId == controller.tabs.value.activeTabId) {
                val delta = scrollY - lastScrollY
                val canHide = canHideChromeFor(tabId)
                pageScrollable[tabId] = canHide || (pageScrollable[tabId] == true && (view.contentHeight * view.scale) > view.height * BrowserChromePolicy.MIN_SCROLLABLE_RATIO)
                if (!canHide) {
                    setToolbarVisible(true)
                } else if (scrollY <= 8) {
                    setToolbarVisible(true)
                } else if (delta > 24) {
                    setToolbarVisible(false)
                } else if (delta < -24) {
                    setToolbarVisible(true)
                }
            }
            lastScrollY = scrollY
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

    fun switchTabByOffset(offset: Int) {
        val list = controller.tabs.value.tabs
        if (list.size < 2) return
        val idx = list.indexOfFirst { it.id == controller.tabs.value.activeTabId }
        if (idx < 0) return
        controller.selectTab(list[(idx + offset + list.size) % list.size].id)
    }

    val translatingTabIds: Set<String> = translationSessions?.translatingTabIds().orEmpty()

    Column(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = settings.showTabStrip && toolbarVisible && !readingMode) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 8.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(state.tabs, key = { it.id }) { tab ->
                    TabChip(
                        tab = tab,
                        selected = tab.id == state.activeTabId,
                        onSelect = { controller.selectTab(tab.id) },
                        onClose = { closeTabWithUndo(tab.id) },
                    )
                }
                item(key = "tab-strip-add") {
                    IconButton(
                        onClick = { controller.openTab() },
                        modifier = Modifier.size(48.dp).testTag("tab-strip-add"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Tab baru")
                    }
                }
            }
        }

        AnimatedVisibility(visible = toolbarVisible && !readingMode) {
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
                bookmarked = activeTab?.url?.let { url -> bookmarks.any { it.url == url } } == true,
                menuOpen = menuOpen,
                onMenuOpen = { menuOpen = true },
                onMenuDismiss = { menuOpen = false },
                onBackClick = { activeWebView()?.goBack() },
                onForwardClick = { activeWebView()?.goForward() },
                onReloadOrStop = { reloadOrStopActive() },
                onBookmarkClick = { toggleBookmarkActive() },
                onTabsClick = { showTabs = true },
                siteHost = hostOf(activeTab?.url),
                adblockEnabled = adblockState.config.adblockEnabled,
                siteWhitelisted = hostOf(activeTab?.url)?.let { host -> adblock?.isWhitelisted(host) } == true,
                onToggleSiteWhitelist = {
                    hostOf(activeTab?.url)?.let { host -> adblock?.toggleSiteWhitelist(host) }
                },
                onOpenAdblockSettings = onOpenAdblockDns,
                onOpenUrl = { url -> navigateActive(url) },
                bookmarks = bookmarks,
                recentHistory = recentHistory,
                onNewTab = { controller.openTab() },
                onReadingMode = {
                    menuOpen = false
                    readingMode = true
                },
                adblockBlockedCount = adblockState.blockedCount,
                onPauseSite = {
                    hostOf(activeTab?.url)?.let { host -> adblock?.toggleSiteWhitelist(host) }
                },
                translatingTabCount = translatingTabIds.size,
                onPreviousTab = { switchTabByOffset(-1) },
                onNextTab = { switchTabByOffset(1) },
            ) {
                // Strip ikon cepat ala Chrome di baris paling atas menu overflow.
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    MenuQuickAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        label = "Kembali",
                        tag = "nav-back",
                        onClick = { menuOpen = false; activeWebView()?.goBack() },
                    )
                    MenuQuickAction(
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        label = "Maju",
                        tag = "nav-forward",
                        onClick = { menuOpen = false; activeWebView()?.goForward() },
                    )
                    MenuQuickAction(
                        icon = if (activeTab?.url?.let { url -> bookmarks.any { it.url == url } } == true) {
                            Icons.Default.Bookmark
                        } else {
                            Icons.Default.BookmarkBorder
                        },
                        label = "Bookmark",
                        tag = "bookmark-button",
                        onClick = {
                            menuOpen = false
                            toggleBookmarkActive()
                        },
                    )
                    MenuQuickAction(
                        icon = Icons.Default.Info,
                        label = "Info situs",
                        tag = "menu-site-info",
                        onClick = { menuOpen = false; onOpenAdblockDns() },
                    )
                    MenuQuickAction(
                        icon = if (activeTab?.isLoading == true) Icons.Default.Close else Icons.Default.Refresh,
                        label = if (activeTab?.isLoading == true) "Berhenti" else "Muat ulang",
                        tag = "nav-reload-stop",
                        onClick = {
                            menuOpen = false
                            reloadOrStopActive()
                        },
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Tab baru") },
                    onClick = { menuOpen = false; controller.openTab() },
                    modifier = Modifier.testTag("menu-new-tab"),
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    text = { Text("Tab samaran baru") },
                    onClick = { menuOpen = false; onOpenTabPribadi() },
                    modifier = Modifier.testTag("menu-private-tab"),
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null) },
                    text = { Text("Terjemahkan halaman") },
                    onClick = { openPageTranslator() },
                    modifier = Modifier.testTag("menu-translator"),
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.Security, contentDescription = null) },
                    text = { Text("Blokir Iklan & Pelacak (${adblockState.blockedCount} diblokir)") },
                    onClick = { menuOpen = false; onOpenAdblockDns() },
                    modifier = Modifier.testTag("menu-adblock-settings"),
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                    text = { Text("Riwayat") },
                    onClick = { menuOpen = false; onOpenHistory() },
                    modifier = Modifier.testTag("menu-history"),
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                    text = { Text("Unduhan") },
                    onClick = { menuOpen = false; onOpenDownloads() },
                    modifier = Modifier.testTag("menu-downloads"),
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.Bookmark, contentDescription = null) },
                    text = { Text("Bookmark") },
                    onClick = { menuOpen = false; onOpenBookmarks() },
                    modifier = Modifier.testTag("menu-bookmarks"),
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                    text = { Text("Bagikan") },
                    onClick = { menuOpen = false; shareActiveTab() },
                    modifier = Modifier.testTag("menu-share"),
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                    text = { Text("Salin tautan") },
                    onClick = { menuOpen = false; copyActiveLink() },
                    modifier = Modifier.testTag("menu-copy-link"),
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    text = { Text("Cari di halaman") },
                    onClick = { openFindBar() },
                    modifier = Modifier.testTag("menu-find-in-page"),
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.DesktopWindows, contentDescription = null) },
                    text = { Text("Situs desktop") },
                    trailingIcon = {
                        Switch(
                            checked = settings.desktopMode,
                            onCheckedChange = null,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onSettingsChange { it.copy(desktopMode = !it.desktopMode) }
                        activeTab?.id?.let { forcedReloadTabs.add(it) }
                        activeWebView()?.reload()
                    },
                    modifier = Modifier.testTag("menu-desktop-mode"),
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.MenuBook, contentDescription = null) },
                    text = { Text("Layar penuh baca") },
                    onClick = {
                        menuOpen = false
                        readingMode = true
                    },
                    modifier = Modifier.testTag("menu-reading-mode"),
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    text = { Text("Pengaturan") },
                    onClick = { menuOpen = false; onOpenSettings() },
                    modifier = Modifier.testTag("menu-settings"),
                )
                DropdownMenuItem(
                    leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null) },
                    text = { Text("Pengaturan Browser") },
                    onClick = { menuOpen = false; onOpenBrowserSettings() },
                    modifier = Modifier.testTag("menu-browser-settings"),
                )
            }
        }

        if (adblockState.config.enabled && !adblockState.dnsHealthy && !warningDismissed) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("adblock-warning"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        "DNS Adblock gagal dihubungi. Mode longgar aktif: iklan mungkin lolos.",
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(
                        onClick = { onOpenAdblockDns() },
                        modifier = Modifier.testTag("adblock-warning-fix"),
                    ) {
                        Text("Perbaiki")
                    }
                    IconButton(
                        onClick = { warningDismissed = true },
                        modifier = Modifier.testTag("adblock-warning-close"),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup peringatan")
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = findState.open,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
        ) {
            FindInPageBar(
                state = findState,
                onQueryChange = { query ->
                    findState = FindInPageModel.searchQuery(findState, query)
                    val view = activeWebView() ?: return@FindInPageBar
                    if (query.isBlank()) {
                        view.clearMatches()
                        findState = findState.copy(searched = true, total = 0, current = 0)
                    } else {
                        view.findAllAsync(query)
                    }
                },
                onPrevious = {
                    findState = findState.copy(
                        current = FindInPageModel.nextIndex(findState.current, findState.total, forward = false),
                    )
                    activeWebView()?.findNext(false)
                },
                onNext = {
                    findState = findState.copy(
                        current = FindInPageModel.nextIndex(findState.current, findState.total, forward = true),
                    )
                    activeWebView()?.findNext(true)
                },
                onClose = { closeFindBar() },
            )
        }

        // Blank-screen safeguard: halaman kosong saat adblock aktif tidak mematikan UI,
        // melainkan menampilkan banner dengan pemulihan satu ketuk.
        blankBannerHost?.let { host ->
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("blank-page-banner"),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Halaman tampak kosong. Jika karena pemblokir, muat ulang tanpa blokir untuk situs ini.",
                        modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(
                        onClick = {
                            adblock?.setSiteWhitelisted(host, true)
                            blankBannerHost = null
                            val tab = controller.tabs.value.activeTab
                            val view = activeTab?.id?.let { pool.get(it) }
                            if (tab?.id != null) forcedReloadTabs.add(tab.id)
                            view?.reload()
                            if (view == null && tab?.id != null && tab.url != null) {
                                requestedUrls.remove(tab.id)
                                controller.navigate(tab.id, tab.url)
                            }
                        },
                        modifier = Modifier.testTag("blank-page-reload-unblocked"),
                    ) {
                        Text("Muat ulang tanpa blokir")
                    }
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            val tab = activeTab
            when {
                tab == null -> NewTabContent(
                    engine = engine,
                    bookmarks = bookmarks,
                    recentHistory = recentHistory,
                    onSearch = { navigateActive(it) },
                    onOpenUrl = { navigateActive(it) },
                    onOpenTxtFile = { openTxtLauncher.launch(arrayOf("text/plain")) },
                    onOpenBookmarks = onOpenBookmarks,
                    onOpenHistory = onOpenHistory,
                    onOpenDownloads = onOpenDownloads,
                    adblockActive = adblockState.config.enabled,
                    autoTranslateActive = pageState.autoTranslate,
                )
                tab.url == null && tab.content == null -> NewTabContent(
                    engine = engine,
                    bookmarks = bookmarks,
                    recentHistory = recentHistory,
                    onSearch = { navigateActive(it) },
                    onOpenUrl = { navigateActive(it) },
                    onOpenTxtFile = { openTxtLauncher.launch(arrayOf("text/plain")) },
                    onOpenBookmarks = onOpenBookmarks,
                    onOpenHistory = onOpenHistory,
                    onOpenDownloads = onOpenDownloads,
                    adblockActive = adblockState.config.enabled,
                    autoTranslateActive = pageState.autoTranslate,
                )
                else -> key(tab.id) {
                    AndroidView(
                        factory = {
                            val existing = pool.get(tab.id)
                            (existing?.parent as? ViewGroup)?.removeView(existing)
                            if (existing != null) {
                                touchWebView(tab.id)
                                existing
                            } else {
                                // Sisakan satu slot sebelum menaruh WebView baru agar pool tidak
                                // mengevict sendiri tanpa menyimpan state/scroll tab korban.
                                evictWebViews(tab.id, MAX_LIVE_WEBVIEWS - 1)
                                createWebView(tab.id, tab).also {
                                    pool.put(tab.id, it)
                                    touchWebView(tab.id)
                                }
                            }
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
                                    // Dua argumen agar jalur muat eksplisit mudah diinstrumentasi/diuji.
                                    webView.loadUrl(target, emptyMap())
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
                    controller = translator,
                    onClose = { closePageTranslator() },
                    onTranslatePrimary = {
                        translatorCollapsed = true
                        startTranslationForCurrentMode()
                    },
                    onRestore = {
                        activeTab?.id?.let { id ->
                            cancelScanJobs(id)
                            observerAttached -= id
                            sessionDocToken.remove(id)
                        }
                        activeWebView()?.evaluateJavascript(PageScripts.restoreTextScript()) { }
                        activeWebView()?.evaluateJavascript(PageScripts.removeImageOverlayScript()) { }
                        translator.restore()
                    },
                    onThemeChange = { theme ->
                        translator.setReaderTheme(theme)
                        val current = translator.state.value
                        applyReaderTheme(current.readerTheme, current.readerZoom)
                    },
                    onZoomChange = { zoom ->
                        translator.setReaderZoom(zoom)
                        val current = translator.state.value
                        applyReaderTheme(current.readerTheme, current.readerZoom)
                    },
                    onModeChange = { changePageMode(it) },
                    onAutoToggleChange = { on ->
                        translator.setAutoTranslate(on)
                        val t = activeTab
                        val v = activeWebView()
                        if (on && t != null && v != null) {
                            translatorCollapsed = true
                            autoCollectForTab(t.id, t.url ?: "", v, PageLoadKind.TOGGLE_ON)
                        }
                    },
                    onCancelImageBatch = { translator.cancelImageBatch() },
                    onToggleVisibleOnly = { translator.setVisibleOnly(it) },
                    onRescanRemaining = {
                        val t = activeTab
                        val view = activeWebView()
                        val s = translator.state.value
                        if (t != null && view != null && !s.isPlainText && !s.tabPaused && !isScanBusy(t.id)) {
                            if (s.restoredForCurrentLoad) {
                                cancelScanJobs(t.id)
                                observerAttached -= t.id
                                translator.clearRestoredForCurrentLoad()
                                val gen = translator.beginLoad(ScanTrigger.MANUAL, t.url)
                                settleInFlight += t.id
                                scope.launch {
                                    try {
                                        waitForDomSettle(view, t.id)
                                        val cur = translator.state.value
                                        if (!tabStillValid(t.id, null) || cur.tabPaused) return@launch
                                        if (cur.loadGeneration != gen) return@launch
                                        runTextScan(
                                            tabId = t.id,
                                            view = view,
                                            target = translator,
                                            generation = gen,
                                            reset = true,
                                            autoScope = false,
                                            manual = false,
                                            trigger = ScanTrigger.MANUAL,
                                        )
                                    } finally {
                                        settleInFlight -= t.id
                                    }
                                }
                            } else {
                                runTextScan(
                                    tabId = t.id,
                                    view = view,
                                    target = translator,
                                    generation = translator.state.value.loadGeneration,
                                    reset = false,
                                    autoScope = false,
                                    manual = true,
                                    trigger = ScanTrigger.MANUAL,
                                )
                            }
                        }
                    },
                    onRetryFailed = {
                        val s = translator.state.value
                        if (s.tabPaused) return@PageTranslatorPanel
                        val view = activeWebView()
                        val cookie = runCatching {
                            CookieManager.getInstance().getCookie(activeTab?.url.orEmpty())
                        }.getOrNull()
                        if (s.mode != PageTranslationMode.IMAGE && !s.isLoading) {
                            translator.retryFailedTextChunks()
                        }
                        if (s.mode != PageTranslationMode.TEXT && s.imageProgressFailed > 0 && !s.imageBatchRunning) {
                            translator.retryFailedImages(
                                referer = activeTab?.url,
                                userAgent = view?.settings?.userAgentString,
                                cookie = cookie,
                            )
                        }
                    },
                    onTranslateAgain = {
                        val s = translator.state.value
                        val view = activeWebView()
                        val imagesHandledByTextBranch = s.mode == PageTranslationMode.ALL &&
                            !s.isPlainText && s.textBlocks.isNotEmpty() && !s.tabPaused &&
                            activeTab != null && view != null
                        val cookie = runCatching {
                            CookieManager.getInstance().getCookie(activeTab?.url.orEmpty())
                        }.getOrNull()
                        if (s.mode != PageTranslationMode.IMAGE && !s.tabPaused) {
                            val t = activeTab
                            if (s.isPlainText || s.textBlocks.isEmpty() || view == null || t == null) {
                                translator.translateText(bypassCache = true)
                            } else {
                                cancelScanJobs(t.id)
                                observerAttached -= t.id
                                view.evaluateJavascript(PageScripts.restoreTextScript()) {
                                    if (!tabStillValid(t.id, null)) return@evaluateJavascript
                                    if (translator.state.value.tabPaused) return@evaluateJavascript
                                    translator.clearRestoredForCurrentLoad()
                                    val gen = translator.beginLoad(ScanTrigger.MANUAL, t.url)
                                    runTextScan(
                                        tabId = t.id,
                                        view = view,
                                        target = translator,
                                        generation = gen,
                                        reset = true,
                                        autoScope = false,
                                        manual = true,
                                        trigger = ScanTrigger.MANUAL,
                                        translateAgain = true,
                                    )
                                    val after = translator.state.value
                                    if (after.mode == PageTranslationMode.ALL && !after.tabPaused &&
                                        after.loadGeneration == gen
                                    ) {
                                        collectImagesInto(translator, view, t.id, t.url.orEmpty()) {
                                            val cur = translator.state.value
                                            if (cur.mode != PageTranslationMode.ALL || cur.tabPaused ||
                                                cur.imageBatchRunning || cur.images.isEmpty()
                                            ) return@collectImagesInto
                                            if (cur.visibleOnly) {
                                                translator.translateVisibleImages(
                                                    referer = t.url,
                                                    userAgent = view.settings.userAgentString,
                                                    cookie = cookie,
                                                    bypassCache = true,
                                                )
                                            } else {
                                                translator.translateAllImages(
                                                    referer = t.url,
                                                    userAgent = view.settings.userAgentString,
                                                    cookie = cookie,
                                                    bypassCache = true,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (s.mode != PageTranslationMode.TEXT && !imagesHandledByTextBranch && s.images.isNotEmpty()) {
                            if (s.visibleOnly) {
                                translator.translateVisibleImages(
                                    referer = activeTab?.url,
                                    userAgent = view?.settings?.userAgentString,
                                    cookie = cookie,
                                    bypassCache = true,
                                )
                            } else {
                                translator.translateAllImages(
                                    referer = activeTab?.url,
                                    userAgent = view?.settings?.userAgentString,
                                    cookie = cookie,
                                    bypassCache = true,
                                )
                            }
                        }
                    },
                    onTogglePeekOriginal = { translator.togglePeekOriginal() },
                    collapsed = translatorCollapsed,
                    onToggleCollapsed = { translatorCollapsed = it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            if (readingMode) {
                // Area tepi atas 16dp untuk memunculkan kembali top bar kapan saja.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .heightIn(min = 16.dp, max = 16.dp)
                        .testTag("reading-mode-top-edge")
                        .clickable {
                            readingMode = false
                            setToolbarVisible(true)
                        },
                )
                Surface(
                    onClick = {
                        readingMode = false
                        setToolbarVisible(true)
                    },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.72f),
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(12.dp)
                        .testTag("exit-reading-mode"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Tampilkan bar", style = MaterialTheme.typography.labelLarge)
                    }
                }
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
            translatingTabIds = translatingTabIds,
            onCloseAll = {
                val allIds = controller.tabs.value.tabs.map { it.id }
                allIds.forEach { id -> closeTabWithUndo(id) }
                showTabs = false
            },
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
private fun MenuQuickAction(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(62.dp)
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(24.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onSelect,
        color = container,
        contentColor = contentColor,
        shape = RoundedCornerShape(50),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tab.isPrivate) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = "Tab pribadi",
                    modifier = Modifier.size(16.dp),
                )
            } else {
                DomainMonogram(
                    urlOrTitle = tab.url ?: tab.title,
                    size = 16.dp,
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                tab.title,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).widthIn(max = 150.dp),
            )
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Tutup tab ${tab.title}",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

internal fun translatorCollectStillValid(
    capturedTabId: String?,
    capturedUrl: String?,
    currentTabId: String?,
    currentUrl: String?,
): Boolean = capturedTabId != null && capturedUrl != null &&
    capturedTabId == currentTabId && capturedUrl == currentUrl

internal fun httpReasonPhrase(statusCode: Int): String = when (statusCode) {
    200 -> "OK"
    201 -> "Created"
    204 -> "No Content"
    301 -> "Moved Permanently"
    302 -> "Found"
    304 -> "Not Modified"
    400 -> "Bad Request"
    401 -> "Unauthorized"
    403 -> "Forbidden"
    404 -> "Not Found"
    500 -> "Internal Server Error"
    else -> ""
}

private fun SurrogatePayload.toWebResourceResponse(): WebResourceResponse =
    WebResourceResponse(
        mimeType,
        encoding,
        statusCode,
        reasonPhrase,
        emptyMap(),
        ByteArrayInputStream(body),
    )

internal fun isMainFrameSslError(errorUrl: String?, pageUrl: String?): Boolean {
    val errorHost = errorUrl?.let { runCatching { java.net.URI(it).host }.getOrNull() } ?: return false
    val pageHost = pageUrl?.let { runCatching { java.net.URI(it).host }.getOrNull() } ?: return false
    return errorHost.equals(pageHost, ignoreCase = true)
}

internal fun sslErrorMessage(host: String?, primaryErrorCode: Int): String {
    val base = if (host.isNullOrBlank()) {
        "Koneksi tidak aman: sertifikat SSL tidak valid. Halaman dibatalkan."
    } else {
        "Koneksi tidak aman: sertifikat SSL tidak valid untuk $host. Halaman dibatalkan."
    }
    return if (primaryErrorCode > 0) "$base (kode $primaryErrorCode)" else base
}

internal fun shouldResetTranslationForNavigation(
    previousTabId: String?,
    previousUrl: String?,
    currentTabId: String?,
    currentUrl: String?,
    originTabId: String?,
): Boolean {
    if (previousTabId == null || previousUrl == null) return false
    if (currentTabId == null || currentTabId != previousTabId) return false
    if (currentUrl == previousUrl) return false
    return originTabId == null || currentTabId == originTabId
}

internal fun canApplyTranslationsOnTab(activeTabId: String?, originTabId: String?): Boolean =
    originTabId == null || activeTabId == originTabId

internal fun canStartAutoTranslation(
    autoTranslate: Boolean,
    isLoading: Boolean,
    imageBatchRunning: Boolean,
): Boolean = autoTranslate && !isLoading && !imageBatchRunning

/** Paging aman per batch (80 blok) tanpa batas keras lama 2.000 blok. */
private const val MAX_COLLECTED_TEXT_BLOCKS = 50_000
private const val MAX_TEXT_SCAN_CALLS = 200
private const val INTERNAL_DNS_TIMEOUT_MS = 15_000L

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
