package com.bjendaik.smartkey.security

/**
 * Strips sensitive fields (passwords, PINs, tokens, full keys) from logs before persisting or displaying.
 */
object LogRedactor {

    private val sensitiveKeyValueRegex = Regex(
        pattern = "(?i)(password|pass|pin|token|secret|key|auth|credential)\\s*[:=]\\s*['\"]?[^\\s,;'\"]+['\"]?"
    )
    private val longHexRegex = Regex("\\b[0-9a-fA-F]{16,}\\b")
    private val macRegex = Regex("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}")

    fun sanitize(input: String, maskMac: Boolean = false): String {
        var out = sensitiveKeyValueRegex.replace(input) { match ->
            val key = match.groupValues[1]
            "$key=[REDACTED]"
        }
        out = longHexRegex.replace(out, "[HEX_REDACTED]")
        if (maskMac) {
            out = macRegex.replace(out) { m ->
                val v = m.value
                "${v.take(5)}:**:**:${v.takeLast(2)}"
            }
        }
        return out
    }
}
