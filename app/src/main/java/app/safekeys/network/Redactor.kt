package app.safekeys.network

import java.text.Normalizer

/**
 * Removes strong identifiers on the device before anything is sent. The backend assumes pre-redacted input.
 *
 * Replaced: phone numbers, e-mail addresses, links, street addresses, long digit runs (ID numbers, card-like
 * numbers) and @handles. Replaced with [PHONE], [EMAIL], [LINK], [LOCATION], [ID], [HANDLE].
 *
 * NOT replaced (known limitation): personal names. Number words ("חמש שש..."), letter-for-digit tricks and
 * addresses without a street word are not caught.
 *
 * Any exception makes [redactOrNull] return null, and the caller then sends nothing for that message.
 */
object Redactor {

    private val bidiAndInvisible = Regex("[\\u00AD\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]")
    private val bracketAt = Regex("\\s*[\\[(]\\s*at\\s*[\\])]\\s*", RegexOption.IGNORE_CASE)
    private val bracketDot = Regex("\\s*[\\[(]\\s*dot\\s*[\\])]\\s*", RegexOption.IGNORE_CASE)

    private val email = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
    private val link = Regex(
        "(?i)\\b(?:https?://|www\\.|t\\.me/)\\S+" +
            "|\\b[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(?:com|net|org|co|il|io|me|ly|gl|info|app|xyz|biz|us|uk|ru)\\b(?:/\\S*)?",
    )
    private val handle = Regex("(?<![\\w@])@[A-Za-z0-9_.]{3,30}\\b")

    /** Israeli and international mobile/landline numbers: 0 + 8-9 digits, or +972 / 972 + 8-9 digits, separators allowed. */
    private val phone = Regex(
        "(?<![0-9])(?:\\+|00)?972[\\s.\\-]*(?:[0-9][\\s.\\-]*){8,9}(?![0-9])" +
            "|(?<![0-9])0(?:[\\s.\\-]*[0-9]){8,9}(?![0-9])",
    )

    /** Hebrew and English street names followed by a house number, or a number followed by a street word. */
    private val hebrewStreet = Regex(
        "(?:רחוב|שדרות|שדרת|סמטת|כיכר|ככר|שד'|שד׳)\\s+[\\u0590-\\u05FF'\"׳״\\-]+(?:\\s+[\\u0590-\\u05FF'\"׳״\\-]+){0,2}" +
            "(?:\\s+\\d{1,4}[\\u0590-\\u05FF]{0,2})?",
    )
    private val englishStreet = Regex(
        "(?i)\\b\\d{1,4}\\s+[a-z][a-z'\\-]*(?:\\s+[a-z][a-z'\\-]*){0,2}\\s+(?:street|st|avenue|ave|road|rd|boulevard|blvd)\\b\\.?",
    )

    /** Any run of 6 or more digits, with spaces, dashes or dots between them (ID numbers, card numbers). */
    private val longDigits = Regex("(?<![0-9])(?:[0-9][\\s.\\-]*){5,}[0-9](?![0-9])")

    /** Redacted text, or null when redaction fails. Never throws. */
    fun redactOrNull(text: String): String? = try {
        redact(text)
    } catch (e: Exception) {
        null
    }

    fun redact(input: String): String {
        var text = Normalizer.normalize(input, Normalizer.Form.NFKC)
        text = toAsciiDigits(bidiAndInvisible.replace(text, ""))
        text = bracketAt.replace(text, "@")
        text = bracketDot.replace(text, ".")
        text = email.replace(text, "[EMAIL]")
        text = link.replace(text, "[LINK]")
        text = handle.replace(text, "[HANDLE]")
        text = phone.replace(text, "[PHONE]")
        text = hebrewStreet.replace(text, "[LOCATION]")
        text = englishStreet.replace(text, "[LOCATION]")
        text = longDigits.replace(text, "[ID]")
        return text
    }

    /** Converts any Unicode decimal digit (Arabic-Indic, Devanagari, ...) to ASCII 0-9. */
    private fun toAsciiDigits(text: String): String {
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val digit = if (Character.getType(cp) == Character.DECIMAL_DIGIT_NUMBER.toInt()) Character.digit(cp, 10) else -1
            if (digit >= 0) sb.append(('0' + digit)) else sb.appendCodePoint(cp)
            i += Character.charCount(cp)
        }
        return sb.toString()
    }
}

/**
 * Prepares redacted text for sending: skips what cannot carry meaning, and keeps the END of long text
 * (the newest content matters most). Pure and unit-tested.
 */
object TextLimits {
    /** Client-side cap. The backend schema has no maximum today (backend change request). */
    const val MAX_CHARS = 1_000

    private val tokenOnly = Regex("\\[(PHONE|EMAIL|LINK|LOCATION|ID|HANDLE)\\]")

    /** Returns the text to send, or null when the message should not be sent. */
    fun prepare(redacted: String): String? {
        val trimmed = redacted.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.codePointCount(0, trimmed.length) < 2) return null
        // Emoji or punctuation only: nothing to analyse.
        if (trimmed.none { it.isLetterOrDigit() }) return null
        // Only redaction tokens left, such as "[PHONE]": nothing to analyse.
        if (tokenOnly.replace(trimmed, "").none { it.isLetterOrDigit() }) return null
        return truncateKeepingEnd(trimmed, MAX_CHARS)
    }

    /** Keeps the last [max] characters, starting at a word boundary when one is close, never inside a surrogate pair. */
    fun truncateKeepingEnd(text: String, max: Int): String {
        if (text.length <= max) return text
        var start = text.length - max
        if (Character.isLowSurrogate(text[start])) start++
        val cut = text.substring(start)
        val space = cut.indexOfFirst { it.isWhitespace() }
        return if (space in 0..(max / 4)) cut.substring(space + 1).trimStart() else cut
    }
}
