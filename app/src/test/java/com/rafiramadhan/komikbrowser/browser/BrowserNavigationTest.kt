package com.rafiramadhan.komikbrowser.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserNavigationTest {
    @Test fun popupOnlyAllowedWithUserGesture() {
        assertTrue(PopupPolicy.shouldOpenWindow(isUserGesture = true))
        assertFalse(PopupPolicy.shouldOpenWindow(isUserGesture = false))
    }

    @Test fun backFollowsPriorityOrder() {
        val everything = BackInputs(
            fullscreen = true,
            overlayOpen = true,
            omniboxEditing = true,
            findBarOpen = true,
            tabSwitcherOpen = true,
            translatorPanelOpen = true,
            webViewCanGoBack = true,
            hasOpenerTab = true,
        )
        assertEquals(BackAction.EXIT_FULLSCREEN, BackActionResolver.resolve(everything))
        assertEquals(BackAction.CLOSE_OVERLAY, BackActionResolver.resolve(everything.copy(fullscreen = false)))
        assertEquals(
            BackAction.CLEAR_OMNIBOX,
            BackActionResolver.resolve(everything.copy(fullscreen = false, overlayOpen = false)),
        )
        assertEquals(
            BackAction.CLOSE_FIND_BAR,
            BackActionResolver.resolve(everything.copy(fullscreen = false, overlayOpen = false, omniboxEditing = false)),
        )
        assertEquals(
            BackAction.CLOSE_TAB_SWITCHER,
            BackActionResolver.resolve(
                everything.copy(fullscreen = false, overlayOpen = false, omniboxEditing = false, findBarOpen = false),
            ),
        )
        assertEquals(
            BackAction.CLOSE_TRANSLATOR,
            BackActionResolver.resolve(
                everything.copy(
                    fullscreen = false,
                    overlayOpen = false,
                    omniboxEditing = false,
                    findBarOpen = false,
                    tabSwitcherOpen = false,
                ),
            ),
        )
        assertEquals(
            BackAction.WEBVIEW_BACK,
            BackActionResolver.resolve(
                everything.copy(
                    fullscreen = false,
                    overlayOpen = false,
                    omniboxEditing = false,
                    findBarOpen = false,
                    tabSwitcherOpen = false,
                    translatorPanelOpen = false,
                ),
            ),
        )
        assertEquals(
            BackAction.CLOSE_CHILD_TAB,
            BackActionResolver.resolve(
                everything.copy(
                    fullscreen = false,
                    overlayOpen = false,
                    omniboxEditing = false,
                    findBarOpen = false,
                    tabSwitcherOpen = false,
                    translatorPanelOpen = false,
                    webViewCanGoBack = false,
                ),
            ),
        )
        assertEquals(BackAction.SYSTEM, BackActionResolver.resolve(BackInputs()))
        assertFalse(BackActionResolver.isHandled(BackInputs()))
        assertTrue(BackActionResolver.isHandled(BackInputs(translatorPanelOpen = true)))
    }
}
