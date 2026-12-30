package com.rafiramadhan.komikbrowser.adblock

import com.rafiramadhan.komikbrowser.util.LatencyFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.net.URI

class AdblockDnsController(
    private val scope: CoroutineScope,
    private val storage: DnsAdblockStorage,
    private val resolver: DohDnsResolver = DohDnsResolver(OkHttpClient()),
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val aiBaseUrlProvider: () -> String = { "" },
    private val fetchList: suspend (String) -> String = { throw AdblockException("Gagal mengambil daftar filter.") },
    private val lookupFn: suspend (String, String) -> DohLookup = { url, host -> resolver.lookup(url, host) },
    private val cachedLookupFn: (String) -> DohLookup? = { host -> resolver.cached(host) },
) {
    private val _state = MutableStateFlow(
        AdblockDnsState(
            config = storage.loadConfig(),
            whitelist = storage.whitelist(),
            blockedCount = storage.blockedCount(),
        ),
    )
    val state: StateFlow<AdblockDnsState> = _state.asStateFlow()

    @Volatile
    private var compiledText: String? = null

    @Volatile
    private var compiledRules: UblockRules = UblockRules()

    private var testJob: Job? = null

    fun refresh() {
        _state.value = AdblockDnsState(
            config = storage.loadConfig(),
            whitelist = storage.whitelist(),
            blockedCount = storage.blockedCount(),
            isTesting = _state.value.isTesting,
            testMessage = _state.value.testMessage,
            testOk = _state.value.testOk,
            dnsHealthy = _state.value.dnsHealthy,
        )
        invalidateRules()
    }

    private fun invalidateRules() {
        compiledText = null
    }

    private fun rulesFor(text: String): UblockRules {
        if (compiledText != text) {
            compiledRules = UblockFilterMatcher.compile(text)
            compiledText = text
        }
        return compiledRules
    }

    fun validateDohUrl(raw: String): String? {
        val url = raw.trim()
        if (url.isEmpty()) return "URL DoH wajib diisi."
        val lower = url.lowercase()
        if (lower.startsWith("tls://") || lower.startsWith("dot://")) {
            return "DNS-over-TLS (tls://) belum didukung. Gunakan URL DoH HTTPS (https://...)."
        }
        if (lower.startsWith("udp://") || lower.startsWith("quic://") || lower.startsWith("tcp://")) {
            return "DNS UDP/TCP biasa tidak didukung. Gunakan URL DoH HTTPS (https://...)."
        }
        if (!lower.startsWith("https://")) {
            return "Hanya DoH HTTPS yang didukung. Contoh: https://dns.google/dns-query"
        }
        val uri = runCatching { URI(url) }.getOrNull() ?: return "URL DoH tidak valid."
        val host = uri.host ?: return "URL DoH tidak valid."
        if (isIpLiteral(host)) return "DoH harus memakai nama host (bukan alamat IP)."
        if (host.equals("localhost", ignoreCase = true)) return "DoH harus memakai nama host publik."
        return null
    }

    private fun isIpLiteral(host: String): Boolean {
        if (host.startsWith("[") || host.contains(':')) return true
        val parts = host.split('.')
        return parts.size == 4 && parts.all { part -> part.isNotEmpty() && part.all { it.isDigit() } && (part.toIntOrNull() ?: 256) in 0..255 }
    }

    fun testDns(rawUrl: String) {
        val url = rawUrl.trim()
        val error = validateDohUrl(url)
        testJob?.cancel()
        if (error != null) {
            _state.update { it.copy(isTesting = false, testMessage = error, testOk = false) }
            return
        }
        _state.update { it.copy(isTesting = true, testMessage = null, testOk = false) }
        testJob = scope.launch {
            val start = clockMs()
            try {
                lookupFn(url, "example.com")
                val elapsed = (clockMs() - start).coerceAtLeast(0L)
                _state.update {
                    it.copy(
                        isTesting = false,
                        testOk = true,
                        testMessage = "DNS terhubung (${LatencyFormatter.formatLatencyMs(elapsed)}).",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val elapsed = (clockMs() - start).coerceAtLeast(0L)
                _state.update {
                    it.copy(
                        isTesting = false,
                        testOk = false,
                        testMessage = "${e.message ?: "Gagal menghubungi server DNS."} (${LatencyFormatter.formatLatencyMs(elapsed)})",
                    )
                }
            }
        }
    }

    fun save(
        rawUrl: String,
        filterText: String,
        enabled: Boolean,
        strictMode: Boolean,
    ): Boolean {
        val url = rawUrl.trim()
        val error = validateDohUrl(url)
        if (error != null) {
            _state.update { it.copy(testMessage = error, testOk = false) }
            return false
        }
        val previous = storage.loadConfig()
        val next = previous.copy(
            dohUrl = url,
            filterText = filterText,
            enabled = enabled,
            strictMode = strictMode,
        )
        storage.saveConfig(next)
        invalidateRules()
        _state.update {
            it.copy(
                config = next,
                testMessage = "Pengaturan adblock disimpan.",
                testOk = true,
            )
        }
        return true
    }

    fun saveAndUse(rawUrl: String, filterText: String, strictMode: Boolean): Boolean =
        save(rawUrl, filterText, enabled = true, strictMode = strictMode)

    fun setEnabled(enabled: Boolean): Boolean {
        val current = storage.loadConfig()
        if (enabled) {
            val error = validateDohUrl(current.dohUrl)
            if (error != null) {
                _state.update { it.copy(testMessage = error, testOk = false) }
                return false
            }
        }
        val next = current.copy(enabled = enabled)
        storage.saveConfig(next)
        _state.update { it.copy(config = next) }
        return true
    }

    fun setStrictMode(strict: Boolean) {
        val current = storage.loadConfig()
        val next = current.copy(strictMode = strict)
        storage.saveConfig(next)
        _state.update { it.copy(config = next, dnsHealthy = if (strict) it.dnsHealthy else true) }
    }

    fun updateFilters(url: String) {
        val target = url.trim()
        if (!target.startsWith("https://") && !target.startsWith("http://")) {
            _state.update { it.copy(testMessage = "URL daftar filter harus http:// atau https://.", testOk = false) }
            return
        }
        scope.launch {
            try {
                val text = fetchList(target)
                val lines = text.lines().count { it.isNotBlank() }
                val next = storage.loadConfig().let { config ->
                    config.copy(
                        filterText = text,
                        filterUrls = (listOf(target) + config.filterUrls.filterNot { it == target }).take(10),
                    )
                }
                storage.saveConfig(next)
                invalidateRules()
                _state.update {
                    it.copy(
                        config = next,
                        testMessage = "Daftar filter diperbarui ($lines baris).",
                        testOk = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(testMessage = e.message ?: "Gagal mengambil daftar filter.", testOk = false)
                }
            }
        }
    }

    fun isWhitelisted(host: String): Boolean {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return false
        val list = _state.value.whitelist
        return list.any { normalized == it || normalized.endsWith(".$it") }
    }

    fun toggleSiteWhitelist(host: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return
        val current = storage.whitelist().toMutableList()
        val index = current.indexOfFirst { normalized == it || normalized.endsWith(".$it") }
        if (index >= 0) current.removeAt(index) else current.add(normalized)
        storage.saveWhitelist(current)
        _state.update { it.copy(whitelist = current) }
    }

    fun isBypassedHost(host: String): Boolean {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return true
        if (normalized == "localhost" || normalized == "127.0.0.1" || normalized == "::1" || normalized == "::") return true
        val dohHost = runCatching { URI(storage.loadConfig().dohUrl).host }.getOrNull()?.lowercase()
        if (!dohHost.isNullOrBlank() && normalized == dohHost) return true
        val aiHost = runCatching { URI(aiBaseUrlProvider().trim()).host }.getOrNull()?.lowercase()
        if (!aiHost.isNullOrBlank() && normalized == aiHost) return true
        return false
    }

    fun isHostBlocked(host: String, pageHost: String? = null): Boolean {
        val config = _state.value.config
        if (!config.enabled) return false
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return false
        if (normalized == "localhost" || normalized == "127.0.0.1" || normalized == "::1") return false
        if (pageHost != null && isWhitelisted(pageHost)) return false
        if (isWhitelisted(normalized) || isBypassedHost(normalized)) return false
        return UblockFilterMatcher.matches(rulesFor(config.filterText), normalized)
    }

    fun onRequestBlocked() {
        val next = storage.blockedCount() + 1
        storage.saveBlockedCount(next)
        _state.update { it.copy(blockedCount = next) }
    }

    suspend fun resolveHost(host: String): DohLookup? {
        val config = _state.value.config
        if (!config.enabled) return null
        val normalized = normalizeHost(host)
        if (normalized.isEmpty() || isBypassedHost(normalized) || isWhitelisted(normalized)) return null
        return try {
            val result = lookupFn(config.dohUrl, normalized)
            _state.update { it.copy(dnsHealthy = true) }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (config.strictMode) {
                DohLookup(blocked = true, addresses = emptyList(), ttlSeconds = 0)
            } else {
                _state.update {
                    it.copy(
                        dnsHealthy = false,
                        testMessage = "DNS Adblock gagal: ${e.message ?: "server tidak dapat dihubungi"}",
                    )
                }
                DohLookup(blocked = false, addresses = emptyList(), ttlSeconds = 0)
            }
        }
    }

    fun shouldBlockSync(host: String, pageHost: String? = null): Boolean {
        if (isHostBlocked(host, pageHost)) return true
        val config = _state.value.config
        if (!config.enabled) return false
        val normalized = normalizeHost(host)
        if (normalized.isEmpty() || isBypassedHost(normalized)) return false
        if (pageHost != null && isWhitelisted(pageHost)) return false
        if (isWhitelisted(normalized)) return false
        return cachedLookupFn(normalized)?.blocked == true
    }

    private fun normalizeHost(host: String): String {
        val trimmed = host.trim().lowercase().removePrefix("[").substringBefore("]")
        return trimmed.trimEnd('.')
    }
}
