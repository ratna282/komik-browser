package com.rafiramadhan.komikbrowser.util

import java.util.Locale

object LatencyFormatter {
    fun formatLatencyMs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        if (safe < 1000L) return "$safe ms"
        val hundredths = safe / 10L
        return String.format(Locale.US, "%d,%02d dtk", hundredths / 100L, hundredths % 100L)
    }
}
