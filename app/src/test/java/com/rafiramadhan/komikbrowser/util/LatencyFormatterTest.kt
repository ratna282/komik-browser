package com.rafiramadhan.komikbrowser.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class LatencyFormatterTest {
    @Test fun formatsMillisecondsBelowOneSecond() {
        assertEquals("0 ms", LatencyFormatter.formatLatencyMs(0))
        assertEquals("342 ms", LatencyFormatter.formatLatencyMs(342))
        assertEquals("999 ms", LatencyFormatter.formatLatencyMs(999))
    }

    @Test fun formatsSecondsWithCommaDecimalAndThreadLocaleIndependent() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("1,00 dtk", LatencyFormatter.formatLatencyMs(1000))
            assertEquals("1,25 dtk", LatencyFormatter.formatLatencyMs(1250))
            assertEquals("12,34 dtk", LatencyFormatter.formatLatencyMs(12_344))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun negativeValuesAreClampedToZero() {
        assertEquals("0 ms", LatencyFormatter.formatLatencyMs(-5))
    }
}
