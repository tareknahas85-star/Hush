package com.tarek.blocknumber

/**
 * Number normalization and wildcard matching shared by the blacklist,
 * whitelist, spam database, and call simulator.
 */
object NumberUtils {

    private val BIDI_AND_FORMAT_CHARS = setOf(
        '\u200E', '\u200F', '\u200C', '\u200D',
        '\u202A', '\u202B', '\u202C', '\u202D', '\u202E',
        '\u2066', '\u2067', '\u2068', '\u2069', '\uFEFF'
    )

    /** Converts Arabic-Indic (٠-٩) and Extended Arabic-Indic (۰-۹) digits to ASCII '0'..'9'. */
    private fun toAsciiDigit(ch: Char): Char = when (ch) {
        in '\u0660'..'\u0669' -> ('0' + (ch - '\u0660'))
        in '\u06F0'..'\u06F9' -> ('0' + (ch - '\u06F0'))
        else -> ch
    }

    private fun stripNoise(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch in BIDI_AND_FORMAT_CHARS) continue
            if (ch.isWhitespace() || ch == '-' || ch == '(' || ch == ')' || ch == '.') continue
            sb.append(toAsciiDigit(ch))
        }
        return sb.toString()
    }

    /**
     * Keeps ASCII digits and a single leading '+'. Converts leading "00" to "+".
     * Examples:
     *  "+963 11-223 344" -> "+96311223344"
     *  "00963 944 111 222" -> "+963944111222"
     *  "٠٩٤٤١١١٢٢٢" -> "0944111222"
     */
    fun normalize(raw: String): String {
        val cleaned = stripNoise(raw)
        if (cleaned.isEmpty()) return ""
        val sb = StringBuilder(cleaned.length)
        cleaned.forEachIndexed { i, ch ->
            when {
                ch.isDigit() -> sb.append(ch)
                ch == '+' && i == 0 -> sb.append(ch)
            }
        }
        val result = sb.toString()
        return if (result.startsWith("00") && result.length > 2) {
            "+" + result.substring(2)
        } else {
            result
        }
    }

    /** Like [normalize] but also preserves wildcard characters '*' and '#'. */
    fun normalizePattern(raw: String): String {
        val cleaned = stripNoise(raw)
        if (cleaned.isEmpty()) return ""
        val sb = StringBuilder(cleaned.length)
        cleaned.forEachIndexed { i, ch ->
            when {
                ch.isDigit() || ch == '*' || ch == '#' -> sb.append(ch)
                ch == '+' && i == 0 -> sb.append(ch)
            }
        }
        val result = sb.toString()
        return if (result.startsWith("00") && result.length > 2) {
            "+" + result.substring(2)
        } else {
            result
        }
    }

    /** Returns only ASCII digits from [raw]. */
    fun digitsOnly(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val mapped = toAsciiDigit(ch)
            if (mapped.isDigit()) sb.append(mapped)
        }
        return sb.toString()
    }

    /**
     * Last 9 digits when at least 9 digits exist. Used as an indexed fallback
     * so local format (0944123456) matches international (+963944123456).
     */
    fun suffixKey(raw: String): String {
        val d = digitsOnly(raw)
        return if (d.length >= 9) d.takeLast(9) else ""
    }

    /** Candidate normalized representations for exact database lookups. */
    fun lookupCandidates(raw: String): List<String> {
        val n = normalize(raw)
        if (n.isEmpty()) return emptyList()
        val bare = n.removePrefix("+")
        return linkedSetOf(n, bare, "+$bare", "00$bare").toList()
    }

    /**
     * Wildcard match:
     *  '*' matches any sequence of digits (incl. empty)
     *  '#' matches exactly one digit
     *  Leading '+' / '00' are handled loosely.
     *  For exact patterns (no '*' or '#'), local vs international forms with
     *  at least 9 digits also match via shared 9-digit suffix.
     */
    fun wildcardMatches(pattern: String, number: String): Boolean {
        val p = normalizePattern(pattern)
        val n = normalize(number)
        if (p.isEmpty() || n.isEmpty()) return false

        val hasWildcard = p.contains('*') || p.contains('#')
        val body = buildString {
            p.forEach { ch ->
                when (ch) {
                    '*' -> append("[0-9]*")
                    '#' -> append("[0-9]")
                    '+' -> {} // handled loosely below
                    else -> append(ch)
                }
            }
        }
        val directMatch = try {
            val regex = Regex("^\\+?$body$")
            regex.matches(n) || regex.matches(n.removePrefix("+"))
        } catch (_: Exception) {
            false
        }
        if (directMatch) return true

        // Fallback for exact numbers comparing local (0944...) vs international (+963944...)
        if (!hasWildcard) {
            val pSuffix = suffixKey(p)
            val nSuffix = suffixKey(n)
            if (pSuffix.isNotEmpty() && pSuffix == nSuffix) return true
        }
        return false
    }
}
