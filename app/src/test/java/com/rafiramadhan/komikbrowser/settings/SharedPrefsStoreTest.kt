package com.rafiramadhan.komikbrowser.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharedPrefsStoreTest {
    @Test fun writesReadsAndRemovesValues() {
        val prefs = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("komik_browser_test", Context.MODE_PRIVATE)
        val store = SharedPrefsStore(prefs)

        assertNull(store.getString("k"))
        store.putString("k", "nilai")
        assertEquals("nilai", store.getString("k"))
        store.remove("k")
        assertNull(store.getString("k"))
    }
}
