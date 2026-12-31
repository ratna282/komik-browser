package com.rafiramadhan.komikbrowser.adblock

import java.net.URI

/**
 * Parses Adblock-style filter lists, hosts files and custom rules, then matches
 * them without touching the network. Domain rules are stored in hash sets and
 * matched against the host suffixes, so tens of thousands of rules stay cheap.
 */
class FilterRuleEngine private constructor(
    private val blockDomainsAny: Set<String>,
    private val blockDomainsThirdParty: Set<String>,
    private val blockDomainsFirstParty: Set<String>,
    private val blockPaths: List<PathRule>,
    private val blockWildcards: List<WildcardRule>,
    private val blockSubstrings: List<SubstringRule>,
    private val allowDomainsAny: Set<String>,
    private val allowDomainsThirdParty: Set<String>,
    private val allowDomainsFirstParty: Set<String>,
    private val allowPaths: List<PathRule>,
    private val allowWildcards: List<WildcardRule>,
    private val allowSubstrings: List<SubstringRule>,
    private val cosmeticHideGlobal: Set<String>,
    private val cosmeticHideRules: List<CosmeticRule>,
    private val cosmeticAllowGlobal: Set<String>,
    private val cosmeticAllowRules: List<CosmeticRule>,
) {
    val ruleCount: Int
        get() = blockDomainsAny.size + blockDomainsThirdParty.size + blockDomainsFirstParty.size +
            blockPaths.size + blockWildcards.size + blockSubstrings.size +
            allowDomainsAny.size + allowDomainsThirdParty.size + allowDomainsFirstParty.size +
            allowPaths.size + allowWildcards.size + allowSubstrings.size +
            cosmeticHideGlobal.size + cosmeticHideRules.size + cosmeticAllowGlobal.size + cosmeticAllowRules.size

    fun isBlocked(url: String, pageHost: String? = null, thirdParty: Boolean? = null): Boolean {
        val parsed = parseUrl(url) ?: return false
        val isThirdParty = thirdParty ?: if (pageHost != null) isThirdParty(parsed.host, pageHost) else false
        if (matchesAny(parsed, isThirdParty, allowDomainsAny, allowDomainsThirdParty, allowDomainsFirstParty, allowPaths, allowWildcards, allowSubstrings)) {
            return false
        }
        return matchesAny(parsed, isThirdParty, blockDomainsAny, blockDomainsThirdParty, blockDomainsFirstParty, blockPaths, blockWildcards, blockSubstrings)
    }

    fun isException(url: String, pageHost: String? = null, thirdParty: Boolean? = null): Boolean {
        val parsed = parseUrl(url) ?: return false
        val isThirdParty = thirdParty ?: if (pageHost != null) isThirdParty(parsed.host, pageHost) else false
        return matchesAny(parsed, isThirdParty, allowDomainsAny, allowDomainsThirdParty, allowDomainsFirstParty, allowPaths, allowWildcards, allowSubstrings)
    }

    fun hiddenSelectors(pageHost: String?): List<String> {
        val host = pageHost?.trim()?.lowercase()?.trimEnd('.') ?: ""
        val selectors = LinkedHashSet<String>()
        selectors += cosmeticHideGlobal
        if (host.isNotEmpty()) {
            cosmeticHideRules.forEach { rule ->
                if (rule.matches(host)) selectors += rule.selector
            }
        }
        selectors -= cosmeticAllowGlobal
        if (host.isNotEmpty()) {
            cosmeticAllowRules.forEach { rule ->
                if (rule.matches(host)) selectors -= rule.selector
            }
        }
        return selectors.toList()
    }

    fun cosmeticCss(pageHost: String?): String = buildString {
        hiddenSelectors(pageHost).forEach { selector ->
            append(selector).append(" { display: none !important; }\n")
        }
    }

    private fun matchesAny(
        parsed: ParsedUrl,
        thirdParty: Boolean,
        domainsAny: Set<String>,
        domainsThirdParty: Set<String>,
        domainsFirstParty: Set<String>,
        paths: List<PathRule>,
        wildcards: List<WildcardRule>,
        substrings: List<SubstringRule>,
    ): Boolean {
        if (matchesDomainSet(parsed.host, domainsAny)) return true
        if (thirdParty && matchesDomainSet(parsed.host, domainsThirdParty)) return true
        if (!thirdParty && matchesDomainSet(parsed.host, domainsFirstParty)) return true
        for (rule in paths) {
            if (!constraintApplies(rule.constraint, thirdParty)) continue
            if (!matchesDomain(parsed.host, rule.domain)) continue
            if (rule.pathRegex != null) {
                if (rule.pathRegex.containsMatchIn(parsed.rawPath)) return true
            } else if (parsed.rawPath.startsWith(rule.pathPrefix)) {
                return true
            }
        }
        for (rule in wildcards) {
            if (constraintApplies(rule.constraint, thirdParty) && rule.regex.containsMatchIn(parsed.fullUrl)) return true
        }
        for (rule in substrings) {
            if (!constraintApplies(rule.constraint, thirdParty)) continue
            if (parsed.fullUrl.contains(rule.needle)) return true
        }
        return false
    }

    private fun matchesDomainSet(host: String, set: Set<String>): Boolean {
        if (set.isEmpty()) return false
        var candidate = host
        while (true) {
            if (candidate in set) return true
            val dot = candidate.indexOf('.')
            if (dot < 0) return false
            candidate = candidate.substring(dot + 1)
        }
    }

    private fun matchesDomain(host: String, domain: String): Boolean =
        host == domain || host.endsWith(".$domain")

    private fun constraintApplies(constraint: Int, thirdParty: Boolean): Boolean = when (constraint) {
        Constraint.THIRD_PARTY -> thirdParty
        Constraint.FIRST_PARTY -> !thirdParty
        else -> true
    }

    private data class ParsedUrl(val host: String, val rawPath: String, val fullUrl: String)

    private fun parseUrl(url: String): ParsedUrl? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return null
        if (host.isEmpty()) return null
        val rawPath = uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
        return ParsedUrl(host, rawPath, url.lowercase())
    }

    private data class PathRule(
        val domain: String,
        val pathPrefix: String,
        val pathRegex: Regex?,
        val constraint: Int,
    )

    private data class WildcardRule(val regex: Regex, val constraint: Int)

    private data class SubstringRule(val needle: String, val constraint: Int)

    private data class CosmeticRule(val domains: List<String>, val selector: String) {
        fun matches(host: String): Boolean =
            domains.any { domain -> host == domain || host.endsWith(".$domain") }
    }

    private object Constraint {
        const val ANY = 0
        const val THIRD_PARTY = 1
        const val FIRST_PARTY = 2
    }

    class Builder internal constructor() {
        private val blockDomainsAny = HashSet<String>()
        private val blockDomainsThirdParty = HashSet<String>()
        private val blockDomainsFirstParty = HashSet<String>()
        private val blockPaths = ArrayList<PathRule>()
        private val blockWildcards = ArrayList<WildcardRule>()
        private val blockSubstrings = ArrayList<SubstringRule>()
        private val allowDomainsAny = HashSet<String>()
        private val allowDomainsThirdParty = HashSet<String>()
        private val allowDomainsFirstParty = HashSet<String>()
        private val allowPaths = ArrayList<PathRule>()
        private val allowWildcards = ArrayList<WildcardRule>()
        private val allowSubstrings = ArrayList<SubstringRule>()
        private val cosmeticHideGlobal = LinkedHashSet<String>()
        private val cosmeticHideRules = ArrayList<CosmeticRule>()
        private val cosmeticAllowGlobal = LinkedHashSet<String>()
        private val cosmeticAllowRules = ArrayList<CosmeticRule>()

        fun addFilterText(text: String): Builder {
            text.lineSequence().forEach { addLine(it, forceAllow = false) }
            return this
        }

        fun addAllowText(text: String): Builder {
            text.lineSequence().forEach { addLine(it, forceAllow = true) }
            return this
        }

        private fun addLine(rawLine: String, forceAllow: Boolean) {
            val line = rawLine.trim()
            if (line.isEmpty()) return
            val allowCosmeticIndex = line.indexOf("#@#")
            if (allowCosmeticIndex >= 0) {
                addCosmetic(line, allowCosmeticIndex, allow = true)
                return
            }
            val hideCosmeticIndex = line.indexOf("##")
            if (hideCosmeticIndex >= 0) {
                addCosmetic(line, hideCosmeticIndex, allow = false)
                return
            }
            if (line.startsWith("!") || line.startsWith("#")) return
            val withoutInlineComment = line.substringBefore(" #").trim()
            if (withoutInlineComment.isEmpty()) return

            val hostTokens = withoutInlineComment.split(WHITESPACE)
            if (hostTokens.size >= 2 && hostTokens[0] in HOSTS_FILE_IPS) {
                hostTokens.drop(1).takeWhile { !it.startsWith("#") }.forEach { token ->
                    addDomainRule(token.trim().lowercase(), forceAllow, Constraint.ANY)
                }
                return
            }

            val dollar = withoutInlineComment.lastIndexOf('$')
            val pattern = if (dollar > 0) withoutInlineComment.substring(0, dollar).trim() else withoutInlineComment
            val options = if (dollar > 0) withoutInlineComment.substring(dollar + 1).split(',') else emptyList()
            var thirdPartyOnly = false
            var firstPartyOnly = false
            options.forEach { option ->
                when (option.trim().lowercase()) {
                    "third-party" -> thirdPartyOnly = true
                    "~third-party" -> firstPartyOnly = true
                }
            }
            val constraint = when {
                thirdPartyOnly -> Constraint.THIRD_PARTY
                firstPartyOnly -> Constraint.FIRST_PARTY
                else -> Constraint.ANY
            }

            var body = pattern
            var isAllow = forceAllow
            if (body.startsWith("@@")) {
                isAllow = true
                body = body.substring(2).trim()
            }
            if (body.isEmpty()) return

            val anchored = body.startsWith("||")
            if (anchored) body = body.substring(2)
            addNetworkPattern(body, anchored, isAllow, constraint)
        }

        private fun addNetworkPattern(body: String, anchored: Boolean, allow: Boolean, constraint: Int) {
            val pattern = body.trim()
            if (pattern.isEmpty()) return
            if (anchored) {
                val slash = pattern.indexOf('/')
                if (slash < 0) {
                    val domain = pattern.trimEnd('^', '|').lowercase()
                    if (!isValidDomain(domain)) return
                    addDomainRule(domain, allow, constraint)
                    return
                }
                val domain = pattern.substring(0, slash).trimEnd('^', '|').lowercase()
                if (!isValidDomain(domain)) return
                val rawPath = pattern.substring(slash).trimEnd('^', '|')
                if (rawPath.isEmpty() || rawPath == "/") {
                    addDomainRule(domain, allow, constraint)
                    return
                }
                val pathRule = if (rawPath.contains('*')) {
                    PathRule(domain, rawPath, Regex(wildcardRegexBody(rawPath, endAnchored = false)), constraint)
                } else {
                    PathRule(domain, rawPath, null, constraint)
                }
                if (allow) allowPaths += pathRule else blockPaths += pathRule
                return
            }
            val lower = pattern.lowercase()
            val looksLikeDomain = !lower.contains('/') && !lower.contains('*') && !lower.contains('|') &&
                !lower.contains('^') && !lower.contains('?') && !lower.contains('=') && isValidDomain(lower)
            if (looksLikeDomain) {
                addDomainRule(lower, allow, constraint)
                return
            }
            val cleaned = pattern.trimEnd('^')
            val cleanedLower = cleaned.lowercase()
            val hasWildcard = cleanedLower.contains('*')
            val hasUrlChars = cleanedLower.contains('/') || cleanedLower.contains('?') || cleanedLower.contains('=') ||
                cleanedLower.contains('&') || cleanedLower.contains(':')
            if (hasWildcard) {
                val startAnchored = cleanedLower.startsWith("|")
                val endAnchored = cleanedLower.endsWith("|")
                val core = cleanedLower.trim('|')
                val regex = Regex(wildcardRegexBody(core, startAnchored, endAnchored))
                val rule = WildcardRule(regex, constraint)
                if (allow) allowWildcards += rule else blockWildcards += rule
                return
            }
            if (hasUrlChars) {
                val substring = cleanedLower.trimStart('|').trimEnd('^', '|')
                // Aturan substring pendek (mis. "/ad") berisiko menyapu URL sah;
                // terapkan panjang minimum aman dan hormati opsi $third-party.
                val minLength = if (substring.contains('/')) 4 else 6
                if (substring.length >= minLength) {
                    val rule = SubstringRule(substring, constraint)
                    if (allow) allowSubstrings += rule else blockSubstrings += rule
                }
                return
            }
            val domain = cleanedLower.trim('|')
            addDomainRule(domain, allow, constraint)
        }

        private fun addDomainRule(domain: String, allow: Boolean, constraint: Int) {
            if (!isValidDomain(domain)) return
            val targetConstraint = if (allow) {
                if (constraint == Constraint.THIRD_PARTY) allowDomainsThirdParty
                else if (constraint == Constraint.FIRST_PARTY) allowDomainsFirstParty
                else allowDomainsAny
            } else {
                if (constraint == Constraint.THIRD_PARTY) blockDomainsThirdParty
                else if (constraint == Constraint.FIRST_PARTY) blockDomainsFirstParty
                else blockDomainsAny
            }
            targetConstraint += domain
        }

        private fun addCosmetic(line: String, index: Int, allow: Boolean) {
            val separator = if (allow) "#@#" else "##"
            val left = line.substring(0, index).trim()
            val selector = line.substring(index + separator.length).trim()
            if (selector.isEmpty()) return
            if (selector.any { it == '{' || it == '}' || it == '\n' || it == '\r' } || selector.contains("</")) return
            val domains = if (left.isEmpty()) {
                emptyList()
            } else {
                left.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() && isValidDomain(it) }
            }
            if (left.isNotEmpty() && domains.isEmpty()) return
            if (allow) {
                if (domains.isEmpty()) cosmeticAllowGlobal += selector else cosmeticAllowRules += CosmeticRule(domains, selector)
            } else {
                if (domains.isEmpty()) cosmeticHideGlobal += selector else cosmeticHideRules += CosmeticRule(domains, selector)
            }
        }

        fun build(): FilterRuleEngine = FilterRuleEngine(
            blockDomainsAny = blockDomainsAny,
            blockDomainsThirdParty = blockDomainsThirdParty,
            blockDomainsFirstParty = blockDomainsFirstParty,
            blockPaths = blockPaths,
            blockWildcards = blockWildcards,
            blockSubstrings = blockSubstrings,
            allowDomainsAny = allowDomainsAny,
            allowDomainsThirdParty = allowDomainsThirdParty,
            allowDomainsFirstParty = allowDomainsFirstParty,
            allowPaths = allowPaths,
            allowWildcards = allowWildcards,
            allowSubstrings = allowSubstrings,
            cosmeticHideGlobal = cosmeticHideGlobal,
            cosmeticHideRules = cosmeticHideRules,
            cosmeticAllowGlobal = cosmeticAllowGlobal,
            cosmeticAllowRules = cosmeticAllowRules,
        )
    }

    companion object {
        private val WHITESPACE = Regex("\\s+")
        private val HOSTS_FILE_IPS = setOf("0.0.0.0", "127.0.0.1", "::", "::1")
        private val DOMAIN_REGEX = Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$")

        val EMPTY: FilterRuleEngine = parse(emptyList())

        fun builder(): Builder = Builder()

        fun fromText(vararg texts: String): FilterRuleEngine {
            val builder = builder()
            texts.forEach { builder.addFilterText(it) }
            return builder.build()
        }

        fun parse(filterTexts: List<String>, allowTexts: List<String> = emptyList()): FilterRuleEngine {
            val builder = builder()
            filterTexts.forEach { builder.addFilterText(it) }
            allowTexts.forEach { builder.addAllowText(it) }
            return builder.build()
        }

        fun isThirdParty(host: String, pageHost: String): Boolean {
            val target = host.trim().lowercase().trimEnd('.')
            val page = pageHost.trim().lowercase().trimEnd('.')
            if (target.isEmpty() || page.isEmpty()) return false
            if (target == page || target.endsWith(".$page") || page.endsWith(".$target")) return false
            return baseDomain(target) != baseDomain(page)
        }

        private fun baseDomain(host: String): String {
            if (host.contains(':') || host.all { it.isDigit() || it == '.' }) return host
            val parts = host.split('.')
            return if (parts.size <= 2) host else parts.takeLast(2).joinToString(".")
        }

        private fun isValidDomain(domain: String): Boolean = domain.length <= 253 && DOMAIN_REGEX.matches(domain)

        private fun wildcardRegexBody(pattern: String, startAnchored: Boolean = false, endAnchored: Boolean = false): String {
            val out = StringBuilder()
            out.append('^')
            for (ch in pattern) {
                when (ch) {
                    '*' -> out.append(".*")
                    '^' -> out.append("(?:[^a-zA-Z0-9_.-]|$)")
                    '|' -> Unit
                    else -> {
                        if (ch in "\\.+?()[]{}^$") out.append('\\')
                        out.append(ch)
                    }
                }
            }
            if (endAnchored) out.append('$')
            return out.toString()
        }
    }
}
