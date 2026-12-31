package com.rafiramadhan.komikbrowser.ui.browser

/**
 * Aturan anti-lockout untuk krom browser (URL bar, tombol tab, menu).
 * Status tersembunyi hanya boleh terjadi pada halaman nyata yang dapat digulir;
 * semua keadaan darurat (tab baru, error, halaman blokir, blank, loading awal)
 * wajib memaksa krom tampil.
 */
object BrowserChromePolicy {
    const val MIN_SCROLLABLE_RATIO = 1.25

    fun canAutoHideChrome(
        autoHideToolbar: Boolean,
        isNewTab: Boolean,
        isLoading: Boolean,
        progress: Int,
        scrollHeight: Int,
        clientHeight: Int,
        isErrorPage: Boolean = false,
        isBlockedPage: Boolean = false,
    ): Boolean {
        if (!autoHideToolbar) return false
        if (isNewTab || isErrorPage || isBlockedPage) return false
        if (isLoading || progress < 100) return false
        if (clientHeight <= 0) return false
        return scrollHeight > clientHeight * MIN_SCROLLABLE_RATIO
    }

    /** Blank putih bukan halaman normal: selalu pulihkan krom dan tampilkan banner. */
    fun isBlankPage(
        url: String?,
        textLength: Int,
        mediaCount: Int,
        isAdblockActive: Boolean,
    ): Boolean {
        if (!isAdblockActive) return false
        val value = url.orEmpty()
        if (value.isBlank() || value.startsWith("about:") || value.startsWith("content:") ||
            value.startsWith("komik-") || value.startsWith("file:")
        ) return false
        if (!value.startsWith("http://") && !value.startsWith("https://")) return false
        return textLength == 0 && mediaCount == 0
    }
}

/** Transisi krom yang murni agar mudah diuji tanpa WebView. */
data class ChromeVisibilityState(
    val toolbarVisible: Boolean = true,
    val readingMode: Boolean = false,
    val scrollable: Boolean = false,
    val pageReady: Boolean = false,
)

object ChromeVisibilityReducer {
    fun restoreOnNavigation(): ChromeVisibilityState = ChromeVisibilityState(toolbarVisible = true)

    fun onPageStarted(state: ChromeVisibilityState): ChromeVisibilityState =
        state.copy(toolbarVisible = true, pageReady = false, scrollable = false)

    fun onPageFinished(
        state: ChromeVisibilityState,
        scrollable: Boolean,
        blankOrError: Boolean,
    ): ChromeVisibilityState = state.copy(
        toolbarVisible = if (scrollable && !blankOrError) state.toolbarVisible else true,
        scrollable = scrollable && !blankOrError,
        pageReady = true,
    )

    fun onError(state: ChromeVisibilityState): ChromeVisibilityState =
        state.copy(toolbarVisible = true, pageReady = false, scrollable = false)

    fun onContentShrunk(state: ChromeVisibilityState): ChromeVisibilityState =
        state.copy(toolbarVisible = true, scrollable = false)

    fun onBackWhileHidden(state: ChromeVisibilityState): ChromeVisibilityState =
        if (state.readingMode) state.copy(readingMode = false, toolbarVisible = true)
        else state.copy(toolbarVisible = true)

    fun onScroll(
        state: ChromeVisibilityState,
        autoHideToolbar: Boolean,
        scrollingDown: Boolean,
        canHide: Boolean,
    ): ChromeVisibilityState = when {
        !autoHideToolbar || !canHide -> state.copy(toolbarVisible = true)
        scrollingDown -> state.copy(toolbarVisible = false)
        else -> state.copy(toolbarVisible = true)
    }
}
