package com.rafiramadhan.komikbrowser.adblock

import com.rafiramadhan.komikbrowser.util.LatencyFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.net.URI

class AdblockDnsController(
    private val scope: CoroutineScope,
    private val storage: DnsAdblockStorage,
    private val resolver: DohDnsResolver = DohDnsResolver(OkHttpClient()),
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val aiBaseUrlProvider: () -> String = { "" },
    private val proxyHostProvider: () -> String = { "" },
    private val lookupFn: suspend (String, String) -> DohLookup = { url, host -> resolver.lookup(url, host) },
    private val cachedLookupFn: (String) -> DohLookup? = { host -> resolver.cached(host) },
    private val adTestLookupFn: suspend (String, String) -> DohLookup = { url, host -> resolver.testAdBlocking(url, host) },
) {
    private val firstLoadExecutor = java.util.concurrent.Executors.newFixedThreadPool(2) { r ->
        Thread(r, "adblock-first-load").apply { isDaemon = true }
    }
    private val firstLoadDispatcher = firstLoadExecutor.asCoroutineDispatcher()
    private val filterCache = FilterListCache(storage.store)
    @Volatile private var filterEngine: FilterRuleEngine? = null
    private val _state = MutableStateFlow(
        AdblockDnsState(
            config = storage.loadConfig(),
            whitelist = storage.whitelist(),
            blockedCount = storage.blockedCount(),
        ),
    )
    val state: StateFlow<AdblockDnsState> = _state.asStateFlow()
    val activityLog = AdblockActivityLog()
    private val _logVersion = MutableStateFlow(0)
    val logVersion: StateFlow<Int> = _logVersion.asStateFlow()

    fun clearActivityLog() {
        activityLog.clear()
        _logVersion.value += 1
    }

    fun recordActivity(
        pageHost: String?,
        requestHost: String,
        decision: ActivityDecision,
        source: ActivitySource,
    ) {
        activityLog.record(pageHost, requestHost, decision, source)
        _logVersion.value += 1
    }

    fun setSiteWhitelisted(host: String, whitelisted: Boolean) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return
        val current = storage.whitelist().toMutableList()
        val present = current.any { normalized == it || normalized.endsWith(".$it") }
        if (whitelisted && !present) current.add(normalized)
        if (!whitelisted && present) current.removeAll { normalized == it || normalized.endsWith(".$it") }
        storage.saveWhitelist(current)
        _state.update { it.copy(whitelist = current) }
    }

    private val pendingHosts = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val failedHosts = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private var testJob: Job? = null

    fun refreshFilterEngine() {
        filterEngine = null
    }

    fun updateFilterSettings(
        filterUrls: List<String>,
        customBlockRules: String,
        customAllowRules: String,
        autoUpdateFilters: Boolean,
    ): Boolean {
        val cleaned = filterUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val invalid = cleaned.any { url ->
            val parsed = url.toHttpUrlOrNull()
            parsed == null || parsed.scheme != "https"
        }
        if (invalid) {
            _state.update { it.copy(testMessage = "Filter list harus memakai URL HTTPS.", testOk = false) }
            return false
        }
        val next = storage.loadConfig().copy(
            filterUrls = cleaned,
            customBlockRules = customBlockRules,
            customAllowRules = customAllowRules,
            autoUpdateFilters = autoUpdateFilters,
        )
        storage.saveConfig(next)
        filterEngine = null
        _state.update { it.copy(config = next, testMessage = "Pengaturan filter disimpan.", testOk = true) }
        return true
    }

    private fun currentEngine(): FilterRuleEngine {
        filterEngine?.let { return it }
        val config = _state.value.config
        val builder = FilterRuleEngine.builder()
        builder.addFilterText(config.customBlockRules)
        builder.addFilterText(filterCache.combinedText(config.filterUrls))
        builder.addAllowText(config.customAllowRules)
        return builder.build().also { filterEngine = it }
    }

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

    fun testAdBlocking(rawUrl: String, adHost: String = DohDnsResolver.CANONICAL_AD_HOST) {
        val url = rawUrl.trim()
        val error = validateDohUrl(url)
        if (error != null) {
            _state.update { it.copy(testMessage = error, testOk = false) }
            return
        }
        _state.update { it.copy(isTesting = true, testMessage = null, testOk = false) }
        scope.launch {
            try {
                val result = adTestLookupFn(url, adHost)
                _state.update {
                    it.copy(
                        isTesting = false,
                        testOk = result.blocked,
                        testMessage = if (result.blocked) {
                            "Uji blokir iklan: berhasil ($adHost diblokir)."
                        } else {
                            "Uji blokir iklan: server DoH tidak memblokir $adHost."
                        },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isTesting = false,
                        testOk = false,
                        testMessage = "Uji blokir iklan gagal: ${e.message ?: "server tidak dapat dihubungi"}",
                    )
                }
            }
        }
    }

    fun clearDnsCache() {
        resolver.clearCache()
        failedHosts.clear()
        _state.update { it.copy(testMessage = "Cache DNS dihapus.", testOk = true) }
    }

    fun save(
        rawUrl: String,
        enabled: Boolean,
        strictMode: Boolean,
    ): Boolean {
        val url = rawUrl.trim()
        val error = validateDohUrl(url)
        if (error != null) {
            _state.update { it.copy(testMessage = error, testOk = false) }
            return false
        }
        failedHosts.clear()
        val previous = storage.loadConfig()
        val next = previous.copy(
            dohUrl = url,
            enabled = enabled,
            strictMode = strictMode,
        )
        storage.saveConfig(next)
        _state.update {
            it.copy(
                config = next,
                testMessage = "Pengaturan adblock disimpan.",
                testOk = true,
            )
        }
        return true
    }

    fun saveAndUse(rawUrl: String, strictMode: Boolean): Boolean =
        save(rawUrl, enabled = true, strictMode = strictMode)

    /** Mengaktifkan/mematikan Blokir Iklan & Pelacak tanpa mengubah DNS Aman. */
    fun setAdblockEnabled(enabled: Boolean) {
        updateConfig { it.copy(adblockEnabled = enabled) }
        filterEngine = null
    }

    /** Mengaktifkan/mematikan DNS Aman (DoH) tanpa mengubah Blokir Iklan & Pelacak. */
    fun setDohEnabled(enabled: Boolean): Boolean = setEnabled(enabled)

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
        val proxyHost = proxyHostProvider().trim().lowercase().trimEnd('.')
        if (proxyHost.isNotEmpty() && normalized == proxyHost) return true
        return false
    }

    fun setTrackerBlockingMode(mode: TrackerBlockingMode) {
        updateConfig { it.copy(trackerBlockingMode = mode) }
    }

    fun setCosmeticHidingEnabled(enabled: Boolean) {
        updateConfig { it.copy(cosmeticHidingEnabled = enabled) }
    }

    fun setInternalDnsEnabled(enabled: Boolean) {
        updateConfig { it.copy(internalDnsEnabled = enabled) }
    }

    fun setPopupGuardEnabled(enabled: Boolean) {
        updateConfig { it.copy(popupGuardEnabled = enabled) }
    }

    fun setBlockFirstLoad3p(enabled: Boolean) {
        updateConfig { it.copy(blockFirstLoad3p = enabled) }
    }

    private fun updateConfig(transform: (AdblockConfig) -> AdblockConfig) {
        val next = transform(storage.loadConfig())
        storage.saveConfig(next)
        _state.update { it.copy(config = next) }
    }

    /**
     * Anti-Lolos Pertama: tunggu resolusi DoH untuk host third-party maksimal
     * [timeoutMs] (500-800 ms) di thread pool terpisah berkonkurensi 2.
     * Mengembalikan true hanya jika host terbukti diblokir DNS Adblock.
     */
    fun awaitFirstLoadBlock(
        url: String,
        pageHost: String?,
        resourceHint: String? = null,
        timeoutMs: Long = 600L,
    ): Boolean {
        val config = _state.value.config
        if (!config.enabled || !config.blockFirstLoad3p) return false
        val host = runCatching { URI(url.trim()).host }.getOrNull()?.let(::normalizeHost) ?: return false
        if (host.isEmpty() || isBypassedHost(host) || isWhitelisted(host)) return false
        if (AntiBotBypassHosts.isBypassedHost(host) || AntiBotBypassHosts.isAuthHost(host) || AntiBotBypassHosts.isChallengeUrl(url)) return false
        if (pageHost != null && isWhitelisted(pageHost)) return false
        if (pageHost != null && !FilterRuleEngine.isThirdParty(host, normalizeHost(pageHost))) return false
        cachedLookupFn(host)?.let { return it.blocked }
        warmHost(host)
        val resolved = runBlocking(firstLoadDispatcher) {
            withTimeoutOrNull(timeoutMs.coerceIn(100L, 800L)) {
                lookupFn(config.dohUrl, host)
            }
        }
        return resolved?.blocked == true
    }

    fun close() {
        firstLoadExecutor.shutdownNow()
    }

    fun isHostBlocked(host: String, pageHost: String? = null): Boolean =
        isRequestBlocked("https://${normalizeHost(host)}/", pageHost)

    fun isRequestBlocked(url: String, pageHost: String? = null, resourceHint: String? = null): Boolean {
        val host = runCatching { URI(url.trim()).host }.getOrNull()?.let(::normalizeHost) ?: return false
        if (host.isEmpty()) return false
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "::") return false
        if (isWhitelisted(host) || (pageHost != null && isWhitelisted(pageHost))) {
            recordActivity(pageHost, host, ActivityDecision.ALLOWED, ActivitySource.WHITELIST)
            return false
        }
        if (isBypassedHost(host)) return false

        val config = _state.value.config
        val adblockOn = config.adblockEnabled
        // Host/path anti-bot & captcha selalu diizinkan sebelum filter, built-in,
        // maupun DoH - kecuali pengguna memblokirnya manual lewat aturan kustom.
        val antiBotHost = AntiBotBypassHosts.isBypassedHost(host) || AntiBotBypassHosts.isAuthHost(host)
        val antiBotPath = AntiBotBypassHosts.isChallengeUrl(url)
        if ((antiBotHost || antiBotPath) && !(adblockOn && matchesCustomRules(host, config.customBlockRules))) {
            recordActivity(pageHost, host, ActivityDecision.BYPASS, ActivitySource.WHITELIST)
            return false
        }

        if (adblockOn) {
            val engine = currentEngine()
            val thirdParty = pageHost?.let { FilterRuleEngine.isThirdParty(host, it) }
            if (engine.ruleCount > 0) {
                if (engine.isException(url, pageHost, thirdParty)) {
                    recordActivity(pageHost, host, ActivityDecision.ALLOWED, ActivitySource.FILTER_LIST)
                    return false
                }
                if (engine.isBlocked(url, pageHost, thirdParty)) {
                    val source = if (matchesCustomRules(host, config.customBlockRules)) {
                        ActivitySource.CUSTOM
                    } else {
                        ActivitySource.FILTER_LIST
                    }
                    recordActivity(pageHost, host, ActivityDecision.BLOCKED, source)
                    return true
                }
            }

            if (BuiltInBlocklist.isBlockedHost(host, config.trackerBlockingMode, pageHost)) {
                recordActivity(pageHost, host, ActivityDecision.BLOCKED, ActivitySource.BUILT_IN)
                return true
            }
        }
        if (!config.enabled) return false
        cachedLookupFn(host)?.let {
            recordActivity(
                pageHost,
                host,
                if (it.blocked) ActivityDecision.BLOCKED else ActivityDecision.ALLOWED,
                ActivitySource.DNS,
            )
            return it.blocked
        }
        if (config.strictMode && host in failedHosts) {
            recordActivity(pageHost, host, ActivityDecision.BLOCKED, ActivitySource.DNS)
            return true
        }
        warmHost(host)
        return false
    }

    private fun matchesCustomRules(host: String, rules: String): Boolean {
        if (rules.isBlank()) return false
        return rules.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("!") && !it.startsWith("#") }
            .any { line ->
                val cleaned = line.removePrefix("||").removePrefix("|").removePrefix("@@")
                    .substringBefore('^').substringBefore('$').substringBefore('/')
                    .trim('*', '.')
                    .lowercase()
                cleaned.isNotEmpty() && (host == cleaned || host.endsWith(".$cleaned") || host.contains(cleaned))
            }
    }

    private fun warmHost(normalizedHost: String) {
        if (cachedLookupFn(normalizedHost) != null) return
        if (!pendingHosts.add(normalizedHost)) return
        scope.launch {
            try {
                resolveHost(normalizedHost)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // resolveHost already records failures; warm-up must never crash callers.
            } finally {
                pendingHosts.remove(normalizedHost)
            }
        }
    }

    fun onRequestBlocked() {
        val next = storage.blockedCount() + 1
        storage.saveBlockedCount(next)
        _state.update { it.copy(blockedCount = next) }
    }

    /** Sumber keputusan blokir terakhir untuk host tertentu (untuk halaman blokir). */
    fun lastBlockSource(host: String): ActivitySource? {
        val normalized = normalizeHost(host)
        return activityLog.all()
            .firstOrNull { it.requestHost == normalized && it.decision == ActivityDecision.BLOCKED }
            ?.source
    }

    /** Selector kosmetik dari aturan filter list (## / #@#) untuk halaman. */
    fun cosmeticSelectors(pageHost: String?): List<String> {
        val config = _state.value.config
        if (!config.adblockEnabled || !config.cosmeticHidingEnabled) return emptyList()
        return currentEngine().hiddenSelectors(pageHost)
    }

    suspend fun resolveHost(host: String): DohLookup? {
        val config = _state.value.config
        if (!config.enabled) return null
        val normalized = normalizeHost(host)
        if (normalized.isEmpty() || isBypassedHost(normalized) || isWhitelisted(normalized)) return null
        return try {
            val result = lookupFn(config.dohUrl, normalized)
            failedHosts.remove(normalized)
            _state.update { it.copy(dnsHealthy = true) }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (config.strictMode) {
                failedHosts += normalized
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

    fun shouldBlockSync(host: String, pageHost: String? = null): Boolean = isHostBlocked(host, pageHost)

    private fun normalizeHost(host: String): String {
        val trimmed = host.trim().lowercase().removePrefix("[").substringBefore("]")
        return trimmed.trimEnd('.')
    }
}
