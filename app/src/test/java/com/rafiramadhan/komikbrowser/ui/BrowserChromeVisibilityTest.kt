package com.rafiramadhan.komikbrowser.ui

import com.rafiramadhan.komikbrowser.ui.browser.BrowserChromePolicy
import com.rafiramadhan.komikbrowser.ui.browser.ChromeVisibilityReducer
import com.rafiramadhan.komikbrowser.ui.browser.ChromeVisibilityState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserChromeVisibilityTest {
    @Test fun shortPageRejectsAutoHide() {
        assertFalse(
            BrowserChromePolicy.canAutoHideChrome(
                autoHideToolbar = true,
                isNewTab = false,
                isLoading = false,
                progress = 100,
                scrollHeight = 1200,
                clientHeight = 1000,
            ),
        )
    }

    @Test fun blankAndErrorPagesRejectAutoHide() {
        assertFalse(
            BrowserChromePolicy.canAutoHideChrome(
                autoHideToolbar = true,
                isNewTab = false,
                isLoading = false,
                progress = 100,
                scrollHeight = 5000,
                clientHeight = 1000,
                isErrorPage = true,
            ),
        )
        assertFalse(
            BrowserChromePolicy.canAutoHideChrome(
                autoHideToolbar = true,
                isNewTab = false,
                isLoading = false,
                progress = 100,
                scrollHeight = 5000,
                clientHeight = 1000,
                isBlockedPage = true,
            ),
        )
    }

    @Test fun onlyScrollableRealPageWithAutoHideCanHide() {
        assertTrue(
            BrowserChromePolicy.canAutoHideChrome(
                autoHideToolbar = true,
                isNewTab = false,
                isLoading = false,
                progress = 100,
                scrollHeight = 1300,
                clientHeight = 1000,
            ),
        )
        assertFalse(
            BrowserChromePolicy.canAutoHideChrome(
                autoHideToolbar = false,
                isNewTab = false,
                isLoading = false,
                progress = 100,
                scrollHeight = 5000,
                clientHeight = 1000,
            ),
        )
        assertFalse(
            BrowserChromePolicy.canAutoHideChrome(
                autoHideToolbar = true,
                isNewTab = true,
                isLoading = false,
                progress = 100,
                scrollHeight = 5000,
                clientHeight = 1000,
            ),
        )
        assertFalse(
            BrowserChromePolicy.canAutoHideChrome(
                autoHideToolbar = true,
                isNewTab = false,
                isLoading = true,
                progress = 60,
                scrollHeight = 5000,
                clientHeight = 1000,
            ),
        )
    }

    @Test fun scrollDownHidesOnlyWhenAllowed() {
        val shown = ChromeVisibilityState(toolbarVisible = true)
        val hidden = ChromeVisibilityReducer.onScroll(
            state = shown,
            autoHideToolbar = true,
            scrollingDown = true,
            canHide = true,
        )
        assertFalse(hidden.toolbarVisible)
        val refused = ChromeVisibilityReducer.onScroll(
            state = shown,
            autoHideToolbar = true,
            scrollingDown = true,
            canHide = false,
        )
        assertTrue(refused.toolbarVisible)
        val up = ChromeVisibilityReducer.onScroll(
            state = hidden,
            autoHideToolbar = true,
            scrollingDown = false,
            canHide = true,
        )
        assertTrue(up.toolbarVisible)
    }

    @Test fun navigationAndErrorRestoreToolbar() {
        val hidden = ChromeVisibilityState(toolbarVisible = false, pageReady = true, scrollable = true)
        assertTrue(ChromeVisibilityReducer.onPageStarted(hidden).toolbarVisible)
        assertTrue(ChromeVisibilityReducer.onError(hidden).toolbarVisible)
        assertTrue(ChromeVisibilityReducer.onContentShrunk(hidden).toolbarVisible)

        val finishedShort = ChromeVisibilityReducer.onPageFinished(hidden, scrollable = false, blankOrError = false)
        assertTrue(finishedShort.toolbarVisible)

        val finishedBlank = ChromeVisibilityReducer.onPageFinished(hidden, scrollable = true, blankOrError = true)
        assertTrue(finishedBlank.toolbarVisible)

        val finishedTall = ChromeVisibilityReducer.onPageFinished(hidden, scrollable = true, blankOrError = false)
        assertFalse(finishedTall.toolbarVisible)
    }

    @Test fun backWhileHiddenRestoresToolbarAndExitsReadingMode() {
        val hidden = ChromeVisibilityState(toolbarVisible = false)
        assertEquals(true, ChromeVisibilityReducer.onBackWhileHidden(hidden).toolbarVisible)

        val reading = ChromeVisibilityState(toolbarVisible = false, readingMode = true)
        val afterBack = ChromeVisibilityReducer.onBackWhileHidden(reading)
        assertTrue(afterBack.toolbarVisible)
        assertFalse(afterBack.readingMode)
    }

    @Test fun restartAlwaysStartsWithToolbarVisible() {
        assertTrue(ChromeVisibilityState().toolbarVisible)
        assertEquals(ChromeVisibilityState(toolbarVisible = true), ChromeVisibilityReducer.restoreOnNavigation())
    }

    @Test fun blankPageDetectedOnlyForHttpPageWithAdblock() {
        assertTrue(
            BrowserChromePolicy.isBlankPage(
                url = "https://komik.test/chapter/1",
                textLength = 0,
                mediaCount = 0,
                isAdblockActive = true,
            ),
        )
        assertFalse(
            BrowserChromePolicy.isBlankPage(
                url = "about:blank",
                textLength = 0,
                mediaCount = 0,
                isAdblockActive = true,
            ),
        )
        assertFalse(
            BrowserChromePolicy.isBlankPage(
                url = "https://komik.test/chapter/1",
                textLength = 0,
                mediaCount = 0,
                isAdblockActive = false,
            ),
        )
        assertFalse(
            BrowserChromePolicy.isBlankPage(
                url = "https://komik.test/chapter/1",
                textLength = 10,
                mediaCount = 0,
                isAdblockActive = true,
            ),
        )
        assertFalse(
            BrowserChromePolicy.isBlankPage(
                url = "https://komik.test/chapter/1",
                textLength = 0,
                mediaCount = 2,
                isAdblockActive = true,
            ),
        )
    }
}
