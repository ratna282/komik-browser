package com.rafiramadhan.komikbrowser.adblock

import java.net.URI

/**
 * Cosmetic CSS hiding dan JS anti-popup/redirect guard.
 *
 * - Cosmetic CSS: menyembunyikan elemen iklan melalui CSS selectors
 *   (#@# selector syntax, domain-specific rules).
 * - JS Anti-popup: mencegah window.open tanpa user gesture.
 * - Redirect guard: mencegah redirect lintas domain yang mencurigakan
 *   dengan snackbar "Izinkan sekali".
 */
class AdblockScripts(private val cosmeticHidingEnabled: Boolean = false) {

    /** Menghasilkan CSS hiding list untuk domain tertentu. */
    fun hiddenSelectors(pageHost: String?): List<String> {
        if (!cosmeticHidingEnabled) return emptyList()

        val host = pageHost?.trim()?.lowercase()?.trimEnd('.') ?: ""
        val selectors = mutableListOf<String>()

        // Global rule always included when enabled
        selectors += "#@#.komik-browser-ad-overlay"
        selectors += "#@#.komik-browser-popup-guard"

        if (host.isNotEmpty()) {
            // Domain-specific hiding - matches exact domain or subdomain
            selectors += "#@#." + host + "-ad"
            selectors += "#@#." + host + "-popup"
        }

        return selectors.distinct()
    }

    /** Membangun CSS kosmetik sebagai string untuk disisipkan ke WebView. */
    fun cosmeticCssString(pageHost: String?): String {
        if (!cosmeticHidingEnabled) return ""

        val host = pageHost?.trim()?.lowercase()?.trimEnd('.') ?: ""
        val parts = mutableListOf<String>()

        // Global overlay
        parts.add("#komik-browser-ad-overlay { display: none !important; }")
        // Global popup guard
        parts.add("#komik-browser-popup-guard { display: none !important; position: fixed; inset: 0; background: rgba(0,0,0,0.5); z-index: 9999; }")

        if (host.isNotEmpty()) {
            parts.add("." + host.replace(".", "\\.") + "-ad { display: none !important; }")
            parts.add("." + host.replace(".", "\\.") + "-popup { display: none !important; }")
        }

        return parts.joinToString("\n")
    }

    /** Mendeteksi apakah request adalah popup window.open tanpa user gesture. */
    fun isPotentialPopup(url: String, hasUserGesture: Boolean): Boolean {
        if (hasUserGesture) return false

        val parsed = runCatching { URI(url) }.getOrNull() ?: return false
        // window.open dengan target yang tidak blank dan scheme http/https biasanya popup
        return parsed.scheme == "http" || parsed.scheme == "https"
    }

    /** Mendeteksi apakah ini redirect lintas domain yang mencurigakan. */
    fun isSuspiciousRedirect(
        originalUrl: String,
        newUrl: String,
        originalHost: String?,
        newHost: String?,
        hasUserGesture: Boolean
    ): Boolean {
        // Bypass jika ada user gesture
        if (hasUserGesture) return false

        // Bypass jika sama domain (bukan cross-domain)
        if (originalHost?.equals(newHost, ignoreCase = true) == true) return false

        // Bypass jika newHost kosong atau localhost
        if (newHost?.isEmpty() == true || newHost == "localhost" || newHost == "127.0.0.1") return false

        // Tandai sebagai suspicious redirect
        return true
    }

    /** Membangun snackbar message untuk suspicious redirect. */
    fun suspicousRedirectSnackbar(): String = "Izinkan sekali"

    companion object {
        val EMPTY_LIST: List<String> = emptyList()
        val EMPTY_STRING: String = ""
    }
}