package com.rafiramadhan.komikbrowser.browser

object PopupPolicy {
    fun shouldOpenWindow(isUserGesture: Boolean): Boolean = isUserGesture
}

data class BackInputs(
    val fullscreen: Boolean = false,
    val overlayOpen: Boolean = false,
    val omniboxEditing: Boolean = false,
    val findBarOpen: Boolean = false,
    val tabSwitcherOpen: Boolean = false,
    val translatorPanelOpen: Boolean = false,
    val webViewCanGoBack: Boolean = false,
    val hasOpenerTab: Boolean = false,
)

enum class BackAction {
    EXIT_FULLSCREEN,
    CLOSE_OVERLAY,
    CLEAR_OMNIBOX,
    CLOSE_FIND_BAR,
    CLOSE_TAB_SWITCHER,
    CLOSE_TRANSLATOR,
    WEBVIEW_BACK,
    CLOSE_CHILD_TAB,
    SYSTEM,
}

object BackActionResolver {
    fun resolve(input: BackInputs): BackAction = when {
        input.fullscreen -> BackAction.EXIT_FULLSCREEN
        input.overlayOpen -> BackAction.CLOSE_OVERLAY
        input.omniboxEditing -> BackAction.CLEAR_OMNIBOX
        input.findBarOpen -> BackAction.CLOSE_FIND_BAR
        input.tabSwitcherOpen -> BackAction.CLOSE_TAB_SWITCHER
        input.translatorPanelOpen -> BackAction.CLOSE_TRANSLATOR
        input.webViewCanGoBack -> BackAction.WEBVIEW_BACK
        input.hasOpenerTab -> BackAction.CLOSE_CHILD_TAB
        else -> BackAction.SYSTEM
    }

    fun isHandled(input: BackInputs): Boolean = resolve(input) != BackAction.SYSTEM
}
