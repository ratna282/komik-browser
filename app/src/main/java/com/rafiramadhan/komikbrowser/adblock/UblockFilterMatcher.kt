package com.rafiramadhan.komikbrowser.adblock

data class UblockRules(
    val block: List<String> = emptyList(),
    val allow: List<String> = emptyList(),
)

object UblockFilterMatcher {
    private val HOSTS_LOCAL = setOf("0.0.0.0", "127.0.0.1", "::", "::1")

    fun compile(text: String): UblockRules {
        val block = LinkedHashSet<String>()
        val allow = LinkedHashSet<String>()
        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("!") || line.startsWith("#") || line.startsWith("[")) return@forEach
            when {
                line.startsWith("@@") -> normalizeDomainRule(line.removePrefix("@@"))?.let { allow += it }
                line.startsWith("||") || line.startsWith("|") -> normalizeDomainRule(line.trimStart('|'))?.let { block += it }
                else -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 2 && parts[0] in HOSTS_LOCAL) {
                        normalizeHost(parts[1])?.let { host ->
                            if (host != "localhost" && !host.startsWith("localhost.")) block += host
                        }
                    }
                }
            }
        }
        return UblockRules(block = block.toList(), allow = allow.toList())
    }

    private fun normalizeDomainRule(rule: String): String? {
        var value = rule.trim().substringBefore('$').substringBefore('^')
        value = value.trimStart('|').trim('/')
        value = value.substringBefore('/')
        value = value.substringBefore('?')
        return normalizeHost(value)
    }

    private fun normalizeHost(raw: String): String? {
        val value = raw.trim().lowercase().trimEnd('.').removePrefix(".")
        if (value.isBlank() || value.contains(' ') || value.contains('*')) return null
        if (!value.contains('.')) return null
        if (value.any { !(it.isLetterOrDigit() || it == '.' || it == '-' || it == '_') }) return null
        return value
    }

    fun matches(rules: UblockRules, host: String): Boolean {
        val normalized = host.trim().lowercase().trimEnd('.')
        if (normalized.isBlank()) return false
        if (rules.allow.any { domainMatches(normalized, it) }) return false
        return rules.block.any { domainMatches(normalized, it) }
    }

    private fun domainMatches(host: String, domain: String): Boolean =
        host == domain || host.endsWith(".$domain")
}
