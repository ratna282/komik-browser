package com.rafiramadhan.komikbrowser.adblock

import java.net.URI

/**
 * Host dan path anti-bot/captcha yang tidak boleh diblokir oleh filter list,
 * built-in blocklist, maupun DoH. Pemblokiran manual eksplisit oleh pengguna
 * (aturan kustom) tetap dihormati oleh [AdblockDnsController].
 */
object AntiBotBypassHosts {
    /** Host yang selalu diizinkan (challenge, captcha, verifikasi manusia). */
    val bypassHosts: Set<String> = setOf(
        "challenges.cloudflare.com",
        "static.cloudflareinsights.com",
        "recaptcha.net",
        "www.recaptcha.net",
        "hcaptcha.com",
        "newassets.hcaptcha.com",
        "imgs.hcaptcha.com",
        "arkoselabs.com",
        "client-api.arkoselabs.com",
        "funcaptcha.com",
        "captcha-delivery.com",
        "ddos-guard.net",
        "geo.captcha-delivery.com",
    )

    /** Host login/auth yang popup/redirect-nya tidak boleh dicegat popup guard. */
    val authHosts: Set<String> = setOf(
        "accounts.google.com",
        "accounts.youtube.com",
        "login.microsoftonline.com",
        "login.live.com",
        "appleid.apple.com",
        "facebook.com",
        "m.facebook.com",
        "id.facebook.com",
    )

    private val challengePathMarkers = listOf(
        "/cdn-cgi/",
        "/recaptcha/",
        "/turnstile/",
        "/hcaptcha/",
        "/funcaptcha/",
        "/arkoselabs/",
    )

    fun isBypassedHost(host: String): Boolean {
        val normalized = normalize(host)
        if (normalized.isEmpty()) return false
        return bypassHosts.any { normalized == it || normalized.endsWith(".$it") }
    }

    fun isAuthHost(host: String): Boolean {
        val normalized = normalize(host)
        if (normalized.isEmpty()) return false
        return authHosts.any { normalized == it || normalized.endsWith(".$it") }
    }

    fun isAuthOrCaptchaHost(host: String): Boolean = isBypassedHost(host) || isAuthHost(host)

    fun isChallengeUrl(url: String): Boolean {
        val raw = url.trim()
        if (raw.isEmpty()) return false
        val lower = raw.lowercase()
        if (challengePathMarkers.any { lower.contains(it) }) return true
        val pathAndQuery = runCatching { URI(raw) }.getOrNull()?.let { uri ->
            val path = uri.rawPath.orEmpty()
            val query = uri.rawQuery.orEmpty()
            "$path?$query".lowercase()
        } ?: return false
        return challengePathMarkers.any { pathAndQuery.contains(it) }
    }

    fun isChallengeHost(host: String): Boolean = isBypassedHost(host)

    private fun normalize(host: String): String =
        host.trim().lowercase().removePrefix("[").substringBefore("]").trimEnd('.')
}
