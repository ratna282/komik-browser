package com.rafiramadhan.komikbrowser.translator

enum class PageLoadKind { STARTUP, NEW_TAB, NAVIGATION, RELOAD, BACK_FORWARD, SPA, TOGGLE_ON }

enum class AutoTranslateAction { NONE, COLLECT, RESET_AND_COLLECT }

data class DomMarkerState(val hasText: Boolean = false, val hasImage: Boolean = false)

/** Aturan murni pemicu auto-translate global (startup, tab, reload, bfcache, SPA, toggle). */
object AutoTranslateTriggers {
    const val SPA_DEBOUNCE_MS = 800L

    fun markersComplete(mode: PageTranslationMode, marker: DomMarkerState): Boolean = when (mode) {
        PageTranslationMode.TEXT -> marker.hasText
        PageTranslationMode.IMAGE -> marker.hasImage
        PageTranslationMode.ALL -> marker.hasText && marker.hasImage
    }

    fun action(
        kind: PageLoadKind,
        autoTranslate: Boolean,
        url: String?,
        restoredForCurrentLoad: Boolean,
        mode: PageTranslationMode,
        marker: DomMarkerState,
    ): AutoTranslateAction {
        if (!autoTranslate) return AutoTranslateAction.NONE
        if (!PageTranslationController.shouldAutoTranslate(url)) return AutoTranslateAction.NONE
        if (restoredForCurrentLoad && kind != PageLoadKind.RELOAD && kind != PageLoadKind.TOGGLE_ON) {
            return AutoTranslateAction.NONE
        }
        if (kind == PageLoadKind.RELOAD) return AutoTranslateAction.RESET_AND_COLLECT
        if (markersComplete(mode, marker)) return AutoTranslateAction.NONE
        return AutoTranslateAction.COLLECT
    }
}
