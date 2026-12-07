package app.safekeys.detection

/**
 * Normalises Hebrew / English text so that obfuscated or differently written
 * words still match the dictionary.
 *
 * Steps:
 *  1. lowercase; offensive emojis become word tokens (🖕 -> "fingermoji")
 *  2. drop invisible characters and Hebrew niqqud (nikud)
 *  3. map final letters to regular ones (ך->כ, ם->מ, ן->נ, ף->פ, ץ->צ)
 *  4. merge letters that are often confused in spelling (ט->ת, ק->כ)
 *  5. map leet-speak digits/symbols to letters (1->i, 0->o, 4->a, 3->e, ...)
 *  6. replace every non-letter with a space (or, in the "squeezed" variant,
 *     delete symbols inside words: "מט*מטם" -> "מתמתמ")
 *  7. collapse repeated letters ("זייין" -> "זין", "אידיוטטט" -> "אידיות")
 *
 * The same normalisation is applied to the dictionary and to the regex patterns,
 * so both sides always agree.
 */
object TextNormalizer {

    // Escapes are resolved by the regex engine, so no bidi/BOM characters live in the source.
    private val invisible = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF\\u00AD]")
    private val niqqud = Regex("[֑-ׇ]")
    private val nonLetter = Regex("[^a-zא-ת]+")
    private val symbolsInWords = Regex("[^a-zא-ת\\s]+")
    private val whitespace = Regex("\\s+")

    private val letterMap = mapOf(
        // final letters
        'ך' to 'כ', 'ם' to 'מ', 'ן' to 'נ', 'ף' to 'פ', 'ץ' to 'צ',
        // common spelling confusions (מטומטם / מתומתם, מניאק / מניאכ)
        'ט' to 'ת', 'ק' to 'כ',
    )

    private val leet = mapOf(
        '0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '5' to 's',
        '7' to 't', '@' to 'a', '$' to 's',
    )

    /** Offensive emojis become words, so the dictionary can list them. */
    private val emojiTokens = mapOf(
        0x1F595 to "fingermoji", // 🖕
        0x1F52A to "weaponmoji", // 🔪
        0x1F52B to "weaponmoji", // 🔫
        0x1F5E1 to "weaponmoji", // 🗡
        0x1F4A3 to "weaponmoji", // 💣
        0x1F921 to "clownmoji",  // 🤡
        0x1F4A9 to "poopmoji",   // 💩
    )

    fun normalize(input: String): String = normalizeInternal(input, squeeze = false)

    /** Like [normalize] but symbols inside words are deleted instead of splitting the word. */
    fun normalizeSqueezed(input: String): String = normalizeInternal(input, squeeze = true)

    private fun normalizeInternal(input: String, squeeze: Boolean): String {
        val lower = replaceEmojis(input.lowercase())
        val cleaned = niqqud.replace(invisible.replace(lower, ""), "")

        val mapped = StringBuilder(cleaned.length)
        for (ch in cleaned) {
            mapped.append(leet[ch] ?: letterMap[ch] ?: ch)
        }

        val spaced = if (squeeze) {
            whitespace.replace(symbolsInWords.replace(mapped, ""), " ").trim()
        } else {
            nonLetter.replace(mapped, " ").trim()
        }
        if (spaced.isEmpty()) return ""

        return spaced.split(' ').joinToString(" ") { collapse(it) }
    }

    /** Applies the letter mapping only; used to write regex patterns in natural Hebrew. */
    fun mapLetters(input: String): String =
        buildString(input.length) { for (ch in input) append(letterMap[ch] ?: ch) }

    /** "aaabbb" -> "ab" (only runs of identical characters). */
    fun collapse(token: String): String {
        val sb = StringBuilder(token.length)
        for (ch in token) {
            if (sb.isEmpty() || sb[sb.length - 1] != ch) sb.append(ch)
        }
        return sb.toString()
    }

    /**
     * Hebrew "skeleton": the word without the vowel letters ו and י (except the first letter),
     * so plene and defective spellings meet: "מטומטם" and "מטמטם" -> "מתמתמ".
     */
    fun skeleton(token: String): String {
        if (token.isEmpty() || token[0] !in 'א'..'ת') return token
        return token[0] + token.substring(1).filter { it != 'ו' && it != 'י' }
    }

    private fun replaceEmojis(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            val token = emojiTokens[cp]
            if (token != null) sb.append(' ').append(token).append(' ') else sb.appendCodePoint(cp)
            i += Character.charCount(cp)
        }
        return sb.toString()
    }
}
