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

    @Test fun autoStartBlockedWhileAnyBatchRunsOrWhenOff() {
        assertTrue(canStartAutoTranslation(autoTranslate = true, isLoading = false, imageBatchRunning = false))
        assertFalse(canStartAutoTranslation(autoTranslate = false, isLoading = false, imageBatchRunning = false))
        assertFalse(canStartAutoTranslation(autoTranslate = true, isLoading = true, imageBatchRunning = false))
        assertFalse(canStartAutoTranslation(autoTranslate = true, isLoading = false, imageBatchRunning = true))
    }
}
