package com.rafiramadhan.komikbrowser.ui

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
}
