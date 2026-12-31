package com.rafiramadhan.komikbrowser.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TranslatorAutoGuardsTest {
    @Test fun collectResultAcceptedOnlyOnSameTabAndUrl() {
        assertTrue(translatorCollectStillValid("tab1", "https://a.test/", "tab1", "https://a.test/"))
        assertFalse(translatorCollectStillValid("tab1", "https://a.test/", "tab2", "https://a.test/"))
        assertFalse(translatorCollectStillValid("tab1", "https://a.test/", "tab1", "https://b.test/"))
        assertFalse(translatorCollectStillValid(null, "https://a.test/", "tab1", "https://a.test/"))
        assertFalse(translatorCollectStillValid("tab1", null, "tab1", "https://a.test/"))
    }

    @Test fun sameTabUrlChangeResetsButTabSwitchDoesNot() {
        // Chapter berikutnya: tab sama, URL berubah -> reset + auto jalan lagi.
        assertTrue(
            shouldResetTranslationForNavigation(
                previousTabId = "tab1", previousUrl = "https://s.test/ch1",
                currentTabId = "tab1", currentUrl = "https://s.test/ch2",
                originTabId = "tab1",
            ),
        )
        // Tab popup iklan menjadi aktif: jangan batalkan proses di tab asal.
        assertFalse(
            shouldResetTranslationForNavigation(
                previousTabId = "tab1", previousUrl = "https://s.test/ch1",
                currentTabId = "tab-popup", currentUrl = "https://ads.test/",
                originTabId = "tab1",
            ),
        )
        // Reload / URL sama: tidak ada reset.
        assertFalse(
            shouldResetTranslationForNavigation(
                previousTabId = "tab1", previousUrl = "https://s.test/ch1",
                currentTabId = "tab1", currentUrl = "https://s.test/ch1",
                originTabId = "tab1",
            ),
        )
        // Navigasi di tab yang bukan asal terjemahan: abaikan.
        assertFalse(
            shouldResetTranslationForNavigation(
                previousTabId = "tab2", previousUrl = "https://s.test/a",
                currentTabId = "tab2", currentUrl = "https://s.test/b",
                originTabId = "tab1",
            ),
        )
        // Pertama kali (belum ada previous): tidak ada reset.
        assertFalse(
            shouldResetTranslationForNavigation(
                previousTabId = null, previousUrl = null,
                currentTabId = "tab1", currentUrl = "https://s.test/ch1",
                originTabId = "tab1",
            ),
        )
    }

    @Test fun translationsApplyOnlyOnOriginTab() {
        assertTrue(canApplyTranslationsOnTab(activeTabId = "tab1", originTabId = "tab1"))
        assertFalse(canApplyTranslationsOnTab(activeTabId = "tab-popup", originTabId = "tab1"))
        assertTrue(canApplyTranslationsOnTab(activeTabId = "tab1", originTabId = null))
    }

    @Test fun autoStartBlockedWhileAnyBatchRunsOrWhenOff() {
        assertTrue(canStartAutoTranslation(autoTranslate = true, isLoading = false, imageBatchRunning = false))
        assertFalse(canStartAutoTranslation(autoTranslate = false, isLoading = false, imageBatchRunning = false))
        assertFalse(canStartAutoTranslation(autoTranslate = true, isLoading = true, imageBatchRunning = false))
        assertFalse(canStartAutoTranslation(autoTranslate = true, isLoading = false, imageBatchRunning = true))
    }

    @Test fun startupNewTabAndSpaTriggerCollectWithoutOpenPanel() {
        val kinds = listOf(
            com.rafiramadhan.komikbrowser.translator.PageLoadKind.STARTUP,
            com.rafiramadhan.komikbrowser.translator.PageLoadKind.NEW_TAB,
            com.rafiramadhan.komikbrowser.translator.PageLoadKind.NAVIGATION,
            com.rafiramadhan.komikbrowser.translator.PageLoadKind.SPA,
            com.rafiramadhan.komikbrowser.translator.PageLoadKind.TOGGLE_ON,
        )
        kinds.forEach { kind ->
            assertEquals(
                kind.name,
                com.rafiramadhan.komikbrowser.translator.AutoTranslateAction.COLLECT,
                com.rafiramadhan.komikbrowser.translator.AutoTranslateTriggers.action(
                    kind = kind,
                    autoTranslate = true,
                    url = "https://komik.test/ch1",
                    restoredForCurrentLoad = false,
                    mode = com.rafiramadhan.komikbrowser.translator.PageTranslationMode.TEXT,
                    marker = com.rafiramadhan.komikbrowser.translator.DomMarkerState(),
                ),
            )
        }
        // txt:// lokal juga dipicu.
        assertEquals(
            com.rafiramadhan.komikbrowser.translator.AutoTranslateAction.COLLECT,
            com.rafiramadhan.komikbrowser.translator.AutoTranslateTriggers.action(
                kind = com.rafiramadhan.komikbrowser.translator.PageLoadKind.NEW_TAB,
                autoTranslate = true,
                url = "txt://lokal/tab1",
                restoredForCurrentLoad = false,
                mode = com.rafiramadhan.komikbrowser.translator.PageTranslationMode.TEXT,
                marker = com.rafiramadhan.komikbrowser.translator.DomMarkerState(),
            ),
        )
        // about:blank / internal tidak pernah dipicu.
        assertEquals(
            com.rafiramadhan.komikbrowser.translator.AutoTranslateAction.NONE,
            com.rafiramadhan.komikbrowser.translator.AutoTranslateTriggers.action(
                kind = com.rafiramadhan.komikbrowser.translator.PageLoadKind.NEW_TAB,
                autoTranslate = true,
                url = "about:blank",
                restoredForCurrentLoad = false,
                mode = com.rafiramadhan.komikbrowser.translator.PageTranslationMode.TEXT,
                marker = com.rafiramadhan.komikbrowser.translator.DomMarkerState(),
            ),
        )
    }

    @Test fun reloadForcesResetAndBfcacheWithMarkersSkips() {
        assertEquals(
            com.rafiramadhan.komikbrowser.translator.AutoTranslateAction.RESET_AND_COLLECT,
            com.rafiramadhan.komikbrowser.translator.AutoTranslateTriggers.action(
                kind = com.rafiramadhan.komikbrowser.translator.PageLoadKind.RELOAD,
                autoTranslate = true,
                url = "https://komik.test/ch1",
                restoredForCurrentLoad = true,
                mode = com.rafiramadhan.komikbrowser.translator.PageTranslationMode.TEXT,
                marker = com.rafiramadhan.komikbrowser.translator.DomMarkerState(hasText = true, hasImage = true),
            ),
        )
        // Back/Forward bfcache: penanda lengkap -> tidak diulang.
        assertEquals(
            com.rafiramadhan.komikbrowser.translator.AutoTranslateAction.NONE,
            com.rafiramadhan.komikbrowser.translator.AutoTranslateTriggers.action(
                kind = com.rafiramadhan.komikbrowser.translator.PageLoadKind.BACK_FORWARD,
                autoTranslate = true,
                url = "https://komik.test/ch1",
                restoredForCurrentLoad = false,
                mode = com.rafiramadhan.komikbrowser.translator.PageTranslationMode.IMAGE,
                marker = com.rafiramadhan.komikbrowser.translator.DomMarkerState(hasText = true, hasImage = true),
            ),
        )
        // Penanda hilang/tidak lengkap -> ulangi.
        assertEquals(
            com.rafiramadhan.komikbrowser.translator.AutoTranslateAction.COLLECT,
            com.rafiramadhan.komikbrowser.translator.AutoTranslateTriggers.action(
                kind = com.rafiramadhan.komikbrowser.translator.PageLoadKind.BACK_FORWARD,
                autoTranslate = true,
                url = "https://komik.test/ch1",
                restoredForCurrentLoad = false,
                mode = com.rafiramadhan.komikbrowser.translator.PageTranslationMode.ALL,
                marker = com.rafiramadhan.komikbrowser.translator.DomMarkerState(hasText = true, hasImage = false),
            ),
        )
    }

    @Test fun restoredRestoreHoldsOnlyCurrentLoadAndOffNeverTriggers() {
        assertEquals(
            com.rafiramadhan.komikbrowser.translator.AutoTranslateAction.NONE,
            com.rafiramadhan.komikbrowser.translator.AutoTranslateTriggers.action(
                kind = com.rafiramadhan.komikbrowser.translator.PageLoadKind.SPA,
                autoTranslate = true,
                url = "https://komik.test/ch1",
                restoredForCurrentLoad = true,
                mode = com.rafiramadhan.komikbrowser.translator.PageTranslationMode.TEXT,
                marker = com.rafiramadhan.komikbrowser.translator.DomMarkerState(),
            ),
        )
        assertEquals(
            com.rafiramadhan.komikbrowser.translator.AutoTranslateAction.NONE,
            com.rafiramadhan.komikbrowser.translator.AutoTranslateTriggers.action(
                kind = com.rafiramadhan.komikbrowser.translator.PageLoadKind.STARTUP,
                autoTranslate = false,
                url = "https://komik.test/ch1",
                restoredForCurrentLoad = false,
                mode = com.rafiramadhan.komikbrowser.translator.PageTranslationMode.TEXT,
                marker = com.rafiramadhan.komikbrowser.translator.DomMarkerState(),
            ),
        )
    }
}
