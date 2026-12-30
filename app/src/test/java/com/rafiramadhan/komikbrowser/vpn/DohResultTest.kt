package com.rafiramadhan.komikbrowser.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DohResultTest {
    @Test fun parsesOkResult() {
        assertEquals(DohResult.Ok(42L), DohResultParser.parse("{\"ok\":true,\"rttMs\":42}"))
        assertEquals(DohResult.Ok(0L), DohResultParser.parse("{\"ok\":true,\"rttMs\":0}"))
    }

    @Test fun parsesErrorResult() {
        assertEquals(DohResult.Error("ditolak"), DohResultParser.parse("{\"ok\":false,\"error\":\"ditolak\"}"))
    }

    @Test fun brokenOrIncompleteStringsBecomeGenericError() {
        val broken = DohResultParser.parse("bukan json")
        assertTrue(broken is DohResult.Error)
        assertTrue((broken as DohResult.Error).message.isNotBlank())

        val missingRtt = DohResultParser.parse("{\"ok\":true}")
        assertTrue(missingRtt is DohResult.Error)

        val missingMessage = DohResultParser.parse("{\"ok\":false}")
        assertTrue(missingMessage is DohResult.Error)
        assertTrue((missingMessage as DohResult.Error).message.isNotBlank())
    }
}
