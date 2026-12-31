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

    /**
     * Membangun script IIFE aman untuk menyuntikkan CSS kosmetik via
     * evaluateJavascript (bukan loadUrl("javascript:...") yang dapat menimpa
     * dokumen dengan nilai kembalian).
     */
    fun cosmeticInjectionScript(css: String): String {
        if (css.isBlank()) return ""
        val quoted = quoteJsString(css)
        return "(function(){try{var id='komik-browser-cosmetic-style';" +
            "var s=document.getElementById(id);if(!s){s=document.createElement('style');s.id=id;" +
            "(document.head||document.documentElement).appendChild(s);}s.textContent=$quoted;" +
            "}catch(e){}})();"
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

    private fun quoteJsString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '<' -> sb.append("\\u003c")
                '>' -> sb.append("\\u003e")
                '&' -> sb.append("\\u0026")
                '\u2028' -> sb.append("\\u2028")
                '\u2029' -> sb.append("\\u2029")
                else -> if (ch.code < 0x20) sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }

    companion object {
        val EMPTY_LIST: List<String> = emptyList()
        val EMPTY_STRING: String = ""

        private val DANGEROUS_SELECTORS = setOf("html", "body", ":root", "#app", "#root", "#__next", "#__nuxt")

        /**
         * Menyaring selector kosmetik berbahaya yang dapat menyembunyikan
         * seluruh dokumen atau modal captcha/login.
         */
        fun sanitizeSelectors(selectors: List<String>): List<String> =
            selectors.filter { raw ->
                val selector = raw.trim()
                if (selector.isEmpty()) return@filter false
                val lower = selector.lowercase()
                if (lower in DANGEROUS_SELECTORS) return@filter false
                if (lower.startsWith("html") || lower.startsWith("body") || lower.startsWith(":root")) return@filter false
                if (lower.contains("captcha") || lower.contains("login") || lower.contains("auth") ||
                    lower.contains("turnstile") || lower.contains("recaptcha") || lower.contains("gc-bubble")
                ) return@filter false
                if (selector.contains("</") || selector.contains("{") || selector.contains("}")) return@filter false
                true
            }
    }
}